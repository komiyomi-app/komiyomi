// Ported from TachiyomiSY exh/ui/batchadd/BatchAddScreen.kt @ c66aa22
// Komiyomi: Voyager screen + Injekt screen model; works for anime and manga.
package komiyomi.extensions.batchadd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.plus

class BatchAddScreen(private val isAnime: Boolean) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel { BatchAddScreenModel(isAnime) }
        val state by screenModel.state.collectAsStateWithLifecycle()

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.batch_add),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { paddingValues ->
            if (!state.adding) {
                Column(
                    Modifier
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(MaterialTheme.padding.medium),
                ) {
                    Text(
                        text = stringResource(KMR.strings.batch_add_summary_text),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.text,
                        onValueChange = screenModel::updateText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp),
                        placeholder = { Text(text = stringResource(KMR.strings.batch_add_hint)) },
                        keyboardOptions = KeyboardOptions(
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Uri,
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = screenModel::start,
                    ) {
                        Text(text = stringResource(KMR.strings.batch_add_button))
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = paddingValues + PaddingValues(MaterialTheme.padding.medium),
                ) {
                    item(key = "top") {
                        Column {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LinearWavyProgressIndicator(
                                    progress = {
                                        if (state.progressTotal > 0) {
                                            state.progress.toFloat() / state.progressTotal
                                        } else {
                                            0f
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${state.progress}/${state.progressTotal}",
                                    modifier = Modifier.padding(start = 12.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    itemsIndexed(
                        state.events,
                        // Events are only appended, so an event keeps its index
                        key = { index, _ -> index },
                    ) { _, event ->
                        Text(
                            text = if (event.ok) {
                                stringResource(KMR.strings.batch_add_ok, event.title.orEmpty())
                            } else {
                                stringResource(KMR.strings.batch_add_error, event.url)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (event.ok) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        )
                    }
                    if (state.done) {
                        item(key = "finish") {
                            Column {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(
                                        KMR.strings.batch_add_result,
                                        state.events.count { it.ok },
                                        state.events.count { !it.ok },
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = screenModel::finish,
                                ) {
                                    Text(text = stringResource(KMR.strings.batch_add_finish))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.showEmptyDialog) {
            AlertDialog(
                onDismissRequest = screenModel::dismissDialog,
                confirmButton = {
                    TextButton(onClick = screenModel::dismissDialog) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                },
                text = { Text(text = stringResource(KMR.strings.batch_add_empty)) },
            )
        }
    }
}
