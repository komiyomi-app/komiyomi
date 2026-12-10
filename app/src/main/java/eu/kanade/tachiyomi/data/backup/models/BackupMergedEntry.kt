// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/models/BackupMergedEntry.kt @ c66aa22 (C1).
// Same ProtoNumbers as SY so merged entries in TachiyomiSY backups restore. Komiyomi also uses them for anime.
package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * One underlying entry of a merged entry. [isInfoManga] and [chapterSortMode] are legacy SY fields,
 * only read from old backups; new backups store them in [BackupMergeSettings]. [mangaUrl] and
 * [mangaSourceId] identify the underlying entry (anime too, despite the name).
 */
@Serializable
data class BackupMergedEntry(
    @ProtoNumber(1) var isInfoManga: Boolean = false,
    @ProtoNumber(2) var fetchChapterUpdates: Boolean = false,
    @ProtoNumber(3) var chapterSortMode: Int = 0,
    @ProtoNumber(4) var chapterPriority: Int = 0,
    @ProtoNumber(5) var downloadChapters: Boolean = false,
    @ProtoNumber(7) var mangaUrl: String = "",
    @ProtoNumber(8) var mangaSourceId: Long = 0,
)

/** Merge-level settings. The info entry is identified by url + source, resolved to an id on restore. */
@Serializable
data class BackupMergeSettings(
    @ProtoNumber(1) var chapterSortMode: Int = 0,
    @ProtoNumber(2) var infoMangaUrl: String = "",
    @ProtoNumber(3) var infoMangaSourceId: Long = 0,
)
