// Ported from Mihon app/src/main/java/eu/kanade/tachiyomi/data/track/hikka/dto/HKAuthTokenInfo.kt @ 0ea2a8a
package eu.kanade.tachiyomi.data.track.hikka.dto

import kotlinx.serialization.Serializable

@Serializable
data class HKAuthTokenInfo(
    val reference: String,
    val created: Long,
    val client: HKClient,
    val scope: List<String>,
    val expiration: Long,
    val used: Long,
)
