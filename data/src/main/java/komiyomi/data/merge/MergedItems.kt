// Ported from TachiyomiSY @ c66aa22 (C1): the de-duplication of
// data/src/main/sqldelight/tachiyomi/data/chapter.sq `getDedupedMergedChapters` and
// domain/src/main/java/tachiyomi/domain/chapter/interactor/GetMergedChaptersByMangaId.kt `applyPriorityOrder`,
// rewritten in Kotlin and made generic so it works for chapters (manga) and episodes (anime).
package komiyomi.data.merge

import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode

/**
 * Picks and orders the chapters/episodes of a merged entry.
 *
 * [items] are all chapters of the underlying [entries]. The result is ordered newest first and its
 * source order is renumbered 0..n, so Aniyomi's "by source" sort keeps working across entries.
 */
internal fun <T> mergeItems(
    items: List<T>,
    entries: List<MergedEntry>,
    sortMode: Int,
    ownerId: (T) -> Long,
    number: (T) -> Double,
    sourceOrder: (T) -> Long,
    withSourceOrder: (T, Long) -> T,
): List<T> {
    val priority = entries.associate { it.entryId to it.chapterPriority }
    val owned = items.filter { ownerId(it) in priority }
    val byPriority = compareBy<T>({ priority[ownerId(it)] }, { ownerId(it) }, { sourceOrder(it) })

    val picked = when (sortMode) {
        MergeSettings.CHAPTER_SORT_PRIORITY -> {
            // Keep each chapter number once: the copy from the entry tried first (D5 source order).
            val best = HashMap<Double, Pair<Int, Long>>()
            owned.filter { number(it) >= 0 }.forEach {
                val key = (priority[ownerId(it)] ?: Int.MAX_VALUE) to ownerId(it)
                val current = best[number(it)]
                if (current == null || compareValuesBy(key, current, { it.first }, { it.second }) < 0) {
                    best[number(it)] = key
                }
            }
            val kept = owned.filter { number(it) < 0 || best[number(it)]?.second == ownerId(it) }
            return priorityOrder(kept, ownerId, number, sourceOrder, withSourceOrder)
        }
        MergeSettings.CHAPTER_SORT_MOST_CHAPTERS -> {
            val top = owned.groupBy(ownerId).maxWithOrNull(
                compareBy<Map.Entry<Long, List<T>>>({ it.value.size }, { -it.key }),
            )?.key
            owned.filter { ownerId(it) == top }
        }
        MergeSettings.CHAPTER_SORT_HIGHEST_CHAPTER_NUMBER -> {
            val top = owned.filter { number(it) >= 0 }.groupBy(ownerId).maxWithOrNull(
                compareBy<Map.Entry<Long, List<T>>>({ e -> e.value.maxOf(number) }, { -it.key }),
            )?.key
            owned.filter { ownerId(it) == top }
        }
        // NONE and NO_DEDUPE: everything, grouped by entry priority.
        else -> owned
    }
    return picked.sortedWith(byPriority).mapIndexed { i, item -> withSourceOrder(item, i.toLong()) }
}

/** Orders by number; an unrecognized chapter stays after the number before it in its own source. */
private fun <T> priorityOrder(
    items: List<T>,
    ownerId: (T) -> Long,
    number: (T) -> Double,
    sourceOrder: (T) -> Long,
    withSourceOrder: (T, Long) -> T,
): List<T> {
    val keyed = items.groupBy(ownerId).flatMap { (_, sourceItems) ->
        var anchor = Double.NEGATIVE_INFINITY
        var sinceAnchor = 0
        // Source order 0 = newest, so walk oldest → newest.
        sourceItems.sortedByDescending(sourceOrder).map { item ->
            val key = if (number(item) >= 0) {
                anchor = number(item)
                sinceAnchor = 0
                number(item) to 0
            } else {
                anchor to (1 + sinceAnchor++)
            }
            item to key
        }
    }
    return keyed
        .sortedWith(compareBy({ it.second.first }, { it.second.second }))
        .map { it.first }
        .reversed()
        .mapIndexed { i, item -> withSourceOrder(item, i.toLong()) }
}

fun mergeChapters(chapters: List<Chapter>, entries: List<MergedEntry>, sortMode: Int): List<Chapter> =
    mergeItems(
        chapters,
        entries,
        sortMode,
        ownerId = { it.mangaId },
        number = { it.chapterNumber },
        sourceOrder = { it.sourceOrder },
        withSourceOrder = { c, order -> c.copy(sourceOrder = order) },
    )

fun mergeEpisodes(episodes: List<Episode>, entries: List<MergedEntry>, sortMode: Int): List<Episode> =
    mergeItems(
        episodes,
        entries,
        sortMode,
        ownerId = { it.animeId },
        number = { it.episodeNumber },
        sourceOrder = { it.sourceOrder },
        withSourceOrder = { e, order -> e.copy(sourceOrder = order) },
    )
