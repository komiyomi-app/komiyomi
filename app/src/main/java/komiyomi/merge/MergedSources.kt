package komiyomi.merge

import komiyomi.data.merge.KomiMergeRepository
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * C1 + D5: finds where a merged chapter/episode really lives, and its fallback copies.
 *
 * D5 "Source order" = the merge's entry priority: when a chapter fails to load from its own source,
 * the reader/player tries the same chapter number on the next entries, in that order.
 */
object MergedSources {
    private val repository: KomiMergeRepository get() = Injekt.get()

    /**
     * The chapter itself first, then the same chapter number on the other entries of merge
     * [mergeId], in source order. Unrecognized numbers (< 0) have no fallbacks.
     */
    suspend fun chapterCandidates(mergeId: Long, chapter: Chapter): List<Pair<Manga, Chapter>> {
        val getManga: GetManga = Injekt.get()
        val chapters: ChapterRepository = Injekt.get()
        val own = getManga.await(chapter.mangaId)?.let { listOf(it to chapter) }.orEmpty()
        if (chapter.chapterNumber < 0) return own
        val others = repository.getEntries(anime = false, mergeId)
            .filter { it.entryId != chapter.mangaId }
            .mapNotNull { entry ->
                val manga = getManga.await(entry.entryId) ?: return@mapNotNull null
                val copy = chapters.getChapterByMangaId(entry.entryId, applyScanlatorFilter = false)
                    .firstOrNull { it.chapterNumber == chapter.chapterNumber }
                    ?: return@mapNotNull null
                manga to copy
            }
        return own + others
    }

    /** Same as [chapterCandidates] for an anime episode. */
    suspend fun episodeCandidates(mergeId: Long, episode: Episode): List<Pair<Anime, Episode>> {
        val getAnime: GetAnime = Injekt.get()
        val episodes: EpisodeRepository = Injekt.get()
        val own = getAnime.await(episode.animeId)?.let { listOf(it to episode) }.orEmpty()
        if (episode.episodeNumber < 0) return own
        val others = repository.getEntries(anime = true, mergeId)
            .filter { it.entryId != episode.animeId }
            .mapNotNull { entry ->
                val anime = getAnime.await(entry.entryId) ?: return@mapNotNull null
                val copy = episodes.getEpisodeByAnimeId(entry.entryId)
                    .firstOrNull { it.episodeNumber == episode.episodeNumber }
                    ?: return@mapNotNull null
                anime to copy
            }
        return own + others
    }
}
