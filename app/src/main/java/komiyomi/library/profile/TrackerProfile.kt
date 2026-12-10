package komiyomi.library.profile

import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistInterceptor
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.network.jsonMime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes

/** D4: what the tracker profile sheet shows. Null fields are hidden. */
data class TrackerProfile(
    val name: String,
    val avatarUrl: String?,
    val animeCount: Int?,
    val mangaCount: Int?,
    /** 0–100. */
    val animeMeanScore: Double?,
    val mangaMeanScore: Double?,
    val url: String?,
)

/**
 * D4: loads the logged-in user's profile. Only AniList has a full profile today;
 * other trackers return null and the sheet shows just the name and Log out.
 * Cached in memory for [CACHE_TTL_MS].
 */
object TrackerProfileLoader {

    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private const val ANILIST_API = "https://graphql.anilist.co/"

    private class CacheEntry(val token: String, val profile: TrackerProfile) {
        val time = System.currentTimeMillis()
    }

    private val cache = ConcurrentHashMap<Long, CacheEntry>()
    private val json = Json { ignoreUnknownKeys = true }

    private val client by lazy {
        Injekt.get<NetworkHelper>().client.newBuilder()
            .rateLimit(permits = 10, period = 1.minutes)
            .build()
    }

    fun supportsProfile(tracker: Tracker): Boolean = tracker is Anilist

    suspend fun load(tracker: Tracker): TrackerProfile? {
        if (!tracker.isLoggedIn) return null
        val token = tracker.getPassword()
        cache[tracker.id]
            ?.takeIf { it.token == token && System.currentTimeMillis() - it.time < CACHE_TTL_MS }
            ?.let { return it.profile }
        val profile = when (tracker) {
            is Anilist -> loadAnilist(tracker)
            else -> null
        } ?: return null
        cache[tracker.id] = CacheEntry(token, profile)
        return profile
    }

    private suspend fun loadAnilist(tracker: Anilist): TrackerProfile = withIOContext {
        val authClient = client.newBuilder()
            .addInterceptor(AnilistInterceptor(tracker, tracker.getPassword()))
            .build()
        val body = buildJsonObject { put("query", VIEWER_QUERY) }
        val viewer = authClient.newCall(POST(ANILIST_API, body = body.toString().toRequestBody(jsonMime)))
            .await()
            .use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                json.decodeFromString<ViewerResponse>(response.body.string()).data.viewer
            }
        TrackerProfile(
            name = viewer.name,
            avatarUrl = viewer.avatar?.large,
            animeCount = viewer.statistics?.anime?.count,
            mangaCount = viewer.statistics?.manga?.count,
            animeMeanScore = viewer.statistics?.anime?.meanScore?.takeIf { it > 0 },
            mangaMeanScore = viewer.statistics?.manga?.meanScore?.takeIf { it > 0 },
            url = viewer.siteUrl,
        )
    }

    private val VIEWER_QUERY = """
        query {
          Viewer {
            name siteUrl avatar { large }
            statistics { anime { count meanScore } manga { count meanScore } }
          }
        }
    """.trimIndent()

    @Serializable
    private data class ViewerResponse(val data: ViewerData)

    @Serializable
    private data class ViewerData(@SerialName("Viewer") val viewer: ViewerDto)

    @Serializable
    private data class ViewerDto(
        val name: String,
        val siteUrl: String? = null,
        val avatar: AvatarDto? = null,
        val statistics: StatisticsDto? = null,
    )

    @Serializable
    private data class AvatarDto(val large: String? = null)

    @Serializable
    private data class StatisticsDto(val anime: StatDto? = null, val manga: StatDto? = null)

    @Serializable
    private data class StatDto(val count: Int? = null, val meanScore: Double? = null)
}
