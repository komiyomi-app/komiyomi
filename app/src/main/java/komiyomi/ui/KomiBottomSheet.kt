package komiyomi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.components.AdaptiveSheet

/** Small grey bar at the top of a bottom drawer. */
@Composable
fun KomiDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 10.dp, bottom = 6.dp)
            .size(width = 32.dp, height = 4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

/** Bottom drawer with a drag handle (AdaptiveSheet keeps it above the keyboard). */
@Composable
fun KomiBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    AdaptiveSheet(onDismissRequest = onDismissRequest, modifier = modifier) {
        Column {
            KomiDragHandle(Modifier.align(Alignment.CenterHorizontally))
            content()
        }
    }
}

/**
 * Drop-in for Material's AlertDialog, shown as a bottom drawer: same slots
 * (icon, title, text, buttons), so a form dialog switches by changing one word.
 */
@Composable
fun KomiDialogSheet(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    // Accepted so AlertDialog calls compile unchanged; a sheet has no window options to set.
    @Suppress("UNUSED_PARAMETER") properties: DialogProperties = DialogProperties(),
) {
    val colors = MaterialTheme.colorScheme
    KomiBottomSheet(onDismissRequest = onDismissRequest, modifier = modifier) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp)) {
            if (icon != null) {
                CompositionLocalProvider(LocalContentColor provides colors.secondary) {
                    Box(Modifier.padding(bottom = 12.dp)) { icon() }
                }
            }
            if (title != null) {
                CompositionLocalProvider(
                    LocalContentColor provides colors.onSurface,
                    LocalTextStyle provides MaterialTheme.typography.headlineSmall,
                ) {
                    Box(Modifier.padding(bottom = 12.dp)) { title() }
                }
            }
            if (text != null) {
                CompositionLocalProvider(
                    LocalContentColor provides colors.onSurfaceVariant,
                    LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                ) {
                    Box(
                        Modifier
                            .weight(1f, fill = false)
                            .heightIn(max = 520.dp),
                    ) { text() }
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}
