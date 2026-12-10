// Ported from TachiyomiSY app/src/main/java/eu/kanade/presentation/category/SourceCategoryScreen.kt and
// app/src/main/java/eu/kanade/tachiyomi/ui/browse/source/SourcesScreen.kt (source category picker) @ c66aa22 (C8).
// Simplified to two dialogs: manage categories (Sources ⋮) and pick a source's categories (long-press).
package komiyomi.extensions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eu.kanade.presentation.components.AppBar
import komiyomi.ui.KomiDialogSheet
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.i18n.stringResource

/** Sources ⋮ → "Source categories": add or delete categories. */
@Composable
fun KomiSourceCategoriesDialog(anime: Boolean, onDismissRequest: () -> Unit) {
    val store = remember { KomiSourceCategories() }
    var names by remember { mutableStateOf(store.names(anime)) }
    var newName by remember { mutableStateOf("") }

    KomiDialogSheet(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KMR.strings.source_categories)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (names.isEmpty()) {
                    Text(stringResource(KMR.strings.source_categories_empty))
                }
                names.forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            store.delete(anime, name)
                            names = store.names(anime)
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                        }
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(KMR.strings.source_categories_new)) },
                    singleLine = true,
                    trailingIcon = {
                        TextButton(
                            enabled = newName.isNotBlank(),
                            onClick = {
                                store.add(anime, newName)
                                newName = ""
                                names = store.names(anime)
                            },
                        ) { Text(stringResource(MR.strings.action_add)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_ok)) }
        },
    )
}

/** Long-press a source → "Categories": tick the categories this source belongs to. */
@Composable
fun KomiSourceCategoryPickerDialog(
    anime: Boolean,
    sourceId: Long,
    sourceName: String,
    onDismissRequest: () -> Unit,
) {
    val store = remember { KomiSourceCategories() }
    val names = remember { store.names(anime) }
    var selected by remember { mutableStateOf(store.categoriesOf(anime, sourceId)) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(sourceName) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (names.isEmpty()) {
                    Text(stringResource(KMR.strings.source_categories_empty))
                }
                names.forEach { name ->
                    LabeledCheckbox(
                        label = name,
                        checked = name in selected,
                        onCheckedChange = { checked -> selected = if (checked) selected + name else selected - name },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                store.setCategoriesOf(anime, sourceId, selected)
                onDismissRequest()
            }) { Text(stringResource(MR.strings.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) }
        },
    )
}

/** State for the C8 dialogs on the Sources tab (anime or manga). */
@Stable
class KomiSourceCategoryUi internal constructor(val anime: Boolean) {
    var showManage by mutableStateOf(false)

    /** (source id, source name) whose categories are being picked. */
    var pickerFor by mutableStateOf<Pair<Long, String>?>(null)

    /** (source id, source name) whose advanced settings are open (C22). */
    var settingsFor by mutableStateOf<Pair<Long, String>?>(null)
}

@Composable
fun rememberKomiSourceCategoryUi(anime: Boolean): KomiSourceCategoryUi = remember(anime) { KomiSourceCategoryUi(anime) }

/** Sources `⋮` → "Source categories". */
@Composable
fun KomiSourceCategoryUi.overflowAction(): AppBar.OverflowAction = AppBar.OverflowAction(
    title = stringResource(KMR.strings.source_categories),
    onClick = { showManage = true },
)

@Composable
fun KomiSourceCategoryUi.Dialogs() {
    if (showManage) {
        KomiSourceCategoriesDialog(anime = anime, onDismissRequest = { showManage = false })
    }
    pickerFor?.let { (id, name) ->
        KomiSourceCategoryPickerDialog(anime = anime, sourceId = id, sourceName = name, onDismissRequest = {
            pickerFor =
                null
        })
    }
    settingsFor?.let { (id, name) ->
        KomiSourceSettingsDialog(anime = anime, sourceId = id, sourceName = name, onDismissRequest = {
            settingsFor =
                null
        })
    }
}
