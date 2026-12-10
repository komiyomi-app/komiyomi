package komiyomi.library

import android.content.Context
import eu.kanade.domain.items.chapter.interactor.SetReadStatus
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.manga.interactor.TrackChapter
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Library selection → "+1": mark the next chapter / episode as done and send it to the trackers.
 * Works for tracker-only titles too (no chapters): their tracker progress just goes up by one.
 */
object KomiPlusOne {

    /** Returns how many titles moved on. */
    suspend fun manga(context: Context, mangaIds: Collection<Long>): Int {
        val getChapters = Injekt.get<GetChaptersByMangaId>()
        val getTracks = Injekt.get<GetMangaTracks>()
        val setRead = Injekt.get<SetReadStatus>()
        val trackChapter = Injekt.get<TrackChapter>()
        var moved = 0
        mangaIds.forEach { id ->
            val chapters = getChapters.await(id).filter { it.chapterNumber >= 0 }.sortedBy { it.chapterNumber }
            val tracked = getTracks.await(id).maxOfOrNull { it.lastChapterRead } ?: 0.0
            val nextChapter = chapters.firstOrNull { !it.read }
            val next = nextChapter?.chapterNumber ?: (maxOf(tracked, chapters.lastOrNull()?.chapterNumber ?: 0.0) + 1)
            if (nextChapter == null && chapters.isNotEmpty() && getTracks.await(id).isEmpty()) return@forEach
            nextChapter?.let { setRead.await(true, it) }
            trackChapter.await(context, id, next)
            moved++
        }
        return moved
    }

    suspend fun anime(context: Context, animeIds: Collection<Long>): Int {
        val getEpisodes = Injekt.get<GetEpisodesByAnimeId>()
        val getTracks = Injekt.get<GetAnimeTracks>()
        val setSeen = Injekt.get<SetSeenStatus>()
        val trackEpisode = Injekt.get<TrackEpisode>()
        var moved = 0
        animeIds.forEach { id ->
            val episodes = getEpisodes.await(id).filter { it.episodeNumber >= 0 }.sortedBy { it.episodeNumber }
            val tracked = getTracks.await(id).maxOfOrNull { it.lastEpisodeSeen } ?: 0.0
            val nextEpisode = episodes.firstOrNull { !it.seen }
            val next = nextEpisode?.episodeNumber ?: (maxOf(tracked, episodes.lastOrNull()?.episodeNumber ?: 0.0) + 1)
            if (nextEpisode == null && episodes.isNotEmpty() && getTracks.await(id).isEmpty()) return@forEach
            nextEpisode?.let { setSeen.await(true, it) }
            trackEpisode.await(context, id, next)
            moved++
        }
        return moved
    }
}
