// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderActivity.kt (AutoScroll) @ c66aa22
// Komiyomi: driven by a reader-sheet toggle instead of SY's start button and gestures;
// it pauses while the reader menu or a dialog is open.
package komiyomi.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerViewer
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonViewer
import kotlinx.coroutines.delay
import tachiyomi.presentation.core.util.collectAsState
import kotlin.time.Duration.Companion.seconds

private const val NANOS_PER_SECOND = 1_000_000_000f

/**
 * While on and not [paused]: the webtoon viewer scrolls one screen height every
 * [KomiReaderPreferences.autoScrollInterval] seconds (smoothly); paged viewers turn a page
 * that often. Draws nothing.
 */
@Composable
fun KomiAutoScroll(viewer: Viewer?, paused: Boolean) {
    val prefs = remember { KomiReaderPreferences() }
    val enabled by prefs.autoScroll().collectAsState()
    val interval by prefs.autoScrollInterval().collectAsState()
    if (!enabled || paused || viewer == null) return

    // Keep the screen awake while scrolling on its own
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(viewer, interval) {
        val seconds = interval.coerceAtLeast(1)
        when (viewer) {
            is WebtoonViewer -> {
                val recycler = viewer.recycler
                var carry = 0f
                var lastFrame = withFrameNanos { it }
                while (true) {
                    withFrameNanos { frame ->
                        val elapsed = (frame - lastFrame) / NANOS_PER_SECOND
                        lastFrame = frame
                        // Whole pixels only; keep the rest for the next frame
                        carry += recycler.height * elapsed / seconds
                        val step = carry.toInt()
                        if (step != 0) {
                            recycler.scrollBy(0, step)
                            carry -= step
                        }
                    }
                }
            }
            is PagerViewer -> {
                while (true) {
                    delay(seconds.seconds)
                    viewer.moveToNext()
                }
            }
            else -> Unit
        }
    }
}
