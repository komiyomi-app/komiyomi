// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/create/creators/SavedSearchBackupCreator.kt
// and restore/restorers/SavedSearchRestorer.kt @ c66aa22 (C2).
package komiyomi.backup

import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import komiyomi.data.savedsearch.KomiSavedSearchRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object KomiSavedSearchBackup {
    private val repository: KomiSavedSearchRepository get() = Injekt.get()

    suspend fun create(anime: Boolean): List<BackupSavedSearch> = repository.getAll(anime).map {
        BackupSavedSearch(
            name = it.name,
            query = it.query.orEmpty(),
            filterList = it.filtersJson ?: "[]",
            source = it.source,
        )
    }

    /** Same name on the same source = replaced with the backup's version. */
    suspend fun restore(anime: Boolean, searches: List<BackupSavedSearch>) {
        searches.forEach {
            repository.upsert(
                anime = anime,
                source = it.source,
                name = it.name,
                query = it.query.ifBlank { null },
                filtersJson = it.filterList.ifBlank { null },
            )
        }
    }
}
