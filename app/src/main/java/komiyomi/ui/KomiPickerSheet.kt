package komiyomi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Expressive "pick one" list as a bottom drawer: rounded option cards, the chosen one filled with a check.
 * Used for settings with a list of choices (theme, language, start screen…) instead of a radio dialog.
 */
@Composable
fun <T> KomiPickerSheet(
    title: String,
    entries: Map<out T, String>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismissRequest: () -> Unit,
) {
    KomiBottomSheet(onDismissRequest = onDismissRequest) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .heightIn(max = 480.dp)
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            items(entries.entries.toList()) { (key, label) ->
                KomiPickerOption(
                    label = label,
                    isSelected = key == selected,
                    onClick = {
                        onSelect(key)
                        onDismissRequest()
                    },
                )
            }
        }
    }
}

@Composable
fun KomiPickerOption(label: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (isSelected) colors.onSecondaryContainer else colors.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .semantics { selected = isSelected },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (isSelected) {
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Outlined.Check, contentDescription = null)
            }
        }
    }
}
