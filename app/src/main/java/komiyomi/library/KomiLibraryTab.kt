package komiyomi.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.vectorResource
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.download.DownloadsTab
import eu.kanade.tachiyomi.ui.history.HistoriesTab
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import komiyomi.ui.KomiMediaMode
import komiyomi.ui.KomiMediaSwitch
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * When set, the upstream LibraryToolbar shows these icons instead of its own
 * (search and filter move into the ⋮ menu). Keeps the top bar at max 3 icons.
 */
val LocalKomiLibraryActions = staticCompositionLocalOf<ImmutableList<AppBar.AppBarAction>?> { null }

/** Shown after the library title (the Anime/Manga switch). */
val LocalKomiLibraryTitleExtra = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

/** Library tab: wraps the upstream anime and manga libraries with an Anime | Manga switch. */
data object KomiLibraryTab : Tab {

    /** true = manga library is shown. Follows the app-wide Anime/Manga choice. */
    val showManga: Boolean get() = KomiMediaMode.isManga.get()

    fun show(manga: Boolean) {
        KomiMediaMode.isManga.set(manga)
    }

    override val options: TabOptions
        @Composable
        get() = TabOptions(
            index = 1u,
            title = stringResource(KMR.strings.label_library),
            icon = rememberVectorPainter(Icons.Outlined.CollectionsBookmark),
        )

    override suspend fun onReselect(navigator: Navigator) {
        if (showManga) MangaLibraryTab.onReselect(navigator) else AnimeLibraryTab.onReselect(navigator)
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val showManga by KomiMediaMode.isManga.collectAsState()
        HideContinueButtonOnce()
        val (trackers, activeTracker) = rememberTrackerFilterState(showManga)
        var showTrackerSheet by remember { mutableStateOf(false) }
        val actions = persistentListOf<AppBar.AppBarAction>(
            AppBar.Action(
                title = stringResource(MR.strings.label_recent_updates),
                icon = ImageVector.vectorResource(R.drawable.ic_updates_outline_24dp),
                onClick = { navigator.push(UpdatesTab) },
            ),
        ).let { base ->
            // One "Trackers" chip instead of a row of tracker chips; filled while a tracker filter is on.
            if (trackers.isEmpty()) {
                base
            } else {
                base.add(
                    AppBar.Action(
                        title = stringResource(KMR.strings.header_trackers),
                        icon = Icons.Outlined.Sync,
                        iconTint = if (activeTracker != null) MaterialTheme.colorScheme.primary else null,
                        onClick = { showTrackerSheet = true },
                    ),
                )
            }
        }.addAll(
            listOf(
                // In the ⋮ menu to keep the top bar calm.
                AppBar.OverflowAction(
                    title = stringResource(MR.strings.label_recent_manga),
                    onClick = { navigator.push(HistoriesTab) },
                ),
                // In the ⋮ menu to keep the top bar calm.
                AppBar.OverflowAction(
                    title = stringResource(MR.strings.label_download_queue),
                    onClick = { navigator.push(DownloadsTab) },
                ),
            ),
        )
        if (showTrackerSheet) {
            TrackerFilterSheet(isManga = showManga, onDismissRequest = { showTrackerSheet = false })
        }
        val titleExtra: @Composable () -> Unit = {
            KomiMediaSwitch(
                selectedIndex = if (showManga) 1 else 0,
                labels = listOf(stringResource(KMR.strings.switch_anime), stringResource(KMR.strings.switch_manga)),
                badges = listOf(false, false),
                onSelect = { show(it == 1) },
            )
        }
        // Takes the status bar space, so the library's own top bar doesn't add it again.
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            CompositionLocalProvider(
                LocalKomiLibraryActions provides actions,
                LocalKomiLibraryTitleExtra provides titleExtra,
            ) {
                if (showManga) MangaLibraryTab.Content() else AnimeLibraryTab.Content()
            }
        }
    }
}

/** The ▶ continue button on covers is off in Komiyomi; switch it off once for existing installs. */
@Composable
private fun HideContinueButtonOnce() {
    LaunchedEffect(Unit) {
        val store = Injekt.get<PreferenceStore>()
        val done = store.getBoolean("komi_continue_button_reset", false)
        if (!done.get()) {
            Injekt.get<LibraryPreferences>().showContinueViewingButton().set(false)
            done.set(true)
        }
    }
}
