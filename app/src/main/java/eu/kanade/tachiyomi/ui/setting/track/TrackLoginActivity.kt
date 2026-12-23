package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.tracking.KomiLoginGuard
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.i18n.komiyomi.KMR

class TrackLoginActivity : BaseOAuthLoginActivity() {

    // KOMI --> one path for every tracker: check the reply was asked for, log in, say how it went
    override fun handleResult(data: Uri?) {
        if (data?.isHierarchical != true) return returnToSettings() // malformed link
        val code = data.getQueryParameter("code")
        when (data.host) {
            "anilist-auth" -> {
                val token = "(?:access_token=)(.*?)(?:&)".toRegex()
                    .find(data.fragment.toString())
                    ?.groupValues
                    ?.get(1)
                finishLogin(data, trackerManager.aniList, token) { trackerManager.aniList.login(it) }
            }
            "bangumi-auth" -> finishLogin(data, trackerManager.bangumi, code, requireState = true) {
                trackerManager.bangumi.login(it)
            }
            "myanimelist-auth" -> finishLogin(data, trackerManager.myAnimeList, code, requireState = true) {
                trackerManager.myAnimeList.login(it)
            }
            "shikimori-auth" -> finishLogin(data, trackerManager.shikimori, code, requireState = true) {
                trackerManager.shikimori.login(it)
            }
            "simkl-auth" -> finishLogin(data, trackerManager.simkl, code) { trackerManager.simkl.login(it) }
            "mangabaka-auth" -> finishLogin(data, trackerManager.mangaBaka, code, requireState = true) {
                trackerManager.mangaBaka.login(it)
            }
            "hikka-auth" -> finishLogin(data, trackerManager.hikka, data.getQueryParameter("reference")) {
                trackerManager.hikka.login(it)
            }
            else -> returnToSettings()
        }
    }

    /** [credential] is the code or token in the reply; null when the user pressed cancel on the site. */
    private fun finishLogin(
        data: Uri,
        tracker: Tracker,
        credential: String?,
        requireState: Boolean = false,
        login: suspend (String) -> Unit,
    ) {
        val asked = KomiLoginGuard.consume(data.host!!, data.getQueryParameter("state"), requireState)
        if (!asked) {
            // Leave the current login alone
            showResult(KMR.strings.track_login_not_started, tracker)
            returnToSettings()
            return
        }
        if (credential.isNullOrEmpty()) {
            showResult(KMR.strings.track_login_failed, tracker)
            returnToSettings()
            return
        }
        lifecycleScope.launchIO {
            login(credential)
            withUIContext {
                showResult(
                    if (tracker.isLoggedIn) KMR.strings.track_login_success else KMR.strings.track_login_failed,
                    tracker,
                )
                returnToSettings()
            }
        }
    }

    private fun showResult(message: StringResource, tracker: Tracker) {
        applicationContext.toast(stringResource(message, tracker.name), Toast.LENGTH_LONG)
    }
    // KOMI <--
}
