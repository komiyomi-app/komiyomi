package eu.kanade.tachiyomi.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object PkceUtil {

    fun generateCodeVerifier(): String {
        val codeVerifier = ByteArray(50)
        SecureRandom().nextBytes(codeVerifier)
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(codeVerifier)
    }

    // KOMI --> needed by the MangaBaka tracker (ported from Mihon PkceUtil.kt @ 0ea2a8a)
    fun generateS256Codes(): PkceCodes {
        val codeVerifier = generateCodeVerifier()
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray())
        val codeChallenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest)

        return PkceCodes(codeVerifier = codeVerifier, codeChallenge = codeChallenge)
    }
    // KOMI <--
}

// KOMI -->
data class PkceCodes(
    val codeVerifier: String,
    val codeChallenge: String,
)
// KOMI <--
