package komiyomi.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import komiyomi.catalog.CatalogCover
import komiyomi.catalog.CatalogFilter
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.ShimmerCoverGrid
import komiyomi.catalog.komiWithoutLibrary
import komiyomi.ui.komiPillFieldColors
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.LocalDate

// AniList's genre names (the API matches them exactly).
private val GENRES = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music",
    "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)
private val POPULAR_TAGS = listOf(
    "Isekai", "Reincarnation", "Time Manipulation", "Revenge", "Martial Arts", "Magic", "School",
    "Female Protagonist", "Villainess", "Royal Affairs",
)
private val SEASONS = listOf("WINTER", "SPRING", "SUMMER", "FALL")
private val ANIME_FORMATS = listOf("TV", "MOVIE", "OVA", "ONA", "SPECIAL")
private val MANGA_FORMATS = listOf("MANGA", "NOVEL", "ONE_SHOT")
private val STATUSES = listOf("RELEASING", "FINISHED", "NOT_YET_RELEASED", "HIATUS")
private val SCORES = listOf(60, 70, 80, 90)

private fun humanize(value: String): String =
    value.split('_').joinToString(" ") { it.lowercase().replaceFirstChar(Char::titlecase) }
        .replace("Tv", "TV").replace("Ova", "OVA").replace("Ona", "ONA")

/**
 * Discover filters: a sheet with genres, tags and more. Changes are kept as a draft and
 * only applied with "Show results".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoverFilterSheet(
    filter: CatalogFilter,
    isManga: Boolean,
    onApply: (CatalogFilter) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var draft by remember { mutableStateOf(filter) }
    var tagInput by remember { mutableStateOf("") }
    val years = remember { (LocalDate.now().year + 1 downTo LocalDate.now().year - 6).toList() }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
        ) {
            Section(stringResource(KMR.strings.discover_filter_genres)) {
                GENRES.forEach { genre ->
                    Chip(genre, genre in draft.genres) {
                        draft = draft.copy(genres = draft.genres.toggle(genre))
                    }
                }
            }
            Section(stringResource(KMR.strings.discover_filter_tags)) {
                (POPULAR_TAGS + draft.tags).distinct().forEach { tag ->
                    Chip(tag, tag in draft.tags) { draft = draft.copy(tags = draft.tags.toggle(tag)) }
                }
            }
            TextField(
                value = tagInput,
                onValueChange = { tagInput = it },
                placeholder = { Text(stringResource(KMR.strings.discover_filter_tag_hint)) },
                singleLine = true,
                shape = CircleShape,
                colors = komiPillFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val tag = tagInput.trim()
                        if (tag.isNotEmpty()) draft = draft.copy(tags = draft.tags + tag)
                        tagInput = ""
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
            Section(stringResource(KMR.strings.discover_filter_year)) {
                years.forEach { year ->
                    Chip(year.toString(), draft.year == year) {
                        draft = draft.copy(year = if (draft.year == year) null else year)
                    }
                }
            }
            if (!isManga) {
                Section(stringResource(KMR.strings.discover_filter_season)) {
                    SEASONS.forEach { season ->
                        Chip(humanize(season), draft.season == season) {
                            draft = draft.copy(season = if (draft.season == season) null else season)
                        }
                    }
                }
            }
            Section(stringResource(KMR.strings.discover_filter_format)) {
                (if (isManga) MANGA_FORMATS else ANIME_FORMATS).forEach { format ->
                    Chip(humanize(format), draft.format == format) {
                        draft = draft.copy(format = if (draft.format == format) null else format)
                    }
                }
            }
            Section(stringResource(KMR.strings.discover_filter_status)) {
                STATUSES.forEach { status ->
                    Chip(humanize(status), draft.status == status) {
                        draft = draft.copy(status = if (draft.status == status) null else status)
                    }
                }
            }
            Section(stringResource(KMR.strings.discover_filter_score)) {
                SCORES.forEach { score ->
                    Chip("$score%", draft.minScore == score) {
                        draft = draft.copy(minScore = if (draft.minScore == score) null else score)
                    }
                }
            }
            Section(stringResource(KMR.strings.discover_filter_library)) {
                Chip(stringResource(KMR.strings.discover_filter_hide_library), draft.hideInLibrary) {
                    draft = draft.copy(hideInLibrary = !draft.hideInLibrary)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 16.dp),
            ) {
                FilledTonalButton(onClick = { draft = CatalogFilter() }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(KMR.strings.discover_filter_reset))
                }
                Button(onClick = { onApply(draft) }, modifier = Modifier.weight(2f)) {
                    Text(stringResource(KMR.strings.discover_filter_show))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, chips: @Composable () -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) }, shape = CircleShape)
}

private fun Set<String>.toggle(value: String): Set<String> = if (value in this) this - value else this + value

/** Discover with filters on: removable chips for each filter, then the matching titles in a grid. */
@Composable
fun DiscoverFilterResults(
    filter: CatalogFilter,
    isManga: Boolean,
    onFilterChange: (CatalogFilter) -> Unit,
    onOpenSheet: () -> Unit,
    onClick: (CatalogMedia) -> Unit,
    bottomPadding: Dp = 0.dp,
) {
    val results by produceState<List<CatalogMedia>?>(null, filter, isManga) {
        value = null
        value = try {
            CatalogProvider.default.browse(filter, isManga)
                .let { if (filter.hideInLibrary) it.komiWithoutLibrary(isManga) else it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Discover filters failed" }
            emptyList()
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp + bottomPadding),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            ActiveFilterChips(filter, onFilterChange, onOpenSheet)
        }
        val loaded = results
        when {
            loaded == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                ShimmerCoverGrid(rows = 3)
            }
            loaded.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(KMR.strings.discover_filter_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            else -> items(loaded, key = { it.id }) { media ->
                CatalogCover(media = media, onClick = { onClick(media) })
            }
        }
    }
}

/** "Filters N" chip (opens the sheet) and one removable chip per active filter. Discover and Search. */
@Composable
fun ActiveFilterChips(
    filter: CatalogFilter,
    onFilterChange: (CatalogFilter) -> Unit,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notInLibrary = stringResource(KMR.strings.discover_filter_not_in_library)
    val removable = buildList<Pair<String, CatalogFilter>> {
        filter.genres.forEach { add(it to filter.copy(genres = filter.genres - it)) }
        filter.tags.forEach { add(it to filter.copy(tags = filter.tags - it)) }
        filter.year?.let { add(it.toString() to filter.copy(year = null)) }
        filter.season?.let { add(humanize(it) to filter.copy(season = null)) }
        filter.format?.let { add(humanize(it) to filter.copy(format = null)) }
        filter.status?.let { add(humanize(it) to filter.copy(status = null)) }
        filter.minScore?.let { add("≥ $it%" to filter.copy(minScore = null)) }
        if (filter.hideInLibrary) add(notInLibrary to filter.copy(hideInLibrary = false))
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.padding(bottom = 8.dp),
    ) {
        item {
            FilterChip(
                selected = true,
                onClick = onOpenSheet,
                label = { Text("${stringResource(KMR.strings.discover_filters)} ${filter.activeCount}") },
                leadingIcon = {
                    Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                shape = CircleShape,
            )
        }
        removable.forEach { (label, without) ->
            item {
                InputChip(
                    selected = false,
                    onClick = { onFilterChange(without) },
                    label = { Text(label) },
                    trailingIcon = {
                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    shape = CircleShape,
                )
            }
        }
    }
}
