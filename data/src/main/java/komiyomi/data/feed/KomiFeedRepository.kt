// Ported from TachiyomiSY data/src/main/java/tachiyomi/data/source/FeedSavedSearchRepositoryImpl.kt @ c66aa22
// (C3). One repository for both DBs: `anime` picks the anime or the manga database.
package komiyomi.data.feed

import kotlinx.coroutines.flow.Flow
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler

/**
 * One Discover feed row. [savedSearchId] null = the source's Latest (or Popular) list;
 * otherwise the results of that saved search ([name], [query], [filtersJson]).
 */
data class KomiFeed(
    val id: Long,
    val source: Long,
    val savedSearchId: Long?,
    val name: String?,
    val query: String?,
    val filtersJson: String?,
)

/** Backup form, same fields as TachiyomiSY's BackupFeed. */
data class KomiFeedBackupRow(val source: Long, val global: Boolean, val savedSearchName: String?)

private fun mapFeed(
    id: Long,
    source: Long,
    savedSearch: Long?,
    name: String?,
    query: String?,
    filtersJson: String?,
) = KomiFeed(id, source, savedSearch, name, query, filtersJson)

private fun mapBackupRow(source: Long, global: Boolean, name: String?) = KomiFeedBackupRow(source, global, name)

class KomiFeedRepository(
    private val mangaHandler: MangaDatabaseHandler,
    private val animeHandler: AnimeDatabaseHandler,
) {
    fun subscribeGlobal(anime: Boolean): Flow<List<KomiFeed>> = if (anime) {
        animeHandler.subscribeToList { komi_feedQueries.selectGlobal(::mapFeed) }
    } else {
        mangaHandler.subscribeToList { komi_feedQueries.selectGlobal(::mapFeed) }
    }

    suspend fun getGlobal(anime: Boolean): List<KomiFeed> = if (anime) {
        animeHandler.awaitList { komi_feedQueries.selectGlobal(::mapFeed) }
    } else {
        mangaHandler.awaitList { komi_feedQueries.selectGlobal(::mapFeed) }
    }

    /** Adds a global feed unless the same source + saved search is already there. */
    suspend fun insertGlobal(anime: Boolean, source: Long, savedSearchId: Long?) {
        insert(anime, source, savedSearchId, global = true)
    }

    suspend fun delete(anime: Boolean, id: Long) {
        if (anime) {
            animeHandler.await { komi_feedQueries.deleteById(id) }
        } else {
            mangaHandler.await { komi_feedQueries.deleteById(id) }
        }
    }

    /** Saves [ids] (all global feeds) in this order. */
    suspend fun reorder(anime: Boolean, ids: List<Long>) {
        if (anime) {
            animeHandler.await(inTransaction = true) {
                ids.forEachIndexed { i, id -> komi_feedQueries.updateOrder(i.toLong() + 1, id) }
            }
        } else {
            mangaHandler.await(inTransaction = true) {
                ids.forEachIndexed { i, id -> komi_feedQueries.updateOrder(i.toLong() + 1, id) }
            }
        }
    }

    // Backup (TachiyomiSY ProtoNumber 601 for manga, 1601 for anime)

    suspend fun getBackupRows(anime: Boolean): List<KomiFeedBackupRow> = if (anime) {
        animeHandler.awaitList { komi_feedQueries.selectAllWithSavedSearchName(::mapBackupRow) }
    } else {
        mangaHandler.awaitList { komi_feedQueries.selectAllWithSavedSearchName(::mapBackupRow) }
    }

    /** Restores one feed; saved searches must be restored first (matched by source + name). */
    suspend fun restore(anime: Boolean, row: KomiFeedBackupRow) {
        val savedSearchId = row.savedSearchName?.let { name ->
            if (anime) {
                animeHandler.awaitOneOrNull { komi_feedQueries.selectSavedSearchId(row.source, name) }
            } else {
                mangaHandler.awaitOneOrNull { komi_feedQueries.selectSavedSearchId(row.source, name) }
            } ?: return // saved search missing → skip this feed
        }
        insert(anime, row.source, savedSearchId, row.global)
    }

    private suspend fun insert(anime: Boolean, source: Long, savedSearchId: Long?, global: Boolean) {
        if (anime) {
            animeHandler.await(inTransaction = true) {
                if (komi_feedQueries.countMatching(source, global, savedSearchId).executeAsOne() == 0L) {
                    komi_feedQueries.insert(source, savedSearchId, global)
                }
            }
        } else {
            mangaHandler.await(inTransaction = true) {
                if (komi_feedQueries.countMatching(source, global, savedSearchId).executeAsOne() == 0L) {
                    komi_feedQueries.insert(source, savedSearchId, global)
                }
            }
        }
    }
}
