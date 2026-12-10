// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/models/BackupManga.kt
// (custom* fields) @ c66aa22. Maps Komiyomi's edited info (C4) to SY's backup fields and back.
package komiyomi.backup

import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import komiyomi.data.custominfo.KomiCustomInfo

fun BackupManga.putKomiCustomInfo(info: KomiCustomInfo?) {
    if (info == null) return
    customTitle = info.title
    customAuthor = info.author
    customArtist = info.artist
    customThumbnailUrl = info.thumbnailUrl
    customDescription = info.description
    customGenre = info.genre
    customStatus = info.status?.toInt() ?: 0
}

fun BackupAnime.putKomiCustomInfo(info: KomiCustomInfo?) {
    if (info == null) return
    customTitle = info.title
    customAuthor = info.author
    customArtist = info.artist
    customThumbnailUrl = info.thumbnailUrl
    customDescription = info.description
    customGenre = info.genre
    customStatus = info.status?.toInt() ?: 0
}

/** Null when the backup has no edited info. In SY, status 0 means "not edited". */
fun BackupManga.toKomiCustomInfo(entryId: Long): KomiCustomInfo? = KomiCustomInfo(
    id = entryId,
    title = customTitle,
    author = customAuthor,
    artist = customArtist,
    thumbnailUrl = customThumbnailUrl,
    description = customDescription,
    genre = customGenre,
    status = customStatus.takeIf { it != 0 }?.toLong(),
).takeUnless { it.isEmpty }

fun BackupAnime.toKomiCustomInfo(entryId: Long): KomiCustomInfo? = KomiCustomInfo(
    id = entryId,
    title = customTitle,
    author = customAuthor,
    artist = customArtist,
    thumbnailUrl = customThumbnailUrl,
    description = customDescription,
    genre = customGenre,
    status = customStatus.takeIf { it != 0 }?.toLong(),
).takeUnless { it.isEmpty }
