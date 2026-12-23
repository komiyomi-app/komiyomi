package komiyomi.onboarding

import android.content.Context
import android.net.Uri
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.util.system.logcat

/**
 * The automatic storage folder: Komiyomi's own folder on the phone
 * (Android/data/<app id>/files). It needs no permission and no folder picker,
 * so the welcome wizard can set it up without asking. Android deletes it when
 * the app is uninstalled, which is why the wizard still offers a custom folder.
 */
object KomiDefaultStorage {

    /** The automatic folder as a file:// URI string, or null if phone storage isn't available. */
    fun uri(context: Context): String? {
        val dir = context.getExternalFilesDir(null) ?: return null
        if (!dir.exists() && !dir.mkdirs()) return null
        return Uri.fromFile(dir).toString()
    }

    fun isDefault(context: Context, pref: Preference<String>): Boolean {
        return pref.isSet() && pref.get() == uri(context)
    }

    /** Points [pref] at the automatic folder. StorageManager then creates the sub-folders. */
    fun use(context: Context, pref: Preference<String>): Boolean {
        val uri = uri(context)
        if (uri == null) {
            logcat(LogPriority.WARN) { "Komiyomi: automatic storage folder unavailable" }
            return false
        }
        pref.set(uri)
        return true
    }

    /** Called when the wizard opens: use the automatic folder unless a folder was already chosen. */
    fun ensure(context: Context, pref: Preference<String>) {
        if (!pref.isSet()) use(context, pref)
    }
}
