package komiyomi.entry

import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.catalog.CatalogProvider
import komiyomi.domain.link.MediaLinks
import komiyomi.match.NormalizedLevenshtein
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Finds the AniList id of a local library entry (K11, K15):
 * 1. its Komiyomi link (`komi_media_link`), 2. its AniList track, 3. an AniList search by title.
 */
class EntryAnilistResolver(
    private val provider: CatalogProvider = CatalogProvider.default,
    private val trackerManager: TrackerManager = Injekt.get(),
    private val mediaLinks: MediaLinks = Injekt.get(),
    private val getAnimeTracks: GetAnimeTracks = Injekt.get(),
    private val getMangaTracks: GetMangaTracks = Injekt.get(),
) {

    /** The AniList id from the link or the track, without any network call. */
    suspend fun linkedId(isAnime: Boolean, entryId: Long): Long? = withIOContext {
        val anilistId = trackerManager.aniList.id
        mediaLinks.getByEntry(isAnime, entryId).firstOrNull { it.trackerId == anilistId }?.let {
            return@withIOContext it.remoteId
        }
        if (isAnime) {
            getAnimeTracks.await(entryId).firstOrNull { it.trackerId == anilistId }?.remoteId
        } else {
            getMangaTracks.await(entryId).firstOrNull { it.trackerId == anilistId }?.remoteId
        }
    }

    /** [linkedId], or else the closest AniList search result for [title]. Null if nothing was found. */
    suspend fun resolve(isAnime: Boolean, entryId: Long, title: String): Long? {
        linkedId(isAnime, entryId)?.let { return it }
        if (title.isBlank()) return null
        val results = provider.search(title, isManga = !isAnime)
        val wanted = title.lowercase()
        return results
            .maxByOrNull { NormalizedLevenshtein.similarity(wanted, it.title.lowercase()) }
            ?.id
    }
}
