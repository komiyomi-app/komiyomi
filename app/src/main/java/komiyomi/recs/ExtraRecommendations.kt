// Ported from TachiyomiSY exh/recs/sources/MyAnimeListPagingSource.kt and
// exh/recs/sources/MangaUpdatesPagingSource.kt @ c66aa22 (endpoints and JSON fields only;
// results are mapped to AniList titles so they open the normal title page).
package komiyomi.recs

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.network.jsonMime
import komiyomi.catalog.CatalogDetails
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.CatalogProvider
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import logcat.LogPriority
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

/** C10 settings. Off by default (Settings → Advanced → Recommendations). */
class KomiRecsPreferences(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    fun extraSources() = preferenceStore.getBoolean("komi_recs_extra_sources", false)
}

/**
 * C10: extra "More like this" titles from MyAnimeList (Jikan, public) and, for manga, MangaUpdates.
 * Both lists are turned into AniList titles (by MAL ID, or by title search) in one AniList request each.
 * Results are cached for [CACHE_TTL_MS]; a source that fails is just skipped.
 */
class ExtraRecommendations(
    private val provider: CatalogProvider = CatalogProvider.default,
    baseClient: OkHttpClient = Injekt.get<NetworkHelper>().client,
) {

    // Jikan allows 3 requests/second and 60/minute; one per second keeps both APIs happy.
    private val client = baseClient.newBuilder()
        .rateLimit(permits = 1, period = 1.seconds)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(details: CatalogDetails): List<CatalogMedia> {
        val key = "${details.isManga}:${details.id}"
        cache[key]?.takeIf { System.currentTimeMillis() - it.time < CACHE_TTL_MS }?.let { return it.value }

        val mal = safe("MyAnimeList") { fromMal(details) }
        val mangaUpdates = if (details.isManga) safe("MangaUpdates") { fromMangaUpdates(details) } else emptyList()
        // Alternate the two lists so neither one fills the row on its own.
        val merged = buildList {
            for (i in 0 until maxOf(mal.size, mangaUpdates.size)) {
                mal.getOrNull(i)?.let(::add)
                mangaUpdates.getOrNull(i)?.let(::add)
            }
        }.distinctBy { it.id }.filter { it.id != details.id }

        if (cache.size > MAX_CACHE) cache.clear()
        cache[key] = CacheEntry(merged)
        return merged
    }

    private suspend fun fromMal(details: CatalogDetails): List<CatalogMedia> {
        val malId = details.malId ?: return emptyList()
        val type = if (details.isManga) "manga" else "anime"
        val response = withIOContext {
            client.newCall(GET("$JIKAN_API$type/$malId/recommendations")).awaitSuccess().use {
                json.decodeFromString<JikanResponse>(it.body.string())
            }
        }
        val ids = response.data.map { it.entry.malId }.distinct().take(PER_SOURCE)
        return provider.fromMalIds(ids, details.isManga)
    }

    private suspend fun fromMangaUpdates(details: CatalogDetails): List<CatalogMedia> {
        val search = details.titleRomaji ?: details.title
        val seriesId = withIOContext {
            val body = buildJsonObject {
                put("search", search)
                put("stype", "title")
            }
            client.newCall(POST("${MU_API}series/search", body = body.toString().toRequestBody(jsonMime)))
                .awaitSuccess()
                .use { json.decodeFromString<MuSearchResponse>(it.body.string()) }
                .results.firstOrNull()?.record?.seriesId
        } ?: return emptyList()
        val series = withIOContext {
            client.newCall(GET("${MU_API}series/$seriesId")).awaitSuccess().use {
                json.decodeFromString<MuSeries>(it.body.string())
            }
        }
        // Community picks first, then "similar" (category) picks, like SY's two lists.
        val names = (series.recommendations + series.categoryRecommendations)
            .mapNotNull { it.seriesName }
            .distinct()
            .take(PER_SOURCE)
        return provider.matchTitles(names, isManga = true)
    }

    private suspend fun safe(name: String, block: suspend () -> List<CatalogMedia>): List<CatalogMedia> =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Extra recommendations: $name failed" }
            emptyList()
        }

    private class CacheEntry(val value: List<CatalogMedia>) {
        val time = System.currentTimeMillis()
    }

    @Serializable
    private data class JikanResponse(val data: List<JikanRec> = emptyList())

    @Serializable
    private data class JikanRec(val entry: JikanEntry)

    @Serializable
    private data class JikanEntry(@SerialName("mal_id") val malId: Long)

    @Serializable
    private data class MuSearchResponse(val results: List<MuSearchResult> = emptyList())

    @Serializable
    private data class MuSearchResult(val record: MuRecord? = null)

    @Serializable
    private data class MuRecord(@SerialName("series_id") val seriesId: Long)

    @Serializable
    private data class MuSeries(
        val recommendations: List<MuRec> = emptyList(),
        @SerialName("category_recommendations")
        val categoryRecommendations: List<MuRec> = emptyList(),
    )

    @Serializable
    private data class MuRec(@SerialName("series_name") val seriesName: String? = null)

    companion object {
        private const val JIKAN_API = "https://api.jikan.moe/v4/"
        private const val MU_API = "https://api.mangaupdates.com/v1/"
        private const val PER_SOURCE = 15
        private const val MAX_CACHE = 50
        private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L

        // Shared, so the cache survives leaving the title page.
        private val cache = ConcurrentHashMap<String, CacheEntry>()
    }
}
