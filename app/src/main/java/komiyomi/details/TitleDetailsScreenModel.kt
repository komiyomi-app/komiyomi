package komiyomi.details

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogError
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.CatalogUserEntry
import komiyomi.catalog.toCatalogError
import komiyomi.match.MatchBinder
import komiyomi.match.SourceMatcher
import komiyomi.recs.ExtraRecommendations
import komiyomi.recs.KomiRecsPreferences
import komiyomi.trackeronly.TrackerOnlyEntries
import komiyomi.trackeronly.TrackerTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/** Loads one title from the tracker catalog, plus the user's own list entry if logged in. */
class TitleDetailsScreenModel(
    private val id: Long,
    // K14: MyAnimeList needs the type (its anime and manga IDs overlap) and its own provider.
    private val isAnime: Boolean = true,
    private val trackerId: Long = TrackerManager.ANILIST,
    private val provider: CatalogProvider = CatalogProvider.forTracker(trackerId),
    private val matcher: SourceMatcher = SourceMatcher(),
    private val recsPreferences: KomiRecsPreferences = KomiRecsPreferences(),
) : StateScreenModel<TitleDetailsScreenModel.State>(State.Loading) {

    private var loadJob: Job? = null

    // Must be above init: a cached title loads right away, before later fields are set up
    private val binder by lazy { MatchBinder() }

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        mutableState.value = State.Loading
        loadJob = screenModelScope.launch {
            mutableState.value = try {
                State.Success(provider.details(id, isManga = !isAnime))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Failed to load title $id" }
                State.Error(e.toCatalogError())
            }
            // The extras don't depend on each other: load them side by side.
            if (state.value is State.Success) {
                launch { loadUserEntry() }
                launch { loadRecommendations() }
                launch { refreshInLibrary() }
            }
        }
    }

    /** True when the user is logged in to the tracker, so the list entry can be edited here. */
    val canEditUserEntry: Boolean get() = provider.canEditUserEntry

    /** Saves the list entry on the tracker and shows the saved values. False when it failed. */
    suspend fun saveUserEntry(entry: CatalogUserEntry): Boolean {
        val saved = try {
            // Offline: queued and sent later; show the new values now
            when (val r = komiyomi.tracking.KomiPendingEdits.save(trackerId, id, isManga = !isAnime, entry = entry)) {
                is komiyomi.tracking.KomiPendingEdits.Outcome.Saved -> r.entry
                komiyomi.tracking.KomiPendingEdits.Outcome.Queued -> entry
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to save list entry for $id" }
            return false
        }
        mutableState.update { if (it is State.Success) it.copy(userEntry = saved) else it }
        return true
    }

    // Optional extra: if it fails (e.g. expired login) the section just stays hidden.
    private suspend fun loadUserEntry() {
        val entry = try {
            provider.userEntry(id, isManga = !isAnime)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to load list entry for $id" }
            null
        } ?: return
        mutableState.update { if (it is State.Success) it.copy(userEntry = entry) else it }
    }

    // K15 "More like this": optional too, the row stays hidden on failure.
    private suspend fun loadRecommendations() {
        val recommendations = try {
            provider.recommendations(id, isManga = !isAnime).map { it.media }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to load recommendations for $id" }
            emptyList()
        }
        mutableState.update {
            if (it is State.Success) it.copy(recommendations = recommendations, recommendationsLoaded = true) else it
        }
        loadExtraRecommendations()
    }

    // C10: optional MyAnimeList / MangaUpdates picks, appended after AniList's without duplicates.
    private suspend fun loadExtraRecommendations() {
        if (!recsPreferences.extraSources().get()) return
        // K14: the extra sources return AniList titles; MyAnimeList's own list is already shown.
        if (trackerId != TrackerManager.ANILIST) return
        val details = (state.value as? State.Success)?.details ?: return
        val extra = ExtraRecommendations().load(details)
        if (extra.isEmpty()) return
        mutableState.update { state ->
            if (state !is State.Success) return@update state
            val merged = (state.recommendations + extra).distinctBy { it.id }.take(MAX_RECOMMENDATIONS)
            state.copy(recommendations = merged)
        }
    }

    private suspend fun refreshInLibrary() {
        val details = (state.value as? State.Success)?.details ?: return
        val inLibrary = binder.isInLibrary(!details.isManga, details.id, details.trackerId)
        mutableState.update { if (it is State.Success) it.copy(inLibrary = inLibrary) else it }
    }

    /**
     * K12: "Add to library" without picking a source. Creates a tracker-only entry and binds
     * AniList if logged in. Returns false if the tracker couldn't be bound.
     */

    /** "In library" button: removes (or with [inLibrary] = true, puts back) the linked entry. */
    suspend fun setInLibrary(details: CatalogDetails, inLibrary: Boolean) {
        if (binder.setInLibrary(!details.isManga, details.id, details.trackerId, inLibrary)) {
            mutableState.update { if (it is State.Success) it.copy(inLibrary = inLibrary) else it }
        }
    }

    suspend fun addToLibrary(details: CatalogDetails): Boolean {
        // Removed earlier but still linked: put the same entry back (keeps its source and progress)
        val linked = binder.linkedEntryId(
            !details.isManga,
            details.id,
            includeTrackerOnly = true,
            trackerId = details.trackerId,
        )
        if (linked != null) {
            setInLibrary(details, true)
            return true
        }
        val entryId = TrackerOnlyEntries().add(TrackerTitle.from(details))
        val bound = if (details.isManga) {
            binder.bindMangaTracker(details, entryId)
        } else {
            binder.bindAnimeTracker(details, entryId)
        }
        mutableState.update { if (it is State.Success) it.copy(inLibrary = true) else it }
        return bound
    }

    /**
     * What the Watch/Read button should do (K6): open the linked entry, send the user to add
     * extensions, or show the match sheet.
     */
    suspend fun primaryAction(details: CatalogDetails): PrimaryAction {
        val isAnime = !details.isManga
        binder.linkedEntryId(isAnime, details.id, trackerId = details.trackerId)?.let {
            return PrimaryAction.OpenEntry(it, isAnime)
        }
        if (matcher.sourceCount(isAnime) == 0) return PrimaryAction.NoExtensions(isAnime)
        return PrimaryAction.ShowMatches
    }

    sealed interface PrimaryAction {
        data class OpenEntry(val entryId: Long, val isAnime: Boolean) : PrimaryAction
        data class NoExtensions(val isAnime: Boolean) : PrimaryAction
        data object ShowMatches : PrimaryAction
    }

    companion object {
        private const val MAX_RECOMMENDATIONS = 40
    }

    sealed interface State {
        data object Loading : State
        data class Error(val error: CatalogError) : State
        data class Success(
            val details: CatalogDetails,
            val userEntry: CatalogUserEntry? = null,
            val recommendations: List<CatalogMedia> = emptyList(),
            val recommendationsLoaded: Boolean = false,
            val inLibrary: Boolean = false,
        ) : State
    }
}
