package komiyomi.catalog.mal

import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListInterceptor
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import komiyomi.catalog.CatalogAiring
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.CatalogRecommendation
import komiyomi.catalog.CatalogRelation
import komiyomi.catalog.CatalogUserEntry
import komiyomi.catalog.DiscoverSection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.core.common.util.lang.withIOContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes

/**
 * K14: Discover, Search, title details and "More like this" from MyAnimeList, through the public
 * Jikan v4 API (no key, no login). Values are converted to the AniList-style raw values the UI
 * already understands ("RELEASING", "SEQUEL", ...), so the screens don't need to know the source.
 *
 * Jikan allows about 3 requests/second and 60/minute: requests go out one at a time with a small
 * gap, and results are cached in memory for [CACHE_TTL_MS].
 *
 * The airing calendar and "For you" stay on AniList, so [airingSchedule] and [airedEpisodes] are empty here.
 */
class MalCatalogProvider(
    private val baseClient: OkHttpClient = Injekt.get<NetworkHelper>().client,
) : CatalogProvider {

    override val trackerId: Long = CatalogProvider.MAL

    // Second safety net on top of the one-at-a-time gap below.
    private val client = baseClient.newBuilder()
        .rateLimit(permits = 55, period = 1.minutes)
        .build()

    private val mal by lazy { Injekt.get<TrackerManager>().myAnimeList }

    private val json = Json { ignoreUnknownKeys = true }

    private class CacheEntry<T>(val value: T, val time: Long = System.currentTimeMillis()) {
        fun isFresh() = System.currentTimeMillis() - time < CACHE_TTL_MS
    }

    private val discoverCache = ConcurrentHashMap<Boolean, CacheEntry<Map<DiscoverSection, List<CatalogMedia>>>>()
    private val searchCache = ConcurrentHashMap<String, CacheEntry<List<CatalogMedia>>>()

    // Key = "isManga:id" (anime and manga IDs overlap on MyAnimeList).
    private val detailsCache = ConcurrentHashMap<String, CacheEntry<CatalogDetails>>()
    private val recommendationsCache = ConcurrentHashMap<String, CacheEntry<List<CatalogRecommendation>>>()

    private val requestMutex = Mutex()
    private var lastRequestAt = 0L

    override suspend fun discover(isManga: Boolean): Map<DiscoverSection, List<CatalogMedia>> {
        discoverCache[isManga]?.takeIf { it.isFresh() }?.let { return it.value }

        val result = if (isManga) {
            // Manga has no seasons: "This season" = started since the current quarter began.
            val today = LocalDate.now()
            val seasonStart = LocalDate.of(today.year, (today.monthValue - 1) / 3 * 3 + 1, 1)
            mapOf(
                DiscoverSection.TRENDING to list("top/manga", "filter" to "publishing"),
                DiscoverSection.THIS_SEASON to list(
                    "manga",
                    "start_date" to seasonStart.toString(),
                    "order_by" to "members",
                    "sort" to "desc",
                ),
                DiscoverSection.POPULAR to list("top/manga", "filter" to "bypopularity"),
                DiscoverSection.UPCOMING to list("top/manga", "filter" to "upcoming"),
            ).mapValues { (_, items) -> items.toMedia(isManga = true) }
        } else {
            mapOf(
                DiscoverSection.TRENDING to list("top/anime", "filter" to "airing"),
                DiscoverSection.THIS_SEASON to list("seasons/now"),
                DiscoverSection.POPULAR to list("top/anime", "filter" to "bypopularity"),
                DiscoverSection.UPCOMING to list("seasons/upcoming"),
            ).mapValues { (_, items) -> items.toMedia(isManga = false) }
        }
        discoverCache[isManga] = CacheEntry(result)
        return result
    }

    override suspend fun search(query: String, isManga: Boolean): List<CatalogMedia> {
        val key = "$isManga:${query.trim().lowercase()}"
        searchCache[key]?.takeIf { it.isFresh() }?.let { return it.value }

        val result = list(if (isManga) "manga" else "anime", "q" to query.trim()).toMedia(isManga)
        if (searchCache.size > MAX_CACHE) searchCache.clear()
        searchCache[key] = CacheEntry(result)
        return result
    }

    override suspend fun details(id: Long, isManga: Boolean): CatalogDetails {
        val key = "$isManga:$id"
        detailsCache[key]?.takeIf { it.isFresh() }?.let { return it.value }

        val type = if (isManga) "manga" else "anime"
        val m = get<OneResponse>(url("$type/$id/full")).data
        val result = CatalogDetails(
            id = m.malId,
            isManga = isManga,
            title = m.title.orEmpty(),
            titleEnglish = m.titleEnglish,
            titleNative = m.titleJapanese,
            coverUrl = m.images?.cover(),
            bannerUrl = null,
            format = m.type?.let(::toFormat),
            status = m.status?.let(::toStatus),
            season = m.season?.uppercase(),
            year = m.year ?: (if (isManga) m.published else m.aired)?.prop?.from?.year,
            count = if (isManga) m.chapters else m.episodes,
            genres = m.genres.map { it.name },
            score = m.score?.let { (it * 10).toInt() },
            description = m.synopsis
                ?.replace("[Written by MAL Rewrite]", "")
                ?.trim()
                ?.ifBlank { null },
            studios = m.studios.map { it.name },
            relations = m.relations
                .flatMap { relation -> relation.entry.map { relation.relation.orEmpty() to it } }
                .filter { (_, entry) -> entry.type == "anime" || entry.type == "manga" }
                .map { (relation, entry) -> toRelationType(relation) to entry }
                .sortedBy { (type, _) -> RELATION_ORDER.indexOf(type).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                .map { (relationType, entry) ->
                    CatalogRelation(
                        type = relationType,
                        // Jikan has no covers for related titles.
                        media = entry.toMedia(isManga = entry.type == "manga"),
                    )
                },
            url = m.url ?: siteUrl(id, isManga),
            titleRomaji = m.title,
            synonyms = m.titleSynonyms,
            malId = m.malId,
            trackerId = trackerId,
        )
        if (detailsCache.size > MAX_CACHE) detailsCache.clear()
        detailsCache[key] = CacheEntry(result)
        return result
    }

    /**
     * Read-only list status from the official MyAnimeList API, only when logged in to the
     * MyAnimeList tracker. Not cached: it changes when the user updates their list.
     */
    override val canEditUserEntry: Boolean get() = mal.isLoggedIn

    override suspend fun saveUserEntry(id: Long, isManga: Boolean, entry: CatalogUserEntry): CatalogUserEntry {
        val authClient = baseClient.newBuilder()
            .addInterceptor(MyAnimeListInterceptor(mal))
            .build()
        val repeating = entry.status == "REPEATING"
        val malStatus = when (entry.status) {
            "CURRENT", "REPEATING" -> if (isManga) "reading" else "watching"
            "COMPLETED" -> "completed"
            "PAUSED" -> "on_hold"
            "DROPPED" -> "dropped"
            else -> if (isManga) "plan_to_read" else "plan_to_watch"
        }
        val form = FormBody.Builder()
            .add("status", malStatus)
            .add(if (isManga) "num_chapters_read" else "num_watched_episodes", entry.progress.toString())
            .add("score", (entry.score ?: 0.0).toInt().coerceIn(0, 10).toString())
            .add(if (isManga) "is_rereading" else "is_rewatching", repeating.toString())
            .build()
        val url = "$MAL_API_URL/${if (isManga) "manga" else "anime"}/$id/my_list_status"
        val saved = withIOContext {
            authClient.newCall(Request.Builder().url(url).put(form).build()).await().use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                json.decodeFromString<MalListStatus>(response.body.string())
            }
        }
        return CatalogUserEntry(
            status = toListStatus(saved),
            progress = (if (isManga) saved.numChaptersRead else saved.numEpisodesWatched) ?: 0,
            score = saved.score?.takeIf { it > 0 }?.toDouble(),
        )
    }

    override suspend fun userEntry(id: Long, isManga: Boolean): CatalogUserEntry? {
        if (!mal.isLoggedIn) return null
        val authClient = baseClient.newBuilder()
            .addInterceptor(MyAnimeListInterceptor(mal))
            .build()
        val url = "$MAL_API_URL/${if (isManga) "manga" else "anime"}/$id".toHttpUrl().newBuilder()
            .addQueryParameter("fields", "my_list_status")
            .build()
        val status = withIOContext {
            authClient.newCall(GET(url.toString())).await().use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                json.decodeFromString<MalListItem>(response.body.string())
            }
        }.myListStatus ?: return null
        return CatalogUserEntry(
            status = toListStatus(status),
            progress = (if (isManga) status.numChaptersRead else status.numEpisodesWatched) ?: 0,
            score = status.score?.takeIf { it > 0 }?.toDouble(),
        )
    }

    override suspend fun recommendations(
        id: Long,
        isManga: Boolean,
        background: Boolean,
    ): List<CatalogRecommendation> {
        val key = "$isManga:$id"
        recommendationsCache[key]?.takeIf { it.isFresh() }?.let { return it.value }

        val type = if (isManga) "manga" else "anime"
        val result = get<RecommendationsResponse>(url("$type/$id/recommendations")).data
            .map { CatalogRecommendation(media = it.entry.toMedia(isManga), rating = it.votes) }
            .distinctBy { it.media.id }
        if (recommendationsCache.size > MAX_CACHE) recommendationsCache.clear()
        recommendationsCache[key] = CacheEntry(result)
        return result
    }

    // D1/D2 stay on AniList (see CatalogProvider.default).
    override suspend fun airingSchedule(days: Int): List<CatalogAiring> = emptyList()

    override suspend fun airedEpisodes(mediaIds: Collection<Long>, from: Long, to: Long): List<CatalogAiring> =
        emptyList()

    // IDs here already are MyAnimeList IDs.
    override suspend fun fromMalIds(malIds: List<Long>, isManga: Boolean): List<CatalogMedia> =
        malIds.mapNotNull { malId ->
            try {
                val d = details(malId, isManga)
                CatalogMedia(d.id, d.title, d.coverUrl, d.isManga, d.score, trackerId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }

    override suspend fun matchTitles(titles: List<String>, isManga: Boolean): List<CatalogMedia> =
        titles.mapNotNull { title -> search(title, isManga).firstOrNull() }

    // -- Requests --------------------------------------------------------------------------------

    private suspend fun list(path: String, vararg params: Pair<String, String>): List<JikanMedia> {
        val url = url(path).newBuilder().apply {
            addQueryParameter("sfw", "true")
            addQueryParameter("limit", PER_PAGE.toString())
            params.forEach { (name, value) -> addQueryParameter(name, value) }
        }.build()
        // seasons/now can list the same title twice.
        return get<ListResponse>(url).data.distinctBy { it.malId }
    }

    private fun url(path: String): HttpUrl = "$JIKAN_API_URL/$path".toHttpUrl()

    /** One Jikan request at a time, at least [MIN_GAP_MS] apart. */
    private suspend inline fun <reified T> get(url: HttpUrl): T = requestMutex.withLock {
        val wait = lastRequestAt + MIN_GAP_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        try {
            withIOContext {
                client.newCall(GET(url.toString())).await().use { response ->
                    if (!response.isSuccessful) throw HttpException(response.code)
                    json.decodeFromString<T>(response.body.string())
                }
            }
        } finally {
            lastRequestAt = System.currentTimeMillis()
        }
    }

    // -- Mapping ---------------------------------------------------------------------------------

    private fun List<JikanMedia>.toMedia(isManga: Boolean) = map {
        CatalogMedia(
            id = it.malId,
            title = it.title.orEmpty(),
            coverUrl = it.images?.cover(),
            isManga = isManga,
            score = it.score?.let { score -> (score * 10).toInt() },
            trackerId = trackerId,
        )
    }

    private fun JikanEntry.toMedia(isManga: Boolean) = CatalogMedia(
        id = malId,
        title = title ?: name.orEmpty(),
        coverUrl = images?.cover(),
        isManga = isManga,
        score = null,
        trackerId = trackerId,
    )

    private fun JikanImages.cover(): String? =
        jpg?.largeImageUrl ?: jpg?.imageUrl ?: webp?.largeImageUrl ?: webp?.imageUrl

    /** Jikan type → AniList-style format, e.g. "Light Novel" → "NOVEL". */
    private fun toFormat(type: String): String = when (type) {
        "Light Novel" -> "NOVEL"
        else -> type.uppercase().replace(' ', '_').replace('-', '_')
    }

    /** Jikan status → AniList-style status. */
    private fun toStatus(status: String): String? = when (status) {
        "Currently Airing", "Publishing" -> "RELEASING"
        "Finished Airing", "Finished" -> "FINISHED"
        "Not yet aired", "Not yet published" -> "NOT_YET_RELEASED"
        "On Hiatus" -> "HIATUS"
        "Discontinued" -> "CANCELLED"
        else -> null
    }

    /** Jikan relation → AniList-style relation type. */
    private fun toRelationType(relation: String): String = when (relation) {
        "Prequel" -> "PREQUEL"
        "Sequel" -> "SEQUEL"
        "Parent story", "Full story" -> "PARENT"
        "Side story" -> "SIDE_STORY"
        "Spin-off" -> "SPIN_OFF"
        "Adaptation" -> "ADAPTATION"
        else -> "OTHER"
    }

    /** MyAnimeList list status → AniList-style list status (what the details screen shows). */
    private fun toListStatus(status: MalListStatus): String = when {
        status.isRewatching == true || status.isRereading == true -> "REPEATING"
        else -> when (status.status) {
            "watching", "reading" -> "CURRENT"
            "completed" -> "COMPLETED"
            "on_hold" -> "PAUSED"
            "dropped" -> "DROPPED"
            "plan_to_watch", "plan_to_read" -> "PLANNING"
            else -> status.status.orEmpty()
        }
    }

    // -- DTOs ------------------------------------------------------------------------------------

    @Serializable
    private data class ListResponse(val data: List<JikanMedia> = emptyList())

    @Serializable
    private data class OneResponse(val data: JikanMedia)

    @Serializable
    private data class RecommendationsResponse(val data: List<JikanRecommendation> = emptyList())

    @Serializable
    private data class JikanRecommendation(val entry: JikanEntry, val votes: Int = 0)

    @Serializable
    private data class JikanMedia(
        @SerialName("mal_id") val malId: Long,
        val url: String? = null,
        val images: JikanImages? = null,
        val title: String? = null,
        @SerialName("title_english") val titleEnglish: String? = null,
        @SerialName("title_japanese") val titleJapanese: String? = null,
        @SerialName("title_synonyms") val titleSynonyms: List<String> = emptyList(),
        val type: String? = null,
        val status: String? = null,
        val season: String? = null,
        val year: Int? = null,
        val episodes: Int? = null,
        val chapters: Int? = null,
        val score: Double? = null,
        val synopsis: String? = null,
        val genres: List<JikanNamed> = emptyList(),
        val studios: List<JikanNamed> = emptyList(),
        val relations: List<JikanRelation> = emptyList(),
        val aired: JikanDates? = null,
        val published: JikanDates? = null,
    )

    @Serializable
    private data class JikanImages(val jpg: JikanImage? = null, val webp: JikanImage? = null)

    @Serializable
    private data class JikanImage(
        @SerialName("image_url") val imageUrl: String? = null,
        @SerialName("large_image_url") val largeImageUrl: String? = null,
    )

    @Serializable
    private data class JikanNamed(val name: String)

    @Serializable
    private data class JikanRelation(val relation: String? = null, val entry: List<JikanEntry> = emptyList())

    /** A short title reference: relations use [name], recommendations use [title] and [images]. */
    @Serializable
    private data class JikanEntry(
        @SerialName("mal_id") val malId: Long,
        val type: String? = null,
        val name: String? = null,
        val title: String? = null,
        val images: JikanImages? = null,
    )

    @Serializable
    private data class JikanDates(val prop: JikanDateProp? = null)

    @Serializable
    private data class JikanDateProp(val from: JikanDate? = null)

    @Serializable
    private data class JikanDate(val year: Int? = null)

    @Serializable
    private data class MalListItem(@SerialName("my_list_status") val myListStatus: MalListStatus? = null)

    @Serializable
    private data class MalListStatus(
        val status: String? = null,
        val score: Int? = null,
        @SerialName("num_episodes_watched") val numEpisodesWatched: Int? = null,
        @SerialName("num_chapters_read") val numChaptersRead: Int? = null,
        @SerialName("is_rewatching") val isRewatching: Boolean? = null,
        @SerialName("is_rereading") val isRereading: Boolean? = null,
    )

    companion object {
        private const val JIKAN_API_URL = "https://api.jikan.moe/v4"
        private const val MAL_API_URL = "https://api.myanimelist.net/v2"
        private const val PER_PAGE = 20
        private const val MAX_CACHE = 50
        private const val CACHE_TTL_MS = 30 * 60 * 1000L

        // ~2.5 requests/second at most, under Jikan's 3/second.
        private const val MIN_GAP_MS = 400L

        private val RELATION_ORDER = listOf("PREQUEL", "SEQUEL", "PARENT", "SIDE_STORY", "SPIN_OFF", "ADAPTATION")

        fun siteUrl(id: Long, isManga: Boolean) =
            "https://myanimelist.net/${if (isManga) "manga" else "anime"}/$id"
    }
}
