// Ported from TachiyomiSY exh/pagepreview + presentation/manga/components/PagePreviews.kt @ c66aa22
// Komiyomi changes: SY's PagePreviewSource hook (source-api) is only implemented by SY's built-in
// sources, so it is NOT ported. Instead this works with any standard HttpSource: it loads the first
// chapter's page list and shows the first pages as thumbnails. Metro DI -> Injekt not needed
// (no injected classes). Tap a page to open that chapter in the reader.
package komiyomi.reader.pagepreview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.domain.items.chapter.model.toSChapter
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import komiyomi.reader.KomiReaderPreferences
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

private const val MAX_PREVIEWS = 10

private sealed interface PreviewState {
    data object Loading : PreviewState
    data class Success(val pages: List<Page>) : PreviewState
    data object Error : PreviewState
}

/**
 * C14: horizontal strip of page thumbnails for [chapter] (normally the first chapter).
 * Shows nothing when the setting is off or the source is not an online [HttpSource].
 */
@Composable
fun KomiPagePreviewStrip(
    source: MangaSource?,
    chapter: Chapter?,
    onOpenChapter: (Chapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = remember { KomiReaderPreferences() }
    val enabled by prefs.pagePreview().collectAsState()
    val httpSource = source as? HttpSource
    if (!enabled || httpSource == null || chapter == null) return

    val state by produceState<PreviewState>(PreviewState.Loading, httpSource.id, chapter.id) {
        value = try {
            val pages = withIOContext { httpSource.getPageList(chapter.toSChapter()) }
            PreviewState.Success(pages.take(MAX_PREVIEWS))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Page preview list failed" }
            PreviewState.Error
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            text = stringResource(KMR.strings.page_preview_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        when (val s = state) {
            PreviewState.Loading -> Box(
                modifier = Modifier.fillMaxWidth().height(PREVIEW_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
            PreviewState.Error -> Text(
                text = stringResource(KMR.strings.page_preview_error),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            is PreviewState.Success -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(s.pages, key = { it.index }) { page ->
                    PagePreview(
                        source = httpSource,
                        page = page,
                        onClick = { onOpenChapter(chapter) },
                    )
                }
            }
        }
    }
}

private val PREVIEW_HEIGHT = 160.dp
private val PREVIEW_WIDTH = 106.dp

@Composable
private fun PagePreview(source: HttpSource, page: Page, onClick: () -> Unit) {
    // Download through the source so its headers/cookies/interceptors apply, into the reader's own
    // page cache: nothing is held in memory, and the reader reuses the file instead of downloading again.
    val file by produceState<File?>(null, source.id, page.index, page.url) {
        value = try {
            withIOContext {
                if (page.imageUrl.isNullOrBlank()) page.imageUrl = source.getImageUrl(page)
                val url = page.imageUrl!!
                val cache = Injekt.get<ChapterCache>()
                if (!cache.isImageInCache(url)) cache.putImageToCache(url, source.getImage(page))
                cache.getImageFile(url)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Page preview image failed" }
            NO_FILE
        }
    }
    Column(
        modifier = Modifier
            .width(PREVIEW_WIDTH)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(PREVIEW_WIDTH, PREVIEW_HEIGHT), contentAlignment = Alignment.Center) {
            val data = file
            when {
                data == null -> LoadingIndicator()
                data !== NO_FILE -> AsyncImage(
                    model = data,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.small),
                )
            }
        }
        Text(text = (page.index + 1).toString(), style = MaterialTheme.typography.bodySmall)
    }
}

/** Marks a preview that failed to load (shows an empty box). */
private val NO_FILE = File("")
