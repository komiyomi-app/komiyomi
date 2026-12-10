package komiyomi.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A moving shine over a neutral block, so loading screens show where cards will appear. */
fun Modifier.shimmer(): Modifier = composed {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val shine = MaterialTheme.colorScheme.surfaceContainerLow
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -600f,
        targetValue = 1400f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerX",
    )
    background(
        Brush.linearGradient(
            colors = listOf(base, shine, base),
            start = Offset(x, 0f),
            end = Offset(x + 600f, 300f),
        ),
    )
}

@Composable
fun ShimmerBlock(width: Dp?, height: Dp, modifier: Modifier = Modifier, corner: Dp = 8.dp) {
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .height(height)
            .clip(RoundedCornerShape(corner))
            .shimmer(),
    )
}

/** A cover card placeholder: 2:3 picture plus two title lines. [width] null = fill the cell. */
@Composable
fun ShimmerCover(modifier: Modifier = Modifier, width: Dp? = null) {
    Column(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val picture = if (width != null) {
            Modifier.width(width - 8.dp).height((width - 8.dp) * 1.5f)
        } else {
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
        }
        Box(
            picture
                .clip(RoundedCornerShape(12.dp))
                .shimmer(),
        )
        ShimmerBlock(width = if (width != null) width - 24.dp else null, height = 12.dp)
        ShimmerBlock(width = 60.dp, height = 12.dp)
    }
}

/** A titled row of cover placeholders (Discover sections, More like this). */
@Composable
fun ShimmerCoverRow(showTitle: Boolean = true) {
    Column {
        if (showTitle) {
            ShimmerBlock(
                width = 140.dp,
                height = 18.dp,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
            )
        }
        Row(
            Modifier
                .padding(horizontal = 12.dp)
                .horizontalScroll(rememberScrollState(), enabled = false),
        ) {
            repeat(3) { ShimmerCover(width = 120.dp) }
        }
    }
}

/** Whole-screen placeholder for Discover: a few rows of covers. */
@Composable
fun ShimmerDiscover() {
    Column { repeat(3) { ShimmerCoverRow() } }
}

/** Grid placeholder for search results. */
@Composable
fun ShimmerGrid(columns: Int = 3, rows: Int = 3) {
    Column(Modifier.padding(12.dp)) {
        repeat(rows) {
            Row {
                repeat(columns) { ShimmerCover(Modifier.weight(1f)) }
            }
        }
    }
}

/** Title page placeholder: cover on the left, text lines on the right, then a paragraph. */
@Composable
fun ShimmerDetails(modifier: Modifier = Modifier) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier
                    .width(110.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .shimmer(),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ShimmerBlock(width = null, height = 22.dp)
                ShimmerBlock(width = 120.dp, height = 14.dp)
                ShimmerBlock(width = 90.dp, height = 14.dp)
            }
        }
        ShimmerBlock(width = null, height = 48.dp, corner = 24.dp)
        repeat(4) { ShimmerBlock(width = null, height = 12.dp) }
        ShimmerBlock(width = 180.dp, height = 12.dp)
    }
}

/** Airing calendar placeholder: day headings, each with rows of a small cover and two text lines. */
@Composable
fun ShimmerCalendar() {
    Column {
        repeat(2) {
            ShimmerBlock(
                width = 120.dp,
                height = 18.dp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            )
            repeat(4) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    ShimmerBlock(width = 40.dp, height = 60.dp, corner = 6.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        ShimmerBlock(width = null, height = 14.dp)
                        ShimmerBlock(width = 90.dp, height = 12.dp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
