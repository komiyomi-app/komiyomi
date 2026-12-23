package komiyomi.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import komiyomi.catalog.CatalogUserEntry
import komiyomi.ui.rememberKomiHaptics
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

private val STATUSES = listOf("CURRENT", "PLANNING", "COMPLETED", "PAUSED", "DROPPED", "REPEATING")

/**
 * Edit your tracker entry from the title page: status, progress (with − / +) and a 1–10 score.
 * [total] caps progress when the title's length is known. Completed fills progress to [total].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrackerEntrySheet(
    initial: CatalogUserEntry,
    total: Int?,
    isManga: Boolean,
    saving: Boolean,
    onSave: (CatalogUserEntry) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val haptics = rememberKomiHaptics()
    var status by remember { mutableStateOf(initial.status.ifEmpty { "PLANNING" }) }
    var progress by remember { mutableIntStateOf(initial.progress) }
    var score by remember { mutableIntStateOf(initial.score?.toInt() ?: 0) }
    val max = total?.takeIf { it > 0 } ?: Int.MAX_VALUE

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
        ) {
            SectionTitle(stringResource(KMR.strings.details_entry_status))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                STATUSES.forEach { value ->
                    val label = userStatusLabel(value, isManga)?.let { stringResource(it) } ?: value
                    FilterChip(
                        selected = status == value,
                        onClick = {
                            haptics.tick()
                            status = value
                            if (value == "COMPLETED" && total != null && total > 0) progress = total
                        },
                        label = { Text(label) },
                        shape = CircleShape,
                    )
                }
            }

            SectionTitle(stringResource(KMR.strings.details_entry_progress))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = {
                    haptics.tick()
                    progress = (progress - 1).coerceAtLeast(0)
                }) {
                    Icon(Icons.Outlined.Remove, contentDescription = stringResource(KMR.strings.action_progress_down))
                }
                OutlinedTextField(
                    value = progress.toString(),
                    onValueChange = { text -> text.toIntOrNull()?.let { progress = it.coerceIn(0, max) } },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .width(96.dp),
                )
                FilledTonalIconButton(onClick = {
                    haptics.tick()
                    progress = (progress + 1).coerceAtMost(max)
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(KMR.strings.action_progress_up))
                }
                Text(
                    text = "/ ${total ?: "?"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }

            SectionTitle(stringResource(KMR.strings.details_entry_score))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..10).forEach { value ->
                    FilterChip(
                        selected = score == value,
                        onClick = {
                            haptics.tick()
                            score = if (score == value) 0 else value
                        },
                        label = { Text(value.toString()) },
                        shape = CircleShape,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
            ) {
                FilledTonalButton(onClick = onDismissRequest, modifier = Modifier.weight(1f)) {
                    Text(stringResource(MR.strings.action_cancel))
                }
                Button(
                    onClick = {
                        haptics.confirm()
                        onSave(CatalogUserEntry(status, progress, score.takeIf { it > 0 }?.toDouble()))
                    },
                    enabled = !saving,
                    modifier = Modifier.weight(2f),
                ) {
                    Text(stringResource(MR.strings.action_save))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
    )
}
