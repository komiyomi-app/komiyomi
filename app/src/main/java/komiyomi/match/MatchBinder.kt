package komiyomi.match

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.entries.manga.model.toSManga
import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.manga.interactor.AddMangaTracks
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.manga.MangaTrack
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.browse.anime.migration.search.MigrateAnimeDialogScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.migration.search.MigrateMangaDialogScreenModel
import komiyomi.catalog.CatalogDetails
import komiyomi.domain.link.MediaLink
import komiyomi.domain.link.MediaLinks
import komiyomi.domain.source.TrackerSource
import komiyomi.trackeronly.TrackerOnlyEntries
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaUpdate
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.interactor.SetMangaDefaultChapterFlags
import tachiyomi.domain.items.chapter.interactor.UpdateChapter
import tachiyomi.domain.items.chapter.model.toChapterUpdate
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.toEpisodeUpdate
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * K7: turns the match the user picked into a library entry that is linked to the tracker title.
 *
 * 1. Create (or reuse) the local entry and fetch its episodes/chapters.
 * 2. Add it to the library (default category if the user set one).
 * 3. Save the [MediaLink] so the Watch/Read button opens it directly next time.
 * 4. If logged in to AniList: bind the tracker (Aniyomi's AddAnimeTracks/AddMangaTracks, which also
 *    runs Sync*ProgressWithTrack) and mark already watched/read items as seen/read locally.
 */
class MatchBinder(
    private val trackerOnlyEntries: TrackerOnlyEntries = TrackerOnlyEntries(),
    private val trackerManager: TrackerManager = Injekt.get(),
    private val mediaLinks: MediaLinks = Injekt.get(),
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
    // Anime
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val getAnime: GetAnime = Injekt.get(),
    private val updateAnime: UpdateAnime = Injekt.get(),
    private val updateAnimeFromRemote: UpdateAnimeFromRemote = Injekt.get(),
    private val getAnimeCategories: GetAnimeCategories = Injekt.get(),
    private val setAnimeCategories: SetAnimeCategories = Injekt.get(),
    private val setAnimeDefaultEpisodeFlags: SetAnimeDefaultEpisodeFlags = Injekt.get(),
    private val addAnimeTracks: AddAnimeTracks = Injekt.get(),
    private val getAnimeTracks: GetAnimeTracks = Injekt.get(),
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId = Injekt.get(),
    private val updateEpisode: UpdateEpisode = Injekt.get(),
    // Manga
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val syncChaptersWithSource: SyncChaptersWithSource = Injekt.get(),
    private val getMangaCategories: GetMangaCategories = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
    private val setMangaDefaultChapterFlags: SetMangaDefaultChapterFlags = Injekt.get(),
    private val addMangaTracks: AddMangaTracks = Injekt.get(),
    private val getMangaTracks: GetMangaTracks = Injekt.get(),
    private val getChaptersByMangaId: GetChaptersByMangaId = Injekt.get(),
    private val updateChapter: UpdateChapter = Injekt.get(),
) {

    /** @param trackerBound false if the user is logged in but binding the tracker failed. */
    data class BindResult(val entryId: Long, val trackerBound: Boolean)

    /**
     * The local entry already linked to this tracker title, if it still exists.
     *
     * @param includeTrackerOnly also return K12 tracker-only entries (no source picked yet).
     */
    suspend fun linkedEntryId(
        isAnime: Boolean,
        remoteId: Long,
        includeTrackerOnly: Boolean = false,
        trackerId: Long = TrackerManager.ANILIST,
    ): Long? = withIOContext {
        val link = mediaLinks.get(isAnime, trackerId, remoteId) ?: return@withIOContext null
        if (!includeTrackerOnly && link.sourceId == TrackerSource.ID) return@withIOContext null
        val exists = if (isAnime) getAnime.await(link.entryId) != null else getManga.await(link.entryId) != null
        if (!exists) {
            mediaLinks.delete(isAnime, trackerId, remoteId)
            return@withIOContext null
        }
        link.entryId
    }

    /** True when the tracker title is linked to an entry that is in the library (favorite). */
    suspend fun isInLibrary(isAnime: Boolean, remoteId: Long, trackerId: Long): Boolean = withIOContext {
        val entryId = linkedEntryId(isAnime, remoteId, includeTrackerOnly = true, trackerId = trackerId)
            ?: return@withIOContext false
        if (isAnime) getAnime.await(entryId)?.favorite == true else getManga.await(entryId)?.favorite == true
    }

    /**
     * Title page "In library" button: adds or removes the linked entry. Only the favorite flag
     * changes, so categories, progress, tracking and the date added are kept (and Undo is exact).
     * Returns false when no linked entry exists.
     */
    suspend fun setInLibrary(isAnime: Boolean, remoteId: Long, trackerId: Long, inLibrary: Boolean): Boolean =
        withIOContext {
            val entryId = linkedEntryId(isAnime, remoteId, includeTrackerOnly = true, trackerId = trackerId)
                ?: return@withIOContext false
            if (isAnime) {
                updateAnime.await(AnimeUpdate(id = entryId, favorite = inLibrary))
            } else {
                updateManga.await(MangaUpdate(id = entryId, favorite = inLibrary))
            }
            true
        }

    /** K11 change source: the picked match as a local entry, without adding it to the library. */
    suspend fun localAnime(candidate: MatchCandidate): Anime = withIOContext {
        networkToLocalAnime.await(requireNotNull(candidate.anime).toDomainAnime(candidate.sourceId))
    }

    /** K11 change source: the picked match as a local entry, without adding it to the library. */
    suspend fun localManga(candidate: MatchCandidate): Manga = withIOContext {
        networkToLocalManga.await(requireNotNull(candidate.manga).toDomainManga(candidate.sourceId))
    }

    suspend fun bindAnime(details: CatalogDetails, candidate: MatchCandidate, source: AnimeSource): BindResult =
        withIOContext {
            val sAnime = requireNotNull(candidate.anime)
            var anime = networkToLocalAnime.await(sAnime.toDomainAnime(source.id))

            // Episodes are needed to mark already watched ones. Failure is fine: the title screen retries.
            updateAnimeFromRemote.awaitEpisodesUpdate(
                source = source,
                anime = anime,
                fetchDetails = true,
                fetchEpisodes = true,
            ).getOrNull()?.anime?.let { anime = it }

            // K12: a tracker-only entry moves onto the picked source (categories, tracks, flags).
            val trackerOnly = trackerOnlyEntries.findAnime(details.id, details.trackerId)
            if (trackerOnly != null && trackerOnly.id != anime.id) {
                migrateTrackerOnlyAnime(trackerOnly, anime)
            } else if (!anime.favorite) {
                setAnimeDefaultEpisodeFlags.await(anime)
                updateAnime.awaitUpdateFavorite(anime.id, true)
                val defaultId = libraryPreferences.defaultAnimeCategory().get().toLong()
                val category = getAnimeCategories.await().find { !it.isSystemCategory && it.id == defaultId }
                if (category != null) setAnimeCategories.await(anime.id, listOf(category.id))
            }

            // K14: AniList or MyAnimeList, whichever the title came from.
            val trackerId = details.trackerId
            mediaLinks.save(true, MediaLink(trackerId, details.id, anime.id, source.id))

            BindResult(anime.id, trackerBound = bindAnimeTracker(details, anime.id))
        }

    suspend fun bindManga(details: CatalogDetails, candidate: MatchCandidate, source: CatalogueSource): BindResult =
        withIOContext {
            val sManga = requireNotNull(candidate.manga)
            val manga = networkToLocalManga.await(sManga.toDomainManga(source.id))

            // Chapters are needed to mark already read ones. Failure is fine: the title screen retries.
            try {
                syncChaptersWithSource.await(source.getChapterList(manga.toSManga()), manga, source)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Could not fetch chapters for ${manga.title}" }
            }

            // K12: a tracker-only entry moves onto the picked source (categories, tracks, flags).
            val trackerOnly = trackerOnlyEntries.findManga(details.id, details.trackerId)
            if (trackerOnly != null && trackerOnly.id != manga.id) {
                migrateTrackerOnlyManga(trackerOnly, manga)
            } else if (!manga.favorite) {
                setMangaDefaultChapterFlags.await(manga)
                updateManga.awaitUpdateFavorite(manga.id, true)
                val defaultId = libraryPreferences.defaultMangaCategory().get().toLong()
                val category = getMangaCategories.await().find { !it.isSystemCategory && it.id == defaultId }
                if (category != null) setMangaCategories.await(manga.id, listOf(category.id))
            }

            val trackerId = details.trackerId
            mediaLinks.save(false, MediaLink(trackerId, details.id, manga.id, source.id))

            BindResult(manga.id, trackerBound = bindMangaTracker(details, manga.id))
        }

    internal suspend fun bindAnimeTracker(details: CatalogDetails, animeId: Long): Boolean {
        val tracker = trackerFor(details)
        if (!tracker.isLoggedIn) return true
        if (getAnimeTracks.await(animeId).any { it.trackerId == tracker.id }) {
            // Already bound (e.g. migrated from a tracker-only entry): just mark progress.
            markEpisodesSeen(animeId, tracker.id)
            return true
        }
        return try {
            val track = AnimeTrack.create(tracker.id).apply {
                anime_id = animeId
                remote_id = details.id
                title = details.title
                total_episodes = (details.count ?: 0).toLong()
                tracking_url = details.url
            }
            // Binds on the tracker (adds as "Planning" if it isn't on the list yet) and saves the track.
            addAnimeTracks.bind(tracker.animeService, track, animeId)
            markEpisodesSeen(animeId, tracker.id)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not bind ${tracker.name} to anime $animeId" }
            false
        }
    }

    internal suspend fun bindMangaTracker(details: CatalogDetails, mangaId: Long): Boolean {
        val tracker = trackerFor(details)
        if (!tracker.isLoggedIn) return true
        if (getMangaTracks.await(mangaId).any { it.trackerId == tracker.id }) {
            markChaptersRead(mangaId, tracker.id)
            return true
        }
        return try {
            val track = MangaTrack.create(tracker.id).apply {
                manga_id = mangaId
                remote_id = details.id
                title = details.title
                total_chapters = (details.count ?: 0).toLong()
                tracking_url = details.url
            }
            addMangaTracks.bind(tracker.mangaService, track, mangaId)
            markChaptersRead(mangaId, tracker.id)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not bind ${tracker.name} to manga $mangaId" }
            false
        }
    }

    /** K14: the tracker the title's ID belongs to (AniList or MyAnimeList). */
    private fun trackerFor(details: CatalogDetails): Tracker =
        trackerManager.get(details.trackerId) ?: trackerManager.aniList

    /**
     * K12: reuses Aniyomi's migration (episodes, categories, custom cover/background, tracks) and
     * replaces the old entry, like "Migrate" → "Replace". Keeps the user's own migrate flags.
     */
    private suspend fun migrateTrackerOnlyAnime(old: Anime, new: Anime) {
        val migrator = MigrateAnimeDialogScreenModel()
        val savedFlags = migrator.migrateFlags.get()
        try {
            migrator.migrateAnime(old, new, replace = true, flags = ANIME_MIGRATE_FLAGS)
        } finally {
            migrator.migrateFlags.set(savedFlags)
        }
        // migrateAnime swallows errors; the new entry is only a favorite if it worked.
        check(getAnime.await(new.id)?.favorite == true) { "Could not migrate ${old.title}" }
    }

    private suspend fun migrateTrackerOnlyManga(old: Manga, new: Manga) {
        val migrator = MigrateMangaDialogScreenModel()
        val savedFlags = migrator.migrateFlags.get()
        try {
            migrator.migrateManga(old, new, replace = true, flags = MANGA_MIGRATE_FLAGS)
        } finally {
            migrator.migrateFlags.set(savedFlags)
        }
        check(getManga.await(new.id)?.favorite == true) { "Could not migrate ${old.title}" }
    }

    // Sync*ProgressWithTrack only marks items for "enhanced" trackers, so for AniList we mark
    // episodes up to the remote progress ourselves (same rule: numbered episodes <= progress).
    private suspend fun markEpisodesSeen(animeId: Long, trackerId: Long) {
        val track = getAnimeTracks.await(animeId).firstOrNull { it.trackerId == trackerId } ?: return
        if (track.lastEpisodeSeen <= 0) return
        val updates = getEpisodesByAnimeId.await(animeId)
            .filter { it.isRecognizedNumber && !it.seen && it.episodeNumber <= track.lastEpisodeSeen }
            .map { it.copy(seen = true).toEpisodeUpdate() }
        if (updates.isNotEmpty()) updateEpisode.awaitAll(updates)
    }

    private suspend fun markChaptersRead(mangaId: Long, trackerId: Long) {
        val track = getMangaTracks.await(mangaId).firstOrNull { it.trackerId == trackerId } ?: return
        if (track.lastChapterRead <= 0) return
        val updates = getChaptersByMangaId.await(mangaId)
            .filter { it.isRecognizedNumber && !it.read && it.chapterNumber <= track.lastChapterRead }
            .map { it.copy(read = true).toChapterUpdate() }
        if (updates.isNotEmpty()) updateChapter.awaitAll(updates)
    }

    private companion object {
        // Bits from AnimeMigrationFlags / MangaMigrationFlags (private there): everything except
        // "delete downloaded" (tracker-only entries have no downloads anyway).
        const val ANIME_MIGRATE_FLAGS = 0b01111
        const val MANGA_MIGRATE_FLAGS = 0b01011
    }
}
