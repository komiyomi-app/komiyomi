package komiyomi.entry

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import komiyomi.catalog.CatalogCoverGrid
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.ShimmerCoverGrid
import komiyomi.details.TitleDetailsScreen
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * "More like this" near the top of a library title's page. Finds the title on AniList,
 * then shows its recommendations. Stays hidden if the title isn't found or has none.
 */
@Composable
fun EntryRecommendationsRow(entryId: Long, isAnime: Boolean, title: String) {
    val navigator = LocalNavigator.currentOrThrow
    val resolver = remember { EntryAnilistResolver() }
    val items by produceState<List<CatalogMedia>?>(null, entryId, isAnime, title) {
        value = try {
            val anilistId = resolver.resolve(isAnime, entryId, title)
            if (anilistId == null) {
                emptyList()
            } else {
                CatalogProvider.default.recommendations(anilistId, isManga = !isAnime).map { it.media }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "No recommendations for $title" }
            emptyList()
        }
    }
    val loaded = items
    // Title page B: a grid that scrolls down with the page, shimmer while it loads
    if (loaded != null && loaded.isEmpty()) return
    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        Text(
            text = stringResource(KMR.strings.details_more_like_this),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        )
        if (loaded == null) {
            ShimmerCoverGrid()
        } else {
            CatalogCoverGrid(items = loaded, onClick = { navigator.push(TitleDetailsScreen(it)) })
        }
    }
}
