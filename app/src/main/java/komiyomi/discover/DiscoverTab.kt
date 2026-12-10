package komiyomi.discover

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import komiyomi.calendar.AiringCalendarScreen
import komiyomi.catalog.CatalogAiring
import komiyomi.catalog.CatalogCover
import komiyomi.catalog.CatalogCoverRow
import komiyomi.catalog.CatalogErrorScreen
import komiyomi.catalog.CatalogFilter
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogQuickActionsHost
import komiyomi.catalog.DiscoverSection
import komiyomi.details.TitleDetailsScreen
import komiyomi.discover.feed.DiscoverCustomizeSheet
import komiyomi.discover.feed.FeedItem
import komiyomi.discover.feed.FeedRow
import komiyomi.ui.KomiMediaMode
import komiyomi.ui.KomiMediaSwitch
import komiyomi.ui.KomiTabbedHeader
import komiyomi.ui.MarkAppReady
import komiyomi.ui.ShimmerCoverRow
import komiyomi.ui.ShimmerDiscover
import komiyomi.ui.komiTopAndSides
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

/** Discover tab: AniList Trending, This season, Popular and Upcoming as cover rows. */
data object DiscoverTab : Tab {

    override val options: TabOptions
        @Composable
        get() = TabOptions(
            index = 0u,
            title = stringResource(KMR.strings.label_discover),
            icon = rememberVectorPainter(Icons.Outlined.Explore),
        )

    @Composable
    override fun Content() {
        val screenModel = rememberScreenModel { DiscoverScreenModel() }
        val state by screenModel.state.collectAsStateWithLifecycle()
        // App-wide Anime/Manga choice: follow it, and switching here changes it everywhere.
        val globalIsManga by KomiMediaMode.isManga.collectAsState()
        LaunchedEffect(globalIsManga) { screenModel.setManga(globalIsManga) }
        // Root navigator (tabs live inside it), so the pushed screen covers the bottom bar.
        val navigator = LocalNavigator.currentOrThrow
        val openDetails = { media: CatalogMedia ->
            navigator.push(TitleDetailsScreen(media))
        }
        // C3: feed items are source entries, so they open the Aniyomi title screen.
        val scope = rememberCoroutineScope()
        val openFeedItem = { item: FeedItem ->
            scope.launch {
                val id = screenModel.feedItemToLocalId(item) ?: return@launch
                val screen = if (item.sAnime != null) {
                    AnimeScreen(id, fromSource = true)
                } else {
                    MangaScreen(id, fromSource = true)
                }
                navigator.push(screen)
            }
            Unit
        }

        var showCustomize by remember { mutableStateOf(false) }
        // Discover filters: when any is set, the page shows matching titles instead of the rows
        var filter by remember { mutableStateOf(CatalogFilter()) }
        var showFilters by remember { mutableStateOf(false) }
        LaunchedEffect(state.isManga) { filter = CatalogFilter() }
        if (showFilters) {
            DiscoverFilterSheet(
                filter = filter,
                isManga = state.isManga,
                onApply = {
                    filter = it
                    showFilters = false
                },
                onDismissRequest = { showFilters = false },
            )
        }
        if (showCustomize) {
            DiscoverCustomizeSheet(isAnime = !state.isManga, onDismissRequest = { showCustomize = false })
        }

        Scaffold(
            topBar = {
                // Same header as Library / Extensions / Categories: title + switch, then labeled chips.
                KomiTabbedHeader(
                    title = stringResource(KMR.strings.label_discover),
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
                        // D1: airing calendar
                        AppBar.Action(
                            title = stringResource(KMR.strings.header_calendar),
                            icon = Icons.Outlined.CalendarMonth,
                            onClick = { navigator.push(AiringCalendarScreen()) },
                        ),
                        AppBar.Action(
                            title = stringResource(KMR.strings.header_sections),
                            icon = Icons.Outlined.Tune,
                            onClick = { showCustomize = true },
                        ),
                    ),
                )
            },
        ) { contentPadding ->
            // Pull down to refresh; saved rows stay on screen while new ones load.
            PullRefresh(
                refreshing = state.isRefreshing,
                enabled = state.content is DiscoverScreenModel.Content.Success,
                onRefresh = screenModel::refresh,
                // Lists run behind the floating bottom bar; they get its height as end padding
                modifier = Modifier.padding(contentPadding.komiTopAndSides()),
            ) {
                if (!filter.isEmpty) {
                    DiscoverFilterResults(
                        filter = filter,
                        isManga = state.isManga,
                        onFilterChange = { filter = it },
                        onOpenSheet = { showFilters = true },
                        onClick = openDetails,
                        bottomPadding = contentPadding.calculateBottomPadding(),
                    )
                    return@PullRefresh
                }
                Column {
                    when (val content = state.content) {
                        DiscoverScreenModel.Content.Loading -> ShimmerDiscover()
                        is DiscoverScreenModel.Content.Error ->
                            CatalogErrorScreen(error = content.error, onRetry = screenModel::refresh)
                        is DiscoverScreenModel.Content.Success -> {
                            if (state.isOffline) OfflineNote()
                            DiscoverSections(
                                sections = content.sections,
                                forYou = state.forYou,
                                becauseLiked = state.becauseLiked,
                                airingToday = state.airingToday,
                                feedRows = state.feedRows,
                                onClick = openDetails,
                                onFeedClick = openFeedItem,
                                bottomPadding = contentPadding.calculateBottomPadding(),
                            )
                        }
                    }
                }
            }
        }

        MarkAppReady()
    }
}

/** Small tonal pill: no internet, so these are the saved rows. */
@Composable
private fun OfflineNote() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
                text = stringResource(KMR.strings.discover_offline),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun DiscoverSections(
    sections: Map<DiscoverSection, List<CatalogMedia>>,
    forYou: List<CatalogMedia>,
    becauseLiked: ForYouRecommender.BecauseLiked?,
    airingToday: List<CatalogAiring>,
    feedRows: List<FeedRow>,
    onClick: (CatalogMedia) -> Unit,
    onFeedClick: (FeedItem) -> Unit,
    bottomPadding: Dp = 0.dp,
) {
    if (forYou.isEmpty() && airingToday.isEmpty() && sections.values.all { it.isEmpty() } && feedRows.isEmpty()) {
        EmptyScreen(stringRes = KMR.strings.catalog_empty)
        return
    }
    // Long-press a cover: Plan to watch/read, open on tracker, share
    // Personal rows arrive after the others and go on top: show them unless the user has scrolled
    val listState = rememberLazyListState()
    var userScrolled by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) userScrolled = true }
    LaunchedEffect(airingToday.isNotEmpty(), forYou.isNotEmpty(), becauseLiked != null) {
        if (!userScrolled) listState.scrollToItem(0)
    }
    CatalogQuickActionsHost { onLongClick ->
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 16.dp + bottomPadding)) {
            // K15: "For you" first, only when the library has AniList-linked entries.
            // What airs today from your list comes first
            if (airingToday.isNotEmpty()) {
                item(key = "AIRING_TODAY") {
                    AiringTodayRow(items = airingToday, onClick = onClick, onLongClick = onLongClick)
                }
            }
            if (forYou.isNotEmpty()) {
                item(key = "FOR_YOU") {
                    CatalogCoverRow(
                        title = stringResource(KMR.strings.discover_for_you),
                        items = forYou,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
            }
            if (becauseLiked != null) {
                item(key = "BECAUSE_LIKED") {
                    CatalogCoverRow(
                        title = stringResource(KMR.strings.discover_because_liked, becauseLiked.title),
                        items = becauseLiked.items,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
            }
            DiscoverSection.entries.forEach { section ->
                val items = sections[section].orEmpty()
                if (items.isEmpty()) return@forEach
                item(key = section.name) {
                    CatalogCoverRow(
                        title = stringResource(section.title()),
                        items = items,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
            }
            // C3: "From your sources", always after the AniList rows. Rows that come back empty are hidden.
            feedRows.forEach { row ->
                if (row.items?.isEmpty() == true) return@forEach
                item(key = "FEED_${row.feed.id}") {
                    FeedCoverRow(row = row, onClick = onFeedClick)
                }
            }
        }
    }
}

@Composable
private fun FeedCoverRow(
    row: FeedRow,
    onClick: (FeedItem) -> Unit,
) {
    Column {
        Text(
            text = row.title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        val items = row.items
        if (items == null) {
            ShimmerCoverRow(showTitle = false)
            return@Column
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(items) { item ->
                CatalogCover(
                    media = CatalogMedia(
                        id = 0,
                        title = item.title,
                        coverUrl = item.thumbnailUrl,
                        isManga = item.sManga != null,
                        score = null,
                    ),
                    onClick = { onClick(item) },
                    modifier = Modifier.width(120.dp),
                )
            }
        }
    }
}

private fun DiscoverSection.title() = when (this) {
    DiscoverSection.TRENDING -> KMR.strings.discover_trending
    DiscoverSection.THIS_SEASON -> KMR.strings.discover_this_season
    DiscoverSection.POPULAR -> KMR.strings.discover_popular
    DiscoverSection.UPCOMING -> KMR.strings.discover_upcoming
}
