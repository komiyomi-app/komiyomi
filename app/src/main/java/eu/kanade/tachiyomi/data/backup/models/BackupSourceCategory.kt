// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/models/BackupSourceCategory.kt @ c66aa22 (C8)
package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
data class BackupSourceCategory(
    @ProtoNumber(1) var id: Long = 0,
    @ProtoNumber(2) var name: String = "",
    @ProtoNumber(3) var order: Long = 0,
    @ProtoNumber(4) var sourceIds: List<Long> = emptyList(),
    // SY state fields, mirroring BackupCategory's 601-603 (kept so SY backups round-trip)
    @ProtoNumber(601) var version: Long = 0,
    @ProtoNumber(602) var uid: Long = 0,
    @ProtoNumber(603) var lastModifiedAt: Long = 0,
)
