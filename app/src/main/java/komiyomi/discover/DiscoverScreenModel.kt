package komiyomi.discover

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.catalog.CatalogAiring
import komiyomi.catalog.CatalogError
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.DiscoverSection
import komiyomi.catalog.KomiCatalogPreferences
import komiyomi.catalog.anilist.AnilistCatalogProvider
import komiyomi.catalog.toCatalogError
import komiyomi.discover.feed.DiscoverFeedLoader
import komiyomi.discover.feed.FeedItem
import komiyomi.discover.feed.FeedRow
import komiyomi.discover.feed.KomiFeedPreferences
import komiyomi.domain.link.MediaLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate
import java.time.ZoneId

class DiscoverScreenModel(
    // K14: null = the provider picked in Settings → Advanced (read on every load).
    private val providerOverride: CatalogProvider? = null,
    private val catalogPreferences: KomiCatalogPreferences = KomiCatalogPreferences(),
    private val forYouRecommender: ForYouRecommender = ForYouRecommender(),
    private val feedLoader: DiscoverFeedLoader = DiscoverFeedLoader(),
    private val feedPreferences: KomiFeedPreferences = KomiFeedPreferences(),
    private val cache: DiscoverCache = DiscoverCache(),
) : StateScreenModel<DiscoverScreenModel.State>(State()) {

    private var loadJob: Job? = null
    private var forYouJob: Job? = null
    private var feedJob: Job? = null
    private var airingJob: Job? = null

    private val provider: CatalogProvider get() = providerOverride ?: CatalogProvider.selected()

    init {
        load()
        observeFeed()
        // K14: reload when the user switches the data source.
        screenModelScope.launch {
            catalogPreferences.dataSource().changes().drop(1).collect { load() }
        }
    }

    fun setManga(isManga: Boolean) {
        if (isManga == state.value.isManga) return
        mutableState.update { it.copy(isManga = isManga) }
        load()
        observeFeed()
    }

    // C3: "From your sources" rows, after the AniList rows. Off by default; reloads when the
    // switch or the feed list changes. Each row loads on its own, so a slow source never blocks the rest.
    private fun observeFeed() {
        val anime = !state.value.isManga
        feedJob?.cancel()
        mutableState.update { it.copy(feedRows = emptyList()) }
        feedJob = screenModelScope.launch {
            combine(feedPreferences.enabled().changes(), feedLoader.feeds(anime)) { enabled, feeds ->
                if (enabled) feeds else emptyList()
            }
                .distinctUntilChanged()
                .collectLatest { feeds ->
                    mutableState.update { state ->
                        state.copy(feedRows = feeds.map { FeedRow(it, feedLoader.rowTitle(anime, it), null) })
                    }
                    coroutineScope {
                        feeds.forEach { feed ->
                            launch {
                                val items = try {
                                    feedLoader.load(anime, feed)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    logcat(LogPriority.WARN, e) { "Failed to load feed ${feed.id}" }
                                    emptyList()
                                }
                                mutableState.update { state ->
                                    state.copy(
                                        feedRows = state.feedRows.map {
                                            if (it.feed.id ==
                                                feed.id
                                            ) {
                                                it.copy(items = items)
                                            } else {
                                                it
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
        }
    }

    /** Local entry id for a tapped feed item (saved to the DB on first open), or null on error. */
    suspend fun feedItemToLocalId(item: FeedItem): Long? = try {
        feedLoader.toLocalId(item)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logcat(LogPriority.WARN, e) { "Failed to open feed item" }
        null
    }

    /** Pull down to refresh: always asks the internet, and reloads the "From your sources" rows too. */
    fun refresh() {
        load(force = true)
        observeFeed()
    }

    /**
     * Shows the saved rows first (if any). Asks the internet only when they are older than
     * 6 hours, there are none, or [force]. If that fails, the saved rows stay and [State.isOffline] is set.
     */
    fun load(force: Boolean = false) {
        val isManga = state.value.isManga
        val trackerId = provider.trackerId
        loadJob?.cancel()
        forYouJob?.cancel()
        // The saved rows are read inside the job (off the main thread); For you / Airing wait for it.
        loadJob = screenModelScope.launch {
            val cached = cache.read(trackerId, isManga)
            mutableState.update {
                it.copy(
                    content = if (cached != null) Content.Success(cached.sections) else Content.Loading,
                    forYou = cached?.forYou.orEmpty(),
                    isOffline = false,
                    isRefreshing = cached != null && (force || !cached.isFresh),
                )
            }
            // Fresh saved rows: skip the main request, but still load the personal rows below
            // (they used to be skipped too, so "For you" / "Airing today" stayed hidden)
            val needsLoad = cached == null || !cached.isFresh || force
            if (!needsLoad) return@launch
            try {
                val sections = provider.discover(isManga)
                val entry = DiscoverCache.Entry(System.currentTimeMillis(), sections, cached?.forYou.orEmpty())
                cache.write(trackerId, isManga, entry)
                mutableState.update { it.copy(content = Content.Success(sections)) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update {
                    if (cached != null) {
                        it.copy(isOffline = true)
                    } else {
                        it.copy(content = Content.Error(e.toCatalogError()))
                    }
                }
            }
            mutableState.update { it.copy(isRefreshing = false) }
        }
        loadForYou(isManga, trackerId)
        loadAiringToday(isManga)
    }

    // "Airing today": episodes of titles on your list / in your library that air today (local time),
    // earlier ones first. Anime only, AniList only; hidden when empty or on error.
    private fun loadAiringToday(isManga: Boolean) {
        airingJob?.cancel()
        mutableState.update { it.copy(airingToday = emptyList()) }
        if (isManga) return
        airingJob = screenModelScope.launch {
            loadJob?.join()
            val today = try {
                val anilist = CatalogProvider.default
                val zone = ZoneId.systemDefault()
                val start = LocalDate.now(zone).atStartOfDay(zone).toEpochSecond()
                val end = start + 24 * 60 * 60
                val now = System.currentTimeMillis() / 1000
                val links = Injekt.get<MediaLinks>()
                val libraryIds = links.getFavoriteLinks(isAnime = true, trackerId = TrackerManager.ANILIST)
                    .mapTo(HashSet()) { it.remoteId }
                // MyAnimeList-linked titles: AniList knows their MAL IDs
                val malIds = links.getFavoriteLinks(isAnime = true, trackerId = CatalogProvider.MAL).map { it.remoteId }
                if (malIds.isNotEmpty()) {
                    (anilist as AnilistCatalogProvider).mapIds(malIds, fromMal = true, isManga = false)
                        .values.toCollection(libraryIds)
                }
                val aired = if (libraryIds.isEmpty()) emptyList() else anilist.airedEpisodes(libraryIds, start, now)
                val upcoming = anilist.airingSchedule(1)
                    .filter { it.airingAt < end && (it.onList || it.media.id in libraryIds) }
                (aired + upcoming).distinctBy { it.media.id to it.episode }.sortedBy { it.airingAt }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Failed to load Airing today" }
                emptyList()
            }
            mutableState.update { it.copy(airingToday = today) }
        }
    }

    // K15: loaded after the main sections, so it never delays them; hidden when empty.
    // On error the saved "For you" row (if any) stays.
    private fun loadForYou(isManga: Boolean, trackerId: Long) {
        forYouJob = screenModelScope.launch {
            loadJob?.join()
            val forYou = try {
                forYouRecommender.forYou(isManga)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Failed to load For you" }
                return@launch
            }
            cache.read(trackerId, isManga)?.let { cache.write(trackerId, isManga, it.copy(forYou = forYou)) }
            mutableState.update { if (it.isManga == isManga) it.copy(forYou = forYou) else it }
            // "Because you liked X" (after For you, so its requests come second)
            val liked = runCatching { forYouRecommender.becauseYouLiked(isManga) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrNull()
            mutableState.update { if (it.isManga == isManga) it.copy(becauseLiked = liked) else it }
        }
    }

    data class State(
        val isManga: Boolean = false,
        val content: Content = Content.Loading,
        /** Saved rows are shown while new ones load (pull-to-refresh spinner). */
        val isRefreshing: Boolean = false,
        /** The internet request failed, so these are the saved rows. */
        val isOffline: Boolean = false,
        /** K15 "For you" row, shown first; empty = hidden. */
        val forYou: List<CatalogMedia> = emptyList(),
        /** "Because you liked X" row; null = hidden. */
        val becauseLiked: ForYouRecommender.BecauseLiked? = null,
        /** C3 feed rows, shown after the AniList rows; empty = hidden (the default). */
        val feedRows: List<FeedRow> = emptyList(),
        /** Episodes airing today for titles on your list; empty = hidden. */
        val airingToday: List<CatalogAiring> = emptyList(),
    )

    sealed interface Content {
        data object Loading : Content
        data class Error(val error: CatalogError) : Content
        data class Success(val sections: Map<DiscoverSection, List<CatalogMedia>>) : Content
    }
}
