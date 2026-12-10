package komiyomi.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.getEnum
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Komiyomi-only library settings (Phase 7 SY ports).
 * Kept apart from upstream LibraryPreferences so upstream merges stay easy.
 * Cheap to create: it only wraps the shared PreferenceStore.
 * `anime` = true for the anime library, false for the manga library (each has its own filters).
 */
class KomiLibraryPreferences(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    // C6: filter by tracking status (Reading/Watching, Completed, …), one tri-state per status
    fun filterTrackStatus(anime: Boolean, status: KomiTrackStatus) = preferenceStore.getEnum(
        "komi_library_filter_track_status_${type(anime)}_${status.name.lowercase()}",
        TriState.DISABLED,
    )

    // C17: show only / hide entries from NSFW sources (or with adult genre tags)
    fun filterNsfw(anime: Boolean) = preferenceStore.getEnum(
        "komi_library_filter_nsfw_${type(anime)}",
        TriState.DISABLED,
    )

    // C5: build the library tabs from categories (default), sources, tracking status or status
    fun groupBy(anime: Boolean) = preferenceStore.getEnum(
        "komi_library_group_by_${type(anime)}",
        KomiLibraryGroup.CATEGORY,
    )

    /** Emits whenever any Komiyomi library filter (or the grouping) changes, so the list is rebuilt. */
    fun filterChanges(anime: Boolean): Flow<Unit> = merge(
        filterNsfw(anime).changes().map { },
        groupBy(anime).changes().map { },
        *KomiTrackStatus.entries.map { filterTrackStatus(anime, it).changes().map { } }.toTypedArray(),
    )

    /** All Komiyomi filter values. */
    fun activeFilters(anime: Boolean): List<TriState> =
        KomiTrackStatus.entries.map { filterTrackStatus(anime, it).get() } + filterNsfw(anime).get()

    /** True while any Komiyomi filter is on, to light up the library filter icon. */
    fun hasActiveFilters(anime: Boolean): Flow<Boolean> =
        filterChanges(anime).map { activeFilters(anime).any { it != TriState.DISABLED } }

    private fun type(anime: Boolean) = if (anime) "anime" else "manga"
}
