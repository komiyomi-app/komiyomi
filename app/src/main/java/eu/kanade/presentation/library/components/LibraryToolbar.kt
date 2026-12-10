package eu.kanade.presentation.library.components

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.SearchToolbar
import komiyomi.library.LocalKomiLibraryActions
import komiyomi.library.LocalKomiLibraryTitleExtra
import komiyomi.ui.KomiTabbedHeader
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.Pill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active

@Composable
fun LibraryToolbar(
    hasActiveFilters: Boolean,
    selectedCount: Int,
    title: LibraryToolbarTitle,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomEntry: () -> Unit,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    navigateUp: (() -> Unit)? = null,
    // KOMI --> C26: ⋮ → Clean titles while selecting
    onClickCleanTitles: (() -> Unit)? = null,
    onClickChangeSource: (() -> Unit)? = null, // bulk Change source
    onClickReorder: (() -> Unit)? = null, // C19: ⋮ → Reorder titles
    onClickMigrate: (() -> Unit)? = null, // ⋮ → Migrate
    onClickSyncFromTracker: (() -> Unit)? = null, // ⋮ → Sync from tracker
    onClickStats: (() -> Unit)? = null, // ⋮ → Stats
    // KOMI <--
) = when {
    selectedCount > 0 -> LibrarySelectionToolbar(
        selectedCount = selectedCount,
        onClickUnselectAll = onClickUnselectAll,
        onClickSelectAll = onClickSelectAll,
        onClickInvertSelection = onClickInvertSelection,
        onClickCleanTitles = onClickCleanTitles, // KOMI
        onClickChangeSource = onClickChangeSource, // KOMI
    )
    else -> LibraryRegularToolbar(
        title = title,
        hasFilters = hasActiveFilters,
        searchQuery = searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        onClickFilter = onClickFilter,
        onClickRefresh = onClickRefresh,
        onClickGlobalUpdate = onClickGlobalUpdate,
        onClickOpenRandomEntry = onClickOpenRandomEntry,
        scrollBehavior = scrollBehavior,
        navigateUp = navigateUp,
        onClickReorder = onClickReorder, // KOMI
        onClickMigrate = onClickMigrate, // KOMI
        onClickSyncFromTracker = onClickSyncFromTracker, // KOMI
        onClickStats = onClickStats, // KOMI
    )
}

@Composable
private fun LibraryRegularToolbar(
    title: LibraryToolbarTitle,
    hasFilters: Boolean,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomEntry: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    navigateUp: (() -> Unit)?,
    onClickReorder: (() -> Unit)? = null, // KOMI
    onClickMigrate: (() -> Unit)? = null, // KOMI
    onClickSyncFromTracker: (() -> Unit)? = null, // KOMI
    onClickStats: (() -> Unit)? = null, // KOMI
) {
    val pillAlpha = if (isSystemInDarkTheme()) 0.12f else 0.08f
    // KOMI --> inside the Komiyomi Library tab: shared header with labeled chips (Search, Filter, Updates, Trackers)
    val komiActions = LocalKomiLibraryActions.current
    if (komiActions != null && searchQuery == null) {
        // Shared Komiyomi header: title + Anime/Manga switch + ⋮, then labeled chips.
        KomiTabbedHeader(
            title = title.text,
            navigateUp = navigateUp,
            switch = LocalKomiLibraryTitleExtra.current,
            actions = (
                persistentListOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_search),
                        icon = Icons.Outlined.Search,
                        onClick = { onSearchQueryChange("") },
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_filter),
                        icon = Icons.Outlined.FilterList,
                        iconTint = if (hasFilters) MaterialTheme.colorScheme.active else null,
                        onClick = onClickFilter,
                    ),
                ) +
                    komiActions +
                    persistentListOf(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_update_library),
                            onClick = onClickGlobalUpdate,
                        ),
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_update_category),
                            onClick = onClickRefresh,
                        ),
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_open_random_manga),
                            onClick = onClickOpenRandomEntry,
                        ),
                    ) +
                    listOfNotNull( // C19
                        onClickReorder?.let {
                            AppBar.OverflowAction(title = stringResource(KMR.strings.library_reorder), onClick = it)
                        },
                        onClickMigrate?.let {
                            AppBar.OverflowAction(title = stringResource(MR.strings.label_migration), onClick = it)
                        },
                        onClickSyncFromTracker?.let {
                            AppBar.OverflowAction(title = stringResource(KMR.strings.tracker_pull), onClick = it)
                        },
                        onClickStats?.let {
                            AppBar.OverflowAction(title = stringResource(KMR.strings.stats_title), onClick = it)
                        },
                    )
                ).toImmutableList(),
            statusBarPadding = false, // KomiLibraryTab already takes the status bar space
        )
        return
    }
    // KOMI <--
    SearchToolbar(
        titleContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title.text,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, false),
                    overflow = TextOverflow.Ellipsis,
                )
                if (title.numberOfEntries != null) {
                    Pill(
                        text = "${title.numberOfEntries}",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = pillAlpha),
                        fontSize = 14.sp,
                    )
                }
                // KOMI: Anime/Manga switch next to the title (Komiyomi Library tab)
                LocalKomiLibraryTitleExtra.current?.invoke()
            }
        },
        searchQuery = searchQuery,
        onChangeSearchQuery = onSearchQueryChange,
        // KOMI -->
        searchEnabled = komiActions == null,
        // KOMI <--
        actions = {
            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            AppBarActions(
                persistentListOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_filter),
                        icon = Icons.Outlined.FilterList,
                        iconTint = filterTint,
                        onClick = onClickFilter,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_update_library),
                        onClick = onClickGlobalUpdate,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_update_category),
                        onClick = onClickRefresh,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_open_random_manga),
                        onClick = onClickOpenRandomEntry,
                    ),
                ),
            )
        },
        scrollBehavior = scrollBehavior,
        navigateUp = navigateUp,
    )
}

@Composable
private fun LibrarySelectionToolbar(
    selectedCount: Int,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
    onClickCleanTitles: (() -> Unit)? = null, // KOMI
    onClickChangeSource: (() -> Unit)? = null, // KOMI
) {
    AppBar(
        titleContent = { Text(text = "$selectedCount") },
        actions = {
            AppBarActions(
                persistentListOf<AppBar.AppBarAction>(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_all),
                        icon = Icons.Outlined.SelectAll,
                        onClick = onClickSelectAll,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_inverse),
                        icon = Icons.Outlined.FlipToBack,
                        onClick = onClickInvertSelection,
                    ),
                ).let { actions ->
                    // KOMI --> C26
                    var list = actions
                    if (onClickChangeSource != null) {
                        list = list.add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.entry_change_source),
                                onClick = onClickChangeSource,
                            ),
                        )
                    }
                    if (onClickCleanTitles != null) {
                        list = list.add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.library_clean_titles),
                                onClick = onClickCleanTitles,
                            ),
                        )
                    }
                    list
                    // KOMI <--
                },
            )
        },
        isActionMode = true,
        onCancelActionMode = onClickUnselectAll,
    )
}

@Immutable
data class LibraryToolbarTitle(
    val text: String,
    val numberOfEntries: Int? = null,
)
