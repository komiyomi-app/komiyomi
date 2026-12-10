package komiyomi.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import komiyomi.ui.ShimmerCover

/**
 * Title page B: covers in a grid that scrolls with the page (no sideways scrolling).
 * Not lazy on purpose: it sits inside the page's own list and holds a few dozen items at most.
 */
@Composable
fun <T> KomiCoverGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    columns: Int = 3,
    cell: @Composable (T, Modifier) -> Unit,
) {
    Column(modifier = modifier.padding(horizontal = 12.dp)) {
        items.chunked(columns).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                rowItems.forEach { cell(it, Modifier.weight(1f)) }
                repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun CatalogCoverGrid(
    items: List<CatalogMedia>,
    onClick: (CatalogMedia) -> Unit,
    modifier: Modifier = Modifier,
) {
    KomiCoverGrid(items, modifier) { media, cellModifier ->
        CatalogCover(media = media, onClick = { onClick(media) }, modifier = cellModifier)
    }
}

/** Shimmer placeholder in the same grid shape, while covers load. */
@Composable
fun ShimmerCoverGrid(modifier: Modifier = Modifier, rows: Int = 2, columns: Int = 3) {
    KomiCoverGrid(List(rows * columns) { it }, modifier, columns) { _, cellModifier ->
        ShimmerCover(modifier = cellModifier)
    }
}
