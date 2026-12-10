// Ported from TachiyomiSY app/src/main/java/eu/kanade/domain/manga/interactor/SmartSearchMerge.kt @ c66aa22 (C1).
// Changes: Injekt instead of Metro, manga + anime, and the original entry leaves the library (the merged
// entry replaces it, with its categories, tracks and Komiyomi tracker link).
package komiyomi.merge

import komiyomi.data.merge.KomiMergeRepository
import komiyomi.domain.link.MediaLink
import komiyomi.domain.link.MediaLinks
import komiyomi.domain.source.MergedSource
import komiyomi.domain.source.isMerged
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaUpdate
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.track.anime.repository.AnimeTrackRepository
import tachiyomi.domain.track.manga.repository.MangaTrackRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class KomiMerger(
    private val repository: KomiMergeRepository = Injekt.get(),
    private val mediaLinks: MediaLinks = Injekt.get(),
) {
    class MergeException(val reason: Reason) : Exception(reason.name)

    enum class Reason { SAME_ENTRY, ALREADY_MERGED, MERGED_INTO_MERGED, NOT_FOUND }

    /**
     * Merges [otherId] into [originalId]. If [originalId] is already a merged entry, [otherId] is added
     * to it; otherwise a new merged entry is created from [originalId]. Returns the merged entry's id.
     */
    suspend fun merge(isAnime: Boolean, originalId: Long, otherId: Long): Long {
        if (originalId == otherId) throw MergeException(Reason.SAME_ENTRY)
        return if (isAnime) mergeAnime(originalId, otherId) else mergeManga(originalId, otherId)
    }

    private suspend fun mergeManga(originalId: Long, otherId: Long): Long {
        val mangas: MangaRepository = Injekt.get()
        val original = mangas.getMangaById(originalId)
        val other = mangas.getMangaById(otherId)
        if (other.isMerged()) throw MergeException(Reason.MERGED_INTO_MERGED)

        if (original.isMerged()) {
            if (repository.getEntries(false, original.id).any { it.entryId == other.id }) {
                throw MergeException(Reason.ALREADY_MERGED)
            }
            repository.addEntries(false, original.id, listOf(other.id))
            return original.id
        }

        val merged = Manga.create().copy(
            source = MergedSource.ID,
            url = original.url,
            title = original.title,
            artist = original.artist,
            author = original.author,
            description = original.description,
            genre = original.genre,
            status = original.status,
            thumbnailUrl = original.thumbnailUrl,
            initialized = true,
            favorite = true,
            dateAdded = System.currentTimeMillis(),
            lastUpdate = original.lastUpdate,
            viewerFlags = original.viewerFlags,
            chapterFlags = original.chapterFlags,
        )
        // Reuse a stale merged row with the same url (e.g. from an older merge) instead of a duplicate.
        val existing = mangas.getMangaByUrlAndSourceId(merged.url, MergedSource.ID)
        val mergedId = if (existing != null) {
            if (existing.favorite) throw MergeException(Reason.ALREADY_MERGED)
            mangas.updateManga(MangaUpdate(id = existing.id, favorite = true, dateAdded = merged.dateAdded))
            existing.id
        } else {
            mangas.insertManga(merged) ?: throw MergeException(Reason.NOT_FOUND)
        }

        repository.addEntries(false, mergedId, listOf(original.id, other.id))
        repository.saveSettings(
            false,
            komiyomi.data.merge.MergeSettings(
                mergedId,
                komiyomi.data.merge.MergeSettings.CHAPTER_SORT_NONE,
                original.id,
            ),
        )

        // The merged entry takes the original's place in the library.
        val categories = Injekt.get<GetMangaCategories>().await(original.id).map { it.id }
        Injekt.get<SetMangaCategories>().await(mergedId, categories)
        val tracks: MangaTrackRepository = Injekt.get()
        tracks.getTracksByMangaId(original.id).forEach { tracks.insertManga(it.copy(mangaId = mergedId)) }
        mediaLinks.getByEntry(false, original.id).forEach {
            mediaLinks.save(false, MediaLink(it.trackerId, it.remoteId, mergedId, MergedSource.ID))
        }
        mangas.updateManga(MangaUpdate(id = original.id, favorite = false))
        return mergedId
    }

    private suspend fun mergeAnime(originalId: Long, otherId: Long): Long {
        val animes: AnimeRepository = Injekt.get()
        val original = animes.getAnimeById(originalId)
        val other = animes.getAnimeById(otherId)
        if (other.isMerged()) throw MergeException(Reason.MERGED_INTO_MERGED)

        if (original.isMerged()) {
            if (repository.getEntries(true, original.id).any { it.entryId == other.id }) {
                throw MergeException(Reason.ALREADY_MERGED)
            }
            repository.addEntries(true, original.id, listOf(other.id))
            return original.id
        }

        val merged = Anime.create().copy(
            source = MergedSource.ID,
            url = original.url,
            title = original.title,
            artist = original.artist,
            author = original.author,
            description = original.description,
            genre = original.genre,
            status = original.status,
            thumbnailUrl = original.thumbnailUrl,
            initialized = true,
            favorite = true,
            dateAdded = System.currentTimeMillis(),
            lastUpdate = original.lastUpdate,
            viewerFlags = original.viewerFlags,
            episodeFlags = original.episodeFlags,
        )
        val existing = animes.getAnimeByUrlAndSourceId(merged.url, MergedSource.ID)
        val mergedId = if (existing != null) {
            if (existing.favorite) throw MergeException(Reason.ALREADY_MERGED)
            animes.updateAnime(AnimeUpdate(id = existing.id, favorite = true, dateAdded = merged.dateAdded))
            existing.id
        } else {
            animes.insertAnime(merged) ?: throw MergeException(Reason.NOT_FOUND)
        }

        repository.addEntries(true, mergedId, listOf(original.id, other.id))
        repository.saveSettings(
            true,
            komiyomi.data.merge.MergeSettings(
                mergedId,
                komiyomi.data.merge.MergeSettings.CHAPTER_SORT_NONE,
                original.id,
            ),
        )

        val categories = Injekt.get<GetAnimeCategories>().await(original.id).map { it.id }
        Injekt.get<SetAnimeCategories>().await(mergedId, categories)
        val tracks: AnimeTrackRepository = Injekt.get()
        tracks.getTracksByAnimeId(original.id).forEach { tracks.insertAnime(it.copy(animeId = mergedId)) }
        mediaLinks.getByEntry(true, original.id).forEach {
            mediaLinks.save(true, MediaLink(it.trackerId, it.remoteId, mergedId, MergedSource.ID))
        }
        animes.updateAnime(AnimeUpdate(id = original.id, favorite = false))
        return mergedId
    }

    /** Removes one entry from a merge. When fewer than 2 remain, the last one goes back to the library. */
    suspend fun removeEntry(isAnime: Boolean, mergeId: Long, mergedEntryRowId: Long) {
        repository.removeEntry(isAnime, mergedEntryRowId)
        val left = repository.getEntries(isAnime, mergeId)
        if (left.size >= 2) return
        left.firstOrNull()?.let {
            if (isAnime) {
                Injekt.get<AnimeRepository>().updateAnime(AnimeUpdate(id = it.entryId, favorite = true))
            } else {
                Injekt.get<MangaRepository>().updateManga(MangaUpdate(id = it.entryId, favorite = true))
            }
        }
    }
}
