package komiyomi.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction

/** A cover with the title under it. Used in Discover rows and the Search grid. */
@Composable
fun CatalogCover(
    media: CatalogMedia,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Small "Anime" / "Manga" label on the cover (mixed search results). */
    showType: Boolean = false,
    /** Long-press: quick actions (Discover / Search). */
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(4.dp),
    ) {
        Box {
            AsyncImage(
                model = media.coverUrl,
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (showType) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(6.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (media.isManga) KMR.strings.switch_manga else KMR.strings.switch_anime,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(
            text = media.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Full-screen error with a Retry button. */
@Composable
fun CatalogErrorScreen(
    error: CatalogError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EmptyScreen(
        stringRes = when (error) {
            CatalogError.RATE_LIMITED -> KMR.strings.catalog_error_rate_limited
            CatalogError.OFFLINE -> KMR.strings.catalog_error_offline
            CatalogError.OTHER -> KMR.strings.catalog_error_generic
        },
        modifier = modifier,
        actions = persistentListOf(
            EmptyScreenAction(KMR.strings.action_retry, Icons.Outlined.Refresh, onRetry),
        ),
    )
}

/** A titled horizontal row of covers (Discover sections, "More like this"). */
@Composable
fun CatalogCoverRow(
    title: String,
    items: List<CatalogMedia>,
    onClick: (CatalogMedia) -> Unit,
    onLongClick: ((CatalogMedia) -> Unit)? = null,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(items, key = { it.id }) { media ->
                CatalogCover(
                    media = media,
                    onClick = { onClick(media) },
                    onLongClick = onLongClick?.let { { it(media) } },
                    modifier = Modifier.width(120.dp),
                )
            }
        }
    }
}
