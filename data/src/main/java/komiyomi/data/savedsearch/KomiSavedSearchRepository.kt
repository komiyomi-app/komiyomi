// Ported from TachiyomiSY data/src/main/java/tachiyomi/data/source/SavedSearchRepositoryImpl.kt @ c66aa22
// (C2). One repository for both DBs: `anime` picks the anime or the manga database.
package komiyomi.data.savedsearch

import kotlinx.coroutines.flow.Flow
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler

/** A saved source search: [query] plus the filter state as SY-format JSON ([filtersJson]). */
data class KomiSavedSearch(
    val id: Long,
    val source: Long,
    val name: String,
    val query: String?,
    val filtersJson: String?,
)

private fun mapSavedSearch(id: Long, source: Long, name: String, query: String?, filtersJson: String?) =
    KomiSavedSearch(id, source, name, query, filtersJson)

class KomiSavedSearchRepository(
    private val mangaHandler: MangaDatabaseHandler,
    private val animeHandler: AnimeDatabaseHandler,
) {
    fun subscribeBySource(anime: Boolean, sourceId: Long): Flow<List<KomiSavedSearch>> = if (anime) {
        animeHandler.subscribeToList { komi_saved_searchQueries.selectBySource(sourceId, ::mapSavedSearch) }
    } else {
        mangaHandler.subscribeToList { komi_saved_searchQueries.selectBySource(sourceId, ::mapSavedSearch) }
    }

    suspend fun getAll(anime: Boolean): List<KomiSavedSearch> = if (anime) {
        animeHandler.awaitList { komi_saved_searchQueries.selectAll(::mapSavedSearch) }
    } else {
        mangaHandler.awaitList { komi_saved_searchQueries.selectAll(::mapSavedSearch) }
    }

    /** Inserts, or replaces the query/filters of the search with the same source + name. */
    suspend fun upsert(anime: Boolean, source: Long, name: String, query: String?, filtersJson: String?) {
        if (anime) {
            animeHandler.await { komi_saved_searchQueries.upsert(source, name, query, filtersJson) }
        } else {
            mangaHandler.await { komi_saved_searchQueries.upsert(source, name, query, filtersJson) }
        }
    }

    suspend fun delete(anime: Boolean, id: Long) {
        if (anime) {
            animeHandler.await { komi_saved_searchQueries.deleteById(id) }
        } else {
            mangaHandler.await { komi_saved_searchQueries.deleteById(id) }
        }
    }
}
