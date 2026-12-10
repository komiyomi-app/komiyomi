package komiyomi.calendar

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.catalog.CatalogAiring
import komiyomi.catalog.CatalogError
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.toCatalogError
import komiyomi.domain.link.MediaLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** D1: loads the next 7 days of AniList airing episodes and groups them by local day. */
class AiringCalendarScreenModel(
    private val provider: CatalogProvider = CatalogProvider.default,
    private val mediaLinks: MediaLinks = Injekt.get(),
    private val trackerManager: TrackerManager = Injekt.get(),
) : StateScreenModel<AiringCalendarScreenModel.State>(State()) {

    private var loadJob: Job? = null
    private var all: List<CatalogAiring> = emptyList()

    /** AniList IDs of library anime linked to AniList (works without login). */
    private var libraryIds: Set<Long> = emptySet()

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        mutableState.update { it.copy(loading = true, error = null) }
        loadJob = screenModelScope.launch {
            try {
                libraryIds = mediaLinks.getFavoriteLinks(isAnime = true, trackerId = trackerManager.aniList.id)
                    .mapTo(HashSet()) { it.remoteId }
                all = provider.airingSchedule(DAYS)
                mutableState.update { it.copy(loading = false, days = group(it.myListOnly)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Airing calendar failed" }
                mutableState.update { it.copy(loading = false, error = e.toCatalogError()) }
            }
        }
    }

    fun setMyListOnly(value: Boolean) {
        mutableState.update { it.copy(myListOnly = value, days = group(value)) }
    }

    private fun group(myListOnly: Boolean): List<Day> {
        val zone = ZoneId.systemDefault()
        return all
            .filter { !myListOnly || it.onList || it.media.id in libraryIds }
            .groupBy { Instant.ofEpochSecond(it.airingAt).atZone(zone).toLocalDate() }
            .toSortedMap()
            .map { (date, items) -> Day(date, items.sortedBy { it.airingAt }) }
    }

    data class Day(val date: LocalDate, val items: List<CatalogAiring>)

    data class State(
        val loading: Boolean = true,
        val error: CatalogError? = null,
        val myListOnly: Boolean = false,
        val days: List<Day> = emptyList(),
    )

    companion object {
        const val DAYS = 7
    }
}
