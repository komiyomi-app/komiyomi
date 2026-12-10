// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/create/creators/FeedBackupCreator.kt
// and restore/restorers/FeedRestorer.kt @ c66aa22 (C3).
package komiyomi.backup

import eu.kanade.tachiyomi.data.backup.models.BackupFeed
import komiyomi.data.feed.KomiFeedBackupRow
import komiyomi.data.feed.KomiFeedRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object KomiFeedBackup {
    private val repository: KomiFeedRepository get() = Injekt.get()

    suspend fun create(anime: Boolean): List<BackupFeed> = repository.getBackupRows(anime).map {
        BackupFeed(source = it.source, global = it.global, savedSearchName = it.savedSearchName)
    }

    /** Duplicates are skipped; feeds whose saved search is missing are skipped too. */
    suspend fun restore(anime: Boolean, feeds: List<BackupFeed>) {
        feeds.forEach {
            repository.restore(anime, KomiFeedBackupRow(it.source, it.global, it.savedSearchName))
        }
    }
}
