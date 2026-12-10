package eu.kanade.presentation.more.settings.widget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import komiyomi.ui.KomiPickerSheet

@Composable
fun <T> ListPreferenceWidget(
    value: T,
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    entries: Map<out T, String>,
    onValueChange: (T) -> Unit,
) {
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onPreferenceClick = { isDialogShown = true },
    )

    // KOMI --> expressive bottom-sheet picker instead of the radio-button dialog
    if (isDialogShown) {
        KomiPickerSheet(
            title = title,
            entries = entries,
            selected = value,
            onSelect = { if (it != value) onValueChange(it) },
            onDismissRequest = { isDialogShown = false },
        )
    }
    // KOMI <--
}
