package komiyomi.download

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.util.system.copyToClipboard
import komiyomi.download.KomiDownloadErrors.Companion.asText
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen

/**
 * Downloads → Error log: why recent downloads failed. Tap "Details" to see where in the
 * code it happened; copy one entry (or all) to paste into a bug report.
 */
class KomiDownloadErrorsScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val store = remember { KomiDownloadErrors() }
        val errors by remember { store.changes() }.collectAsState(initial = store.get())
        val label = stringResource(KMR.strings.download_errors)

        Scaffold(
            topBar = {
                AppBar(
                    title = label,
                    navigateUp = navigator::pop,
                    actions = {
                        if (errors.isNotEmpty()) {
                            IconButton(onClick = { context.copyToClipboard(label, store.asText(errors)) }) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(KMR.strings.download_errors_copy_all),
                                )
                            }
                            IconButton(onClick = store::clear) {
                                Icon(
                                    Icons.Outlined.DeleteSweep,
                                    contentDescription = stringResource(KMR.strings.download_errors_clear),
                                )
                            }
                        }
                    },
                )
            },
        ) { contentPadding ->
            if (errors.isEmpty()) {
                EmptyScreen(KMR.strings.download_errors_empty, modifier = Modifier.padding(contentPadding))
                return@Scaffold
            }
            LazyColumn(
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "hint") {
                    Text(
                        stringResource(KMR.strings.download_errors_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(errors, key = { "${it.time}:${it.title}:${it.item}" }) { entry ->
                    ErrorCard(entry, onCopy = { context.copyToClipboard(label, entry.asText()) })
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(entry: KomiDownloadErrors.Entry, onCopy: () -> Unit) {
    var expanded by rememberSaveable(entry.time) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val time = remember(entry.time) {
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
            .format(java.util.Date(entry.time))
    }
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = colors.error)
                Text(
                    entry.title.ifBlank { stringResource(KMR.strings.download_errors_queue) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onCopy) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(KMR.strings.download_errors_copy),
                    )
                }
            }
            val where = listOf(entry.item, entry.source).filter(String::isNotBlank).joinToString(" · ")
            if (where.isNotEmpty()) {
                Text(where, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text(
                entry.message + if (entry.count > 1) "  (×${entry.count})" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
            )
            Text(time, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            if (entry.details.isNotBlank()) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        stringResource(
                            if (expanded) {
                                KMR.strings.download_errors_hide_details
                            } else {
                                KMR.strings.download_errors_details
                            },
                        ),
                    )
                }
                if (expanded) {
                    Text(
                        entry.details,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.clickable(onClick = onCopy),
                    )
                }
            }
        }
    }
}

/** Top-bar button in Downloads that opens the error log. Shows a dot when there are errors. */
@Composable
fun KomiDownloadErrorsAction() {
    val navigator = LocalNavigator.currentOrThrow
    val store = remember { KomiDownloadErrors() }
    val errors by remember { store.changes() }.collectAsState(initial = store.get())
    IconButton(onClick = { navigator.push(KomiDownloadErrorsScreen()) }) {
        BadgedBox(badge = { if (errors.isNotEmpty()) Badge() }) {
            Icon(Icons.Outlined.BugReport, contentDescription = stringResource(KMR.strings.download_errors))
        }
    }
}
