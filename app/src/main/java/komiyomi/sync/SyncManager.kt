// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncManager.kt @ c66aa22
// Komiyomi: protocol v1 flow (the v2 server-merge, items and settings-delta parts are not ported),
// extended to anime entries, episodes and anime categories. Metro DI -> Injekt defaults.
package komiyomi.sync

import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.restore.BackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import komiyomi.sync.service.GoogleDriveSyncService
import komiyomi.sync.service.SyncData
import komiyomi.sync.service.SyncResult
import komiyomi.sync.service.SyncYomiSyncService
import komiyomi.sync.service.gzipBackup
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.model.MangaUpdate
import tachiyomi.domain.entries.manga.repository.MangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.IOException

/**
 * C25: runs one two-way sync.
 *
 * 1. Build an in-memory backup of the library (manga + anime) with [BackupCreator].
 * 2. Hand it to the chosen service, which merges it with the remote copy and uploads the result.
 * 3. Restore the entries the merge changed, and take out of the library what another device removed.
 */
class SyncManager(
    private val context: Context,
    private val syncPreferences: SyncPreferences = SyncPreferences(),
    private val notifier: SyncNotifier = SyncNotifier(context),
    private val json: Json = Injekt.get(),
    private val protoBuf: ProtoBuf = Injekt.get(),
    private val mangaRepository: MangaRepository = Injekt.get(),
    private val animeRepository: AnimeRepository = Injekt.get(),
    private val mangaHandler: MangaDatabaseHandler = Injekt.get(),
    private val animeHandler: AnimeDatabaseHandler = Injekt.get(),
) {

    /** Returns true when the sync finished (also when there was nothing to do). */
    suspend fun syncData(): Boolean {
        // A sync that died during a restore leaves rows flagged; those rows would stop counting edits.
        resetSyncingFlags()

        val syncOptions = syncPreferences.getSyncSettings()
        val service = when (SyncService.fromInt(syncPreferences.syncService.get())) {
            SyncService.SYNCYOMI -> SyncYomiSyncService(context, json, syncPreferences, notifier, protoBuf)
            SyncService.GOOGLE_DRIVE -> GoogleDriveSyncService(context, json, syncPreferences, protoBuf)
            SyncService.NONE -> {
                logcat(LogPriority.WARN) { "Sync requested but no sync service is chosen" }
                return false
            }
        }

        val backupOptions = BackupOptions(
            libraryEntries = syncOptions.libraryEntries,
            categories = syncOptions.categories,
            chapters = syncOptions.chapters,
            tracking = syncOptions.tracking,
            history = syncOptions.history,
            readEntries = true,
            // Settings and extensions stay per device in Komiyomi's sync.
            appSettings = false,
            extensionStores = false,
            customButton = false,
            sourceSettings = false,
            privateSettings = false,
            extensions = false,
        )

        logcat(LogPriority.DEBUG) { "Begin create sync backup" }
        val localBackup = BackupCreator(context, isAutoBackup = false).createBackup(backupOptions)
            // Only library data travels (see the options above).
            .copy(
                backupPreferences = emptyList(),
                backupSourcePreferences = emptyList(),
                backupMangaExtensionRepo = emptyList(),
                backupExtensions = emptyList(),
                backupAnimeExtensionStores = emptyList(),
                backupCustomButton = emptyList(),
            )
        logcat(LogPriority.DEBUG) { "End create sync backup" }

        val syncData = SyncData(deviceId = syncPreferences.uniqueDeviceID(), backup = localBackup)
        val result: SyncResult = service.doSync(syncData)
        val remoteBackup = result.backup
        if (remoteBackup == null) {
            notifier.showSyncError(result.failure?.message)
            return false
        }

        if (!result.changed || remoteBackup === localBackup) {
            logcat(LogPriority.DEBUG) { "Skip restore, nothing new on the remote" }
            finishWithSuccess()
            return true
        }

        removeDeletedElsewhere(localBackup, remoteBackup)

        val changedManga = mangaToRestore(localBackup.backupManga, remoteBackup.backupManga)
        val changedAnime = animeToRestore(localBackup.backupAnime, remoteBackup.backupAnime)
        val categoriesChanged =
            remoteBackup.backupCategories.map { it.name } != localBackup.backupCategories.map { it.name } ||
                remoteBackup.backupAnimeCategories.map { it.name } != localBackup.backupAnimeCategories.map { it.name }

        if (changedManga.isEmpty() && changedAnime.isEmpty() && !categoriesChanged) {
            finishWithSuccess()
            return true
        }

        val toRestore = Backup(
            backupManga = changedManga,
            backupCategories = remoteBackup.backupCategories,
            backupSources = remoteBackup.backupSources,
            isLegacy = false,
            backupAnime = changedAnime,
            backupAnimeCategories = remoteBackup.backupAnimeCategories,
            backupAnimeSources = remoteBackup.backupAnimeSources,
        )
        val uri = writeSyncDataToCache(toRestore) ?: return false

        try {
            // Runs inside the sync worker, so the restore is awaited (SY awaits its restore worker too).
            BackupRestorer(context, BackupNotifier(context), isSync = true).restore(
                uri,
                RestoreOptions(
                    libraryEntries = syncOptions.libraryEntries,
                    categories = syncOptions.categories,
                    appSettings = false,
                    extensionStores = false,
                    customButtons = false,
                    sourceSettings = false,
                    extensions = false,
                ),
            )
        } finally {
            resetSyncingFlags()
        }

        finishWithSuccess()
        return true
    }

    private suspend fun resetSyncingFlags() {
        mangaHandler.await {
            mangasQueries.resetIsSyncing()
            chaptersQueries.resetIsSyncing()
        }
        animeHandler.await {
            animesQueries.resetIsSyncing()
            episodesQueries.resetIsSyncing()
        }
    }

    /**
     * A library entry this device sent but the merge dropped was removed on another device
     * (the merge only drops entries unchanged since the last sync). Take it out of the library here too.
     */
    private suspend fun removeDeletedElsewhere(local: Backup, merged: Backup) {
        if (syncPreferences.lastSyncTimestamp.get() == 0L) return

        val mergedManga = merged.backupManga.mapTo(mutableSetOf()) { it.source to it.url }
        local.backupManga
            .filter { it.favorite && (it.source to it.url) !in mergedManga }
            .forEach { removed ->
                val dbManga = mangaRepository.getMangaByUrlAndSourceId(removed.url, removed.source) ?: return@forEach
                mangaRepository.updateManga(MangaUpdate(id = dbManga.id, favorite = false))
            }

        val mergedAnime = merged.backupAnime.mapTo(mutableSetOf()) { it.source to it.url }
        local.backupAnime
            .filter { it.favorite && (it.source to it.url) !in mergedAnime }
            .forEach { removed ->
                val dbAnime = animeRepository.getAnimeByUrlAndSourceId(removed.url, removed.source) ?: return@forEach
                animeRepository.updateAnime(AnimeUpdate(id = dbAnime.id, favorite = false))
            }
    }

    /** Entries that are new here, or where the merge picked a newer entry or a newer chapter. */
    private fun mangaToRestore(local: List<BackupManga>, merged: List<BackupManga>): List<BackupManga> {
        val localByKey = local.associateBy { it.source to it.url }
        return merged.filter { remote ->
            val mine = localByKey[remote.source to remote.url] ?: return@filter remote.favorite
            if (remote.version > mine.version || remote.favorite != mine.favorite) return@filter true
            val myChapters = mine.chapters.associateBy { it.url }
            remote.chapters.any { ch -> myChapters[ch.url]?.let { ch.version > it.version } ?: true } ||
                remote.categories.toSet() != mine.categories.toSet()
        }
    }

    private fun animeToRestore(local: List<BackupAnime>, merged: List<BackupAnime>): List<BackupAnime> {
        val localByKey = local.associateBy { it.source to it.url }
        return merged.filter { remote ->
            val mine = localByKey[remote.source to remote.url] ?: return@filter remote.favorite
            if (remote.version > mine.version || remote.favorite != mine.favorite) return@filter true
            val myEpisodes = mine.episodes.associateBy { it.url }
            remote.episodes.any { ep -> myEpisodes[ep.url]?.let { ep.version > it.version } ?: true } ||
                remote.categories.toSet() != mine.categories.toSet()
        }
    }

    private fun finishWithSuccess() {
        syncPreferences.lastSyncTimestamp.set(System.currentTimeMillis())
        notifier.showSyncSuccess(null)
    }

    private fun writeSyncDataToCache(backup: Backup): Uri? {
        val cacheFile = File(context.cacheDir, "komiyomi_sync_data.proto.gz")
        return try {
            cacheFile.writeBytes(gzipBackup(backup, protoBuf))
            Uri.fromFile(cacheFile)
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "Failed to write sync data to cache" }
            null
        }
    }
}
