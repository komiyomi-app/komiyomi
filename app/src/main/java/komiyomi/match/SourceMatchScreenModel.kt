package komiyomi.match

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.source.CatalogueSource
import komiyomi.catalog.CatalogDetails
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Backs the "Find in your extensions" sheet: streams ranked matches for [details] and binds the
 * one the user picks (K6 + K7).
 *
 * @param forMigration K11 "Change source": don't bind; send the picked entry to [migrationPicks] instead.
 */
class SourceMatchScreenModel(
    private val details: CatalogDetails,
    private val forMigration: Boolean = false,
    private val matcher: SourceMatcher = SourceMatcher(),
    private val binder: MatchBinder = MatchBinder(),
    private val animeSourceManager: AnimeSourceManager = Injekt.get(),
    private val mangaSourceManager: MangaSourceManager = Injekt.get(),
) : StateScreenModel<SourceMatchScreenModel.State>(State()) {

    val isAnime: Boolean = !details.isManga

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val _migrationPicks = Channel<MigrationPick>(Channel.BUFFERED)
    val migrationPicks = _migrationPicks.receiveAsFlow()

    private var searchJob: Job? = null

    /** Starts the automatic search with all title variants, unless results are already there. */
    fun startIfNeeded() {
        val s = state.value
        if (searchJob?.isActive == true || (s.started && !s.cancelled)) return
        search(s.query.takeIf { it.isNotBlank() })
    }

    fun updateQuery(query: String) {
        mutableState.update { it.copy(query = query) }
    }

    /** Searches with what the user typed, or with all title variants if it's empty. */
    fun submitQuery() {
        search(state.value.query.trim().takeIf { it.isNotEmpty() })
    }

    /** Called when the sheet closes, so we don't keep hitting extensions in the background. */
    fun stop() {
        if (searchJob?.isActive == true) {
            searchJob?.cancel()
            mutableState.update { it.copy(searching = false, cancelled = true) }
        }
    }

    private fun search(manualQuery: String?) {
        searchJob?.cancel()
        val titles = manualQuery?.let { listOf(it) } ?: SourceMatcher.titleVariants(details)
        val total = matcher.sourceCount(isAnime)
        mutableState.update {
            it.copy(
                started = true,
                cancelled = false,
                searching = true,
                doneSources = 0,
                failedSources = 0,
                totalSources = total,
                candidates = persistentListOf(),
            )
        }
        searchJob = screenModelScope.launch {
            matcher.search(isAnime, titles).collect { result ->
                mutableState.update { s ->
                    s.copy(
                        doneSources = s.doneSources + 1,
                        failedSources = s.failedSources + if (result.error != null) 1 else 0,
                        candidates = (s.candidates + result.candidates)
                            .sortedByDescending { it.score }
                            .toImmutableList(),
                    )
                }
            }
            mutableState.update { it.copy(searching = false) }
        }
    }

    fun pick(candidate: MatchCandidate) {
        if (state.value.binding) return
        stop()
        mutableState.update { it.copy(binding = true) }
        screenModelScope.launch {
            try {
                if (forMigration) {
                    val pick = if (isAnime) {
                        MigrationPick(anime = binder.localAnime(candidate))
                    } else {
                        MigrationPick(manga = binder.localManga(candidate))
                    }
                    _migrationPicks.send(pick)
                    return@launch
                }
                val result = if (isAnime) {
                    val source = requireNotNull(animeSourceManager.get(candidate.sourceId))
                    binder.bindAnime(details, candidate, source)
                } else {
                    val source = requireNotNull(mangaSourceManager.get(candidate.sourceId) as? CatalogueSource)
                    binder.bindManga(details, candidate, source)
                }
                _events.send(Event.Open(result.entryId, isAnime, result.trackerBound))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Could not add ${candidate.title}" }
                _events.send(Event.BindFailed)
            } finally {
                mutableState.update { it.copy(binding = false) }
            }
        }
    }

    @Immutable
    data class State(
        val query: String = "",
        val started: Boolean = false,
        val cancelled: Boolean = false,
        val searching: Boolean = false,
        val doneSources: Int = 0,
        val failedSources: Int = 0,
        val totalSources: Int = 0,
        val candidates: ImmutableList<MatchCandidate> = persistentListOf(),
        val binding: Boolean = false,
    ) {
        val notFound: Boolean get() = started && !searching && !cancelled && candidates.isEmpty()
    }

    /** K11: the entry the user picked to move to; exactly one of the two is set. */
    data class MigrationPick(val anime: Anime? = null, val manga: Manga? = null)

    sealed interface Event {
        data class Open(val entryId: Long, val isAnime: Boolean, val trackerBound: Boolean) : Event
        data object BindFailed : Event
    }
}
