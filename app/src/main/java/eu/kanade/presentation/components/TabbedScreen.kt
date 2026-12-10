package eu.kanade.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.icerock.moko.resources.StringResource
import komiyomi.ui.KomiMediaMode
import komiyomi.ui.KomiMediaSwitch
import komiyomi.ui.KomiPillTabs
import komiyomi.ui.KomiTabbedHeader
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.TabText
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Composable
fun TabbedScreen(
    titleRes: StringResource?,
    tabs: ImmutableList<TabContent>,
    modifier: Modifier = Modifier,
    state: PagerState = rememberPagerState { tabs.size },
    mangaSearchQuery: String? = null,
    onChangeMangaSearchQuery: (String?) -> Unit = {},
    scrollable: Boolean = false,
    animeSearchQuery: String? = null,
    onChangeAnimeSearchQuery: (String?) -> Unit = {},
    // KOMI: tabs come in anime/manga pairs (Browse); one pill per pair + the Anime/Manga switch
    pairedSections: ImmutableList<StringResource>? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // KOMI: two tabs (Anime + Manga) with a title → compact switch in the top bar
    val useMediaSwitch = titleRes != null && !scrollable && tabs.size == 2
    if (useMediaSwitch) {
        // KOMI --> follow the app-wide Anime/Manga choice (page 0 = anime, 1 = manga)
        val globalIsManga by KomiMediaMode.isManga.collectAsState()
        LaunchedEffect(globalIsManga) {
            val page = if (globalIsManga) 1 else 0
            if (state.currentPage != page) state.scrollToPage(page)
        }
        LaunchedEffect(state) {
            snapshotFlow { state.settledPage }.collect { KomiMediaMode.isManga.set(it == 1) }
        }
        // KOMI <--
    }
    // KOMI --> paired mode: page = section * 2 + (manga ? 1 : 0)
    val paired = titleRes != null && pairedSections != null && tabs.size == pairedSections.size * 2
    if (paired) {
        val globalIsManga by KomiMediaMode.isManga.collectAsState()
        LaunchedEffect(globalIsManga) {
            val page = state.currentPage / 2 * 2 + if (globalIsManga) 1 else 0
            if (state.currentPage != page) state.scrollToPage(page)
        }
        LaunchedEffect(state) {
            snapshotFlow { state.settledPage }.collect { KomiMediaMode.isManga.set(it % 2 == 1) }
        }
    }
    // KOMI <--

    Scaffold(
        topBar = {
            if (titleRes != null) {
                val tab = tabs[state.currentPage]
                val searchEnabled = tab.searchEnabled

                val actualQuery = when (state.currentPage % 2) {
                    1 -> mangaSearchQuery // History and Browse
                    else -> animeSearchQuery
                }

                val actualOnChange = when (state.currentPage % 2) {
                    1 -> onChangeMangaSearchQuery // History and Browse
                    else -> onChangeAnimeSearchQuery
                }

                // KOMI --> title + Anime/Manga switch + ⋮, then labeled action chips
                if ((useMediaSwitch || paired) && actualQuery == null) {
                    // In paired mode the switch picks between the two tabs of the current section.
                    val pairStart = if (paired) state.currentPage / 2 * 2 else 0
                    val pair = if (paired) tabs.subList(pairStart, pairStart + 2) else tabs
                    KomiTabbedHeader(
                        title = stringResource(titleRes),
                        navigateUp = tab.navigateUp,
                        switch = {
                            KomiMediaSwitch(
                                selectedIndex = state.currentPage - pairStart,
                                labels = pair.map { stringResource(it.titleRes) },
                                badges = pair.map { (it.badgeNumber ?: 0) > 0 },
                                onSelect = { scope.launch { state.animateScrollToPage(pairStart + it) } },
                            )
                        },
                        // Search first, as a labeled chip like the other actions.
                        actions = (
                            if (searchEnabled) {
                                persistentListOf(
                                    AppBar.Action(
                                        title = stringResource(MR.strings.action_search),
                                        icon = Icons.Outlined.Search,
                                        onClick = { actualOnChange("") },
                                    ),
                                ) +
                                    tab.actions
                            } else {
                                tab.actions
                            }
                            ).toImmutableList(),
                    )
                } else { // KOMI <--
                    SearchToolbar(
                        titleContent = {
                            AppBarTitle(
                                stringResource(titleRes),
                                modifier = modifier,
                                null,
                                tab.numberTitle,
                            )
                        },
                        searchEnabled = searchEnabled,
                        searchQuery = if (searchEnabled) actualQuery else null,
                        onChangeSearchQuery = actualOnChange,
                        actions = { AppBarActions(tab.actions) },
                        navigateUp = tab.navigateUp,
                    )
                } // KOMI
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        Column(
            modifier = Modifier.padding(
                top = contentPadding.calculateTopPadding(),
                start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
            ),
        ) {
            // KOMI --> paired mode: one pill per section (Sources / Extensions / Migrate)
            if (paired && pairedSections != null) {
                KomiPillTabs(
                    titles = pairedSections.map { stringResource(it) },
                    selectedIndex = state.currentPage / 2,
                    onSelect = { scope.launch { state.scrollToPage(it * 2 + state.currentPage % 2) } },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }
            // KOMI <--
            if (!useMediaSwitch && !paired) { // KOMI
                FlexibleTabRow(
                    scrollable = scrollable,
                    selectedTabIndex = state.currentPage,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Tab(
                            selected = state.currentPage == index,
                            onClick = { scope.launch { state.animateScrollToPage(index) } },
                            text = {
                                TabText(
                                    text = stringResource(tab.titleRes),
                                    badgeCount = tab.badgeNumber,
                                )
                            },
                            unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } // KOMI

            HorizontalPager(
                modifier = Modifier.fillMaxSize(),
                state = state,
                userScrollEnabled = !paired, // KOMI: pills and switch pick the page
                verticalAlignment = Alignment.Top,
            ) { page ->
                tabs[page].content(
                    PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                    snackbarHostState,
                )
            }
        }
    }
}

data class TabContent(
    val titleRes: StringResource,
    val badgeNumber: Int? = null,
    val searchEnabled: Boolean = false,
    val actions: ImmutableList<AppBar.AppBarAction> = persistentListOf(),
    val content: @Composable (contentPadding: PaddingValues, snackbarHostState: SnackbarHostState) -> Unit,
    val numberTitle: Int = 0,
    val cancelAction: () -> Unit = {},
    val navigateUp: (() -> Unit)? = null,
)

@Composable
private fun FlexibleTabRow(
    scrollable: Boolean,
    selectedTabIndex: Int,
    block: @Composable () -> Unit,
) {
    return if (scrollable) {
        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 13.dp,
            modifier = Modifier.zIndex(1f),
        ) {
            block()
        }
    } else {
        PrimaryTabRow(
            selectedTabIndex = selectedTabIndex,
            modifier = Modifier.zIndex(1f),
        ) {
            block()
        }
    }
}
