package komiyomi.extensions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.browse.anime.extension.AnimeExtensionsScreenModel
import eu.kanade.tachiyomi.ui.browse.anime.extension.animeExtensionsTab
import eu.kanade.tachiyomi.ui.browse.manga.extension.MangaExtensionsScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.extension.mangaExtensionsTab
import komiyomi.ui.MarkAppReady
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Extensions tab: the upstream anime/manga extension lists behind an Anime | Manga switch.
 * Top bar: search, Repositories, How-to guide (3 icons). Sources/migration stay reachable
 * via ⋮ → Browse sources.
 */
data object ExtensionsTab : Tab {

    private val switchChannel = Channel<Boolean>(1, BufferOverflow.DROP_OLDEST)

    /** Switch to the anime (false) or manga (true) list, e.g. from a shortcut. */
    fun show(manga: Boolean) {
        switchChannel.trySend(manga)
    }

    override val options: TabOptions
        @Composable
        get() = TabOptions(
            index = 3u,
            title = stringResource(KMR.strings.label_extensions),
            icon = rememberVectorPainter(Icons.Outlined.Extension),
        )

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow

        val mangaModel = rememberScreenModel { MangaExtensionsScreenModel() }
        val mangaState by mangaModel.state.collectAsStateWithLifecycle()
        val animeModel = rememberScreenModel { AnimeExtensionsScreenModel() }
        val animeState by animeModel.state.collectAsStateWithLifecycle()

        @Composable
        fun komiActions(isManga: Boolean) = persistentListOf(
            // C2: repos are the cards at the top of the list (tap + to add, long-press to manage)
            // In the ⋮ menu to keep the top bar calm.
            AppBar.OverflowAction(
                title = stringResource(KMR.strings.repo_guide_title),
                onClick = { navigator.push(RepoGuideScreen(isManga = isManga)) },
            ),
            AppBar.OverflowAction(
                title = stringResource(KMR.strings.action_browse_sources),
                onClick = { navigator.push(BrowseTab) },
            ),
        )

        val anime = animeExtensionsTab(animeModel)
        val manga = mangaExtensionsTab(mangaModel)
        // Page 0 = anime, page 1 = manga (TabbedScreen routes search queries by page parity).
        val tabs = persistentListOf(
            anime.copy(
                titleRes = KMR.strings.switch_anime,
                actions = (komiActions(isManga = false) + anime.actions).toImmutableList(),
            ),
            manga.copy(
                titleRes = KMR.strings.switch_manga,
                actions = (komiActions(isManga = true) + manga.actions).toImmutableList(),
            ),
        )
        val pagerState = rememberPagerState { tabs.size }

        Box(Modifier.fillMaxSize()) {
            TabbedScreen(
                titleRes = KMR.strings.label_extensions,
                tabs = tabs,
                state = pagerState,
                mangaSearchQuery = mangaState.searchQuery,
                onChangeMangaSearchQuery = mangaModel::search,
                animeSearchQuery = animeState.searchQuery,
                onChangeAnimeSearchQuery = animeModel::search,
            )
            // K8: "Back to <title>" once an extension was installed for it.
            BackToTitleBanner(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }

        LaunchedEffect(Unit) {
            switchChannel.receiveAsFlow().collectLatest { pagerState.scrollToPage(if (it) 1 else 0) }
        }
        MarkAppReady()
    }
}
