// Ported from TachiyomiSY data/src/main/java/tachiyomi/data/manga/MangaMergeRepositoryImpl.kt @ c66aa22 (C1).
// One repository for both DBs (like KomiFeedRepository): `anime` picks the anime or the manga database.
// "Entry" = a manga or an anime row; "chapter" also means "episode" for anime.
package komiyomi.data.merge

import kotlinx.coroutines.flow.Flow
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler

/** Merge-level settings of one merged entry. */
data class MergeSettings(
    val entryId: Long,
    val chapterSortMode: Int,
    /** The underlying entry whose details (title, cover…) the merged entry shows. Null = first one. */
    val infoEntryId: Long?,
) {
    companion object {
        const val CHAPTER_SORT_NONE = 0
        const val CHAPTER_SORT_NO_DEDUPE = 1
        const val CHAPTER_SORT_PRIORITY = 2
        const val CHAPTER_SORT_MOST_CHAPTERS = 3
        const val CHAPTER_SORT_HIGHEST_CHAPTER_NUMBER = 4
    }
}

/** One underlying entry of a merge. [chapterPriority] 0 = first (also the D5 source order). */
data class MergedEntry(
    val id: Long,
    val mergeId: Long,
    val entryId: Long,
    val fetchChapterUpdates: Boolean,
    val downloadChapters: Boolean,
    val chapterPriority: Int,
)

private fun mapSettings(entryId: Long, sortMode: Long, infoEntryId: Long?) =
    MergeSettings(entryId, sortMode.toInt(), infoEntryId)

private fun mapEntry(
    id: Long,
    mergeId: Long,
    entryId: Long,
    fetchChapterUpdates: Boolean,
    downloadChapters: Boolean,
    chapterPriority: Long,
) = MergedEntry(id, mergeId, entryId, fetchChapterUpdates, downloadChapters, chapterPriority.toInt())

class KomiMergeRepository(
    private val mangaHandler: MangaDatabaseHandler,
    private val animeHandler: AnimeDatabaseHandler,
) {
    suspend fun getSettings(anime: Boolean, entryId: Long): MergeSettings? = if (anime) {
        animeHandler.awaitOneOrNull { komi_mergeQueries.selectMerge(entryId, ::mapSettings) }
    } else {
        mangaHandler.awaitOneOrNull { komi_mergeQueries.selectMerge(entryId, ::mapSettings) }
    }

    fun subscribeSettings(anime: Boolean, entryId: Long): Flow<MergeSettings?> = if (anime) {
        animeHandler.subscribeToOneOrNull { komi_mergeQueries.selectMerge(entryId, ::mapSettings) }
    } else {
        mangaHandler.subscribeToOneOrNull { komi_mergeQueries.selectMerge(entryId, ::mapSettings) }
    }

    /** Underlying entries, in priority (= source) order. */
    suspend fun getEntries(anime: Boolean, mergeId: Long): List<MergedEntry> = if (anime) {
        animeHandler.awaitList { komi_mergeQueries.selectEntriesByMergeId(mergeId, ::mapEntry) }
    } else {
        mangaHandler.awaitList { komi_mergeQueries.selectEntriesByMergeId(mergeId, ::mapEntry) }
    }

    fun subscribeEntries(anime: Boolean, mergeId: Long): Flow<List<MergedEntry>> = if (anime) {
        animeHandler.subscribeToList { komi_mergeQueries.selectEntriesByMergeId(mergeId, ::mapEntry) }
    } else {
        mangaHandler.subscribeToList { komi_mergeQueries.selectEntriesByMergeId(mergeId, ::mapEntry) }
    }

    /** Merged entries that contain [entryId]. */
    suspend fun getMergeIdsContaining(anime: Boolean, entryId: Long): List<Long> = if (anime) {
        animeHandler.awaitList { komi_mergeQueries.selectMergeIdsByEntryId(entryId) }
    } else {
        mangaHandler.awaitList { komi_mergeQueries.selectMergeIdsByEntryId(entryId) }
    }

    suspend fun saveSettings(anime: Boolean, settings: MergeSettings) {
        val sort = settings.chapterSortMode.toLong()
        if (anime) {
            animeHandler.await { komi_mergeQueries.upsertMerge(settings.entryId, sort, settings.infoEntryId) }
        } else {
            mangaHandler.await { komi_mergeQueries.upsertMerge(settings.entryId, sort, settings.infoEntryId) }
        }
    }

    /**
     * Creates or extends the merge [mergeId] with [entryIds] (appended after the existing ones).
     * Entries already in it are ignored.
     */
    suspend fun addEntries(anime: Boolean, mergeId: Long, entryIds: List<Long>) {
        val start = getEntries(anime, mergeId).size
        if (anime) {
            animeHandler.await(inTransaction = true) {
                if (komi_mergeQueries.selectMerge(mergeId).executeAsOneOrNull() == null) {
                    komi_mergeQueries.upsertMerge(
                        mergeId,
                        MergeSettings.CHAPTER_SORT_NONE.toLong(),
                        entryIds.firstOrNull(),
                    )
                }
                entryIds.forEachIndexed { i, id ->
                    komi_mergeQueries.insertEntry(mergeId, id, true, true, (start + i).toLong())
                }
            }
        } else {
            mangaHandler.await(inTransaction = true) {
                if (komi_mergeQueries.selectMerge(mergeId).executeAsOneOrNull() == null) {
                    komi_mergeQueries.upsertMerge(
                        mergeId,
                        MergeSettings.CHAPTER_SORT_NONE.toLong(),
                        entryIds.firstOrNull(),
                    )
                }
                entryIds.forEachIndexed { i, id ->
                    komi_mergeQueries.insertEntry(mergeId, id, true, true, (start + i).toLong())
                }
            }
        }
    }

    /** Saves per-entry settings; the list order becomes the priority (= D5 source order). */
    suspend fun updateEntries(anime: Boolean, entries: List<MergedEntry>) {
        if (anime) {
            animeHandler.await(inTransaction = true) {
                entries.forEachIndexed { i, e ->
                    komi_mergeQueries.updateEntry(e.fetchChapterUpdates, e.downloadChapters, i.toLong(), e.id)
                }
            }
        } else {
            mangaHandler.await(inTransaction = true) {
                entries.forEachIndexed { i, e ->
                    komi_mergeQueries.updateEntry(e.fetchChapterUpdates, e.downloadChapters, i.toLong(), e.id)
                }
            }
        }
    }

    suspend fun removeEntry(anime: Boolean, mergedEntryRowId: Long) {
        if (anime) {
            animeHandler.await { komi_mergeQueries.deleteEntryById(mergedEntryRowId) }
        } else {
            mangaHandler.await { komi_mergeQueries.deleteEntryById(mergedEntryRowId) }
        }
    }

    suspend fun deleteMerge(anime: Boolean, mergeId: Long) {
        if (anime) {
            animeHandler.await { komi_mergeQueries.deleteMerge(mergeId) }
        } else {
            mangaHandler.await { komi_mergeQueries.deleteMerge(mergeId) }
        }
    }
}
