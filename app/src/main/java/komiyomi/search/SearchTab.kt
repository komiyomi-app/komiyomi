package komiyomi.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Tab
import komiyomi.catalog.CatalogCover
import komiyomi.catalog.CatalogErrorScreen
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.CatalogQuickActionsHost
import komiyomi.catalog.KomiCatalogPreferences
import komiyomi.details.TitleDetailsScreen
import komiyomi.discover.ActiveFilterChips
import komiyomi.discover.DiscoverFilterSheet
import komiyomi.ui.KomiMediaMode
import komiyomi.ui.KomiMediaSwitch
import komiyomi.ui.KomiTabbedHeader
import komiyomi.ui.MarkAppReady
import komiyomi.ui.ShimmerGrid
import komiyomi.ui.komiPillFieldColors
import komiyomi.ui.komiTopAndSides
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

/** Search tab: search every AniList title, results as a cover grid. */
data object SearchTab : Tab {

    override val options: TabOptions
        @Composable
        get() = TabOptions(
            index = 2u,
            title = stringResource(KMR.strings.label_search),
            icon = rememberVectorPainter(Icons.Outlined.Search),
        )

    @Composable
    override fun Content() {
        val screenModel = rememberScreenModel { SearchScreenModel() }
        val state by screenModel.state.collectAsStateWithLifecycle()
        // App-wide Anime/Manga choice: follow it, and switching here changes it everywhere.
        val globalIsManga by KomiMediaMode.isManga.collectAsState()
        LaunchedEffect(globalIsManga) { screenModel.setManga(globalIsManga) }
        val focusManager = LocalFocusManager.current
        // Root navigator (tabs live inside it), so the pushed screen covers the bottom bar.
        val navigator = LocalNavigator.currentOrThrow
        val openDetails = { media: CatalogMedia ->
            screenModel.saveRecent() // a result was opened: the search was a good one
            navigator.push(TitleDetailsScreen(media))
        }
        // K14: name the data source picked in Settings → Advanced.
        val catalogPreferences = remember { KomiCatalogPreferences() }
        val isMal = catalogPreferences.dataSource().collectAsState().value == CatalogProvider.MAL
        // Same filter sheet as Discover; filters combine with the search text
        var showFilters by remember { mutableStateOf(false) }
        if (showFilters) {
            DiscoverFilterSheet(
                filter = state.filter,
                isManga = state.isManga,
                onApply = {
                    screenModel.setFilter(it)
                    showFilters = false
                },
                onDismissRequest = { showFilters = false },
            )
        }

        Scaffold(
            topBar = {
                // Same header as Discover / Library / Extensions / Categories.
                KomiTabbedHeader(
                    title = stringResource(KMR.strings.label_search),
                    navigateUp = null,
                    switch = {
                        KomiMediaSwitch(
                            selectedIndex = if (state.isManga) 1 else 0,
                            labels = listOf(
                                stringResource(KMR.strings.switch_anime),
                                stringResource(KMR.strings.switch_manga),
                            ),
                            badges = listOf(false, false),
                            onSelect = { KomiMediaMode.isManga.set(it == 1) },
                        )
                    },
                    actions = persistentListOf(
                        AppBar.Action(
                            title = stringResource(KMR.strings.discover_filters),
                            icon = Icons.Outlined.FilterList,
                            onClick = { showFilters = true },
                        ),
                    ),
                )
            },
        ) { contentPadding ->
            Column(modifier = Modifier.padding(contentPadding.komiTopAndSides())) {
                // KOMI: grid runs behind the bar
                TextField(
                    shape = CircleShape,
                    colors = komiPillFieldColors(),
                    value = state.query,
                    onValueChange = screenModel::setQuery,
                    placeholder = {
                        Text(stringResource(if (isMal) KMR.strings.search_hint_mal else KMR.strings.search_hint))
                    },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { screenModel.setQuery("") }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = stringResource(KMR.strings.action_clear_search),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            screenModel.search()
                            screenModel.saveRecent()
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
                // Search anime and manga together (text search; filters are per type)
                if (state.filter.isEmpty) {
                    FilterChip(
                        selected = state.both,
                        onClick = { screenModel.setBoth(!state.both) },
                        label = { Text(stringResource(KMR.strings.search_both)) },
                        leadingIcon = if (state.both) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (!state.filter.isEmpty) {
                    ActiveFilterChips(
                        filter = state.filter,
                        onFilterChange = screenModel::setFilter,
                        onOpenSheet = { showFilters = true },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
                    )
                }
                when (val content = state.content) {
                    SearchScreenModel.Content.Idle ->
                        if (state.recent.isNotEmpty()) {
                            RecentSearches(
                                recent = state.recent,
                                onClick = {
                                    focusManager.clearFocus()
                                    screenModel.useRecent(it)
                                },
                                onRemove = screenModel::removeRecent,
                                onClear = screenModel::clearRecent,
                            )
                        } else {
                            EmptyScreen(
                                stringRes = if (isMal) KMR.strings.search_prompt_mal else KMR.strings.search_prompt,
                            )
                        }
                    SearchScreenModel.Content.Loading -> ShimmerGrid()
                    is SearchScreenModel.Content.Error ->
                        CatalogErrorScreen(error = content.error, onRetry = { screenModel.search() })
                    is SearchScreenModel.Content.Results ->
                        if (content.items.isEmpty()) {
                            EmptyScreen(stringRes = KMR.strings.search_no_results)
                        } else {
                            CatalogQuickActionsHost { onLongClick ->
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(110.dp),
                                    contentPadding = PaddingValues(
                                        start = 12.dp,
                                        top = 12.dp,
                                        end = 12.dp,
                                        bottom = 12.dp + contentPadding.calculateBottomPadding(),
                                    ),
                                ) {
                                    items(content.items, key = { "${it.isManga}-${it.id}" }) { media ->
                                        CatalogCover(
                                            media = media,
                                            onClick = { openDetails(media) },
                                            showType = state.both && state.filter.isEmpty,
                                            onLongClick = { onLongClick(media) },
                                        )
                                    }
                                }
                            }
                        }
                }
            }
        }

        MarkAppReady()
    }
}

/** Last searches as chips: tap to search again, × to remove one, Clear to remove all. */
@Composable
private fun RecentSearches(
    recent: List<String>,
    onClick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(KMR.strings.search_recent),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear) { Text(stringResource(KMR.strings.search_recent_clear)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.forEach { query ->
                InputChip(
                    selected = false,
                    onClick = { onClick(query) },
                    label = { Text(query) },
                    leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                    trailingIcon = {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = null,
                            modifier = Modifier.clickable { onRemove(query) },
                        )
                    },
                )
            }
        }
    }
}
