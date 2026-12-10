// Ported from Mihon app/src/main/java/eu/kanade/tachiyomi/data/track/hikka/dto/HKOAuth.kt @ 0ea2a8a
package eu.kanade.tachiyomi.data.track.hikka.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HKOAuth(
    @SerialName("secret")
    val accessToken: String,
    val expiration: Long,
    val created: Long,
) {
    // KOMI: System clock instead of kotlin.time.Clock (not used elsewhere in Aniyomi)
    fun isExpired() = System.currentTimeMillis() / 1000 + 5 * 60 >= expiration
}
