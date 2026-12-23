package komiyomi.webview

import android.webkit.WebView
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.core.view.WindowCompat

/**
 * Prints "r,g,b" for the open page: the colour the site declares for this (`theme-color`, as browsers
 * use it), else the background at the top of the page. Painting it on a canvas turns every way of
 * writing a colour into plain numbers.
 */
private const val SITE_COLOR_JS = """
(function () {
  try {
    var ctx = document.createElement('canvas').getContext('2d', { willReadFrequently: true });
    var rgb = function (color) {
      ctx.clearRect(0, 0, 1, 1);
      ctx.fillStyle = 'rgba(0,0,0,0)';
      ctx.fillStyle = color;
      ctx.fillRect(0, 0, 1, 1);
      var d = ctx.getImageData(0, 0, 1, 1).data;
      return d[3] > 229 ? d[0] + ',' + d[1] + ',' + d[2] : null;
    };
    var metas = document.querySelectorAll('meta[name="theme-color"]');
    for (var i = 0; i < metas.length; i++) {
      if (metas[i].media && !matchMedia(metas[i].media).matches) continue;
      var declared = rgb(metas[i].content);
      if (declared) return declared;
    }
    var stack = document.elementsFromPoint(innerWidth / 2, 1);
    stack.push(document.body, document.documentElement);
    for (var j = 0; j < stack.length; j++) {
      var seen = stack[j] && rgb(getComputedStyle(stack[j]).backgroundColor);
      if (seen) return seen;
    }
    return '255,255,255';
  } catch (e) {
    return '';
  }
})()
"""

/** Asks the open page for its colour. [onColor] isn't called when the page gives no usable answer. */
fun WebView.readSiteColor(onColor: (Color) -> Unit) {
    evaluateJavascript(SITE_COLOR_JS) { result ->
        // The answer comes from the website, so accept nothing but three numbers from 0 to 255
        val parts = result.orEmpty().trim('"').split(',').map { it.toIntOrNull() }
        if (parts.size == 3 && parts.all { it != null && it in 0..255 }) {
            onColor(Color(parts[0]!!, parts[1]!!, parts[2]!!))
        }
    }
}

/** The strip behind the phone's status bar, in [color], with light or dark icons to match. */
@Composable
fun KomiStatusBarStrip(color: Color, modifier: Modifier = Modifier) {
    val shown by animateColorAsState(color, label = "statusBar")
    // Zero when one of the app's own banners (incognito, downloaded only) is behind the status bar
    var visible by remember { mutableStateOf(false) }
    Box(
        modifier
            .fillMaxWidth()
            .onSizeChanged { visible = it.height > 0 }
            .background(shown)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
    )

    val window = LocalActivity.current?.window ?: return
    val bars = remember(window) { WindowCompat.getInsetsController(window, window.decorView) }
    val darkIcons = color.luminance() > 0.4f
    if (visible) {
        DisposableEffect(bars, darkIcons) {
            val before = bars.isAppearanceLightStatusBars
            bars.isAppearanceLightStatusBars = darkIcons
            onDispose { bars.isAppearanceLightStatusBars = before }
        }
    }
}
