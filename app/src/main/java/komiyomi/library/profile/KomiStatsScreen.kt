package komiyomi.library.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.details.userStatusLabel
import komiyomi.share.KomiYearReview
import komiyomi.ui.KomiMediaMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Library ⋮ → Stats: your AniList totals, top genres and list breakdown. */
class KomiStatsScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val anilist = remember { Injekt.get<TrackerManager>().aniList }
        var stats by remember { mutableStateOf<KomiStats?>(null) }
        var failed by remember { mutableStateOf(false) }
        var isManga by remember { mutableStateOf(KomiMediaMode.isManga.get()) }

        LaunchedEffect(Unit) {
            if (!anilist.isLoggedIn) return@LaunchedEffect
            try {
                stats = KomiStatsLoader.load(anilist)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Stats failed" }
                failed = true
            }
        }

        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var makingYearCard by remember { mutableStateOf(false) }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.stats_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        // What the people you follow on AniList are up to
                        IconButton(onClick = { navigator.push(KomiFriendsFeedScreen()) }) {
                            Icon(Icons.Outlined.People, contentDescription = stringResource(KMR.strings.friends_title))
                        }
                        // "My year" picture from the phone's own history (no login needed)
                        IconButton(
                            enabled = !makingYearCard,
                            onClick = {
                                makingYearCard = true
                                scope.launch {
                                    val review = KomiYearReview.load()
                                    if (review.isEmpty) {
                                        context.toast(KMR.strings.year_empty)
                                    } else {
                                        KomiYearReview.share(context, review)
                                    }
                                    makingYearCard = false
                                }
                            },
                        ) {
                            Icon(
                                Icons.Outlined.Celebration,
                                contentDescription = stringResource(KMR.strings.year_share),
                            )
                        }
                    },
                )
            },
        ) { padding ->
            val s = stats
            when {
                !anilist.isLoggedIn -> EmptyScreen(KMR.strings.stats_need_login, modifier = Modifier.padding(padding))
                failed -> EmptyScreen(KMR.strings.catalog_error_generic, modifier = Modifier.padding(padding))
                s == null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                ) { LoadingIndicator() }
                else -> StatsContent(
                    stats = s,
                    isManga = isManga,
                    onSelect = { isManga = it },
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@Composable
private fun StatsContent(stats: KomiStats, isManga: Boolean, onSelect: (Boolean) -> Unit, modifier: Modifier) {
    val part = if (isManga) stats.manga else stats.anime
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to KMR.strings.switch_anime, true to KMR.strings.switch_manga).forEachIndexed {
                    i,
                    (manga, label),
                ->
                SegmentedButton(
                    selected = isManga == manga,
                    onClick = { onSelect(manga) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(stringResource(label)) }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(part.count.toString(), stringResource(KMR.strings.stats_titles), Modifier.weight(1f))
            Tile(
                part.progress.toString(),
                stringResource(if (isManga) KMR.strings.stats_chapters else KMR.strings.stats_episodes),
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(
                if (isManga) part.extra.toString() else "%.1f".format(part.extra / 60.0 / 24.0),
                stringResource(if (isManga) KMR.strings.stats_volumes else KMR.strings.stats_days),
                Modifier.weight(1f),
            )
            Tile(
                if (part.meanScore > 0) "%.1f".format(part.meanScore / 10.0) else "–",
                stringResource(KMR.strings.stats_mean_score),
                Modifier.weight(1f),
            )
        }

        if (part.genres.isNotEmpty()) {
            Section(stringResource(KMR.strings.stats_top_genres))
            val max = part.genres.maxOf { it.second }.coerceAtLeast(1)
            part.genres.forEach { (genre, count) -> BarRow(genre, count, count / max.toFloat()) }
        }

        if (part.statuses.isNotEmpty()) {
            Section(stringResource(KMR.strings.stats_your_list))
            val max = part.statuses.values.max().coerceAtLeast(1)
            ORDER.filter { it in part.statuses }.forEach { status ->
                val count = part.statuses.getValue(status)
                val label = userStatusLabel(status, isManga)?.let { stringResource(it) } ?: status
                BarRow(label, count, count / max.toFloat())
            }
        }
    }
}

private val ORDER = listOf("CURRENT", "REPEATING", "COMPLETED", "PAUSED", "DROPPED", "PLANNING")

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun BarRow(label: String, count: Int, fraction: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(110.dp), maxLines = 1)
        LinearProgressIndicator(
            progress = { fraction },
            drawStopIndicator = {},
            modifier = Modifier
                .weight(1f)
                .height(10.dp),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .padding(start = 12.dp)
                .width(40.dp),
        )
    }
}
