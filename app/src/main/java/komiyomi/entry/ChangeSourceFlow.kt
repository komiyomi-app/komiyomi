package komiyomi.entry

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.browse.anime.migration.anime.season.MigrateSeasonSelectScreen
import eu.kanade.tachiyomi.ui.browse.anime.migration.search.MigrateAnimeDialog
import eu.kanade.tachiyomi.ui.browse.anime.migration.search.MigrateAnimeDialogScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.migration.search.MigrateMangaDialog
import eu.kanade.tachiyomi.ui.browse.manga.migration.search.MigrateMangaDialogScreenModel
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogProvider
import komiyomi.domain.link.MediaLink
import komiyomi.domain.link.MediaLinks
import komiyomi.extensions.RepoGuideScreen
import komiyomi.match.SourceMatchScreenModel
import komiyomi.match.SourceMatchSheet
import komiyomi.merge.KomiMerger
import komiyomi.ui.KomiBottomSheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.i18n.komiyomi.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * K11 "Change source": the K6 match sheet for this entry's title, then Aniyomi's own migration dialog
 * (moves progress, categories and tracking), then the Komiyomi link is pointed at the new entry.
 */
@Composable
internal fun Screen.ChangeSourceFlow(
    entryId: Long,
    isAnime: Boolean,
    onDismiss: () -> Unit,
    /** C1 "Merge with…": the picked title is merged into this entry instead of replacing it. */
    merge: Boolean = false,
    /** Bulk change source: called after a move instead of opening the new entry. */
    onMigrated: ((newEntryId: Long) -> Unit)? = null,
    progressLabel: String? = null,
) {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val model = rememberScreenModel(tag = "komi-change-source-$entryId") { ChangeSourceScreenModel(entryId, isAnime) }
    val state by model.state.collectAsStateWithLifecycle()

    val ready = state as? ChangeSourceScreenModel.State.Ready
    if (ready == null) {
        KomiBottomSheet(onDismissRequest = onDismiss) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(48.dp),
                contentAlignment = Alignment.Center,
            ) { LoadingIndicator() }
        }
        return
    }

    val matchModel = rememberScreenModel(tag = "komi-change-source-match-$entryId") {
        SourceMatchScreenModel(ready.details, forMigration = true)
    }
    val matchState by matchModel.state.collectAsStateWithLifecycle()
    var pick by remember { mutableStateOf<SourceMatchScreenModel.MigrationPick?>(null) }

    LaunchedEffect(matchModel) {
        matchModel.startIfNeeded()
        launch {
            matchModel.events.collect { event ->
                if (event is SourceMatchScreenModel.Event.BindFailed) context.toast(KMR.strings.match_add_failed)
            }
        }
        matchModel.migrationPicks.collect { picked ->
            val newId = picked.anime?.id ?: picked.manga?.id
            if (merge && newId != null) {
                val mergedId = try {
                    KomiMerger().merge(isAnime, entryId, newId)
                } catch (e: KomiMerger.MergeException) {
                    context.toast(e.reason.message())
                    return@collect
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.ERROR, e) { "Merge failed" }
                    context.toast(context.stringResource(KMR.strings.merge_failed, e.message.orEmpty()))
                    return@collect
                }
                matchModel.stop()
                onDismiss()
                context.toast(KMR.strings.merge_done)
                navigator.replace(if (isAnime) AnimeScreen(mergedId) else MangaScreen(mergedId))
                return@collect
            }
            if (newId == entryId) context.toast(KMR.strings.change_source_same_entry) else pick = picked
        }
    }

    val picked = pick
    val oldAnime = ready.oldAnime
    val oldManga = ready.oldManga
    when {
        picked == null -> SourceMatchSheet(
            state = matchState,
            onQueryChange = matchModel::updateQuery,
            onSubmitQuery = matchModel::submitQuery,
            onPick = matchModel::pick,
            onAddExtensions = {
                matchModel.stop()
                onDismiss()
                navigator.push(RepoGuideScreen(isManga = !isAnime, backToLabel = ready.details.title))
            },
            onDismissRequest = {
                matchModel.stop()
                onDismiss()
            },
            progressLabel = progressLabel?.let { "$it · ${ready.details.title}" },
        )
        picked.anime != null && oldAnime != null -> {
            val newAnime = picked.anime
            MigrateAnimeDialog(
                oldAnime = oldAnime,
                newAnime = newAnime,
                screenModel = rememberScreenModel(tag = "komi-migrate-anime-$entryId") {
                    MigrateAnimeDialogScreenModel()
                },
                onDismissRequest = { pick = null },
                onClickTitle = { navigator.push(AnimeScreen(newAnime.id, true)) },
                onClickSeasons = { navigator.push(MigrateSeasonSelectScreen(oldAnime, newAnime)) },
                onPopScreen = {
                    model.saveLink(newEntryId = newAnime.id, newSourceId = newAnime.source)
                    if (onMigrated != null) {
                        matchModel.stop()
                        onMigrated(newAnime.id)
                    } else {
                        onDismiss()
                        navigator.replace(AnimeScreen(newAnime.id))
                    }
                },
            )
        }
        picked.manga != null && oldManga != null -> {
            val newManga = picked.manga
            MigrateMangaDialog(
                oldManga = oldManga,
                newManga = newManga,
                screenModel = rememberScreenModel(tag = "komi-migrate-manga-$entryId") {
                    MigrateMangaDialogScreenModel()
                },
                onDismissRequest = { pick = null },
                onClickTitle = { navigator.push(MangaScreen(newManga.id, true)) },
                onPopScreen = {
                    model.saveLink(newEntryId = newManga.id, newSourceId = newManga.source)
                    if (onMigrated != null) {
                        matchModel.stop()
                        onMigrated(newManga.id)
                    } else {
                        onDismiss()
                        navigator.replace(MangaScreen(newManga.id))
                    }
                },
            )
        }
        // Type mismatch can't really happen; go back to the sheet.
        else -> LaunchedEffect(picked) { pick = null }
    }
}

private fun KomiMerger.Reason.message() = when (this) {
    KomiMerger.Reason.SAME_ENTRY -> KMR.strings.merge_same_entry
    KomiMerger.Reason.ALREADY_MERGED -> KMR.strings.merge_already_merged
    KomiMerger.Reason.MERGED_INTO_MERGED -> KMR.strings.merge_into_merged
    KomiMerger.Reason.NOT_FOUND -> KMR.strings.match_add_failed
}

internal class ChangeSourceScreenModel(
    private val entryId: Long,
    private val isAnime: Boolean,
    private val provider: CatalogProvider = CatalogProvider.default,
    private val resolver: EntryAnilistResolver = EntryAnilistResolver(),
    private val trackerManager: TrackerManager = Injekt.get(),
    private val mediaLinks: MediaLinks = Injekt.get(),
    private val getAnime: GetAnime = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
) : StateScreenModel<ChangeSourceScreenModel.State>(State.Loading) {

    init {
        screenModelScope.launch { load() }
    }

    private suspend fun load() {
        val oldAnime = if (isAnime) getAnime.await(entryId) else null
        val oldManga = if (isAnime) null else getManga.await(entryId)
        val title = oldAnime?.title ?: oldManga?.title.orEmpty()

        val anilistId = try {
            resolver.resolve(isAnime, entryId, title)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not find $title on AniList" }
            null
        }
        val details = anilistId?.let {
            try {
                provider.details(it)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Could not load AniList title $it" }
                null
            }
        }
        // Offline / not on AniList: still search extensions with the local title.
        mutableState.value = State.Ready(
            details = details ?: localDetails(title),
            anilistId = details?.id,
            oldAnime = oldAnime,
            oldManga = oldManga,
        )
    }

    private fun localDetails(title: String) = CatalogDetails(
        id = -1L,
        isManga = !isAnime,
        title = title,
        titleEnglish = null,
        titleNative = null,
        coverUrl = null,
        bannerUrl = null,
        format = null,
        status = null,
        season = null,
        year = null,
        count = null,
        genres = emptyList(),
        score = null,
        description = null,
        studios = emptyList(),
        relations = emptyList(),
        url = "",
    )

    /**
     * Points the AniList link at the new entry, once Aniyomi's migration has added it to the library.
     * Runs outside [screenModelScope] because the title screen is replaced right after.
     */
    fun saveLink(newEntryId: Long, newSourceId: Long) {
        val anilistId = (state.value as? State.Ready)?.anilistId ?: return
        launchIO {
            val migrated = if (isAnime) {
                getAnime.await(newEntryId)?.favorite == true
            } else {
                getManga.await(newEntryId)?.favorite == true
            }
            if (!migrated) return@launchIO
            mediaLinks.save(isAnime, MediaLink(trackerManager.aniList.id, anilistId, newEntryId, newSourceId))
        }
    }

    sealed interface State {
        data object Loading : State
        data class Ready(
            val details: CatalogDetails,
            /** Null when the title wasn't found on AniList: no link is saved then. */
            val anilistId: Long?,
            val oldAnime: Anime?,
            val oldManga: Manga?,
        ) : State
    }
}
