// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/browse/feed/FeedTab.kt,
// eu/kanade/presentation/browse/FeedOrderScreen.kt and components/SourceFeedDialogs.kt @ c66aa22 (C3).
// Komiyomi: Discover → Customize sections. One switch for "From your sources" plus the feed list
// (add / move up / delete) for the mode Discover is showing (anime or manga).
package komiyomi.discover.feed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import komiyomi.data.feed.KomiFeed
import komiyomi.data.savedsearch.KomiSavedSearch
import komiyomi.ui.KomiBottomSheet
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState

/** Discover → Customize sections, as a bottom sheet. Pickers open inside the same sheet. */
@Composable
fun DiscoverCustomizeSheet(isAnime: Boolean, onDismissRequest: () -> Unit) {
    val screenModel = remember(isAnime) { DiscoverCustomizeScreenModel(isAnime) }
    DisposableEffect(screenModel) { onDispose { screenModel.onDispose() } }
    val state by screenModel.state.collectAsStateWithLifecycle()
    val enabled by screenModel.enabledPref.collectPrefAsState()

    KomiBottomSheet(onDismissRequest = onDismissRequest) {
        when (val dialog = state.dialog) {
            is DiscoverCustomizeScreenModel.Dialog.PickSource -> PickList(
                title = stringResource(KMR.strings.feed_pick_source),
                options = dialog.sources,
                label = { it.name },
                emptyText = stringResource(KMR.strings.feed_no_sources),
                onPick = screenModel::openSearchPicker,
                onBack = screenModel::dismissDialog,
            )
            is DiscoverCustomizeScreenModel.Dialog.PickSearch -> {
                val defaultLabel = stringResource(
                    if (dialog.source.supportsLatest) MR.strings.latest else MR.strings.popular,
                )
                PickList(
                    title = dialog.source.name,
                    options = listOf<KomiSavedSearch?>(null) + dialog.searches,
                    label = { it?.name ?: defaultLabel },
                    emptyText = "",
                    onPick = { screenModel.add(dialog.source, it) },
                    onBack = screenModel::openSourcePicker,
                )
            }
            null -> SectionsList(isAnime, enabled, state, screenModel)
        }
    }
}

@Composable
private fun SectionsList(
    isAnime: Boolean,
    enabled: Boolean,
    state: DiscoverCustomizeScreenModel.State,
    screenModel: DiscoverCustomizeScreenModel,
) {
    var toDelete by remember { mutableStateOf<Pair<KomiFeed, String>?>(null) }
    toDelete?.let { (feed, title) ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            text = { Text(stringResource(KMR.strings.feed_delete, title)) },
            confirmButton = {
                TextButton(onClick = {
                    screenModel.delete(feed)
                    toDelete = null
                }) { Text(stringResource(MR.strings.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }

    Column(Modifier.padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(KMR.strings.discover_customize),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(if (isAnime) AYMR.strings.label_anime else AYMR.strings.label_manga),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
        modifier = Modifier.heightIn(max = 520.dp),
    ) {
        item(key = "switch") {
            ListItem(
                headlineContent = { Text(stringResource(KMR.strings.feed_section)) },
                supportingContent = { Text(stringResource(KMR.strings.feed_section_summary)) },
                trailingContent = { Switch(checked = enabled, onCheckedChange = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier
                    .clickable { screenModel.enabledPref.set(!enabled) }
                    .padding(horizontal = 8.dp),
            )
        }
        if (enabled) {
            itemsIndexed(state.feeds, key = { _, it -> it.feed.id }) { index, row ->
                ListItem(
                    headlineContent = { Text(row.title) },
                    supportingContent = if (row.feed.name == null) {
                        {
                            Text(
                                stringResource(
                                    if (row.supportsLatest) MR.strings.latest else MR.strings.popular,
                                ),
                            )
                        }
                    } else {
                        null
                    },
                    trailingContent = {
                        Row {
                            if (index > 0) {
                                IconButton(onClick = { screenModel.moveUp(index) }) {
                                    Icon(
                                        Icons.Outlined.ArrowUpward,
                                        contentDescription = stringResource(KMR.strings.action_move_up),
                                    )
                                }
                            }
                            IconButton(onClick = { toDelete = row.feed to row.title }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(MR.strings.action_delete),
                                )
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            item(key = "add") {
                val canAdd = state.feeds.size < DiscoverFeedLoader.MAX_FEEDS
                FilledTonalButton(
                    onClick = screenModel::openSourcePicker,
                    enabled = canAdd,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Text(
                        text = stringResource(
                            if (canAdd) KMR.strings.feed_add else KMR.strings.feed_limit,
                            DiscoverFeedLoader.MAX_FEEDS,
                        ),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> PickList(
    title: String,
    options: List<T>,
    label: (T) -> String,
    emptyText: String,
    onPick: (T) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, end = 24.dp)) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(MR.strings.action_bar_up_description),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (options.isEmpty()) {
        Text(emptyText, modifier = Modifier.padding(24.dp))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        modifier = Modifier.heightIn(max = 520.dp),
    ) {
        items(options) { option ->
            Text(
                text = label(option),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(option) }
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            )
        }
    }
}

class DiscoverCustomizeScreenModel(
    private val isAnime: Boolean,
    private val loader: DiscoverFeedLoader = DiscoverFeedLoader(),
    preferences: KomiFeedPreferences = KomiFeedPreferences(),
) : StateScreenModel<DiscoverCustomizeScreenModel.State>(State()) {

    val enabledPref = preferences.enabled()

    init {
        screenModelScope.launch {
            loader.feeds(isAnime).collectLatest { feeds ->
                val sources = loader.sources(isAnime).associateBy { it.id }
                mutableState.update { state ->
                    state.copy(
                        feeds = feeds.map {
                            FeedEntry(
                                feed = it,
                                title = loader.rowTitle(isAnime, it),
                                supportsLatest = sources[it.source]?.supportsLatest ?: true,
                            )
                        },
                    )
                }
            }
        }
    }

    fun openSourcePicker() {
        mutableState.update { it.copy(dialog = Dialog.PickSource(loader.sources(isAnime))) }
    }

    fun openSearchPicker(source: FeedSource) {
        screenModelScope.launch {
            val searches = loader.savedSearches(isAnime, source.id)
            mutableState.update { it.copy(dialog = Dialog.PickSearch(source, searches)) }
        }
    }

    fun add(source: FeedSource, savedSearch: KomiSavedSearch?) {
        dismissDialog()
        screenModelScope.launch { loader.add(isAnime, source.id, savedSearch?.id) }
    }

    fun delete(feed: KomiFeed) {
        screenModelScope.launch { loader.delete(isAnime, feed.id) }
    }

    fun moveUp(index: Int) {
        val ids = state.value.feeds.map { it.feed.id }.toMutableList()
        if (index !in 1..ids.lastIndex) return
        ids.add(index - 1, ids.removeAt(index))
        screenModelScope.launch { loader.reorder(isAnime, ids) }
    }

    fun dismissDialog() {
        mutableState.update { it.copy(dialog = null) }
    }

    @Immutable
    data class FeedEntry(val feed: KomiFeed, val title: String, val supportsLatest: Boolean)

    sealed interface Dialog {
        data class PickSource(val sources: List<FeedSource>) : Dialog
        data class PickSearch(val source: FeedSource, val searches: List<KomiSavedSearch>) : Dialog
    }

    @Immutable
    data class State(
        val feeds: List<FeedEntry> = emptyList(),
        val dialog: Dialog? = null,
    )
}
