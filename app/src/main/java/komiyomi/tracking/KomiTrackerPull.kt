package komiyomi.tracking

import android.app.Application
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.model.toDomainTrack
import eu.kanade.domain.track.manga.model.toDbTrack
import eu.kanade.domain.track.manga.model.toDomainTrack
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.interactor.UpdateChapter
import tachiyomi.domain.items.chapter.model.toChapterUpdate
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.toEpisodeUpdate
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.interactor.InsertMangaTrack
import tachiyomi.i18n.komiyomi.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Library ⋮ → Sync from tracker: for every library title tracked on a logged-in tracker, fetch the
 * progress from the tracker and mark the episodes/chapters up to it as seen/read here. For when you
 * watched or read in another app or on the tracker's website. Only marks, never unmarks.
 * (Aniyomi refreshes the track when a title opens, but only marks chapters for "enhanced" trackers.)
 */
object KomiTrackerPull {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun start(isManga: Boolean) {
        if (job?.isActive == true) return
        job = scope.launch {
            val app = Injekt.get<Application>()
            withUIContext { app.toast(KMR.strings.tracker_pull_started) }
            val (titles, items) = try {
                if (isManga) pullManga() else pullAnime()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Sync from tracker failed" }
                0 to 0
            }
            withUIContext { app.toast(app.stringResource(KMR.strings.tracker_pull_done, titles, items)) }
        }
    }

    /** Waits between titles (AniList allows ~90 requests a minute); on a rate limit waits a minute. */
    private suspend fun <T> paced(onAniList: Boolean, block: suspend () -> T): T? = try {
        block().also { delay(if (onAniList) 800L else 300L) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        if (e.code == 429) delay(60_000)
        null
    } catch (e: Exception) {
        logcat(LogPriority.WARN, e) { "Sync from tracker: one title failed" }
        null
    }

    private suspend fun pullManga(): Pair<Int, Int> {
        val trackerManager = Injekt.get<TrackerManager>()
        val getTracks = Injekt.get<GetMangaTracks>()
        val insertTrack = Injekt.get<InsertMangaTrack>()
        val getChapters = Injekt.get<GetChaptersByMangaId>()
        val updateChapter = Injekt.get<UpdateChapter>()
        var titles = 0
        var items = 0
        Injekt.get<GetLibraryManga>().await().distinctBy { it.id }.forEach { lib ->
            val tracks = getTracks.await(lib.id)
                .mapNotNull { t -> trackerManager.get(t.trackerId)?.takeIf { it.isLoggedIn }?.let { t to it } }
            if (tracks.isEmpty()) return@forEach
            val onAniList = tracks.any { it.second.id == TrackerManager.ANILIST }
            val progress = paced(onAniList) {
                tracks.maxOf { (track, tracker) ->
                    val fresh = tracker.mangaService.refresh(track.toDbTrack()).toDomainTrack() ?: track
                    insertTrack.await(fresh)
                    fresh.lastChapterRead
                }
            } ?: return@forEach
            if (progress <= 0) return@forEach
            val updates = getChapters.await(lib.id)
                .filter { it.isRecognizedNumber && !it.read && it.chapterNumber <= progress }
                .map { it.copy(read = true).toChapterUpdate() }
            if (updates.isNotEmpty()) {
                updateChapter.awaitAll(updates)
                titles++
                items += updates.size
            }
        }
        return titles to items
    }

    private suspend fun pullAnime(): Pair<Int, Int> {
        val trackerManager = Injekt.get<TrackerManager>()
        val getTracks = Injekt.get<GetAnimeTracks>()
        val insertTrack = Injekt.get<InsertAnimeTrack>()
        val getEpisodes = Injekt.get<GetEpisodesByAnimeId>()
        val updateEpisode = Injekt.get<UpdateEpisode>()
        var titles = 0
        var items = 0
        Injekt.get<GetLibraryAnime>().await().distinctBy { it.id }.forEach { lib ->
            val tracks = getTracks.await(lib.id)
                .mapNotNull { t -> trackerManager.get(t.trackerId)?.takeIf { it.isLoggedIn }?.let { t to it } }
            if (tracks.isEmpty()) return@forEach
            val onAniList = tracks.any { it.second.id == TrackerManager.ANILIST }
            val progress = paced(onAniList) {
                tracks.maxOf { (track, tracker) ->
                    val fresh = tracker.animeService.refresh(track.toDbTrack()).toDomainTrack() ?: track
                    insertTrack.await(fresh)
                    fresh.lastEpisodeSeen
                }
            } ?: return@forEach
            if (progress <= 0) return@forEach
            val updates = getEpisodes.await(lib.id)
                .filter { it.isRecognizedNumber && !it.seen && it.episodeNumber <= progress }
                .map { it.copy(seen = true).toEpisodeUpdate() }
            if (updates.isNotEmpty()) {
                updateEpisode.awaitAll(updates)
                titles++
                items += updates.size
            }
        }
        return titles to items
    }
}
