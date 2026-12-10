package komiyomi.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Spacing for grouped list rows (rows of one group sit together, a gap after the last). */
@Composable
fun Modifier.komiGroupedItem(edges: Pair<Boolean, Boolean>): Modifier {
    // Calm version: no card background, just room after each group.
    val (_, isLast) = edges
    return this.padding(bottom = if (isLast) 16.dp else 0.dp)
}

/** For a flat list of headers and rows: is the row at [index] the first / last of its group? */
inline fun <T> List<T>.komiGroupEdges(index: Int, isHeader: (T) -> Boolean): Pair<Boolean, Boolean> {
    val first = index == 0 || isHeader(this[index - 1])
    val last = index == lastIndex || isHeader(this[index + 1])
    return first to last
}
