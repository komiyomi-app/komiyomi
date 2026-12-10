// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/create/creators/SourceCategoryBackupCreator.kt
// and restore/restorers/SourceCategoryRestorer.kt @ c66aa22 (C8).
package komiyomi.backup

import eu.kanade.tachiyomi.data.backup.models.BackupSourceCategory
import komiyomi.extensions.KomiSourceCategories

object KomiSourceCategoryBackup {

    fun create(anime: Boolean): List<BackupSourceCategory> {
        val store = KomiSourceCategories()
        val members = store.members(anime).groupBy({ it.second }, { it.first })
        return store.names(anime).mapIndexed { index, name ->
            BackupSourceCategory(
                id = index.toLong() + 1,
                name = name,
                order = index.toLong(),
                sourceIds = members[name].orEmpty(),
            )
        }
    }

    /** Merges the backup's categories (and their sources) into the existing ones. */
    fun restore(anime: Boolean, categories: List<BackupSourceCategory>) {
        if (categories.isEmpty()) return
        KomiSourceCategories().addAll(
            anime,
            categories.filter { it.name.isNotBlank() }.associate { it.name.replace("|", "") to it.sourceIds },
        )
    }
}
