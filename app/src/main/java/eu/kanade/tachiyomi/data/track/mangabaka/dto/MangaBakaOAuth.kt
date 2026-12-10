// Ported from Mihon app/src/main/java/eu/kanade/tachiyomi/data/track/mangabaka/dto/MangaBakaOAuth.kt @ 0ea2a8a
package eu.kanade.tachiyomi.data.track.mangabaka.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MangaBakaOAuth(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("refresh_token")
    val refreshToken: String,
    @SerialName("expires_at")
    val expiresAt: Long,
) {
    // KOMI: System clock instead of kotlin.time.Clock (not used elsewhere in Aniyomi)
    fun isExpired(): Boolean = System.currentTimeMillis() / 1000 + 60 > expiresAt
}
