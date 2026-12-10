package komiyomi.settings

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import kotlinx.collections.immutable.persistentListOf
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.system.exitProcess

/**
 * Data and storage → Reset: "Clear cache and restart" (keeps your library) and
 * "Reset app" (deletes everything, like Android's Clear storage). Both ask first.
 */
object KomiResetGroup {

    @Composable
    fun group(): Preference.PreferenceGroup {
        val context = LocalContext.current
        var confirmRestart by rememberSaveable { mutableStateOf(false) }
        var confirmReset by rememberSaveable { mutableStateOf(false) }

        if (confirmRestart) {
            ConfirmDialog(
                title = stringResource(KMR.strings.reset_clear_cache_restart),
                text = stringResource(KMR.strings.reset_clear_cache_restart_confirm),
                confirm = stringResource(KMR.strings.reset_action_restart),
                destructive = false,
                onDismiss = { confirmRestart = false },
                onConfirm = { clearCacheAndRestart(context) },
            )
        }
        if (confirmReset) {
            ConfirmDialog(
                title = stringResource(KMR.strings.reset_app),
                text = stringResource(KMR.strings.reset_app_confirm),
                confirm = stringResource(KMR.strings.reset_action_reset),
                destructive = true,
                onDismiss = { confirmReset = false },
                onConfirm = { resetApp(context) },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.reset_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.reset_clear_cache_restart),
                    subtitle = stringResource(KMR.strings.reset_clear_cache_restart_summary),
                    icon = Icons.Outlined.RestartAlt,
                    onClick = { confirmRestart = true },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.reset_app),
                    subtitle = stringResource(KMR.strings.reset_app_summary),
                    icon = Icons.Outlined.DeleteForever,
                    onClick = { confirmReset = true },
                ),
            ),
        )
    }

    @Composable
    private fun ConfirmDialog(
        title: String,
        text: String,
        confirm: String,
        destructive: Boolean,
        onDismiss: () -> Unit,
        onConfirm: () -> Unit,
    ) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = { Text(text) },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text(
                        text = confirm,
                        color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
    }

    /** Deletes the cache folder (covers, pages, network cache) and the saved Discover rows, then restarts. */
    private fun clearCacheAndRestart(context: Context) {
        try {
            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() }
            java.io.File(context.filesDir, komiyomi.discover.DiscoverCache.DIR_NAME).deleteRecursively()
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to clear cache" }
        }
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        context.startActivity(Intent.makeRestartActivityTask(launch.component))
        exitProcess(0)
    }

    /** Same as Android's "Clear storage": the app closes and starts fresh. */
    private fun resetApp(context: Context) {
        context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData()
    }
}
