package komiyomi.tracking

import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.manga.interactor.AddMangaTracks
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.manga.MangaTrack
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.HttpException
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.CatalogUserEntry
import komiyomi.catalog.anilist.AnilistCatalogProvider
import komiyomi.domain.link.MediaLink
import komiyomi.domain.link.MediaLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Move the library from AniList to MyAnimeList or back, in one go. For every library title linked
 * to the old tracker: find its ID on the new tracker (AniList knows each title's MAL ID), copy
 * status / progress / score to the new tracker's list, track it there, and link it so Discover,
 * Search and title pages show "In library". The old tracking is kept; nothing is deleted.
 *
 * Runs in its own scope, so leaving the screen doesn't stop it. [state] drives the screen.
 */
object KomiTrackerSwitch {

    const val ANILIST = TrackerManager.ANILIST
    const val MAL = CatalogProvider.MAL

    data class Item(
        val isManga: Boolean,
        val entryId: Long,
        val sourceId: Long,
        val title: String,
        val fromRemoteId: Long,
        val total: Long,
        /** Status / progress / score on the old tracker, or null if it was only linked, not tracked. */
        val entry: CatalogUserEntry?,
    )

    data class Plan(val from: Long, val to: Long, val toMove: List<Item>, val alreadyThere: Int)

    sealed interface State {
        data object Idle : State
        data object Preparing : State
        data class Ready(val plan: Plan) : State
        data class Running(val done: Int, val total: Int) : State
        data class Finished(val moved: Int, val alreadyThere: Int, val noMatch: Int, val failed: Int) : State
        data object Failed : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    fun isRunning() = job?.isActive == true

    /** Counts what would move to [to]. Does nothing while a move is running. */
    fun prepare(to: Long) {
        if (isRunning()) return
        job = scope.launch {
            _state.value = State.Preparing
            _state.value = try {
                State.Ready(buildPlan(from = if (to == MAL) ANILIST else MAL, to = to))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Tracker switch: could not read the library" }
                State.Failed
            }
        }
    }

    fun start(plan: Plan) {
        if (isRunning()) return
        job = scope.launch { run(plan) }
    }

    fun reset() {
        if (!isRunning()) _state.value = State.Idle
    }

    private suspend fun buildPlan(from: Long, to: Long): Plan {
        val trackerManager = Injekt.get<TrackerManager>()
        val fromTracker = trackerManager.get(from)
        val mediaLinks = Injekt.get<MediaLinks>()
        val items = mutableListOf<Item>()
        var already = 0

        val getMangaTracks = Injekt.get<GetMangaTracks>()
        Injekt.get<GetLibraryManga>().await().distinctBy { it.id }.forEach { lib ->
            val tracks = getMangaTracks.await(lib.id)
            val links = mediaLinks.getByEntry(false, lib.id)
            if (tracks.any { it.trackerId == to } || links.any { it.trackerId == to }) {
                already++
                return@forEach
            }
            val old = tracks.firstOrNull { it.trackerId == from }
            val remoteId = old?.remoteId ?: links.firstOrNull { it.trackerId == from }?.remoteId ?: return@forEach
            items += Item(
                isManga = true,
                entryId = lib.id,
                sourceId = lib.manga.source,
                title = old?.title?.takeIf { it.isNotBlank() } ?: lib.manga.title,
                fromRemoteId = remoteId,
                total = old?.totalChapters ?: 0,
                entry = old?.let {
                    CatalogUserEntry(
                        status = statusName(from, it.status),
                        progress = it.lastChapterRead.toInt(),
                        score = fromTracker?.mangaService?.get10PointScore(it)?.takeIf { s -> s > 0 },
                    )
                },
            )
        }

        val getAnimeTracks = Injekt.get<GetAnimeTracks>()
        Injekt.get<GetLibraryAnime>().await().distinctBy { it.id }.forEach { lib ->
            val tracks = getAnimeTracks.await(lib.id)
            val links = mediaLinks.getByEntry(true, lib.id)
            if (tracks.any { it.trackerId == to } || links.any { it.trackerId == to }) {
                already++
                return@forEach
            }
            val old = tracks.firstOrNull { it.trackerId == from }
            val remoteId = old?.remoteId ?: links.firstOrNull { it.trackerId == from }?.remoteId ?: return@forEach
            items += Item(
                isManga = false,
                entryId = lib.id,
                sourceId = lib.anime.source,
                title = old?.title?.takeIf { it.isNotBlank() } ?: lib.anime.title,
                fromRemoteId = remoteId,
                total = old?.totalEpisodes ?: 0,
                entry = old?.let {
                    CatalogUserEntry(
                        status = statusName(from, it.status),
                        progress = it.lastEpisodeSeen.toInt(),
                        score = fromTracker?.animeService?.get10PointScore(it)?.takeIf { s -> s > 0 },
                    )
                },
            )
        }
        return Plan(from, to, items, already)
    }

    private suspend fun run(plan: Plan) {
        val trackerManager = Injekt.get<TrackerManager>()
        val toTracker = trackerManager.get(plan.to) ?: return
        val provider = CatalogProvider.forTracker(plan.to)
        val anilist = CatalogProvider.default as AnilistCatalogProvider
        val mediaLinks = Injekt.get<MediaLinks>()
        val total = plan.toMove.size
        var done = 0
        var moved = 0
        var noMatch = 0
        var failed = 0
        _state.value = State.Running(0, total)

        // AniList allows about 90 requests a minute and each title takes 2–3, so go slower there.
        val pause = if (plan.to == ANILIST) 2_000L else 400L

        for ((isManga, group) in plan.toMove.groupBy { it.isManga }) {
            val idMap = try {
                anilist.mapIds(group.map { it.fromRemoteId }, fromMal = plan.from == MAL, isManga = isManga)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Tracker switch: ID lookup failed" }
                failed += group.size
                done += group.size
                _state.update { State.Running(done, total) }
                continue
            }

            for (item in group) {
                val newId = idMap[item.fromRemoteId]
                if (newId == null) {
                    noMatch++
                } else if (moveOne(item, newId, plan.to, toTracker, provider, mediaLinks)) {
                    moved++
                    delay(pause)
                } else {
                    failed++
                }
                done++
                _state.value = State.Running(done, total)
            }
        }
        _state.value = State.Finished(moved, plan.alreadyThere, noMatch, failed)
    }

    private suspend fun moveOne(
        item: Item,
        newId: Long,
        to: Long,
        toTracker: eu.kanade.tachiyomi.data.track.Tracker,
        provider: CatalogProvider,
        mediaLinks: MediaLinks,
    ): Boolean {
        repeat(2) { attempt ->
            try {
                // 1. Put the status / progress / score on the new tracker's list
                item.entry?.let { provider.saveUserEntry(newId, item.isManga, it) }
                // 2. Track it there (bind reads the list entry we just wrote)
                val url = trackingUrl(to, item.isManga, newId)
                if (item.isManga) {
                    val track = MangaTrack.create(to).apply {
                        manga_id = item.entryId
                        remote_id = newId
                        title = item.title
                        total_chapters = item.total
                        tracking_url = url
                    }
                    Injekt.get<AddMangaTracks>().bind(toTracker.mangaService, track, item.entryId)
                } else {
                    val track = AnimeTrack.create(to).apply {
                        anime_id = item.entryId
                        remote_id = newId
                        title = item.title
                        total_episodes = item.total
                        tracking_url = url
                    }
                    Injekt.get<AddAnimeTracks>().bind(toTracker.animeService, track, item.entryId)
                }
                // 3. Link it, for "In library" on Discover / Search / title pages
                mediaLinks.save(!item.isManga, MediaLink(to, newId, item.entryId, item.sourceId))
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (e.code == 429 && attempt == 0) {
                    delay(60_000) // rate limited: wait a minute, try once more
                } else {
                    logcat(LogPriority.WARN, e) { "Tracker switch: could not move ${item.title}" }
                    return false
                }
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Tracker switch: could not move ${item.title}" }
                return false
            }
        }
        return false
    }

    private fun trackingUrl(tracker: Long, isManga: Boolean, id: Long): String {
        val type = if (isManga) "manga" else "anime"
        return if (tracker == MAL) "https://myanimelist.net/$type/$id" else "https://anilist.co/$type/$id"
    }

    /** Local status code of [tracker] → the AniList-style name CatalogProvider.saveUserEntry takes. */
    private fun statusName(tracker: Long, status: Long): String = when (status) {
        1L, 11L -> "CURRENT"
        2L -> "COMPLETED"
        3L -> "PAUSED"
        4L -> "DROPPED"
        5L, 15L -> "PLANNING"
        6L, 16L -> if (tracker == MAL) "PLANNING" else "REPEATING"
        7L, 17L -> "REPEATING"
        else -> "PLANNING"
    }
}
