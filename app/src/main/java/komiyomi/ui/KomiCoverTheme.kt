package komiyomi.ui

import androidx.collection.LruCache
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import eu.kanade.presentation.theme.colorscheme.MonetColorScheme
import eu.kanade.presentation.theme.colorscheme.komiColorSchemeFromSeed
import komiyomi.catalog.KomiCatalogPreferences
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.presentation.core.util.collectAsState

/**
 * Colours the content with a Material You scheme made from [cover]'s main colour (the title page
 * looks like its cover). Keeps the app's light / dark / pure-black choice. Off in Quick settings.
 * [cover] is anything Coil can load: a URL, a Manga, an Anime.
 */
@Composable
fun KomiCoverTheme(cover: Any?, key: String?, content: @Composable () -> Unit) {
    val enabled by remember { KomiCatalogPreferences().coverColors() }.collectAsState()
    val context = LocalContext.current
    val base = MaterialTheme.colorScheme
    val dark = base.background.luminance() < 0.5f
    val amoled = base.background == Color.Black

    var seed by remember(key) { mutableStateOf(key?.let { seeds[it] }) }
    LaunchedEffect(key, enabled, cover != null) {
        if (!enabled || cover == null || key == null || seed != null) return@LaunchedEffect
        seed = withIOContext {
            runCatching {
                val request = ImageRequest.Builder(context).data(cover).size(112).allowHardware(false).build()
                context.imageLoader.execute(request).image?.asDrawable(context.resources)?.toBitmap()
                    ?.let { MonetColorScheme.extractSeedColorFromImage(it) }
            }.getOrNull()
        }?.also { seeds.put(key, it) }
    }

    val scheme = remember(seed, dark, amoled) {
        seed?.let { s ->
            komiColorSchemeFromSeed(context, s, dark).let {
                if (amoled) it.copy(background = Color.Black, surface = Color.Black) else it
            }
        }
    }
    if (!enabled || scheme == null) {
        content()
    } else {
        MaterialTheme(
            colorScheme = scheme,
            shapes = MaterialTheme.shapes,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

/** Seed colour per cover, so going back to a title shows its colours at once. */
private val seeds = LruCache<String, Int>(64)
