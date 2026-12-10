package komiyomi.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * "Remove leftover titles": titles that aren't in the library, have no progress or bookmarks and
 * aren't part of a merge (see komi_cleanup.sq). They pile up from browsing, matching and changing
 * sources. Counts first, asks, then deletes in both databases.
 */
object KomiLeftoverCleanup {

    private suspend fun count(): Long = withIOContext {
        Injekt.get<MangaDatabaseHandler>().awaitOne { komi_cleanupQueries.countLeftovers() } +
            Injekt.get<AnimeDatabaseHandler>().awaitOne { komi_cleanupQueries.countLeftovers() }
    }

    private suspend fun delete() = withIOContext {
        Injekt.get<MangaDatabaseHandler>().await { komi_cleanupQueries.deleteLeftovers() }
        Injekt.get<AnimeDatabaseHandler>().await { komi_cleanupQueries.deleteLeftovers() }
    }

    @Composable
    fun preference(): Preference.PreferenceItem.TextPreference {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var pending by remember { mutableStateOf<Long?>(null) }

        pending?.let { found ->
            AlertDialog(
                onDismissRequest = { pending = null },
                title = { Text(stringResource(KMR.strings.storage_leftovers)) },
                text = {
                    Text(
                        if (found == 0L) {
                            stringResource(KMR.strings.storage_leftovers_none)
                        } else {
                            stringResource(KMR.strings.storage_leftovers_confirm, found)
                        },
                    )
                },
                confirmButton = {
                    if (found == 0L) {
                        TextButton(onClick = { pending = null }) { Text(stringResource(MR.strings.action_ok)) }
                    } else {
                        TextButton(
                            onClick = {
                                pending = null
                                scope.launch {
                                    delete()
                                    context.toast(context.stringResource(KMR.strings.storage_leftovers_done, found))
                                }
                            },
                        ) { Text(stringResource(MR.strings.action_delete)) }
                    }
                },
                dismissButton = {
                    if (found != 0L) {
                        TextButton(onClick = { pending = null }) { Text(stringResource(MR.strings.action_cancel)) }
                    }
                },
            )
        }

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(KMR.strings.storage_leftovers),
            subtitle = stringResource(KMR.strings.storage_leftovers_summary),
            onClick = { scope.launch { pending = count() } },
        )
    }
}
