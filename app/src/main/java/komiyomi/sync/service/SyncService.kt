// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/sync/service/SyncService.kt @ c66aa22
// Komiyomi: protocol v1 merge only, extended to anime entries, episodes and anime categories.
package komiyomi.sync.service

import android.content.Context
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import komiyomi.sync.SyncPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import kotlin.time.Duration.Companion.milliseconds

@Serializable
data class SyncData(
    val deviceId: String = "",
    val backup: Backup? = null,
)

/**
 * Outcome of [SyncService.doSync].
 *
 * @property backup what the caller should restore; null when the sync failed.
 * @property changed false when the remote had nothing new for us and the restore can be skipped.
 */
data class SyncResult(
    val backup: Backup?,
    val changed: Boolean,
    val failure: Throwable? = null,
)

abstract class SyncService(
    val context: Context,
    val json: Json,
    val syncPreferences: SyncPreferences,
) {
    abstract suspend fun doSync(syncData: SyncData): SyncResult

    /**
     * Merges the local and remote sync data. Library entries (manga and anime) are matched by
     * source + url; the higher `version` wins and chapters/episodes are merged one by one.
     * An entry or chapter found on one side only is kept if it changed after the last sync,
     * otherwise it is treated as deleted on the other device.
     */
    protected fun mergeSyncData(localSyncData: SyncData, remoteSyncData: SyncData): SyncData {
        val local = localSyncData.backup
        val remote = remoteSyncData.backup
        val lastSyncSeconds = syncPreferences.lastSyncTimestamp.get().milliseconds.inWholeSeconds
        val syncChapters = syncPreferences.getSyncSettings().chapters

        val mergedMangaCategories = mergeCategoriesLists(local?.backupCategories, remote?.backupCategories)
        val mergedAnimeCategories = mergeCategoriesLists(local?.backupAnimeCategories, remote?.backupAnimeCategories)

        val mergedManga = mergeEntries(
            local = local?.backupManga.orEmpty(),
            remote = remote?.backupManga.orEmpty(),
            lastSyncSeconds = lastSyncSeconds,
            key = { "${it.source}|${it.url}" },
            version = { it.version },
            lastModifiedAt = { it.lastModifiedAt },
            mergeChildren = { winner, l, r ->
                winner.chapters = mergeChildren(
                    l.chapters,
                    r.chapters,
                    lastSyncSeconds,
                    syncChapters,
                    key = { it.url },
                    version = { it.version },
                    lastModifiedAt = { it.lastModifiedAt },
                    takeSourceOrder = { mine, theirs -> mine.sourceOrder = theirs.sourceOrder },
                )
            },
            remapCategories = { entry, isLocal ->
                entry.categories = remapCategories(
                    entry.categories,
                    if (isLocal) local?.backupCategories.orEmpty() else remote?.backupCategories.orEmpty(),
                    mergedMangaCategories,
                )
            },
        )

        val mergedAnime = mergeEntries(
            local = local?.backupAnime.orEmpty(),
            remote = remote?.backupAnime.orEmpty(),
            lastSyncSeconds = lastSyncSeconds,
            key = { "${it.source}|${it.url}" },
            version = { it.version },
            lastModifiedAt = { it.lastModifiedAt },
            mergeChildren = { winner, l, r ->
                winner.episodes = mergeChildren(
                    l.episodes,
                    r.episodes,
                    lastSyncSeconds,
                    syncChapters,
                    key = { it.url },
                    version = { it.version },
                    lastModifiedAt = { it.lastModifiedAt },
                    takeSourceOrder = { mine, theirs -> mine.sourceOrder = theirs.sourceOrder },
                )
            },
            remapCategories = { entry, isLocal ->
                entry.categories = remapCategories(
                    entry.categories,
                    if (isLocal) local?.backupAnimeCategories.orEmpty() else remote?.backupAnimeCategories.orEmpty(),
                    mergedAnimeCategories,
                )
            },
        )

        // Sources are only name lookups for restore error messages: a union is enough.
        val mergedBackup = Backup(
            backupManga = mergedManga,
            backupCategories = mergedMangaCategories,
            backupSources = (local?.backupSources.orEmpty() + remote?.backupSources.orEmpty())
                .distinctBy { it.sourceId },
            isLegacy = false,
            backupAnime = mergedAnime,
            backupAnimeCategories = mergedAnimeCategories,
            backupAnimeSources = (local?.backupAnimeSources.orEmpty() + remote?.backupAnimeSources.orEmpty())
                .distinctBy { it.sourceId },
        )

        return SyncData(
            deviceId = syncPreferences.uniqueDeviceID(),
            backup = mergedBackup,
        )
    }

    /** SY's mergeMangaLists, made generic so it serves both [BackupManga] and [BackupAnime]. */
    private fun <E> mergeEntries(
        local: List<E>,
        remote: List<E>,
        lastSyncSeconds: Long,
        key: (E) -> String,
        version: (E) -> Long,
        lastModifiedAt: (E) -> Long,
        mergeChildren: (winner: E, local: E, remote: E) -> Unit,
        remapCategories: (entry: E, isLocal: Boolean) -> Unit,
    ): List<E> {
        val localMap = local.associateBy(key)
        val remoteMap = remote.associateBy(key)

        val merged = (localMap.keys + remoteMap.keys).mapNotNull { k ->
            val l = localMap[k]
            val r = remoteMap[k]
            when {
                l != null && r == null -> {
                    if (lastSyncSeconds == 0L || lastModifiedAt(l) > lastSyncSeconds) {
                        remapCategories(l, true)
                        l
                    } else {
                        null // deleted on the other device
                    }
                }
                l == null && r != null -> {
                    if (lastSyncSeconds == 0L || lastModifiedAt(r) > lastSyncSeconds) {
                        remapCategories(r, false)
                        r
                    } else {
                        null // deleted on this device
                    }
                }
                l != null && r != null -> {
                    val localWins = version(l) >= version(r)
                    val winner = if (localWins) l else r
                    mergeChildren(winner, l, r)
                    remapCategories(winner, localWins)
                    winner
                }
                else -> null
            }
        }
        logcat(LogPriority.DEBUG) {
            "Sync merge: local=${local.size} remote=${remote.size} merged=${merged.size}"
        }
        return merged
    }

    /** SY's mergeChapters, made generic so it serves both [BackupChapter] and [BackupEpisode]. */
    private fun <C> mergeChildren(
        localChildren: List<C>,
        remoteChildren: List<C>,
        lastSyncSeconds: Long,
        syncingChildren: Boolean,
        key: (C) -> String,
        version: (C) -> Long,
        lastModifiedAt: (C) -> Long,
        takeSourceOrder: (mine: C, theirs: C) -> Unit,
    ): List<C> {
        if (!syncingChildren) return remoteChildren

        val localMap = localChildren.associateBy(key)
        val remoteMap = remoteChildren.associateBy(key)

        return (localMap.keys + remoteMap.keys).mapNotNull { k ->
            val l = localMap[k]
            val r = remoteMap[k]
            when {
                l != null && r == null ->
                    l.takeIf { lastSyncSeconds == 0L || lastModifiedAt(it) > lastSyncSeconds }
                l == null && r != null ->
                    r.takeIf { lastSyncSeconds == 0L || lastModifiedAt(it) > lastSyncSeconds }
                l != null && r != null -> {
                    if (version(l) >= version(r)) {
                        // The remote knows more chapters: keep its source order so the list stays sorted.
                        if (localChildren.size < remoteChildren.size) takeSourceOrder(l, r)
                        l
                    } else {
                        r
                    }
                }
                else -> null
            }
        }
    }

    /**
     * Categories are matched by name (Komiyomi's backup categories carry no uid or version).
     * Both sides are kept, so a sync never loses a category; local order wins on a clash.
     */
    private fun mergeCategoriesLists(
        localCategories: List<BackupCategory>?,
        remoteCategories: List<BackupCategory>?,
    ): List<BackupCategory> {
        if (localCategories == null) return remoteCategories.orEmpty()
        if (remoteCategories == null) return localCategories

        val localNames = localCategories.mapTo(mutableSetOf()) { it.name }
        var nextOrder = (localCategories.maxOfOrNull { it.order } ?: -1L) + 1
        val remoteOnly = remoteCategories
            .filter { it.name !in localNames }
            .sortedBy { it.order }
            .map { BackupCategory(name = it.name, order = nextOrder++, flags = it.flags) }
        return (localCategories + remoteOnly).sortedBy { it.order }
    }

    /** Entries store category `order` values; translate them to the merged list's orders via the name. */
    private fun remapCategories(
        entryCategories: List<Long>,
        sourceCategories: List<BackupCategory>,
        mergedCategories: List<BackupCategory>,
    ): List<Long> {
        val byOrder = sourceCategories.associateBy { it.order }
        val mergedByName = mergedCategories.associateBy { it.name }
        return entryCategories.mapNotNull { order -> byOrder[order]?.let { mergedByName[it.name]?.order } }
    }
}
