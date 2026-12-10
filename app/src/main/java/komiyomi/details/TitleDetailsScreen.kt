package komiyomi.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.catalog.CatalogCover
import komiyomi.catalog.CatalogCoverGrid
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogErrorScreen
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.CatalogUserEntry
import komiyomi.catalog.ShimmerCoverGrid
import komiyomi.extensions.BackToTitle
import komiyomi.extensions.RepoGuideScreen
import komiyomi.library.KomiLibraryTab
import komiyomi.match.SourceMatchScreenModel
import komiyomi.match.SourceMatchSheet
import komiyomi.share.KomiShareCard
import komiyomi.ui.KomiCoverTheme
import komiyomi.ui.ShimmerDetails
import komiyomi.ui.rememberKomiHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchUI
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen

/**
 * Title page built from tracker data (AniList), before any extension is involved.
 * Layout follows Aniyomi's title header: cover + info, synopsis, genre chips.
 *
 * @param isAnime only a hint until the title has loaded (AniList tells us the real type).
 * @param scrollToRecommendations scroll down to "More like this" once it loads (K15, from a library entry).
 * @param openMatchSheet run Watch/Read once loaded (K8, from the Extensions tab's "Back to" banner).
 * @param trackerId which tracker [id] belongs to (K14: AniList or MyAnimeList).
 */
class TitleDetailsScreen(
    private val id: Long,
    val isAnime: Boolean,
    private val scrollToRecommendations: Boolean = false,
    private val openMatchSheet: Boolean = false,
    private val trackerId: Long = TrackerManager.ANILIST,
    // Shown while the full details load, so the page isn't blank (title page speed).
    private val previewTitle: String? = null,
    private val previewCover: String? = null,
) : Screen() {

    constructor(media: CatalogMedia) : this(
        id = media.id,
        isAnime = !media.isManga,
        trackerId = media.trackerId,
        previewTitle = media.title,
        previewCover = media.coverUrl,
    )

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val screenModel = rememberScreenModel { TitleDetailsScreenModel(id, isAnime, trackerId) }
        val state by screenModel.state.collectAsStateWithLifecycle()
        val success = state as? TitleDetailsScreenModel.State.Success
        val scope = rememberCoroutineScope()
        var editingEntry by remember { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }
        // Layout A: the top bar shows the title only once the header has scrolled away
        val detailsListState = rememberLazyListState()
        val headerGone by remember { derivedStateOf { detailsListState.firstVisibleItemIndex > 0 } }
        var showMatchSheet by rememberSaveable { mutableStateOf(false) }
        var autoOpened by rememberSaveable { mutableStateOf(false) }

        // K8: back from the Extensions tab with a new extension → go straight to the match sheet.
        LaunchedEffect(success != null) {
            val loaded = success ?: return@LaunchedEffect
            if (!openMatchSheet || autoOpened) return@LaunchedEffect
            autoOpened = true
            when (val action = screenModel.primaryAction(loaded.details)) {
                is TitleDetailsScreenModel.PrimaryAction.OpenEntry -> navigator.push(
                    entryScreen(action.entryId, action.isAnime),
                )
                TitleDetailsScreenModel.PrimaryAction.ShowMatches -> showMatchSheet = true
                is TitleDetailsScreenModel.PrimaryAction.NoExtensions -> Unit
            }
        }

        // Coloured like its cover (Quick settings → Colours from cover)
        KomiCoverTheme(previewCover ?: success?.details?.coverUrl, key = "t-$isAnime-$trackerId-$id") {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    AppBar(
                        title = if (headerGone) success?.details?.title.orEmpty() else "",
                        navigateUp = navigator::pop,
                        // See-through over the banner; solid once the header has scrolled away
                        backgroundColor = if (headerGone || success == null) null else Color.Transparent,
                        actions = {
                            // At most 3 top-bar icons (BLUEPRINT §4.6).
                            if (success != null) {
                                val url = success.details.url
                                IconButton(onClick = { context.openInBrowser(url) }) {
                                    Icon(
                                        Icons.Outlined.Public,
                                        contentDescription = stringResource(
                                            if (success.details.trackerId == CatalogProvider.MAL) {
                                                KMR.strings.details_open_on_mal
                                            } else {
                                                KMR.strings.details_open_on_anilist
                                            },
                                        ),
                                    )
                                }
                                // Share: as a picture (cover, title, score) or as a link
                                var shareMenu by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { shareMenu = true }) {
                                        Icon(
                                            Icons.Outlined.Share,
                                            contentDescription = stringResource(MR.strings.action_share),
                                        )
                                    }
                                    DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(KMR.strings.share_as_image)) },
                                            onClick = {
                                                shareMenu = false
                                                val d = success.details
                                                scope.launch {
                                                    KomiShareCard.share(
                                                        context,
                                                        KomiShareCard.Info(
                                                            title = d.title,
                                                            coverUrl = d.coverUrl,
                                                            isManga = d.isManga,
                                                            score = d.score,
                                                            facts = d.year?.toString(),
                                                            url = url,
                                                        ),
                                                    )
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(KMR.strings.share_link)) },
                                            onClick = {
                                                shareMenu = false
                                                context.startActivity(
                                                    url.toUri().toShareIntent(context, type = "text/plain"),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                },
            ) { contentPadding ->
                when (val s = state) {
                    TitleDetailsScreenModel.State.Loading -> if (previewTitle != null) {
                        LoadingPreview(previewTitle, previewCover, !isAnime, Modifier.padding(contentPadding))
                    } else {
                        ShimmerDetails(Modifier.padding(contentPadding))
                    }
                    is TitleDetailsScreenModel.State.Error -> CatalogErrorScreen(
                        error = s.error,
                        onRetry = screenModel::load,
                        modifier = Modifier.padding(contentPadding),
                    )
                    is TitleDetailsScreenModel.State.Success -> DetailsContent(
                        listState = detailsListState,
                        details = s.details,
                        userEntry = s.userEntry,
                        recommendations = s.recommendations,
                        recommendationsLoaded = s.recommendationsLoaded,
                        scrollToRecommendations = scrollToRecommendations,
                        contentPadding = contentPadding,
                        onPrimaryClick = {
                            scope.launch {
                                when (val action = screenModel.primaryAction(s.details)) {
                                    is TitleDetailsScreenModel.PrimaryAction.OpenEntry -> {
                                        BackToTitle.clear(id)
                                        navigator.push(entryScreen(action.entryId, action.isAnime))
                                    }
                                    is TitleDetailsScreenModel.PrimaryAction.NoExtensions -> {
                                        BackToTitle.remember(id, action.isAnime, s.details.title, trackerId)
                                        navigator.push(
                                            RepoGuideScreen(isManga = !action.isAnime, backToLabel = s.details.title),
                                        )
                                    }
                                    TitleDetailsScreenModel.PrimaryAction.ShowMatches -> {
                                        showMatchSheet = true
                                    }
                                }
                            }
                        },
                        onRelationClick = {
                            navigator.push(TitleDetailsScreen(it))
                        },
                        inLibrary = s.inLibrary,
                        onEditEntry = { editingEntry = true }.takeIf { screenModel.canEditUserEntry },
                        onRemoveFromLibrary = {
                            scope.launch {
                                screenModel.setInLibrary(s.details, false)
                                val result = snackbarHostState.showSnackbar(
                                    message = context.stringResource(KMR.strings.library_removed, 1),
                                    actionLabel = context.stringResource(MR.strings.action_undo),
                                    duration = SnackbarDuration.Long,
                                )
                                if (result == SnackbarResult.ActionPerformed) screenModel.setInLibrary(s.details, true)
                            }
                        },
                        onAddToLibrary = {
                            scope.launch {
                                try {
                                    val bound = screenModel.addToLibrary(s.details)
                                    context.toast(
                                        if (bound) KMR.strings.tracker_only_added else KMR.strings.match_tracker_failed,
                                    )
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    context.toast(KMR.strings.match_add_failed)
                                }
                            }
                        },
                    )
                }
            }

            // Edit your tracker entry (status, progress, score) right here
            if (editingEntry && success != null) {
                var saving by remember { mutableStateOf(false) }
                TrackerEntrySheet(
                    initial = success.userEntry ?: CatalogUserEntry(status = "PLANNING", progress = 0, score = null),
                    total = success.details.count,
                    isManga = success.details.isManga,
                    saving = saving,
                    onSave = { entry ->
                        saving = true
                        scope.launch {
                            val ok = screenModel.saveUserEntry(entry)
                            saving = false
                            if (ok) {
                                context.toast(KMR.strings.details_entry_saved)
                                editingEntry = false
                            } else {
                                context.toast(KMR.strings.details_entry_save_failed)
                            }
                        }
                    },
                    onDismissRequest = { editingEntry = false },
                )
            }

            val details = success?.details
            if (showMatchSheet && details != null) {
                val matchModel = rememberScreenModel(tag = "match") { SourceMatchScreenModel(details) }
                val matchState by matchModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(matchModel) {
                    matchModel.startIfNeeded()
                    matchModel.events.collect { event ->
                        when (event) {
                            is SourceMatchScreenModel.Event.Open -> {
                                if (!event.trackerBound) context.toast(KMR.strings.match_tracker_failed)
                                BackToTitle.clear(id)
                                navigator.push(entryScreen(event.entryId, event.isAnime))
                                showMatchSheet = false
                            }
                            SourceMatchScreenModel.Event.BindFailed -> context.toast(KMR.strings.match_add_failed)
                        }
                    }
                }
                SourceMatchSheet(
                    state = matchState,
                    onQueryChange = matchModel::updateQuery,
                    onSubmitQuery = matchModel::submitQuery,
                    onPick = matchModel::pick,
                    onAddExtensions = {
                        matchModel.stop()
                        showMatchSheet = false
                        BackToTitle.remember(id, !details.isManga, details.title, trackerId)
                        navigator.push(RepoGuideScreen(isManga = details.isManga, backToLabel = details.title))
                    },
                    onDismissRequest = {
                        matchModel.stop()
                        showMatchSheet = false
                    },
                )
            }
        }
    }
}

/** The Aniyomi title screen for a local library entry. */
private fun entryScreen(entryId: Long, isAnime: Boolean): Screen =
    if (isAnime) AnimeScreen(entryId) else MangaScreen(entryId)

@Composable
private fun DetailsContent(
    details: CatalogDetails,
    userEntry: CatalogUserEntry?,
    recommendations: List<komiyomi.catalog.CatalogMedia>,
    recommendationsLoaded: Boolean,
    scrollToRecommendations: Boolean,
    contentPadding: PaddingValues,
    onPrimaryClick: () -> Unit,
    onRelationClick: (komiyomi.catalog.CatalogMedia) -> Unit,
    inLibrary: Boolean,
    onEditEntry: (() -> Unit)?,
    onAddToLibrary: () -> Unit,
    onRemoveFromLibrary: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    // Title page layout A ("merged hero"): header with one facts line, Read + heart, a slim
    // "your list" row, then story, genres, Related and Similar as plain sections (no tabs).
    // K15: opened from a library entry's "Recommendations" → jump to them once they are there.
    var scrolledToRecommendations by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(recommendations.isNotEmpty()) {
        if (!scrollToRecommendations || scrolledToRecommendations || recommendations.isEmpty()) return@LaunchedEffect
        scrolledToRecommendations = true
        // "More like this" is the last section (title + covers = the last 2 items).
        withFrameNanos { }
        listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 2).coerceAtLeast(0))
    }
    // The banner runs behind the status bar and top bar; only the header's content is pushed down
    val layoutDirection = LocalLayoutDirection.current
    val listPadding = PaddingValues(
        start = contentPadding.calculateStartPadding(layoutDirection),
        end = contentPadding.calculateEndPadding(layoutDirection),
        bottom = contentPadding.calculateBottomPadding(),
    )
    LazyColumn(state = listState, contentPadding = listPadding) {
        item(key = "header") { Header(details, topInset = contentPadding.calculateTopPadding()) }
        item(key = "actions") {
            ActionRow(
                details = details,
                inLibrary = inLibrary,
                onPrimaryClick = onPrimaryClick,
                onToggleLibrary = if (inLibrary) onRemoveFromLibrary else onAddToLibrary,
            )
        }
        if (userEntry != null) {
            item(key = "your-list") { YourListRow(userEntry, details, onEditEntry) }
        } else if (onEditEntry != null) {
            item(key = "add-to-list") { AddToListRow(onEditEntry) }
        }
        details.description?.takeIf { it.isNotBlank() }?.let { description ->
            item(key = "synopsis") { Synopsis(description, details.altTitles()) }
        }
        if (details.genres.isNotEmpty()) {
            item(key = "genres") { GenreChips(details.genres, details.isManga) }
        }
        if (details.relations.isNotEmpty()) {
            item(key = "related-title") { SectionTitle(stringResource(KMR.strings.details_related)) }
            item(key = "related") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(details.relations, key = { "${it.type}-${it.media.id}" }) { relation ->
                        Column(modifier = Modifier.width(110.dp)) {
                            Text(
                                text = stringResource(relationLabel(relation.type)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            CatalogCover(media = relation.media, onClick = { onRelationClick(relation.media) })
                        }
                    }
                }
            }
        }
        // Keep "More like this" last: scrollToRecommendations relies on it.
        if (recommendations.isNotEmpty() || !recommendationsLoaded) {
            item(key = "recommendations-title") { SectionTitle(stringResource(KMR.strings.details_more_like_this)) }
            item(key = "recommendations") {
                if (recommendations.isEmpty()) {
                    ShimmerCoverGrid(rows = 2)
                } else {
                    CatalogCoverGrid(
                        items = recommendations,
                        onClick = onRelationClick,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
            }
        }
    }
}

/** Other names of the title (English, native), shown under the expanded synopsis. */
private fun CatalogDetails.altTitles(): List<String> =
    listOfNotNull(titleEnglish, titleNative).filter { it.isNotBlank() && it != title }.distinct()

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** Wide Read/Watch button with a heart beside it (filled = in library; tap to add or remove). */
@Composable
private fun ActionRow(
    details: CatalogDetails,
    inLibrary: Boolean,
    onPrimaryClick: () -> Unit,
    onToggleLibrary: () -> Unit,
) {
    val haptics = rememberKomiHaptics()
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Button(
            onClick = onPrimaryClick,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
        ) {
            Icon(
                if (details.isManga) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.PlayArrow,
                contentDescription = null,
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(
                stringResource(if (details.isManga) KMR.strings.details_read else KMR.strings.details_watch),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        val colors = MaterialTheme.colorScheme
        FilledTonalIconButton(
            onClick = {
                haptics.toggle(!inLibrary)
                onToggleLibrary()
            },
            shape = RoundedCornerShape(if (inLibrary) 28.dp else 20.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (inLibrary) colors.primaryContainer else colors.secondaryContainer,
                contentColor = if (inLibrary) colors.onPrimaryContainer else colors.onSecondaryContainer,
            ),
            modifier = Modifier.size(56.dp),
        ) {
            Icon(
                if (inLibrary) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = stringResource(
                    if (inLibrary) MR.strings.in_library else MR.strings.add_to_library,
                ),
            )
        }
    }
}

/** One slim row: "Reading · 200 / 201", your score and a progress bar. Tap to edit. */
@Composable
private fun YourListRow(entry: CatalogUserEntry, details: CatalogDetails, onEdit: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { onEdit?.invoke() },
        enabled = onEdit != null,
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val status = userStatusLabel(entry.status, details.isManga)?.let { stringResource(it) }
                val total = details.count?.toString() ?: "?"
                Text(
                    text = listOfNotNull(status, "${entry.progress} / $total").joinToString(" · "),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                entry.score?.let {
                    Icon(
                        Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = it.toString().removeSuffix(".0"),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 2.dp, end = 4.dp),
                    )
                }
                if (onEdit != null) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = stringResource(KMR.strings.details_edit_entry),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            val count = details.count
            if (count != null && count > 0) {
                LinearProgressIndicator(
                    progress = { (entry.progress.toFloat() / count).coerceIn(0f, 1f) },
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
        }
    }
}

/** No list entry yet: a quiet row that opens the edit sheet. */
@Composable
private fun AddToListRow(onEdit: () -> Unit) {
    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(KMR.strings.details_add_to_list),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** Cover and title from the tapped card, with a progress bar, until the details arrive. */
@Composable
private fun LoadingPreview(title: String, coverUrl: String?, isManga: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        Header(
            CatalogDetails(
                id = 0, isManga = isManga, title = title, titleEnglish = null, titleNative = null,
                coverUrl = coverUrl, bannerUrl = null, format = null, status = null, season = null,
                year = null, count = null, genres = emptyList(), score = null, description = null,
                studios = emptyList(), relations = emptyList(), url = "",
            ),
        )
        LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
    }
}

/** Blurred backdrop + cover on the left, titles and facts on the right. */
@Composable
private fun Header(details: CatalogDetails, topInset: Dp = 0.dp) {
    Box {
        val background = MaterialTheme.colorScheme.background
        AsyncImage(
            model = details.bannerUrl ?: details.coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    drawContent()
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, background)))
                }
                .blur(4.dp)
                .alpha(0.2f),
        )
        Row(modifier = Modifier.padding(top = topInset).padding(16.dp)) {
            AsyncImage(
                model = details.coverUrl,
                contentDescription = details.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(110.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Column(
                modifier = Modifier.padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    details.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                // One other name at most; the rest are under the expanded synopsis
                details.titleEnglish?.takeIf { it.isNotBlank() && it != details.title }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.size(4.dp))
                // Layout A: score, year and length in one line instead of cards
                val facts = listOfNotNull(
                    details.score?.let { "★ $it%" },
                    details.year?.let { year -> details.season?.let { "${humanize(it)} $year" } ?: year.toString() },
                    details.count?.let {
                        stringResource(
                            if (details.isManga) {
                                KMR.strings.details_meta_chapters
                            } else {
                                KMR.strings.details_meta_episodes
                            },
                            it,
                        )
                    },
                )
                if (facts.isNotEmpty()) {
                    Text(
                        text = facts.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                InfoLine(
                    listOfNotNull(
                        details.format?.let(::humanize),
                        details.status?.let { statusLabel(it) }?.let { stringResource(it) },
                    ),
                )
                if (details.studios.isNotEmpty()) InfoLine(details.studios.take(2))
            }
        }
    }
}

@Composable
private fun InfoLine(parts: List<String>) {
    if (parts.isEmpty()) return
    Text(
        text = parts.joinToString(" • "),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Synopsis that shows 4 lines and expands on tap. */
@Composable
private fun Synopsis(description: String, altTitles: List<String> = emptyList()) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (expanded && altTitles.isNotEmpty()) {
            Text(
                text = stringResource(KMR.strings.details_also_known_as, altTitles.joinToString(" · ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Text(
            text = stringResource(if (expanded) MR.strings.manga_info_collapse else MR.strings.manga_info_expand),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.End)
                .padding(top = 4.dp),
        )
    }
}

@Composable
private fun GenreChips(genres: List<String>, isManga: Boolean) {
    // C21 (idea from TachiyomiSY tag click → local search): tapping a genre opens the
    // matching library and searches it with the C7 syntax, e.g. genre:"Slice of Life".
    val navigator = LocalNavigator.currentOrThrow
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            genres.forEach { genre ->
                SuggestionChip(
                    onClick = {
                        KomiLibraryTab.show(manga = isManga)
                        navigator.popUntilRoot()
                        // App-wide scope: this screen's scope is cancelled by the pop above.
                        // The search is delivered once the home screen is shown again.
                        launchUI { HomeScreen.search("genre:\"$genre\"") }
                    },
                    label = { Text(genre, style = MaterialTheme.typography.bodySmall) },
                )
            }
        }
    }
}

/** "TV_SHORT" → "TV Short", "SPRING" → "Spring". Short words like TV/OVA stay uppercase. */
private fun humanize(value: String): String = value.split('_').joinToString(" ") { word ->
    if (word.length <= 3) word else word.lowercase().replaceFirstChar { it.uppercase() }
}

private fun statusLabel(status: String): StringResource? = when (status) {
    "FINISHED" -> KMR.strings.details_status_finished
    "RELEASING" -> KMR.strings.details_status_releasing
    "NOT_YET_RELEASED" -> KMR.strings.details_status_not_yet_released
    "CANCELLED" -> KMR.strings.details_status_cancelled
    "HIATUS" -> KMR.strings.details_status_hiatus
    else -> null
}

private fun relationLabel(type: String): StringResource = when (type) {
    "PREQUEL" -> KMR.strings.details_relation_prequel
    "SEQUEL" -> KMR.strings.details_relation_sequel
    "PARENT" -> KMR.strings.details_relation_parent
    "SIDE_STORY" -> KMR.strings.details_relation_side_story
    "SPIN_OFF" -> KMR.strings.details_relation_spin_off
    "ADAPTATION" -> KMR.strings.details_relation_adaptation
    "SOURCE" -> KMR.strings.details_relation_source
    else -> KMR.strings.details_relation_other
}

/** AniList list status → the upstream tracker status strings. */
internal fun userStatusLabel(status: String, isManga: Boolean): StringResource? = when (status) {
    "CURRENT" -> if (isManga) MR.strings.reading else AYMR.strings.watching
    "PLANNING" -> if (isManga) MR.strings.plan_to_read else AYMR.strings.plan_to_watch
    "COMPLETED" -> MR.strings.completed
    "PAUSED" -> MR.strings.paused
    "DROPPED" -> MR.strings.dropped
    "REPEATING" -> if (isManga) MR.strings.repeating else AYMR.strings.repeating_anime
    else -> null
}
