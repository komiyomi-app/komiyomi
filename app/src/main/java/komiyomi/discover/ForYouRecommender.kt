package komiyomi.discover

import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.domain.link.MediaLinks
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap

/**
 * K15 "For you": recommendations of the newest library entries tracked on (or linked to) AniList,
 * merged and ranked by how many of them recommend a title, then its AniList score.
 * Titles already in the library are left out. Results are cached for [CACHE_TTL_MS].
 */
class ForYouRecommender(
    private val provider: CatalogProvider = CatalogProvider.default,
    private val mediaLinks: MediaLinks = Injekt.get(),
    private val trackerManager: TrackerManager = Injekt.get(),
) {

    private class CacheEntry(val seeds: List<Long>, val value: List<CatalogMedia>) {
        val time = System.currentTimeMillis()
        fun isFreshFor(seeds: List<Long>) = this.seeds == seeds && System.currentTimeMillis() - time < CACHE_TTL_MS
    }

    private class Candidate(val media: CatalogMedia) {
        var count = 0
        var ratingSum = 0
    }

    /** Empty when the library has no AniList-linked entries (the row is hidden then). */
    suspend fun forYou(isManga: Boolean): List<CatalogMedia> {
        // KOMI: library titles tracked on AniList (and Discover links), newest first
        val owned = owned(isManga, trackerManager.aniList.id)
        if (owned.isEmpty()) return emptyList()
        val inLibrary = owned.mapTo(HashSet()) { it.remoteId }
        val seeds = owned.sortedByDescending { it.dateAdded }.map { it.remoteId }.take(MAX_SEEDS)

        cache[isManga]?.takeIf { it.isFreshFor(seeds) }?.let { return it.value }

        val candidates = LinkedHashMap<Long, Candidate>()
        var failures = 0
        // One request at a time (the provider also serializes these) to respect AniList's rate limit.
        for (seed in seeds) {
            val recommendations = try {
                provider.recommendations(seed, background = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "For you: no recommendations for $seed" }
                failures++
                continue
            }
            recommendations
                .filter { it.media.isManga == isManga && it.media.id !in inLibrary && it.rating > 0 }
                .take(PER_SEED)
                .forEach { rec ->
                    val candidate = candidates.getOrPut(rec.media.id) { Candidate(rec.media) }
                    candidate.count++
                    candidate.ratingSum += rec.rating
                }
        }
        // Everything failed (offline, rate limited): show nothing and don't cache it.
        if (failures == seeds.size) return emptyList()

        val result = candidates.values
            .sortedWith(
                compareByDescending<Candidate> { it.count }
                    .thenByDescending { it.media.score ?: 0 }
                    .thenByDescending { it.ratingSum },
            )
            .take(MAX_RESULTS)
            .map { it.media }
        cache[isManga] = CacheEntry(seeds, result)
        return result
    }

    /** "Because you liked X": a title from the library. */
    data class BecauseLiked(val title: String, val items: List<CatalogMedia>)

    /**
     * Recommendations of one of your best-scored AniList titles (it changes each day among the
     * top 5). Null when nothing is scored or nothing new is recommended.
     */
    suspend fun becauseYouLiked(isManga: Boolean): BecauseLiked? {
        // AniList first, then MyAnimeList (whichever the library is linked to)
        for (trackerId in listOf(trackerManager.aniList.id, CatalogProvider.MAL)) {
            val owned = owned(isManga, trackerId)
            if (owned.isEmpty()) continue
            val inLibrary = owned.mapTo(HashSet()) { it.remoteId }
            val scored = owned.filter { it.score > 0 && it.title.isNotBlank() }
                .sortedByDescending { it.score }
                .take(5)
            if (scored.isEmpty()) continue
            val pick = scored[(System.currentTimeMillis() / DAY_MS % scored.size).toInt()]
            val seed = pick.remoteId
            val title = pick.title
            val cacheKey = "$isManga-$trackerId-$seed"
            becauseCache[cacheKey]?.let { return it }
            val items = CatalogProvider.forTracker(
                trackerId,
            ).recommendations(seed, isManga = isManga, background = true)
                .filter { it.media.isManga == isManga && it.media.id !in inLibrary }
                .take(MAX_RESULTS)
                .map { it.media }
            if (items.isEmpty()) continue
            return BecauseLiked(title, items).also { becauseCache[cacheKey] = it }
        }
        return null
    }

    private data class Owned(val remoteId: Long, val title: String, val score: Double, val dateAdded: Long)

    /** Library titles on [trackerId]: from their tracks, plus Discover "In library" links. */
    private suspend fun owned(isManga: Boolean, trackerId: Long): List<Owned> {
        val fromTracks = if (isManga) {
            val getTracks = Injekt.get<GetMangaTracks>()
            Injekt.get<GetLibraryManga>().await().distinctBy { it.id }.flatMap { lib ->
                getTracks.await(lib.id).filter { it.trackerId == trackerId }
                    .map { Owned(it.remoteId, it.title.ifBlank { lib.manga.title }, it.score, lib.manga.dateAdded) }
            }
        } else {
            val getTracks = Injekt.get<GetAnimeTracks>()
            Injekt.get<GetLibraryAnime>().await().distinctBy { it.id }.flatMap { lib ->
                getTracks.await(lib.id).filter { it.trackerId == trackerId }
                    .map { Owned(it.remoteId, it.title.ifBlank { lib.anime.title }, it.score, lib.anime.dateAdded) }
            }
        }
        val fromLinks = mediaLinks.getFavoriteLinks(isAnime = !isManga, trackerId = trackerId)
            .map { Owned(it.remoteId, "", 0.0, 0L) }
        return (fromTracks + fromLinks).filter { it.remoteId > 0 }.distinctBy { it.remoteId }
    }

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private val becauseCache = ConcurrentHashMap<String, BecauseLiked>()
        private const val MAX_SEEDS = 10
        private const val PER_SEED = 10
        private const val MAX_RESULTS = 20
        private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L

        // Shared, so the cache survives the Discover screen model.
        private val cache = ConcurrentHashMap<Boolean, CacheEntry>()
    }
}
