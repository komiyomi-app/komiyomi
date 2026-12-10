package komiyomi.trackeronly

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogError
import komiyomi.catalog.CatalogErrorScreen
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.toCatalogError
import komiyomi.extensions.RepoGuideScreen
import komiyomi.match.SourceMatchScreenModel
import komiyomi.match.SourceMatchSheet
import komiyomi.match.SourceMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen

/**
 * K12: "Find source" button shown over the title screen of a tracker-only entry.
 * A [Popup] so it can sit on top of the upstream title screen without changing its layout.
 */
@Composable
fun FindSourceButton(onClick: () -> Unit) {
    Popup(alignment = Alignment.BottomEnd) {
        ExtendedFloatingActionButton(
            text = { Text(stringResource(KMR.strings.tracker_only_find_source)) },
            icon = { Icon(Icons.Outlined.TravelExplore, contentDescription = null) },
            onClick = onClick,
            modifier = Modifier.padding(end = 16.dp, bottom = 32.dp),
        )
    }
}

/**
 * K12: runs the K6 match sheet for a tracker-only entry. Picking a match migrates the entry onto
 * that source (see MatchBinder), then opens the migrated entry in place of the old one.
 *
 * @param remoteId the tracker id, stored as the tracker-only entry's url (see [TrackerTitle.url]).
 * @param trackerId which tracker [remoteId] belongs to (K14: AniList or MyAnimeList).
 */
class FindSourceScreen(
    private val remoteId: Long,
    private val isAnime: Boolean,
    private val trackerId: Long = TrackerManager.ANILIST,
) : Screen {

    companion object {
        /** From a tracker-only entry's url. */
        fun fromUrl(url: String, isAnime: Boolean): FindSourceScreen {
            val (trackerId, remoteId) = TrackerTitle.parseUrl(url)
            return FindSourceScreen(remoteId, isAnime, trackerId)
        }
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val screenModel = rememberScreenModel { FindSourceScreenModel(remoteId, isAnime, trackerId) }
        val state by screenModel.state.collectAsStateWithLifecycle()

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.tracker_only_find_source),
                    navigateUp = navigator::pop,
                )
            },
        ) { contentPadding ->
            when (val s = state) {
                is FindSourceScreenModel.State.Error -> CatalogErrorScreen(
                    error = s.error,
                    onRetry = screenModel::load,
                    modifier = Modifier.padding(contentPadding),
                )
                else -> LoadingScreen(Modifier.padding(contentPadding))
            }
        }

        val details = (state as? FindSourceScreenModel.State.Ready)?.details ?: return
        if (SourceMatcher().sourceCount(isAnime) == 0) {
            LaunchedEffect(Unit) {
                navigator.replace(RepoGuideScreen(isManga = details.isManga, backToLabel = details.title))
            }
            return
        }
        val matchModel = rememberScreenModel(tag = "match") { SourceMatchScreenModel(details) }
        val matchState by matchModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(matchModel) {
            matchModel.startIfNeeded()
            matchModel.events.collect { event ->
                when (event) {
                    is SourceMatchScreenModel.Event.Open -> {
                        if (!event.trackerBound) context.toast(KMR.strings.match_tracker_failed)
                        // Leave this screen, then swap the old tracker-only title screen for the new entry.
                        navigator.pop()
                        navigator.replace(
                            if (event.isAnime) AnimeScreen(event.entryId) else MangaScreen(event.entryId),
                        )
                    }
                    SourceMatchScreenModel.Event.BindFailed -> context.toast(KMR.strings.match_add_failed)
                }
            }
        }
        SourceMatchSheet(
            state = matchState,
            onQueryChange = matchModel::updateQuery,
            onSubmitQuery = matchModel::submitQuery,
            onPick = matchModel::pick,
            onAddExtensions = {
                matchModel.stop()
                navigator.replace(RepoGuideScreen(isManga = details.isManga, backToLabel = details.title))
            },
            onDismissRequest = {
                matchModel.stop()
                navigator.pop()
            },
        )
    }
}

private class FindSourceScreenModel(
    private val remoteId: Long,
    private val isAnime: Boolean,
    private val trackerId: Long,
    private val provider: CatalogProvider = CatalogProvider.forTracker(trackerId),
) : StateScreenModel<FindSourceScreenModel.State>(State.Loading) {

    init {
        load()
    }

    fun load() {
        mutableState.value = State.Loading
        screenModelScope.launch {
            mutableState.value = try {
                State.Ready(provider.details(remoteId, isManga = !isAnime))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                State.Error(e.toCatalogError())
            }
        }
    }

    sealed interface State {
        data object Loading : State
        data class Ready(val details: CatalogDetails) : State
        data class Error(val error: CatalogError) : State
    }
}
