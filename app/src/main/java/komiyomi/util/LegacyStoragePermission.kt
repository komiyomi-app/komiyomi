// Idea from Mihon 3c394bb (Ask for storage permission before saving images on Android 9 and below)
package komiyomi.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.i18n.MR

private const val LEGACY_STORAGE_PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE

/** Android 10+ saves through MediaStore and needs no permission. */
fun Context.hasLegacyStoragePermission(): Boolean {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(this, LEGACY_STORAGE_PERMISSION) == PackageManager.PERMISSION_GRANTED
}

/**
 * Returns a function that runs a save action, first asking for storage permission
 * on Android 9 and below. If the user says no, a short message is shown instead.
 */
@Composable
fun rememberSaveWithStoragePermission(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    val pending = remember { arrayOfNulls<() -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pending[0] ?: return@rememberLauncherForActivityResult
        pending[0] = null
        if (granted) action() else context.toast(MR.strings.missing_storage_permission)
    }
    return remember(launcher) {
        { action ->
            if (context.hasLegacyStoragePermission()) {
                action()
            } else {
                pending[0] = action
                launcher.launch(LEGACY_STORAGE_PERMISSION)
            }
        }
    }
}
