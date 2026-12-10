// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt
// (getGroupedMangaItems) and domain/.../library/model/LibraryGroup.kt @ c66aa22 (C5).
// Generic over the anime and manga library item types; uses KomiTrackStatus for tracking groups.
package komiyomi.library

import android.content.Context
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.track.TrackerManager
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.RadioItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** How the library tabs are built. [CATEGORY] = Aniyomi's normal categories. */
enum class KomiLibraryGroup(val label: StringResource) {
    CATEGORY(KMR.strings.library_group_category),
    SOURCE(KMR.strings.library_group_source),
    TRACK_STATUS(KMR.strings.library_group_track_status),
    STATUS(KMR.strings.library_group_status),
}

// Synthetic group tabs get ids far away from real category ids.
private const val GROUP_ID_BASE = -1_000_000L

// SManga/SAnime status values 0..6 in SY's display order.
private val statusOrder = listOf(1L, 3L, 5L, 6L, 4L, 2L, 0L)
private val statusLabels = mapOf(
    0L to MR.strings.unknown,
    1L to MR.strings.ongoing,
    2L to MR.strings.completed,
    3L to MR.strings.licensed,
    4L to MR.strings.publishing_finished,
    5L to MR.strings.cancelled,
    6L to MR.strings.on_hiatus,
)

/**
 * Regroups a library map (category → items) by [group]. Items in several categories show once.
 * The new tabs reuse the first category's flags, so the chosen sort still applies.
 * Call it after filtering and before sorting.
 */
fun <T> Map<Category, List<T>>.komiRegroup(
    group: KomiLibraryGroup,
    anime: Boolean,
    context: Context,
    entryId: (T) -> Long,
    sourceId: (T) -> Long,
    status: (T) -> Long,
    tracks: (T) -> List<Pair<Long, Long>>,
    sourceName: (Long) -> String,
    trackerManager: TrackerManager,
): Map<Category, List<T>> {
    if (group == KomiLibraryGroup.CATEGORY || isEmpty()) return this
    val flags = keys.first().flags
    val items = values.flatten().distinctBy(entryId)

    fun category(id: Long, name: String, order: Long) =
        Category(id = GROUP_ID_BASE - id, name = name, order = order, flags = flags, hidden = false)

    return when (group) {
        KomiLibraryGroup.SOURCE -> {
            val bySource = items.groupBy(sourceId)
            val names = bySource.keys.associateWith(sourceName)
            val sorted = bySource.keys.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { names[it].orEmpty() })
            sorted.withIndex().associate { (index, id) ->
                // Source ids can be huge; the tab id only has to be unique, so use the index.
                category(index.toLong(), names[id].orEmpty(), index.toLong()) to bySource[id].orEmpty()
            }
        }
        KomiLibraryGroup.STATUS -> {
            items.groupBy { status(it).takeIf { s -> s in statusLabels } ?: 0L }
                .toSortedMap(compareBy { statusOrder.indexOf(it) })
                .mapKeys { (s, _) ->
                    category(s, context.stringResource(statusLabels.getValue(s)), statusOrder.indexOf(s).toLong())
                }
        }
        KomiLibraryGroup.TRACK_STATUS -> {
            val notTracked = KomiTrackStatus.entries.size
            items.groupBy { item ->
                tracks(item).firstNotNullOfOrNull { (trackerId, trackStatus) ->
                    KomiTrackStatus.of(trackerManager.get(trackerId), trackStatus, anime)
                }?.ordinal ?: notTracked
            }
                .toSortedMap()
                .mapKeys { (ordinal, _) ->
                    val name = KomiTrackStatus.entries.getOrNull(ordinal)
                        ?.let { context.stringResource(if (anime) it.animeLabel else it.mangaLabel) }
                        ?: context.stringResource(KMR.strings.library_group_not_tracked)
                    category(ordinal.toLong(), name, ordinal.toLong())
                }
        }
        KomiLibraryGroup.CATEGORY -> this
    }
}

/** "Group by" rows at the end of the library Display sheet (anime and manga). */
@Composable
fun ColumnScope.KomiLibraryGroupItems(anime: Boolean) {
    val pref = remember { KomiLibraryPreferences().groupBy(anime) }
    val selected by pref.collectAsState()
    HeadingItem(KMR.strings.library_group_by)
    KomiLibraryGroup.entries.forEach { group ->
        RadioItem(
            label = stringResource(group.label),
            selected = selected == group,
            onClick = { pref.set(group) },
        )
    }
}
