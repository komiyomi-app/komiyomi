package komiyomi.discover

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import komiyomi.catalog.CatalogAiring
import komiyomi.catalog.CatalogCover
import komiyomi.catalog.CatalogMedia
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Discover: "Airing today" from your list, with the time (or "Out now") and episode under each cover. */
@Composable
fun AiringTodayRow(
    items: List<CatalogAiring>,
    onClick: (CatalogMedia) -> Unit,
    onLongClick: (CatalogMedia) -> Unit,
) {
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val now = remember(items) { System.currentTimeMillis() / 1000 }
    Column {
        Text(
            text = stringResource(KMR.strings.discover_airing_today),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(items, key = { "${it.media.id}-${it.episode}" }) { airing ->
                Column(Modifier.width(120.dp)) {
                    CatalogCover(
                        media = airing.media,
                        onClick = { onClick(airing.media) },
                        onLongClick = { onLongClick(airing.media) },
                    )
                    val aired = airing.airingAt <= now
                    Text(
                        text = if (aired) {
                            stringResource(KMR.strings.discover_airing_aired, airing.episode)
                        } else {
                            val time = Instant.ofEpochSecond(airing.airingAt).atZone(ZoneId.systemDefault())
                            stringResource(KMR.strings.discover_airing_at, timeFormat.format(time), airing.episode)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (aired) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}
