// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/models/BackupFeed.kt @ c66aa22 (C3).
package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
data class BackupFeed(
    @ProtoNumber(1) val source: Long = 0,
    @ProtoNumber(2) val global: Boolean = true,
    @ProtoNumber(3) val savedSearchName: String? = null,
)
