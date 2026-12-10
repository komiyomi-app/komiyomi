// Ported from Mihon app/src/main/java/eu/kanade/tachiyomi/data/track/hikka/dto/HKMangaPagination.kt @ 0ea2a8a
package eu.kanade.tachiyomi.data.track.hikka.dto

import kotlinx.serialization.Serializable

@Serializable
data class HKMangaPagination(
    val pagination: HKPagination,
    val list: List<HKManga>,
)
