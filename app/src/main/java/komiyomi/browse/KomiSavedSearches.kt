// Ported from TachiyomiSY app/src/main/java/eu/kanade/presentation/browse/components/SourceFilterDialog.kt
// (SavedSearchItem row) and BrowseSourceViewModel.kt (saveSearch / onSavedSearch) @ c66aa22 (C2).
// Saved searches show as chips at the top of a source's Filter sheet; "Save" stores the current
// query + filters, tap applies one, long-press deletes it.
package komiyomi.browse

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.browse.anime.source.browse.BrowseAnimeSourceScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreenModel
import komiyomi.data.savedsearch.KomiSavedSearch
import komiyomi.data.savedsearch.KomiSavedSearchRepository
import komiyomi.ui.KomiDialogSheet
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Saved searches for a manga source's Filter sheet. */
@Composable
fun KomiMangaSavedSearches(screenModel: BrowseMangaSourceScreenModel, onApplied: () -> Unit) {
    val source = screenModel.source as? CatalogueSource ?: return
    val state by screenModel.state.collectAsStateWithLifecycle()
    KomiSavedSearchRow(
        anime = false,
        sourceId = source.id,
        currentQuery = { state.toolbarQuery },
        currentFiltersJson = { KomiFilterSerializer.serialize(state.filters) },
        onApply = { search ->
            val filters = source.getFilterList()
            KomiFilterSerializer.parse(search.filtersJson)?.let { KomiFilterSerializer.deserialize(filters, it) }
            screenModel.setFilters(filters)
            screenModel.search(query = search.query.orEmpty(), filters = filters)
            onApplied()
        },
    )
}

/** Saved searches for an anime source's Filter sheet. */
@Composable
fun KomiAnimeSavedSearches(screenModel: BrowseAnimeSourceScreenModel, onApplied: () -> Unit) {
    val source = screenModel.source
    val state by screenModel.state.collectAsStateWithLifecycle()
    KomiSavedSearchRow(
        anime = true,
        sourceId = source.id,
        currentQuery = { state.toolbarQuery },
        currentFiltersJson = { KomiFilterSerializer.serialize(state.filters) },
        onApply = { search ->
            val filters = source.getFilterList()
            KomiFilterSerializer.parse(search.filtersJson)?.let { KomiFilterSerializer.deserialize(filters, it) }
            screenModel.setFilters(filters)
            screenModel.search(query = search.query.orEmpty(), filters = filters)
            onApplied()
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KomiSavedSearchRow(
    anime: Boolean,
    sourceId: Long,
    currentQuery: () -> String?,
    currentFiltersJson: () -> String,
    onApply: (KomiSavedSearch) -> Unit,
) {
    val repository = remember { Injekt.get<KomiSavedSearchRepository>() }
    val scope = rememberCoroutineScope()
    val searches by remember(anime, sourceId) { repository.subscribeBySource(anime, sourceId) }
        .collectAsState(initial = emptyList())
    var showSave by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<KomiSavedSearch?>(null) }

    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Chip(onClick = { showSave = true }) {
            Icon(Icons.Outlined.BookmarkAdd, contentDescription = null)
            Text(stringResource(KMR.strings.saved_search_save), modifier = Modifier.padding(start = 4.dp))
        }
        searches.forEach { search ->
            Chip(onClick = { onApply(search) }, onLongClick = { toDelete = search }) {
                Text(search.name)
            }
        }
    }

    if (showSave) {
        var name by remember { mutableStateOf("") }
        val taken = searches.any { it.name == name.trim() }
        KomiDialogSheet(
            onDismissRequest = { showSave = false },
            title = { Text(stringResource(KMR.strings.saved_search_save)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(KMR.strings.saved_search_name)) },
                    supportingText = if (taken) {
                        { Text(stringResource(KMR.strings.saved_search_replace)) }
                    } else {
                        null
                    },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val query = currentQuery()?.takeIf { it.isNotBlank() }
                        val json = currentFiltersJson()
                        scope.launch { repository.upsert(anime, sourceId, name.trim(), query, json) }
                        showSave = false
                    },
                ) { Text(stringResource(MR.strings.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSave = false }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }

    toDelete?.let { search ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            text = { Text(stringResource(KMR.strings.saved_search_delete, search.name)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repository.delete(anime, search.id) }
                    toDelete = null
                }) { Text(stringResource(MR.strings.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}
