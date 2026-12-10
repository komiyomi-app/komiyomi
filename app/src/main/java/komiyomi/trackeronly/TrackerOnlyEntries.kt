package komiyomi.trackeronly

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogProvider
import komiyomi.domain.link.MediaLink
import komiyomi.domain.link.MediaLinks
import komiyomi.domain.source.TrackerSource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.interactor.SetMangaDefaultChapterFlags
import tachiyomi.domain.items.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** What a tracker-only entry stores: tracker metadata, no source data. */
data class TrackerTitle(
    val remoteId: Long,
    val isAnime: Boolean,
    val title: String,
    val coverUrl: String?,
    val description: String?,
    val genres: List<String>,
    /** Raw AniList status, e.g. "RELEASING". */
    val status: String?,
    /** K14: which tracker [remoteId] belongs to. */
    val trackerId: Long = TrackerManager.ANILIST,
) {
    companion object {
        /**
         * K14: a tracker-only entry's url. AniList stays the bare id (as before), MyAnimeList is
         * "mal:<id>", so the same number on both trackers can't clash.
         */
        fun url(trackerId: Long, remoteId: Long): String =
            if (trackerId == CatalogProvider.MAL) "$MAL_PREFIX$remoteId" else remoteId.toString()

        /** The tracker and remote id stored in a tracker-only entry's url. */
        fun parseUrl(url: String): Pair<Long, Long> =
            if (url.startsWith(MAL_PREFIX)) {
                CatalogProvider.MAL to url.removePrefix(MAL_PREFIX).toLong()
            } else {
                TrackerManager.ANILIST to url.toLong()
            }

        private const val MAL_PREFIX = "mal:"

        fun from(details: CatalogDetails) = TrackerTitle(
            remoteId = details.id,
            isAnime = !details.isManga,
            title = details.title,
            coverUrl = details.coverUrl,
            description = details.description,
            genres = details.genres,
            status = details.status,
            trackerId = details.trackerId,
        )
    }
}

/**
 * K12: creates library entries in the virtual [TrackerSource] ("Add to library" without picking a
 * source, and the AniList list import). Tracker binding is done by the callers, because the
 * details screen binds through the tracker API while the import already has the list entry.
 */
class TrackerOnlyEntries(
    private val trackerManager: TrackerManager = Injekt.get(),
    private val mediaLinks: MediaLinks = Injekt.get(),
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val getAnime: GetAnime = Injekt.get(),
    private val updateAnime: UpdateAnime = Injekt.get(),
    private val getAnimeCategories: GetAnimeCategories = Injekt.get(),
    private val setAnimeCategories: SetAnimeCategories = Injekt.get(),
    private val setAnimeDefaultEpisodeFlags: SetAnimeDefaultEpisodeFlags = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val getMangaCategories: GetMangaCategories = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
    private val setMangaDefaultChapterFlags: SetMangaDefaultChapterFlags = Injekt.get(),
) {

    /**
     * Adds [title] to the library as a tracker-only entry and links it.
     *
     * @param categoryIds categories to put it in; null = the user's default category.
     * @return the local entry id.
     */
    suspend fun add(title: TrackerTitle, categoryIds: List<Long>? = null): Long = withIOContext {
        val entryId = if (title.isAnime) addAnime(title, categoryIds) else addManga(title, categoryIds)
        val link = MediaLink(title.trackerId, title.remoteId, entryId, TrackerSource.ID)
        mediaLinks.save(title.isAnime, link)
        entryId
    }

    /** The tracker-only entry for this tracker title, if there is one. */
    suspend fun findAnime(remoteId: Long, trackerId: Long = TrackerManager.ANILIST): Anime? = withIOContext {
        val link = mediaLinks.get(true, trackerId, remoteId)
            ?.takeIf { it.sourceId == TrackerSource.ID } ?: return@withIOContext null
        getAnime.await(link.entryId)?.takeIf { it.source == TrackerSource.ID }
    }

    suspend fun findManga(remoteId: Long, trackerId: Long = TrackerManager.ANILIST): Manga? = withIOContext {
        val link = mediaLinks.get(false, trackerId, remoteId)
            ?.takeIf { it.sourceId == TrackerSource.ID } ?: return@withIOContext null
        getManga.await(link.entryId)?.takeIf { it.source == TrackerSource.ID }
    }

    private suspend fun addAnime(title: TrackerTitle, categoryIds: List<Long>?): Long {
        val anime = networkToLocalAnime.await(
            Anime.create().copy(
                source = TrackerSource.ID,
                url = TrackerTitle.url(title.trackerId, title.remoteId),
                title = title.title,
                thumbnailUrl = title.coverUrl,
                description = title.description,
                genre = title.genres,
                status = statusOf(title),
                // Nothing to fetch: the library updater skips it and the title screen doesn't refresh.
                updateStrategy = AnimeUpdateStrategy.ONLY_FETCH_ONCE,
                initialized = true,
            ),
        )
        if (!anime.favorite) {
            setAnimeDefaultEpisodeFlags.await(anime)
            updateAnime.awaitUpdateFavorite(anime.id, true)
            val ids = categoryIds ?: listOf(libraryPreferences.defaultAnimeCategory().get().toLong())
            val valid = getAnimeCategories.await().filter { !it.isSystemCategory && it.id in ids }.map { it.id }
            if (valid.isNotEmpty()) setAnimeCategories.await(anime.id, valid)
        }
        return anime.id
    }

    private suspend fun addManga(title: TrackerTitle, categoryIds: List<Long>?): Long {
        val manga = networkToLocalManga.await(
            Manga.create().copy(
                source = TrackerSource.ID,
                url = TrackerTitle.url(title.trackerId, title.remoteId),
                title = title.title,
                thumbnailUrl = title.coverUrl,
                description = title.description,
                genre = title.genres,
                status = statusOf(title),
                updateStrategy = UpdateStrategy.ONLY_FETCH_ONCE,
                initialized = true,
            ),
        )
        if (!manga.favorite) {
            setMangaDefaultChapterFlags.await(manga)
            updateManga.awaitUpdateFavorite(manga.id, true)
            val ids = categoryIds ?: listOf(libraryPreferences.defaultMangaCategory().get().toLong())
            val valid = getMangaCategories.await().filter { !it.isSystemCategory && it.id in ids }.map { it.id }
            if (valid.isNotEmpty()) setMangaCategories.await(manga.id, valid)
        }
        return manga.id
    }

    // SAnime and SManga use the same status numbers (only anime has UPCOMING).
    private fun statusOf(title: TrackerTitle): Long = when (title.status) {
        "RELEASING" -> SManga.ONGOING
        "FINISHED" -> SManga.COMPLETED
        "CANCELLED" -> SManga.CANCELLED
        "HIATUS" -> SManga.ON_HIATUS
        "NOT_YET_RELEASED" -> if (title.isAnime) SAnime.UPCOMING else SManga.UNKNOWN
        else -> SManga.UNKNOWN
    }.toLong()
}
