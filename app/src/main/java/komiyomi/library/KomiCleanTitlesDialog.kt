package komiyomi.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.entry.cleanTitle
import komiyomi.entry.saveCleanTitle
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/** One selected library entry: its ID and current title. */
data class KomiCleanTitleItem(val id: Long, val title: String)

/**
 * C26 from library multi-select: shows "old → new" for the selected titles that would change,
 * then saves them all. Titles that are already clean are only counted.
 */
@Composable
fun KomiCleanTitlesDialog(
    items: List<KomiCleanTitleItem>,
    isAnime: Boolean,
    onDismissRequest: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val changes = remember(items) {
        items.mapNotNull { item -> cleanTitle(item.title)?.let { item to it } }
    }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismissRequest() },
        title = {
            Text(
                text = if (changes.isEmpty()) {
                    stringResource(KMR.strings.library_clean_titles)
                } else {
                    stringResource(KMR.strings.library_clean_titles_confirm, changes.size, items.size)
                },
            )
        },
        text = {
            if (changes.isEmpty()) {
                Text(stringResource(KMR.strings.library_clean_titles_none))
            } else {
                Column {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(changes, key = { it.first.id }) { (item, cleaned) ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textDecoration = TextDecoration.LineThrough,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "→ $cleaned",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    val unchanged = items.size - changes.size
                    if (unchanged > 0) {
                        Text(
                            text = stringResource(KMR.strings.library_clean_titles_already_clean, unchanged),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (changes.isEmpty()) {
                TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_ok)) }
            } else {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            val count = changes.count { (item, cleaned) -> saveCleanTitle(item.id, isAnime, cleaned) }
                            context.toast(context.stringResource(KMR.strings.library_clean_titles_done, count))
                            onDone()
                        }
                    },
                ) { Text(stringResource(KMR.strings.action_clean)) }
            }
        },
        dismissButton = {
            if (changes.isNotEmpty()) {
                TextButton(enabled = !saving, onClick = onDismissRequest) {
                    Text(stringResource(MR.strings.action_cancel))
                }
            }
        },
    )
}
