package komiyomi.trackeronly

import android.app.Application
import androidx.core.text.HtmlCompat
import eu.kanade.domain.track.anime.model.toDomainTrack
import eu.kanade.domain.track.manga.model.toDomainTrack
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.manga.MangaTrack
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistApi
import eu.kanade.tachiyomi.data.track.anilist.AnilistInterceptor
import eu.kanade.tachiyomi.data.track.anilist.dto.ALFuzzyDate
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.network.jsonMime
import komiyomi.domain.link.MediaLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import logcat.LogPriority
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.anime.interactor.CreateAnimeCategoryWithName
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.manga.interactor.CreateMangaCategoryWithName
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.track.anime.interactor.GetTracksPerAnime
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.manga.interactor.GetTracksPerManga
import tachiyomi.domain.track.manga.interactor.InsertMangaTrack
import tachiyomi.i18n.komiyomi.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Duration.Companion.minutes

/**
 * K13: "Import my AniList list". Fetches the logged-in user's anime and manga lists (paged) and
 * adds every title that isn't in the library yet as a tracker-only entry (K12), with its AniList
 * track saved directly from the list data (no extra API call per title).
 *
 * App-wide singleton so the import keeps going if the user leaves the settings screen.
 */
object AnilistListImport {

    sealed interface State {
        data object Idle : State

        /** [total] is 0 while the lists are still being downloaded. */
        data class Running(val done: Int, val total: Int) : State
        data class Done(val summary: Summary) : State
        data class Failed(val message: String?) : State
    }

    data class Summary(val addedAnime: Int, val addedManga: Int, val skipped: Int, val failed: Int)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * @param statusCategories put each title in a category named after its list status.
     * @param customListCategories also put titles in categories named after their AniList custom lists.
     */
    fun start(statusCategories: Boolean, customListCategories: Boolean = false) {
        if (_state.value is State.Running) return
        _state.value = State.Running(0, 0)
        scope.launch {
            _state.value = try {
                val summary = Importer().run(statusCategories, customListCategories) { done, total ->
                    _state.value = State.Running(done, total)
                }
                State.Done(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "AniList import failed" }
                State.Failed(e.message)
            }
        }
    }

    /** Back to [State.Idle] after the summary was shown. */
    fun reset() {
        if (_state.value !is State.Running) _state.value = State.Idle
    }

    private class Importer(
        private val trackerManager: TrackerManager = Injekt.get(),
        private val mediaLinks: MediaLinks = Injekt.get(),
        private val entries: TrackerOnlyEntries = TrackerOnlyEntries(),
        private val getAnime: GetAnime = Injekt.get(),
        private val getManga: GetManga = Injekt.get(),
        private val getTracksPerAnime: GetTracksPerAnime = Injekt.get(),
        private val getTracksPerManga: GetTracksPerManga = Injekt.get(),
        private val insertAnimeTrack: InsertAnimeTrack = Injekt.get(),
        private val insertMangaTrack: InsertMangaTrack = Injekt.get(),
        private val getAnimeCategories: GetAnimeCategories = Injekt.get(),
        private val getMangaCategories: GetMangaCategories = Injekt.get(),
        private val createAnimeCategory: CreateAnimeCategoryWithName = Injekt.get(),
        private val createMangaCategory: CreateMangaCategoryWithName = Injekt.get(),
        private val context: Application = Injekt.get(),
        private val setAnimeCategories: SetAnimeCategories = Injekt.get(),
        private val setMangaCategories: SetMangaCategories = Injekt.get(),
    ) {
        private val anilist = trackerManager.aniList
        private val json = Json { ignoreUnknownKeys = true }

        // AniList allows ~30 requests/minute right now; stay under it.
        private val client = Injekt.get<NetworkHelper>().client.newBuilder()
            .rateLimit(permits = 25, period = 1.minutes)
            .addInterceptor(AnilistInterceptor(anilist, anilist.getPassword()))
            .build()

        suspend fun run(
            statusCategories: Boolean,
            customListCategories: Boolean,
            onProgress: (Int, Int) -> Unit,
        ): Summary {
            check(anilist.isLoggedIn) { context.stringResource(KMR.strings.import_anilist_login_first) }
            val userId = anilist.getUsername().toInt()
            val animeList = fetchList(userId, "ANIME")
            val mangaList = fetchList(userId, "MANGA")
            val total = animeList.size + mangaList.size
            onProgress(0, total)

            val animeInLibrary = trackedRemoteIds(isAnime = true)
            val mangaInLibrary = trackedRemoteIds(isAnime = false)
            var addedAnime = 0
            var addedManga = 0
            var skipped = 0
            var failed = 0
            var done = 0
            for ((isAnime, list) in listOf(true to animeList, false to mangaList)) {
                val inLibrary = if (isAnime) animeInLibrary else mangaInLibrary
                for (item in list) {
                    try {
                        if (item.media.id in inLibrary || isLinked(isAnime, item.media.id)) {
                            skipped++
                            // Already in the library: still sort it into its custom lists
                            if (customListCategories) {
                                mediaLinks.get(isAnime, anilist.id, item.media.id)?.let {
                                    addCustomListCategories(isAnime, it.entryId, item)
                                }
                            }
                        } else {
                            val categories = if (statusCategories) listOf(categoryFor(isAnime, item.status)) else null
                            val entryId = entries.add(item.toTrackerTitle(isAnime), categories)
                            if (customListCategories) addCustomListCategories(isAnime, entryId, item)
                            if (isAnime) {
                                insertAnimeTrack.await(item.toAnimeTrack(entryId))
                                addedAnime++
                            } else {
                                insertMangaTrack.await(item.toMangaTrack(entryId))
                                addedManga++
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logcat(LogPriority.WARN, e) { "Could not import AniList ${item.media.id}" }
                        failed++
                    }
                    onProgress(++done, total)
                }
            }
            return Summary(addedAnime, addedManga, skipped, failed)
        }

        private suspend fun fetchList(userId: Int, type: String): List<ListItem> {
            val items = mutableListOf<ListItem>()
            var page = 1
            do {
                val body = buildJsonObject {
                    put("query", LIST_QUERY)
                    put(
                        "variables",
                        buildJsonObject {
                            put("userId", userId)
                            put("type", type)
                            put("page", page)
                        },
                    )
                }
                val result = client.newCall(POST(API_URL, body = body.toString().toRequestBody(jsonMime)))
                    .await()
                    .use { response ->
                        if (!response.isSuccessful) throw HttpException(response.code)
                        json.decodeFromString<ListResponse>(response.body.string()).data.page
                    }
                items += result.mediaList
                page++
            } while (result.pageInfo.hasNextPage && page <= MAX_PAGES)
            return items
        }

        /** AniList ids that already have a favorite library entry with an AniList track. */
        private suspend fun trackedRemoteIds(isAnime: Boolean): Set<Long> {
            val trackerId = anilist.id
            return if (isAnime) {
                getTracksPerAnime.subscribe().first()
                    .flatMap { (entryId, tracks) ->
                        tracks.filter { it.trackerId == trackerId }.map { it.remoteId to entryId }
                    }
                    .filter { (_, entryId) -> getAnime.await(entryId)?.favorite == true }
                    .map { it.first }
                    .toSet()
            } else {
                getTracksPerManga.subscribe().first()
                    .flatMap { (entryId, tracks) ->
                        tracks.filter { it.trackerId == trackerId }.map { it.remoteId to entryId }
                    }
                    .filter { (_, entryId) -> getManga.await(entryId)?.favorite == true }
                    .map { it.first }
                    .toSet()
            }
        }

        private suspend fun isLinked(isAnime: Boolean, remoteId: Long): Boolean {
            val link = mediaLinks.get(isAnime, anilist.id, remoteId) ?: return false
            val entry = if (isAnime) getAnime.await(link.entryId)?.favorite else getManga.await(link.entryId)?.favorite
            return entry == true
        }

        private val categoryCache = mutableMapOf<Pair<Boolean, String>, Long>()

        /** Adds the entry to a category per enabled AniList custom list (keeps its other categories). */
        private suspend fun addCustomListCategories(isAnime: Boolean, entryId: Long, item: ListItem) {
            val names = item.customLists.orEmpty().filter { it.enabled }.map { it.name }
            if (names.isEmpty()) return
            val wanted = names.map { categoryNamed(isAnime, it) }
            if (isAnime) {
                val current = getAnimeCategories.await(entryId).filterNot { it.isSystemCategory }.map { it.id }
                setAnimeCategories.await(entryId, (current + wanted).distinct())
            } else {
                val current = getMangaCategories.await(entryId).filterNot { it.isSystemCategory }.map { it.id }
                setMangaCategories.await(entryId, (current + wanted).distinct())
            }
        }

        /** Finds or creates the category for an AniList list status, e.g. "Planning". */
        private suspend fun categoryFor(isAnime: Boolean, status: String): Long {
            val name = context.stringResource(
                when (status) {
                    "CURRENT" -> if (isAnime) KMR.strings.import_status_watching else KMR.strings.import_status_reading
                    "COMPLETED" -> KMR.strings.import_status_completed
                    "PAUSED" -> KMR.strings.import_status_paused
                    "DROPPED" -> KMR.strings.import_status_dropped
                    "REPEATING" ->
                        if (isAnime) KMR.strings.import_status_rewatching else KMR.strings.import_status_rereading
                    else -> KMR.strings.import_status_planning
                },
            )
            return categoryNamed(isAnime, name)
        }

        /** Finds or creates a category with this name. */
        private suspend fun categoryNamed(isAnime: Boolean, name: String): Long {
            categoryCache[isAnime to name]?.let { return it }
            suspend fun find(): Long? = if (isAnime) {
                getAnimeCategories.await().firstOrNull { !it.isSystemCategory && it.name.equals(name, true) }?.id
            } else {
                getMangaCategories.await().firstOrNull { !it.isSystemCategory && it.name.equals(name, true) }?.id
            }
            val id = find() ?: run {
                if (isAnime) createAnimeCategory.await(name) else createMangaCategory.await(name)
                requireNotNull(find()) { "Could not create category $name" }
            }
            categoryCache[isAnime to name] = id
            return id
        }

        private fun ListItem.toTrackerTitle(isAnime: Boolean) = TrackerTitle(
            remoteId = media.id,
            isAnime = isAnime,
            title = media.title.userPreferred,
            coverUrl = media.coverImage?.large,
            description = media.description
                ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim() },
            genres = media.genres.orEmpty(),
            status = media.status,
        )

        // Same values as Aniyomi's ALUserAnime/ALUserManga.toTrack().
        private fun ListItem.toAnimeTrack(entryId: Long) = AnimeTrack.create(anilist.id).apply {
            anime_id = entryId
            remote_id = media.id
            library_id = this@toAnimeTrack.id
            title = media.title.userPreferred
            status = when (this@toAnimeTrack.status) {
                "CURRENT" -> Anilist.WATCHING
                "COMPLETED" -> Anilist.COMPLETED
                "PAUSED" -> Anilist.ON_HOLD
                "DROPPED" -> Anilist.DROPPED
                "REPEATING" -> Anilist.REWATCHING
                else -> Anilist.PLAN_TO_WATCH
            }
            score = scoreRaw.toDouble()
            last_episode_seen = progress.toDouble()
            total_episodes = media.episodes ?: 0
            started_watching_date = startedAt?.toEpochMilli() ?: 0
            finished_watching_date = completedAt?.toEpochMilli() ?: 0
            tracking_url = AnilistApi.animeUrl(media.id)
            private = this@toAnimeTrack.private
        }.toDomainTrack(idRequired = false)!!

        private fun ListItem.toMangaTrack(entryId: Long) = MangaTrack.create(anilist.id).apply {
            manga_id = entryId
            remote_id = media.id
            library_id = this@toMangaTrack.id
            title = media.title.userPreferred
            status = when (this@toMangaTrack.status) {
                "CURRENT" -> Anilist.READING
                "COMPLETED" -> Anilist.COMPLETED
                "PAUSED" -> Anilist.ON_HOLD
                "DROPPED" -> Anilist.DROPPED
                "REPEATING" -> Anilist.REREADING
                else -> Anilist.PLAN_TO_READ
            }
            score = scoreRaw.toDouble()
            last_chapter_read = progress.toDouble()
            total_chapters = media.chapters ?: 0
            started_reading_date = startedAt?.toEpochMilli() ?: 0
            finished_reading_date = completedAt?.toEpochMilli() ?: 0
            tracking_url = AnilistApi.mangaUrl(media.id)
            private = this@toMangaTrack.private
        }.toDomainTrack(idRequired = false)!!
    }

    @Serializable
    private class ListResponse(val data: ListData)

    @Serializable
    private class ListData(@SerialName("Page") val page: ListPage)

    @Serializable
    private class ListPage(val pageInfo: PageInfo, val mediaList: List<ListItem>)

    @Serializable
    private class PageInfo(val hasNextPage: Boolean)

    @Serializable
    private class ListItem(
        val id: Long,
        val status: String,
        val scoreRaw: Int = 0,
        val progress: Int = 0,
        val private: Boolean = false,
        val startedAt: ALFuzzyDate? = null,
        val completedAt: ALFuzzyDate? = null,
        val media: ListMedia,
        val customLists: List<CustomList>? = null,
    )

    @Serializable
    private class CustomList(val name: String, val enabled: Boolean = false)

    @Serializable
    private class ListMedia(
        val id: Long,
        val title: ListTitle,
        val coverImage: ListCover? = null,
        val description: String? = null,
        val genres: List<String>? = null,
        val status: String? = null,
        val episodes: Long? = null,
        val chapters: Long? = null,
    )

    @Serializable
    private class ListTitle(val userPreferred: String)

    @Serializable
    private class ListCover(val large: String? = null)

    private const val API_URL = "https://graphql.anilist.co/"

    // Safety stop: 100 pages × 50 = 5000 titles per type.
    private const val MAX_PAGES = 100

    private val LIST_QUERY = """
        query (${'$'}userId: Int, ${'$'}type: MediaType, ${'$'}page: Int) {
          Page(page: ${'$'}page, perPage: 50) {
            pageInfo { hasNextPage }
            mediaList(userId: ${'$'}userId, type: ${'$'}type, sort: MEDIA_ID) {
              id
              status
              scoreRaw: score(format: POINT_100)
              progress
              private
              customLists(asArray: true)
              startedAt { year month day }
              completedAt { year month day }
              media {
                id
                title { userPreferred }
                coverImage { large }
                description(asHtml: false)
                genres
                status
                episodes
                chapters
              }
            }
          }
        }
    """.trimIndent()
}
