package komiyomi.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import komiyomi.catalog.CatalogAiring
import komiyomi.catalog.CatalogErrorScreen
import komiyomi.details.TitleDetailsScreen
import komiyomi.ui.ShimmerCalendar
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** D1: anime airing in the next 7 days, grouped by day. Opened from the Discover top bar. */
class AiringCalendarScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel { AiringCalendarScreenModel() }
        val state by screenModel.state.collectAsStateWithLifecycle()

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.calendar_title),
                    navigateUp = navigator::pop,
                )
            },
        ) { contentPadding ->
            Column(modifier = Modifier.padding(contentPadding)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { screenModel.setMyListOnly(!state.myListOnly) }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(KMR.strings.calendar_my_list_only),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = state.myListOnly, onCheckedChange = screenModel::setMyListOnly)
                }
                val error = state.error
                when {
                    state.loading -> ShimmerCalendar()
                    error != null -> CatalogErrorScreen(error = error, onRetry = screenModel::load)
                    state.days.isEmpty() -> EmptyScreen(stringRes = KMR.strings.calendar_empty)
                    else -> CalendarList(
                        days = state.days,
                        onClick = { navigator.push(TitleDetailsScreen(it.media.id, isAnime = true)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarList(
    days: List<AiringCalendarScreenModel.Day>,
    onClick: (CatalogAiring) -> Unit,
) {
    val today = LocalDate.now()
    val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMM")
    val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val zone = ZoneId.systemDefault()
    LazyColumn {
        days.forEach { day ->
            item(key = "day-${day.date}") {
                Text(
                    text = when (day.date) {
                        today -> stringResource(KMR.strings.calendar_today)
                        today.plusDays(1) -> stringResource(KMR.strings.calendar_tomorrow)
                        else -> day.date.format(dateFormat)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            items(day.items, key = { "${it.media.id}-${it.episode}" }) { airing ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClick(airing) }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    AsyncImage(
                        model = airing.media.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(40.dp)
                            .height(60.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = airing.media.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                KMR.strings.calendar_episode_at,
                                airing.episode,
                                Instant.ofEpochSecond(airing.airingAt).atZone(zone).format(timeFormat),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
