package komiyomi.library

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.MangaTracker
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import tachiyomi.core.common.preference.TriState
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.TriStateItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// Ported from TachiyomiSY eu/kanade/tachiyomi/data/track/TrackStatus.kt @ c66aa22
// (C6 tracking filter). SY maps every tracker's status number by hand; Komiyomi instead
// reads each tracker's own status label, so it also works for anime and for new trackers.

/** A tracker-independent tracking status. */
enum class KomiTrackStatus(val mangaLabel: StringResource, val animeLabel: StringResource) {
    CURRENT(MR.strings.reading, AYMR.strings.watching),
    PLANNING(MR.strings.plan_to_read, AYMR.strings.plan_to_watch),
    COMPLETED(MR.strings.completed, MR.strings.completed),
    REPEATING(MR.strings.repeating, AYMR.strings.repeating_anime),
    PAUSED(MR.strings.paused, MR.strings.paused),
    DROPPED(MR.strings.dropped, MR.strings.dropped),
    ;

    companion object {
        /** Turns one tracker's raw status number into a [KomiTrackStatus], or null if unknown. */
        fun of(tracker: Tracker?, status: Long, anime: Boolean): KomiTrackStatus? {
            if (anime) {
                val service = tracker as? AnimeTracker ?: return null
                return when (status) {
                    service.getWatchingStatus() -> CURRENT
                    service.getCompletionStatus() -> COMPLETED
                    service.getRewatchingStatus() -> REPEATING
                    else -> fromLabel(service.getStatusForAnime(status))
                }
            }
            val service = tracker as? MangaTracker ?: return null
            return when (status) {
                service.getReadingStatus() -> CURRENT
                service.getCompletionStatus() -> COMPLETED
                service.getRereadingStatus() -> REPEATING
                else -> fromLabel(service.getStatusForManga(status))
            }
        }

        private fun fromLabel(label: StringResource?): KomiTrackStatus? = when (label) {
            MR.strings.reading, AYMR.strings.watching -> CURRENT
            MR.strings.plan_to_read, AYMR.strings.plan_to_watch -> PLANNING
            MR.strings.completed -> COMPLETED
            MR.strings.repeating, AYMR.strings.repeating_anime -> REPEATING
            MR.strings.paused, MR.strings.on_hold, MR.strings.on_hold_list -> PAUSED
            MR.strings.dropped -> DROPPED
            else -> null
        }
    }
}

/**
 * Komiyomi library filters, checked for every library entry next to the upstream ones.
 * Build it once per library refresh: it reads the preferences when created.
 */
class KomiLibraryFilter(
    private val anime: Boolean,
    prefs: KomiLibraryPreferences = KomiLibraryPreferences(),
    private val trackerManager: TrackerManager = Injekt.get(),
) {
    private val statusFilters = KomiTrackStatus.entries
        .associateWith { prefs.filterTrackStatus(anime, it).get() }
        .filterValues { it != TriState.DISABLED }

    /**
     * @param sourceId the entry's source.
     * @param genres the entry's genre tags.
     * @param tracks the entry's tracks as (trackerId, status) pairs.
     * @return true if the entry should stay in the library list.
     */
    fun matches(sourceId: Long, genres: List<String>?, tracks: List<Pair<Long, Long>>): Boolean {
        return matchesNsfw(sourceId, genres) && matchesTrackStatus(tracks)
    }

    // C17: NSFW filter
    private val nsfwFilter = prefs.filterNsfw(anime).get()

    /** Sources of installed extensions marked NSFW (read once, only when the filter is on). */
    private val nsfwSourceIds: Set<Long> by lazy {
        if (anime) {
            Injekt.get<AnimeExtensionManager>().installedExtensionsFlow.value
                .filter { it.isNsfw }
                .flatMap { ext -> ext.sources.map { it.id } }
                .toSet()
        } else {
            Injekt.get<MangaExtensionManager>().installedExtensionsFlow.value
                .filter { it.isNsfw }
                .flatMap { ext -> ext.sources.map { it.id } }
                .toSet()
        }
    }

    private fun matchesNsfw(sourceId: Long, genres: List<String>?): Boolean {
        if (nsfwFilter == TriState.DISABLED) return true
        val isNsfw = sourceId in nsfwSourceIds || genres.orEmpty().any(::isAdultTag)
        return if (nsfwFilter == TriState.ENABLED_IS) isNsfw else !isNsfw
    }

    private fun matchesTrackStatus(tracks: List<Pair<Long, Long>>): Boolean {
        if (statusFilters.isEmpty()) return true
        // C6: "is" = at least one tracker has that status; "not" = no tracker has it.
        val statuses = tracks.mapNotNull { (trackerId, status) ->
            KomiTrackStatus.of(trackerManager.get(trackerId), status, anime)
        }.toSet()
        val included = statusFilters.filterValues { it == TriState.ENABLED_IS }.keys
        val excluded = statusFilters.filterValues { it == TriState.ENABLED_NOT }.keys
        if (statuses.any { it in excluded }) return false
        return included.isEmpty() || statuses.any { it in included }
    }
}

// Ported from TachiyomiSY exh/util/LewdMangaChecker.kt @ c66aa22 (tag part only; SY's list of
// site names is left out, Komiyomi uses the extension's own NSFW flag instead).
// "mature" is left out too: many normal titles carry it.
private val adultTags = listOf("hentai", "adult", "smut", "lewd", "nsfw", "erotica", "pornographic", "18+")

private fun isAdultTag(tag: String): Boolean =
    !tag.contains("non-h", true) && adultTags.any { tag.contains(it, true) }

/** Extra rows at the end of the library Filter sheet (anime and manga). */
@Composable
fun ColumnScope.KomiLibraryFilterItems(anime: Boolean, hasTrackers: Boolean) {
    val prefs = remember { KomiLibraryPreferences() }
    // C17
    val nsfwPref = remember { prefs.filterNsfw(anime) }
    val nsfw by nsfwPref.collectAsState()
    TriStateItem(
        label = stringResource(KMR.strings.library_filter_nsfw),
        state = nsfw,
        onClick = { nsfwPref.set(nsfw.next()) },
    )
    if (hasTrackers) {
        HeadingItem(KMR.strings.library_filter_track_status)
        KomiTrackStatus.entries.forEach { status ->
            val pref = remember(status) { prefs.filterTrackStatus(anime, status) }
            val state by pref.collectAsState()
            TriStateItem(
                label = stringResource(if (anime) status.animeLabel else status.mangaLabel),
                state = state,
                onClick = { pref.set(state.next()) },
            )
        }
    }
}
