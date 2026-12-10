package komiyomi.download

import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.KomiCatalogPreferences
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * "Keep next downloaded": after a library update, make sure the next few unwatched episodes /
 * unread chapters of what you're watching or reading are downloaded. A title counts when it is
 * "Watching / Reading" on AniList or MyAnimeList, or (not on those) you have started it.
 * The download queue itself keeps the "only on Wi-Fi" setting.
 */
object KomiKeepAhead {

    private val TRACKERS = setOf(TrackerManager.ANILIST, CatalogProvider.MAL)

    // AniList and MAL store "Watching / Reading" as 1 (manga) or 11 (anime) in the local track
    private val CURRENT = setOf(1L, 11L)

    suspend fun anime() = runSafely {
        val count = KomiCatalogPreferences().keepAhead().get().takeIf { it > 0 } ?: return@runSafely
        val getTracks = Injekt.get<GetAnimeTracks>()
        val getEpisodes = Injekt.get<GetEpisodesByAnimeId>()
        val downloads = Injekt.get<AnimeDownloadManager>()
        var queued = 0
        Injekt.get<GetLibraryAnime>().await().distinctBy { it.id }.forEach { lib ->
            val tracks = getTracks.await(lib.id).filter { it.trackerId in TRACKERS }
            val episodes = getEpisodes.await(lib.id)
            val lastSeen = episodes.filter { it.seen }.maxOfOrNull { it.episodeNumber }
            val current = if (tracks.isEmpty()) lastSeen != null else tracks.any { it.status in CURRENT }
            if (!current) return@forEach
            val anime = lib.anime
            val next = episodes
                .filter { !it.seen && it.episodeNumber > (lastSeen ?: -1.0) }
                .sortedBy { it.episodeNumber }
                .take(count)
                .filterNot { downloads.isEpisodeDownloaded(it.name, it.scanlator, anime.title, anime.source) }
            if (next.isNotEmpty()) {
                downloads.downloadEpisodes(anime, next, autoStart = false)
                queued += next.size
            }
        }
        if (queued > 0) downloads.startDownloads()
    }

    suspend fun manga() = runSafely {
        val count = KomiCatalogPreferences().keepAhead().get().takeIf { it > 0 } ?: return@runSafely
        val getTracks = Injekt.get<GetMangaTracks>()
        val getChapters = Injekt.get<GetChaptersByMangaId>()
        val downloads = Injekt.get<MangaDownloadManager>()
        var queued = 0
        Injekt.get<GetLibraryManga>().await().distinctBy { it.id }.forEach { lib ->
            val tracks = getTracks.await(lib.id).filter { it.trackerId in TRACKERS }
            val chapters = getChapters.await(lib.id, applyScanlatorFilter = true)
            val lastRead = chapters.filter { it.read }.maxOfOrNull { it.chapterNumber }
            val current = if (tracks.isEmpty()) lastRead != null else tracks.any { it.status in CURRENT }
            if (!current) return@forEach
            val manga = lib.manga
            val next = chapters
                .filter { !it.read && it.chapterNumber > (lastRead ?: -1.0) }
                .sortedBy { it.chapterNumber }
                .distinctBy { it.chapterNumber } // one scanlator per chapter
                .take(count)
                .filterNot { downloads.isChapterDownloaded(it.name, it.scanlator, manga.title, manga.source) }
            if (next.isNotEmpty()) {
                downloads.downloadChapters(manga, next, autoStart = false)
                queued += next.size
            }
        }
        if (queued > 0) downloads.startDownloads()
    }

    private inline fun runSafely(block: () -> Unit) {
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Keep next downloaded failed" }
        }
    }
}
