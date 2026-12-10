package komiyomi.library.profile

import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistInterceptor
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.jsonMime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Stats page: the logged-in AniList user's totals. */
data class KomiStats(val anime: Part, val manga: Part) {
    data class Part(
        val count: Int,
        /** Episodes watched or chapters read. */
        val progress: Int,
        /** Minutes watched (anime) or volumes read (manga). */
        val extra: Int,
        /** 0–100, 0 = none. */
        val meanScore: Double,
        val genres: List<Pair<String, Int>>,
        /** AniList status → count, e.g. CURRENT → 12. */
        val statuses: Map<String, Int>,
    )
}

object KomiStatsLoader {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(tracker: Anilist): KomiStats = withIOContext {
        val client = Injekt.get<NetworkHelper>().client.newBuilder()
            .addInterceptor(AnilistInterceptor(tracker, tracker.getPassword()))
            .build()
        val body = buildJsonObject { put("query", QUERY) }
        val stats = client.newCall(POST("https://graphql.anilist.co/", body = body.toString().toRequestBody(jsonMime)))
            .await()
            .use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                json.decodeFromString<Response>(response.body.string()).data.Viewer.statistics
            }
        KomiStats(
            anime = stats.anime.toPart(progress = stats.anime.episodesWatched, extra = stats.anime.minutesWatched),
            manga = stats.manga.toPart(progress = stats.manga.chaptersRead, extra = stats.manga.volumesRead),
        )
    }

    private fun Stat.toPart(progress: Int, extra: Int) = KomiStats.Part(
        count = count,
        progress = progress,
        extra = extra,
        meanScore = meanScore,
        genres = genres.map { it.genre to it.count },
        statuses = statuses.associate { it.status to it.count },
    )

    private val QUERY = """
        query {
          Viewer {
            statistics {
              anime {
                count meanScore episodesWatched minutesWatched
                genres(limit: 6, sort: COUNT_DESC) { genre count }
                statuses { status count }
              }
              manga {
                count meanScore chaptersRead volumesRead
                genres(limit: 6, sort: COUNT_DESC) { genre count }
                statuses { status count }
              }
            }
          }
        }
    """.trimIndent()

    @Suppress("PropertyName")
    @Serializable
    private data class Response(val data: Data)

    @Suppress("PropertyName")
    @Serializable
    private data class Data(val Viewer: Viewer)

    @Serializable
    private data class Viewer(val statistics: Statistics)

    @Serializable
    private data class Statistics(val anime: Stat, val manga: Stat)

    @Serializable
    private data class Stat(
        val count: Int = 0,
        val meanScore: Double = 0.0,
        val episodesWatched: Int = 0,
        val minutesWatched: Int = 0,
        val chaptersRead: Int = 0,
        val volumesRead: Int = 0,
        val genres: List<Genre> = emptyList(),
        val statuses: List<Status> = emptyList(),
    )

    @Serializable
    private data class Genre(val genre: String, val count: Int)

    @Serializable
    private data class Status(val status: String, val count: Int)
}
