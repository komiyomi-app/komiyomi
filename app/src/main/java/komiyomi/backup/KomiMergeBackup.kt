// Ported from TachiyomiSY @ c66aa22 (C1): the merged parts of
// app/src/main/java/eu/kanade/tachiyomi/data/backup/create/creators/MangaBackupCreator.kt,
// restore/restorers/MangaRestorer.kt (resolveMergeSettings) and
// data/src/main/java/tachiyomi/data/backup/RestoreRepositoryImpl.kt (restoreMergedManga).
package komiyomi.backup

import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupMergeSettings
import eu.kanade.tachiyomi.data.backup.models.BackupMergedEntry
import komiyomi.data.merge.KomiMergeRepository
import komiyomi.data.merge.MergeSettings
import komiyomi.domain.source.MergedSource
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.repository.MangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object KomiMergeBackup {
    private val repository: KomiMergeRepository get() = Injekt.get()
    private val mangas: MangaRepository get() = Injekt.get()
    private val animes: AnimeRepository get() = Injekt.get()

    /** The underlying entries of the merged entries in [mangaList]: they are not in the library but must be backed up. */
    suspend fun mangaChildren(mangaList: List<Manga>): List<Manga> =
        mangaList.filter { it.source == MergedSource.ID }
            .flatMap { repository.getEntries(false, it.id) }
            .mapNotNull { runCatching { mangas.getMangaById(it.entryId) }.getOrNull() }

    suspend fun animeChildren(animeList: List<Anime>): List<Anime> =
        animeList.filter { it.source == MergedSource.ID }
            .flatMap { repository.getEntries(true, it.id) }
            .mapNotNull { runCatching { animes.getAnimeById(it.entryId) }.getOrNull() }

    suspend fun put(backup: BackupManga, manga: Manga) {
        if (manga.source != MergedSource.ID) return
        val (entries, settings) = create(anime = false, manga.id) { id ->
            runCatching { mangas.getMangaById(id) }.getOrNull()?.let { it.url to it.source }
        }
        backup.mergedEntries = entries
        backup.mergeSettings = settings
    }

    suspend fun put(backup: BackupAnime, anime: Anime) {
        if (anime.source != MergedSource.ID) return
        val (entries, settings) = create(anime = true, anime.id) { id ->
            runCatching { animes.getAnimeById(id) }.getOrNull()?.let { it.url to it.source }
        }
        backup.mergedEntries = entries
        backup.mergeSettings = settings
    }

    private suspend fun create(
        anime: Boolean,
        mergeId: Long,
        identity: suspend (Long) -> Pair<String, Long>?,
    ): Pair<List<BackupMergedEntry>, BackupMergeSettings?> {
        val entries = repository.getEntries(anime, mergeId).mapNotNull { entry ->
            val (url, source) = identity(entry.entryId) ?: return@mapNotNull null
            BackupMergedEntry(
                fetchChapterUpdates = entry.fetchChapterUpdates,
                chapterPriority = entry.chapterPriority,
                downloadChapters = entry.downloadChapters,
                mangaUrl = url,
                mangaSourceId = source,
            )
        }
        val settings = repository.getSettings(anime, mergeId)?.let { s ->
            val info = s.infoEntryId?.let { identity(it) }
            BackupMergeSettings(
                chapterSortMode = s.chapterSortMode,
                infoMangaUrl = info?.first.orEmpty(),
                infoMangaSourceId = info?.second ?: 0L,
            )
        }
        return entries to settings
    }

    /** Restores the merge of a restored merged manga. Its entries must be restored first. */
    suspend fun restore(backup: BackupManga, mergedId: Long) {
        restore(false, mergedId, backup.mergedEntries, backup.mergeSettings) { url, source ->
            mangas.getMangaByUrlAndSourceId(url, source)?.id
        }
    }

    suspend fun restore(backup: BackupAnime, mergedId: Long) {
        restore(true, mergedId, backup.mergedEntries, backup.mergeSettings) { url, source ->
            animes.getAnimeByUrlAndSourceId(url, source)?.id
        }
    }

    private suspend fun restore(
        anime: Boolean,
        mergedId: Long,
        refs: List<BackupMergedEntry>,
        backupSettings: BackupMergeSettings?,
        idOf: suspend (String, Long) -> Long?,
    ) {
        if (refs.isEmpty()) return
        val ordered = refs.sortedBy { it.chapterPriority }
        val ids = ordered.map { idOf(it.mangaUrl, it.mangaSourceId) }
        repository.addEntries(anime, mergedId, ids.filterNotNull())

        // Per-entry settings (fetch / download / priority) from the backup.
        val saved = repository.getEntries(anime, mergedId)
        val byEntryId = ordered.zip(ids).mapNotNull { (ref, id) -> id?.let { it to ref } }.toMap()
        repository.updateEntries(
            anime,
            saved.sortedBy { byEntryId[it.entryId]?.chapterPriority ?: Int.MAX_VALUE }.map { entry ->
                val ref = byEntryId[entry.entryId] ?: return@map entry
                entry.copy(fetchChapterUpdates = ref.fetchChapterUpdates, downloadChapters = ref.downloadChapters)
            },
        )

        // New backups: mergeSettings. Old SY backups: legacy fields on the entries.
        val sortMode = backupSettings?.chapterSortMode ?: refs.first().chapterSortMode
        val infoRef = if (backupSettings != null) {
            backupSettings.infoMangaUrl.takeIf { it.isNotEmpty() }?.let { it to backupSettings.infoMangaSourceId }
        } else {
            refs.firstOrNull { it.isInfoManga }?.let { it.mangaUrl to it.mangaSourceId }
        }
        val infoId = infoRef?.let { idOf(it.first, it.second) }
        repository.saveSettings(anime, MergeSettings(mergedId, sortMode, infoId ?: saved.firstOrNull()?.entryId))
    }
}
