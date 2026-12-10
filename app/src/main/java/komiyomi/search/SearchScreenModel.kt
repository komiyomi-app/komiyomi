package komiyomi.search

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import komiyomi.catalog.CatalogError
import komiyomi.catalog.CatalogFilter
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.KomiCatalogPreferences
import komiyomi.catalog.komiWithoutLibrary
import komiyomi.catalog.toCatalogError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SearchScreenModel(
    // K14: null = the provider picked in Settings → Advanced (read on every search).
    private val providerOverride: CatalogProvider? = null,
) : StateScreenModel<SearchScreenModel.State>(State()) {

    private val provider: CatalogProvider get() = providerOverride ?: CatalogProvider.selected()

    private var searchJob: Job? = null

    // Recent searches (newest first), saved on keyboard Search or when a result is opened
    private val recentPref = KomiCatalogPreferences().recentSearches()
    private val bothPref = KomiCatalogPreferences().searchBoth()

    init {
        mutableState.update { it.copy(both = bothPref.get()) }
        screenModelScope.launch {
            recentPref.changes().collect { saved ->
                mutableState.update { it.copy(recent = saved.split('\n').filter(String::isNotBlank)) }
            }
        }
    }

    fun saveRecent() {
        val query = state.value.query.trim()
        if (query.length < MIN_QUERY_LENGTH) return
        val list = listOf(query) + state.value.recent.filterNot { it.equals(query, ignoreCase = true) }
        recentPref.set(list.take(MAX_RECENT).joinToString("\n"))
    }

    fun removeRecent(query: String) {
        recentPref.set(state.value.recent.filterNot { it == query }.joinToString("\n"))
    }

    fun clearRecent() = recentPref.set("")

    /** Tap a recent search: fill the box and search right away. */
    fun useRecent(query: String) {
        mutableState.update { it.copy(query = query) }
        search(debounce = false)
        saveRecent()
    }

    fun setQuery(query: String) {
        mutableState.update { it.copy(query = query) }
        search(debounce = true)
    }

    /** Filters (genres, tags, year…): with any set, search runs even with an empty search box. */
    fun setFilter(filter: CatalogFilter) {
        mutableState.update { it.copy(filter = filter) }
        search(debounce = false)
    }

    /** Search anime and manga together (text search only; filters stay per type). */
    fun setBoth(both: Boolean) {
        bothPref.set(both)
        mutableState.update { it.copy(both = both) }
        search(debounce = false)
    }

    fun setManga(isManga: Boolean) {
        if (isManga == state.value.isManga) return
        // Formats differ between anime and manga, so filters start over
        mutableState.update { it.copy(isManga = isManga, filter = CatalogFilter()) }
        search(debounce = false)
    }

    /** Runs the search. With [debounce], waits a bit so we don't call AniList on every key press. */
    fun search(debounce: Boolean = false) {
        val (query, isManga) = state.value.let { it.query.trim() to it.isManga }
        val filter = state.value.filter
        searchJob?.cancel()
        if (filter.isEmpty && query.length < MIN_QUERY_LENGTH) {
            mutableState.update { it.copy(content = Content.Idle) }
            return
        }
        searchJob = screenModelScope.launch {
            if (debounce) delay(DEBOUNCE_MS)
            mutableState.update { it.copy(content = Content.Loading) }
            val content = try {
                if (filter.isEmpty && state.value.both) {
                    // Both at once, then mixed: anime 1, manga 1, anime 2, …
                    coroutineScope {
                        val anime = async { provider.search(query, false) }
                        val manga = async { provider.search(query, true) }
                        Content.Results(interleave(anime.await(), manga.await()))
                    }
                } else if (filter.isEmpty) {
                    Content.Results(provider.search(query, isManga))
                } else {
                    // Filters use AniList's public catalog (MyAnimeList can't filter like this)
                    val items = CatalogProvider.default.browse(filter, isManga, query.ifEmpty { null })
                    Content.Results(if (filter.hideInLibrary) items.komiWithoutLibrary(isManga) else items)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Content.Error(e.toCatalogError())
            }
            mutableState.update { it.copy(content = content) }
        }
    }

    data class State(
        val query: String = "",
        val isManga: Boolean = false,
        val filter: CatalogFilter = CatalogFilter(),
        val content: Content = Content.Idle,
        val recent: List<String> = emptyList(),
        val both: Boolean = false,
    )

    sealed interface Content {
        data object Idle : Content
        data object Loading : Content
        data class Error(val error: CatalogError) : Content
        data class Results(val items: List<CatalogMedia>) : Content
    }

    private fun interleave(a: List<CatalogMedia>, b: List<CatalogMedia>): List<CatalogMedia> =
        (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }

    private companion object {
        const val MIN_QUERY_LENGTH = 2
        const val DEBOUNCE_MS = 600L
        const val MAX_RECENT = 8
    }
}
