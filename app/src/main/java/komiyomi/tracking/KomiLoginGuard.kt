package komiyomi.tracking

import eu.kanade.tachiyomi.util.PkceUtil
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.security.MessageDigest

/**
 * Browser logins come back through links any website or app can open (komiyomi://anilist-auth…).
 * This remembers which login the user really started, so a reply nobody asked for is ignored
 * instead of logging them out or into someone else's account.
 *
 * Saved as app state: survives Android closing the app while the browser is open, never in backups.
 */
object KomiLoginGuard {
    private const val MAX_AGE_MS = 15 * 60 * 1000L

    /** Call when the sign-in page opens. Returns the `state` value for services that send it back. */
    fun begin(service: String): String {
        val state = PkceUtil.generateCodeVerifier()
        pref(service).set("${System.currentTimeMillis()}|$state")
        return state
    }

    /**
     * True if this reply belongs to a login started in the last 15 minutes. Each login works once.
     * [requireState] = the service always returns `state`, so a reply without it is refused.
     */
    fun consume(service: String, state: String?, requireState: Boolean): Boolean {
        val saved = pref(service).get()
        val startedAt = saved.substringBefore('|').toLongOrNull() ?: return false
        val expected = saved.substringAfter('|', "")

        if (System.currentTimeMillis() - startedAt !in 0..MAX_AGE_MS) {
            pref(service).delete()
            return false
        }
        val matches = if (state == null) {
            !requireState
        } else {
            MessageDigest.isEqual(state.toByteArray(), expected.toByteArray())
        }
        // A wrong reply doesn't use up the login: the real one may still be on its way.
        if (matches) pref(service).delete()
        return matches
    }

    private fun pref(service: String): Preference<String> =
        Injekt.get<PreferenceStore>().getString(Preference.appStateKey("komi_login_$service"), "")
}
