package komiyomi.catalog.anilist

import androidx.core.text.HtmlCompat
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.AnilistInterceptor
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.network.jsonMime
import komiyomi.catalog.CatalogAiring
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogFilter
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.CatalogRecommendation
import komiyomi.catalog.CatalogRelation
import komiyomi.catalog.CatalogUserEntry
import komiyomi.catalog.DiscoverSection
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes

/**
 * Reads public lists from the AniList GraphQL API (no login).
 * Results are cached in memory for [CACHE_TTL_MS] so switching tabs doesn't refetch.
 */
class AnilistCatalogProvider(
    baseClient: OkHttpClient = Injekt.get<NetworkHelper>().client,
) : CatalogProvider {

    override val trackerId: Long = TrackerManager.ANILIST

    // AniList allows ~30 requests/minute right now; stay under it (12 + 13 = 25).
    // On-screen requests get their own share, so a "For you" burst can't make a tapped title wait.
    private val client = baseClient.newBuilder()
        .rateLimit(permits = 12, period = 1.minutes)
        .build()
    private val backgroundClient = baseClient.newBuilder()
        .rateLimit(permits = 13, period = 1.minutes)
        .build()

    private val anilist by lazy { Injekt.get<TrackerManager>().aniList }

    private val json = Json { ignoreUnknownKeys = true }

    private class CacheEntry<T>(val value: T, val time: Long = System.currentTimeMillis()) {
        fun isFresh() = System.currentTimeMillis() - time < CACHE_TTL_MS
    }

    private val discoverCache = ConcurrentHashMap<Boolean, CacheEntry<Map<DiscoverSection, List<CatalogMedia>>>>()
    private val searchCache = ConcurrentHashMap<String, CacheEntry<List<CatalogMedia>>>()
    private val detailsCache = ConcurrentHashMap<Long, CacheEntry<CatalogDetails>>()
    private val recommendationsCache = ConcurrentHashMap<Long, CacheEntry<List<CatalogRecommendation>>>()

    // D1: key = "loggedIn:days".
    private val airingCache = ConcurrentHashMap<String, CacheEntry<List<CatalogAiring>>>()

    // Recommendation requests come in bursts ("For you" asks for ~10 titles): send them one at a time.
    private val recommendationsMutex = Mutex()

    override suspend fun discover(isManga: Boolean): Map<DiscoverSection, List<CatalogMedia>> {
        discoverCache[isManga]?.takeIf { it.isFresh() }?.let { return it.value }

        val today = LocalDate.now()
        val seasonStartMonth = (today.monthValue - 1) / 3 * 3 + 1
        val variables = buildJsonObject {
            put("type", if (isManga) "MANGA" else "ANIME")
            put("perPage", PER_PAGE)
            if (isManga) {
                // Manga has no seasons: "This season" = started since the current quarter began.
                put("startAfter", today.year * 10000 + seasonStartMonth * 100)
            } else {
                put("season", SEASONS[(seasonStartMonth - 1) / 3])
                put("seasonYear", today.year)
            }
        }
        val data = query<DiscoverResponse>(DISCOVER_QUERY, variables).data
        val result = mapOf(
            DiscoverSection.TRENDING to data.trending.toMedia(isManga),
            DiscoverSection.THIS_SEASON to data.season.toMedia(isManga),
            DiscoverSection.POPULAR to data.popular.toMedia(isManga),
            DiscoverSection.UPCOMING to data.upcoming.toMedia(isManga),
        )
        discoverCache[isManga] = CacheEntry(result)
        return result
    }

    override suspend fun search(query: String, isManga: Boolean): List<CatalogMedia> {
        val key = "$isManga:${query.trim().lowercase()}"
        searchCache[key]?.takeIf { it.isFresh() }?.let { return it.value }

        val variables = buildJsonObject {
            put("type", if (isManga) "MANGA" else "ANIME")
            put("search", query.trim())
        }
        val result = query<SearchResponse>(SEARCH_QUERY, variables).data.page.toMedia(isManga)
        if (searchCache.size > MAX_SEARCH_CACHE) searchCache.clear()
        searchCache[key] = CacheEntry(result)
        return result
    }

    override suspend fun browse(filter: CatalogFilter, isManga: Boolean, query: String?): List<CatalogMedia> {
        val variables = buildJsonObject {
            put("type", if (isManga) "MANGA" else "ANIME")
            if (filter.genres.isNotEmpty()) put("genres", JsonArray(filter.genres.map(::JsonPrimitive)))
            if (filter.tags.isNotEmpty()) put("tags", JsonArray(filter.tags.map(::JsonPrimitive)))
            filter.year?.let { put("year", it) }
            filter.season?.takeIf { !isManga }?.let { put("season", it) }
            filter.format?.let { put("format", it) }
            filter.status?.let { put("status", it) }
            filter.minScore?.let { put("minScore", it) }
            val search = query?.trim()?.takeIf { it.isNotEmpty() }
            if (search != null) put("search", search)
            put("sort", if (search != null) "SEARCH_MATCH" else "POPULARITY_DESC")
        }
        return query<SearchResponse>(BROWSE_QUERY, variables).data.page.toMedia(isManga)
    }

    override suspend fun details(id: Long, isManga: Boolean): CatalogDetails {
        detailsCache[id]?.takeIf { it.isFresh() }?.let { return it.value }

        val variables = buildJsonObject { put("id", id) }
        val m = query<DetailsResponse>(DETAILS_QUERY, variables).data.media
        val isManga = m.type == "MANGA"
        val result = CatalogDetails(
            id = m.id,
            isManga = isManga,
            title = m.title?.userPreferred.orEmpty(),
            titleEnglish = m.title?.english,
            titleNative = m.title?.native,
            coverUrl = m.coverImage?.extraLarge ?: m.coverImage?.large,
            bannerUrl = m.bannerImage,
            format = m.format,
            status = m.status,
            season = m.season,
            year = m.seasonYear ?: m.startDate?.year,
            count = if (isManga) m.chapters else m.episodes,
            genres = m.genres,
            score = m.averageScore,
            description = m.description
                ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim() }
                ?.ifBlank { null },
            studios = m.studios?.nodes?.map { it.name }.orEmpty(),
            relations = m.relations?.edges.orEmpty()
                .filter { it.node.isAdult != true && (it.node.type == "ANIME" || it.node.type == "MANGA") }
                .sortedBy { RELATION_ORDER.indexOf(it.relationType).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                .map { edge ->
                    CatalogRelation(
                        type = edge.relationType.orEmpty(),
                        media = CatalogMedia(
                            id = edge.node.id,
                            title = edge.node.title?.userPreferred.orEmpty(),
                            coverUrl = edge.node.coverImage?.large,
                            isManga = edge.node.type == "MANGA",
                            score = edge.node.averageScore,
                        ),
                    )
                },
            url = m.siteUrl ?: "https://anilist.co/${if (isManga) "manga" else "anime"}/${m.id}",
            titleRomaji = m.title?.romaji,
            synonyms = m.synonyms,
            malId = m.idMal,
        )
        if (detailsCache.size > MAX_SEARCH_CACHE) detailsCache.clear()
        detailsCache[id] = CacheEntry(result)
        return result
    }

    override val canEditUserEntry: Boolean get() = anilist.isLoggedIn

    override suspend fun saveUserEntry(id: Long, isManga: Boolean, entry: CatalogUserEntry): CatalogUserEntry {
        val authClient = client.newBuilder()
            .addInterceptor(AnilistInterceptor(anilist, anilist.getPassword()))
            .build()
        val variables = buildJsonObject {
            put("id", id)
            put("status", entry.status)
            put("progress", entry.progress)
            put("scoreRaw", ((entry.score ?: 0.0) * 10).toInt()) // scoreRaw is always 0–100
        }
        val saved = query<SaveEntryResponse>(SAVE_ENTRY_MUTATION, variables, authClient).data.entry
        return CatalogUserEntry(
            status = saved.status.orEmpty(),
            progress = saved.progress ?: 0,
            score = saved.score?.takeIf { it > 0 },
        )
    }

    override suspend fun userEntry(id: Long, isManga: Boolean): CatalogUserEntry? {
        if (!anilist.isLoggedIn) return null
        // Not cached: it changes when the user updates their list.
        val authClient = client.newBuilder()
            .addInterceptor(AnilistInterceptor(anilist, anilist.getPassword()))
            .build()
        val variables = buildJsonObject { put("id", id) }
        val entry = query<UserEntryResponse>(USER_ENTRY_QUERY, variables, authClient).data.media.mediaListEntry
            ?: return null
        return CatalogUserEntry(
            status = entry.status.orEmpty(),
            progress = entry.progress ?: 0,
            score = entry.score?.takeIf { it > 0 },
        )
    }

    override suspend fun recommendations(
        id: Long,
        isManga: Boolean,
        background: Boolean,
    ): List<CatalogRecommendation> {
        recommendationsCache[id]?.takeIf { it.isFresh() }?.let { return it.value }
        return if (background) {
            recommendationsMutex.withLock {
                recommendationsCache[id]?.takeIf { it.isFresh() }?.value ?: fetchRecommendations(id, backgroundClient)
            }
        } else {
            fetchRecommendations(id, client)
        }
    }

    private suspend fun fetchRecommendations(id: Long, httpClient: OkHttpClient): List<CatalogRecommendation> {
        val variables = buildJsonObject { put("id", id) }
        val result = query<RecommendationsResponse>(RECOMMENDATIONS_QUERY, variables, httpClient).data.media
            .recommendations?.nodes.orEmpty()
            .mapNotNull { node ->
                val m = node.mediaRecommendation ?: return@mapNotNull null
                if (m.isAdult == true || (m.type != "ANIME" && m.type != "MANGA")) return@mapNotNull null
                CatalogRecommendation(
                    media = CatalogMedia(
                        id = m.id,
                        title = m.title?.userPreferred.orEmpty(),
                        coverUrl = m.coverImage?.large,
                        isManga = m.type == "MANGA",
                        score = m.averageScore,
                    ),
                    rating = node.rating ?: 0,
                )
            }
        if (recommendationsCache.size > MAX_SEARCH_CACHE) recommendationsCache.clear()
        recommendationsCache[id] = CacheEntry(result)
        return result
    }

    override suspend fun airingSchedule(days: Int): List<CatalogAiring> {
        val loggedIn = anilist.isLoggedIn
        val key = "$loggedIn:$days"
        airingCache[key]?.takeIf { it.isFresh() }?.let { return it.value }

        // Logged in: send the token so AniList fills mediaListEntry ("My list only").
        // Several pages per load: use the background share so titles still open quickly.
        val httpClient = if (loggedIn) {
            backgroundClient.newBuilder().addInterceptor(AnilistInterceptor(anilist, anilist.getPassword())).build()
        } else {
            backgroundClient
        }
        val now = System.currentTimeMillis() / 1000
        val result = mutableListOf<CatalogAiring>()
        var page = 1
        // A week is usually 200–300 episodes; cap pages to stay well under the rate limit.
        while (page <= MAX_AIRING_PAGES) {
            val variables = buildJsonObject {
                put("page", page)
                put("from", now)
                put("to", now + days * 24 * 60 * 60L)
            }
            val data = query<AiringResponse>(AIRING_QUERY, variables, httpClient).data.page
            data.airingSchedules.forEach { s ->
                val m = s.media ?: return@forEach
                if (m.isAdult == true) return@forEach
                result += CatalogAiring(
                    media = CatalogMedia(
                        id = m.id,
                        title = m.title?.userPreferred.orEmpty(),
                        coverUrl = m.coverImage?.large,
                        isManga = false,
                        score = m.averageScore,
                    ),
                    episode = s.episode,
                    airingAt = s.airingAt,
                    onList = m.mediaListEntry != null,
                )
            }
            if (data.pageInfo?.hasNextPage != true) break
            page++
        }
        airingCache[key] = CacheEntry(result)
        return result
    }

    override suspend fun airedEpisodes(mediaIds: Collection<Long>, from: Long, to: Long): List<CatalogAiring> {
        if (mediaIds.isEmpty() || to <= from) return emptyList()
        val result = mutableListOf<CatalogAiring>()
        // Public data, no token needed. Chunk the IDs so one request stays small.
        mediaIds.distinct().chunked(AIRED_IDS_PER_REQUEST).forEach { ids ->
            var page = 1
            while (page <= MAX_AIRING_PAGES) {
                val variables = buildJsonObject {
                    put("page", page)
                    put("from", from)
                    put("to", to)
                    putJsonArray("ids") { ids.forEach { add(JsonPrimitive(it)) } }
                }
                val data = query<AiringResponse>(AIRED_QUERY, variables).data.page
                data.airingSchedules.forEach { s ->
                    val m = s.media ?: return@forEach
                    result += CatalogAiring(
                        media = CatalogMedia(
                            id = m.id,
                            title = m.title?.userPreferred.orEmpty(),
                            coverUrl = m.coverImage?.large,
                            isManga = false,
                            score = m.averageScore,
                        ),
                        episode = s.episode,
                        airingAt = s.airingAt,
                        onList = false,
                    )
                }
                if (data.pageInfo?.hasNextPage != true) break
                page++
            }
        }
        return result.sortedBy { it.airingAt }
    }

    override suspend fun fromMalIds(malIds: List<Long>, isManga: Boolean): List<CatalogMedia> {
        if (malIds.isEmpty()) return emptyList()
        val variables = buildJsonObject {
            put("type", if (isManga) "MANGA" else "ANIME")
            putJsonArray("ids") { malIds.forEach { add(JsonPrimitive(it)) } }
        }
        val byMal = query<MalPageResponse>(FROM_MAL_QUERY, variables).data.page.media
            .filter { it.isAdult != true && it.idMal != null }
            .associateBy { it.idMal!! }
        return malIds.mapNotNull { malId ->
            val m = byMal[malId] ?: return@mapNotNull null
            CatalogMedia(m.id, m.title?.userPreferred.orEmpty(), m.coverImage?.large, isManga, m.averageScore)
        }
    }

    override suspend fun matchTitles(titles: List<String>, isManga: Boolean): List<CatalogMedia> {
        if (titles.isEmpty()) return emptyList()
        // One request for all titles: one aliased Page per title (t0, t1, …).
        val params = titles.indices.joinToString(", ") { "${'$'}s$it: String" }
        val pages = titles.indices.joinToString("\n") {
            "t$it: Page(perPage: 1) { media(search: ${'$'}s$it, type: ${'$'}type, isAdult: false) { $MEDIA_FIELDS } }"
        }
        val gql = "query (${'$'}type: MediaType, $params) {\n$pages\n}"
        val variables = buildJsonObject {
            put("type", if (isManga) "MANGA" else "ANIME")
            titles.forEachIndexed { i, title -> put("s$i", title) }
        }
        val data = query<JsonObject>(gql, variables)["data"]?.jsonObject ?: return emptyList()
        return titles.indices.mapNotNull { i ->
            val page = data["t$i"] ?: return@mapNotNull null
            json.decodeFromJsonElement<PageDto>(page).toMedia(isManga).firstOrNull()
        }
    }

    /**
     * Tracker switch: AniList ID ↔ MyAnimeList ID for many titles at once, 50 per request
     * (AniList stores each title's MAL ID). Returns from-ID → to-ID; titles without a match are left out.
     */
    suspend fun mapIds(ids: List<Long>, fromMal: Boolean, isManga: Boolean): Map<Long, Long> {
        val result = mutableMapOf<Long, Long>()
        ids.distinct().chunked(50).forEach { chunk ->
            val variables = buildJsonObject {
                putJsonArray("ids") { chunk.forEach { add(JsonPrimitive(it)) } }
                put("type", if (isManga) "MANGA" else "ANIME")
            }
            val q = if (fromMal) MAP_FROM_MAL_QUERY else MAP_FROM_ANILIST_QUERY
            query<IdMapResponse>(q, variables).data.page.media.forEach { m ->
                val mal = m.idMal ?: return@forEach
                if (fromMal) result[mal] = m.id else result[m.id] = mal
            }
        }
        return result
    }

    /** Next-episode badge: AniList ID → (next episode, airs at epoch seconds), 50 per request. */
    suspend fun nextAiring(ids: List<Long>): Map<Long, Pair<Int, Long>> {
        val result = mutableMapOf<Long, Pair<Int, Long>>()
        ids.distinct().chunked(50).forEach { chunk ->
            val variables = buildJsonObject {
                putJsonArray("ids") { chunk.forEach { add(JsonPrimitive(it)) } }
            }
            query<NextAiringResponse>(NEXT_AIRING_QUERY, variables).data.page.media.forEach { m ->
                m.nextAiringEpisode?.let { result[m.id] = it.episode to it.airingAt }
            }
        }
        return result
    }

    private suspend inline fun <reified T> query(
        query: String,
        variables: JsonObject,
        httpClient: OkHttpClient = client,
    ): T = withIOContext {
        val body = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }
        httpClient.newCall(POST(API_URL, body = body.toString().toRequestBody(jsonMime)))
            .await()
            .use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                json.decodeFromString<T>(response.body.string())
            }
    }

    private fun PageDto.toMedia(isManga: Boolean) = media.map {
        CatalogMedia(
            id = it.id,
            title = it.title?.userPreferred.orEmpty(),
            coverUrl = it.coverImage?.large,
            isManga = isManga,
            score = it.averageScore,
        )
    }

    @Serializable
    private data class DiscoverResponse(val data: DiscoverData)

    @Serializable
    private data class DiscoverData(
        val trending: PageDto,
        val season: PageDto,
        val popular: PageDto,
        val upcoming: PageDto,
    )

    @Serializable
    private data class SearchResponse(val data: SearchData)

    @Serializable
    private data class SearchData(@SerialName("Page") val page: PageDto)

    @Serializable
    private data class PageDto(val media: List<MediaDto> = emptyList())

    @Serializable
    private data class MediaDto(
        val id: Long,
        val title: TitleDto? = null,
        val coverImage: CoverDto? = null,
        val averageScore: Int? = null,
    )

    @Serializable
    private data class TitleDto(
        val userPreferred: String? = null,
        val romaji: String? = null,
        val english: String? = null,
        val native: String? = null,
    )

    @Serializable
    private data class CoverDto(val large: String? = null, val extraLarge: String? = null)

    @Serializable
    private data class DetailsResponse(val data: DetailsData)

    @Serializable
    private data class IdMapResponse(val data: IdMapData)

    @Serializable
    private data class IdMapData(@SerialName("Page") val page: IdMapPage)

    @Serializable
    private data class IdMapPage(val media: List<IdMapMedia> = emptyList())

    @Serializable
    private data class IdMapMedia(val id: Long, val idMal: Long? = null)

    @Serializable
    private data class NextAiringResponse(val data: NextAiringData)

    @Serializable
    private data class NextAiringData(@SerialName("Page") val page: NextAiringPage)

    @Serializable
    private data class NextAiringPage(val media: List<NextAiringMedia> = emptyList())

    @Serializable
    private data class NextAiringMedia(val id: Long, val nextAiringEpisode: NextAiringEpisode? = null)

    @Serializable
    private data class NextAiringEpisode(val episode: Int, val airingAt: Long)

    @Serializable
    private data class DetailsData(@SerialName("Media") val media: DetailsDto)

    @Serializable
    private data class DetailsDto(
        val id: Long,
        val type: String? = null,
        val title: TitleDto? = null,
        val coverImage: CoverDto? = null,
        val bannerImage: String? = null,
        val format: String? = null,
        val status: String? = null,
        val season: String? = null,
        val seasonYear: Int? = null,
        val startDate: DateDto? = null,
        val episodes: Int? = null,
        val chapters: Int? = null,
        val genres: List<String> = emptyList(),
        val averageScore: Int? = null,
        val description: String? = null,
        val studios: StudiosDto? = null,
        val relations: RelationsDto? = null,
        val siteUrl: String? = null,
        val synonyms: List<String> = emptyList(),
        val idMal: Long? = null,
    )

    @Serializable
    private data class DateDto(val year: Int? = null)

    @Serializable
    private data class StudiosDto(val nodes: List<StudioDto> = emptyList())

    @Serializable
    private data class StudioDto(val name: String)

    @Serializable
    private data class RelationsDto(val edges: List<RelationEdgeDto> = emptyList())

    @Serializable
    private data class RelationEdgeDto(val relationType: String? = null, val node: RelationNodeDto)

    @Serializable
    private data class RelationNodeDto(
        val id: Long,
        val type: String? = null,
        val title: TitleDto? = null,
        val coverImage: CoverDto? = null,
        val averageScore: Int? = null,
        val isAdult: Boolean? = null,
    )

    @Serializable
    private data class RecommendationsResponse(val data: RecommendationsData)

    @Serializable
    private data class RecommendationsData(@SerialName("Media") val media: RecommendationsMediaDto)

    @Serializable
    private data class RecommendationsMediaDto(val recommendations: RecommendationConnectionDto? = null)

    @Serializable
    private data class RecommendationConnectionDto(val nodes: List<RecommendationNodeDto> = emptyList())

    @Serializable
    private data class RecommendationNodeDto(
        val rating: Int? = null,
        // Null when the recommended title was deleted.
        val mediaRecommendation: RelationNodeDto? = null,
    )

    @Serializable
    private data class MalPageResponse(val data: MalPageData)

    @Serializable
    private data class MalPageData(@SerialName("Page") val page: MalPageDto)

    @Serializable
    private data class MalPageDto(val media: List<MalMediaDto> = emptyList())

    @Serializable
    private data class MalMediaDto(
        val id: Long,
        val idMal: Long? = null,
        val isAdult: Boolean? = null,
        val title: TitleDto? = null,
        val coverImage: CoverDto? = null,
        val averageScore: Int? = null,
    )

    @Serializable
    private data class AiringResponse(val data: AiringData)

    @Serializable
    private data class AiringData(@SerialName("Page") val page: AiringPageDto)

    @Serializable
    private data class AiringPageDto(
        val pageInfo: PageInfoDto? = null,
        val airingSchedules: List<AiringDto> = emptyList(),
    )

    @Serializable
    private data class PageInfoDto(val hasNextPage: Boolean? = null)

    @Serializable
    private data class AiringDto(val episode: Int, val airingAt: Long, val media: AiringMediaDto? = null)

    @Serializable
    private data class AiringMediaDto(
        val id: Long,
        val isAdult: Boolean? = null,
        val title: TitleDto? = null,
        val coverImage: CoverDto? = null,
        val averageScore: Int? = null,
        val mediaListEntry: ListEntryIdDto? = null,
    )

    @Serializable
    private data class ListEntryIdDto(val id: Long? = null)

    @Serializable
    private data class SaveEntryResponse(val data: SaveEntryData)

    @Serializable
    private data class SaveEntryData(@SerialName("SaveMediaListEntry") val entry: UserEntryDto)

    @Serializable
    private data class UserEntryResponse(val data: UserEntryData)

    @Serializable
    private data class UserEntryData(@SerialName("Media") val media: UserEntryMediaDto)

    @Serializable
    private data class UserEntryMediaDto(val mediaListEntry: UserEntryDto? = null)

    @Serializable
    private data class UserEntryDto(val status: String? = null, val progress: Int? = null, val score: Double? = null)

    companion object {
        private val NEXT_AIRING_QUERY = """
            query (${'$'}ids: [Int]) {
              Page(perPage: 50) { media(id_in: ${'$'}ids, type: ANIME) { id nextAiringEpisode { episode airingAt } } }
            }
        """.trimIndent()

        private val MAP_FROM_ANILIST_QUERY = """
            query (${'$'}ids: [Int], ${'$'}type: MediaType) {
              Page(perPage: 50) { media(id_in: ${'$'}ids, type: ${'$'}type) { id idMal } }
            }
        """.trimIndent()

        private val MAP_FROM_MAL_QUERY = """
            query (${'$'}ids: [Int], ${'$'}type: MediaType) {
              Page(perPage: 50) { media(idMal_in: ${'$'}ids, type: ${'$'}type) { id idMal } }
            }
        """.trimIndent()

        private const val API_URL = "https://graphql.anilist.co/"
        private const val PER_PAGE = 20
        private const val MAX_SEARCH_CACHE = 50
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
        private const val MAX_AIRING_PAGES = 8
        private const val AIRED_IDS_PER_REQUEST = 50
        private val SEASONS = listOf("WINTER", "SPRING", "SUMMER", "FALL")

        /** Sequels and prequels first, the rest after. */
        private val RELATION_ORDER =
            listOf("PREQUEL", "SEQUEL", "PARENT", "SIDE_STORY", "SPIN_OFF", "ADAPTATION", "SOURCE")

        private const val MEDIA_FIELDS = "id title { userPreferred } coverImage { large } averageScore"

        // AniList ignores arguments whose variable is not sent, so one query fits anime and manga.
        private val DISCOVER_QUERY = """
            query (${'$'}type: MediaType, ${'$'}perPage: Int, ${'$'}season: MediaSeason, ${'$'}seasonYear: Int, ${'$'}startAfter: FuzzyDateInt) {
              trending: Page(perPage: ${'$'}perPage) {
                media(type: ${'$'}type, sort: TRENDING_DESC, isAdult: false) { $MEDIA_FIELDS }
              }
              season: Page(perPage: ${'$'}perPage) {
                media(type: ${'$'}type, season: ${'$'}season, seasonYear: ${'$'}seasonYear, startDate_greater: ${'$'}startAfter, sort: POPULARITY_DESC, isAdult: false) { $MEDIA_FIELDS }
              }
              popular: Page(perPage: ${'$'}perPage) {
                media(type: ${'$'}type, sort: POPULARITY_DESC, isAdult: false) { $MEDIA_FIELDS }
              }
              upcoming: Page(perPage: ${'$'}perPage) {
                media(type: ${'$'}type, status: NOT_YET_RELEASED, sort: POPULARITY_DESC, isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """.trimIndent()

        private val DETAILS_QUERY = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id) {
                id idMal type siteUrl synonyms
                title { userPreferred romaji english native }
                coverImage { extraLarge large }
                bannerImage format status season seasonYear startDate { year }
                episodes chapters genres averageScore description
                studios(isMain: true) { nodes { name } }
                relations { edges { relationType(version: 2) node { type isAdult $MEDIA_FIELDS } } }
              }
            }
        """.trimIndent()

        private val SAVE_ENTRY_MUTATION = """
            mutation (${'$'}id: Int, ${'$'}status: MediaListStatus, ${'$'}progress: Int, ${'$'}scoreRaw: Int) {
              SaveMediaListEntry(mediaId: ${'$'}id, status: ${'$'}status, progress: ${'$'}progress, scoreRaw: ${'$'}scoreRaw) {
                status progress score(format: POINT_10_DECIMAL)
              }
            }
        """.trimIndent()

        private val USER_ENTRY_QUERY = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id) { mediaListEntry { status progress score(format: POINT_10_DECIMAL) } }
            }
        """.trimIndent()

        private val RECOMMENDATIONS_QUERY = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id) {
                recommendations(perPage: 25, sort: [RATING_DESC, ID]) {
                  nodes { rating mediaRecommendation { type isAdult $MEDIA_FIELDS } }
                }
              }
            }
        """.trimIndent()

        // D1: the next days' episodes. mediaListEntry is only filled when a token is sent.
        private val AIRING_QUERY = """
            query (${'$'}page: Int, ${'$'}from: Int, ${'$'}to: Int) {
              Page(page: ${'$'}page, perPage: 50) {
                pageInfo { hasNextPage }
                airingSchedules(airingAt_greater: ${'$'}from, airingAt_lesser: ${'$'}to, sort: TIME) {
                  episode airingAt
                  media { isAdult mediaListEntry { id } $MEDIA_FIELDS }
                }
              }
            }
        """.trimIndent()

        // D2: episodes of library titles that aired in a time window (for notifications).
        private val AIRED_QUERY = """
            query (${'$'}page: Int, ${'$'}from: Int, ${'$'}to: Int, ${'$'}ids: [Int]) {
              Page(page: ${'$'}page, perPage: 50) {
                pageInfo { hasNextPage }
                airingSchedules(mediaId_in: ${'$'}ids, airingAt_greater: ${'$'}from, airingAt_lesser: ${'$'}to, sort: TIME) {
                  episode airingAt
                  media { isAdult $MEDIA_FIELDS }
                }
              }
            }
        """.trimIndent()

        // C10: map MyAnimeList IDs to AniList titles in one request.
        private val FROM_MAL_QUERY = """
            query (${'$'}type: MediaType, ${'$'}ids: [Int]) {
              Page(perPage: 50) {
                media(idMal_in: ${'$'}ids, type: ${'$'}type) { idMal isAdult $MEDIA_FIELDS }
              }
            }
        """.trimIndent()

        // Discover filters: unset variables are left out, and AniList then ignores that filter
        private val BROWSE_QUERY = """
            query (${'$'}type: MediaType, ${'$'}genres: [String], ${'$'}tags: [String], ${'$'}year: Int,
                   ${'$'}season: MediaSeason, ${'$'}format: MediaFormat, ${'$'}status: MediaStatus, ${'$'}minScore: Int,
                   ${'$'}search: String, ${'$'}sort: [MediaSort]) {
              Page(perPage: 50) {
                media(type: ${'$'}type, genre_in: ${'$'}genres, tag_in: ${'$'}tags, seasonYear: ${'$'}year,
                      season: ${'$'}season, format: ${'$'}format, status: ${'$'}status,
                      averageScore_greater: ${'$'}minScore, search: ${'$'}search, sort: ${'$'}sort,
                      isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """.trimIndent()

        private val SEARCH_QUERY = """
            query (${'$'}type: MediaType, ${'$'}search: String) {
              Page(perPage: 50) {
                media(type: ${'$'}type, search: ${'$'}search, sort: SEARCH_MATCH, isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """.trimIndent()
    }
}
