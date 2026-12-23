// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/setting/track/GoogleDriveLoginActivity.kt @ c66aa22
package komiyomi.sync

import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.ui.setting.track.BaseOAuthLoginActivity
import komiyomi.sync.service.GoogleDriveService
import komiyomi.tracking.KomiLoginGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.komiyomi.KMR

/** C25: receives <applicationId>:/oauth2redirect?code=… after Google sign-in. */
class GoogleDriveLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(data: Uri?) {
        if (data?.isHierarchical != true) return returnToSettings() // malformed link
        val code = data.getQueryParameter("code")
        val error = data.getQueryParameter("error")
        val asked = KomiLoginGuard.consume(
            GoogleDriveService.LOGIN_GUARD_KEY,
            data.getQueryParameter("state"),
            requireState = true,
        )
        when {
            // A reply nobody asked for could sync the library to someone else's Drive
            !asked -> {
                toast(stringResource(KMR.strings.track_login_not_started, "Google Drive"))
                returnToSettings()
            }
            code != null -> lifecycleScope.launch(Dispatchers.IO) {
                GoogleDriveService(applicationContext, SyncPreferences()).handleAuthorizationCode(
                    code,
                    this@GoogleDriveLoginActivity,
                    onSuccess = {
                        toast(stringResource(KMR.strings.sync_google_drive_login_success))
                        returnToSettings()
                    },
                    onFailure = { message ->
                        toast(stringResource(KMR.strings.sync_google_drive_login_failed, message))
                        returnToSettings()
                    },
                )
            }
            error != null -> {
                toast(stringResource(KMR.strings.sync_google_drive_login_failed, error))
                returnToSettings()
            }
            else -> returnToSettings()
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
