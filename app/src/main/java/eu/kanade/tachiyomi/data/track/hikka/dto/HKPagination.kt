// Ported from Mihon app/src/main/java/eu/kanade/tachiyomi/data/track/hikka/dto/HKPagination.kt @ 0ea2a8a
package eu.kanade.tachiyomi.data.track.hikka.dto

import kotlinx.serialization.Serializable

@Serializable
data class HKPagination(
    val total: Int,
    val pages: Int,
    val page: Int,
)
