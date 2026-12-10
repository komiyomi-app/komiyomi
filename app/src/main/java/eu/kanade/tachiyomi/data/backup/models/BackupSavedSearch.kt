// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/backup/models/BackupSavedSearch.kt @ c66aa22 (C2)
package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
data class BackupSavedSearch(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val query: String = "",
    @ProtoNumber(3) val filterList: String = "",
    @ProtoNumber(4) val source: Long = 0,
)
