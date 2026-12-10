package komiyomi.trackeronly

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * K13: asks whether to sort imported titles into status categories, then shows progress and a
 * summary. The import itself runs in [AnilistListImport], so "Hide" doesn't stop it.
 */
@Composable
fun AnilistImportDialog(onDismissRequest: () -> Unit) {
    val state by AnilistListImport.state.collectAsStateWithLifecycle()
    val title = stringResource(KMR.strings.import_anilist_title)

    when (val s = state) {
        AnilistListImport.State.Idle -> {
            var statusCategories by remember { mutableStateOf(false) }
            var customLists by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = onDismissRequest,
                title = { Text(title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(KMR.strings.import_anilist_summary))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { statusCategories = !statusCategories },
                        ) {
                            Checkbox(checked = statusCategories, onCheckedChange = { statusCategories = it })
                            Text(stringResource(KMR.strings.import_anilist_status_categories))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { customLists = !customLists },
                        ) {
                            Checkbox(checked = customLists, onCheckedChange = { customLists = it })
                            Text(stringResource(KMR.strings.import_anilist_custom_lists))
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { AnilistListImport.start(statusCategories, customLists) }) {
                        Text(stringResource(KMR.strings.import_anilist_start))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
        is AnilistListImport.State.Running -> AlertDialog(
            onDismissRequest = {},
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (s.total == 0) {
                        Text(stringResource(KMR.strings.import_anilist_fetching))
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(stringResource(KMR.strings.import_anilist_progress, s.done, s.total))
                        LinearWavyProgressIndicator(
                            progress = { s.done.toFloat() / s.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                // Keeps running in the background.
                TextButton(onClick = onDismissRequest) { Text(stringResource(KMR.strings.import_anilist_hide)) }
            },
        )
        is AnilistListImport.State.Done -> AlertDialog(
            onDismissRequest = {
                AnilistListImport.reset()
                onDismissRequest()
            },
            title = { Text(title) },
            text = {
                val sum = s.summary
                Text(
                    stringResource(
                        KMR.strings.import_anilist_result,
                        sum.addedAnime,
                        sum.addedManga,
                        sum.skipped,
                        sum.failed,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        AnilistListImport.reset()
                        onDismissRequest()
                    },
                ) { Text(stringResource(MR.strings.action_ok)) }
            },
        )
        is AnilistListImport.State.Failed -> AlertDialog(
            onDismissRequest = {
                AnilistListImport.reset()
                onDismissRequest()
            },
            title = { Text(title) },
            text = { Text(s.message ?: stringResource(KMR.strings.import_anilist_failed)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        AnilistListImport.reset()
                        onDismissRequest()
                    },
                ) { Text(stringResource(MR.strings.action_ok)) }
            },
        )
    }
}
