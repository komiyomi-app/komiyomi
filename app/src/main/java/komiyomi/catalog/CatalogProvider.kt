package komiyomi.catalog

import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.HttpException
import komiyomi.catalog.anilist.AnilistCatalogProvider
import komiyomi.catalog.mal.MalCatalogProvider
import kotlinx.serialization.Serializable
import java.io.IOException

/**
 * Where Discover and Search get their titles from (no login needed).
 * AniList (default) or MyAnimeList (K14), picked in Settings → Advanced → "Discover data source".
 *
 * IDs belong to the provider's tracker ([trackerId]): AniList 123 and MyAnimeList 123 are different titles.
 */
interface CatalogProvider {

    /** The tracker these IDs belong to: [TrackerManager.ANILIST] or [CatalogProvider.MAL]. */
    val trackerId: Long

    /** All Discover sections for anime or manga. */
    suspend fun discover(isManga: Boolean): Map<DiscoverSection, List<CatalogMedia>>

    /** Free-text search. */
    suspend fun search(query: String, isManga: Boolean): List<CatalogMedia>

    /**
     * Discover and Search filters: titles matching every set field of [filter]. With [query], also
     * matching that text (best match first); without, most popular first.
     */
    suspend fun browse(filter: CatalogFilter, isManga: Boolean, query: String? = null): List<CatalogMedia> =
        throw UnsupportedOperationException("Filters need AniList")

    /** True when the user is logged in to this provider's tracker, so their list entry can be edited. */
    val canEditUserEntry: Boolean get() = false

    /**
     * Adds or changes the user's list entry (status uses AniList names: CURRENT, PLANNING, COMPLETED,
     * PAUSED, DROPPED, REPEATING; score is 0–10, 0 = no score). Returns the saved entry.
     */
    suspend fun saveUserEntry(id: Long, isManga: Boolean, entry: CatalogUserEntry): CatalogUserEntry =
        throw UnsupportedOperationException("Editing needs a tracker login")

    /** Everything the title page shows about one title. */

    /** [isManga] is needed by MyAnimeList, where anime and manga IDs overlap. AniList ignores it. */
    suspend fun details(id: Long, isManga: Boolean = false): CatalogDetails

    /** The logged-in user's list entry for this title, or null (not logged in / not on their list). */
    suspend fun userEntry(id: Long, isManga: Boolean = false): CatalogUserEntry?

    /** "More like this" for one title (K15), best rated first. Public, no login needed. */

    /** [background]: a bulk request (e.g. "For you") that may wait so on-screen requests go first. */
    suspend fun recommendations(
        id: Long,
        isManga: Boolean = false,
        background: Boolean = false,
    ): List<CatalogRecommendation>

    /**
     * D1: anime episodes airing in the next [days] days, soonest first.
     * When logged in, [CatalogAiring.onList] marks titles on the user's tracker list.
     */
    suspend fun airingSchedule(days: Int = 7): List<CatalogAiring>

    /** D2: episodes of these titles that aired between [from] and [to] (epoch seconds), oldest first. */
    suspend fun airedEpisodes(mediaIds: Collection<Long>, from: Long, to: Long): List<CatalogAiring>

    /** C10: the titles with these MyAnimeList IDs, in the same order (unknown IDs are skipped). */
    suspend fun fromMalIds(malIds: List<Long>, isManga: Boolean): List<CatalogMedia>

    /** C10: best title-search match for each name, in the same order (no match = skipped). */
    suspend fun matchTitles(titles: List<String>, isManga: Boolean): List<CatalogMedia>

    companion object {
        /** MyAnimeList's tracker ID in Aniyomi's TrackerManager. */
        const val MAL = 1L

        /**
         * The AniList provider. Used directly by AniList-only features (airing calendar, "For you",
         * episode notifications, extra recommendations, list import). One instance, so its
         * in-memory cache survives tab switches.
         */
        val default: CatalogProvider by lazy { AnilistCatalogProvider() }

        /** K14: the MyAnimeList (Jikan) provider. */
        val mal: CatalogProvider by lazy { MalCatalogProvider() }

        /** The provider for IDs of this tracker. Unknown trackers fall back to AniList. */
        fun forTracker(trackerId: Long): CatalogProvider = if (trackerId == MAL) mal else default

        /** K14: the provider the user picked for Discover, Search and title details. */
        fun selected(): CatalogProvider = forTracker(KomiCatalogPreferences().dataSource().get())
    }
}

enum class DiscoverSection { TRENDING, THIS_SEASON, POPULAR, UPCOMING }

/** One title as shown in a cover row or grid. */
// Serializable so Discover can save rows for offline use (DiscoverCache).
@Serializable
data class CatalogMedia(
    val id: Long,
    val title: String,
    val coverUrl: String?,
    val isManga: Boolean,
    /** 0–100, or null when the tracker has no score yet. */
    val score: Int?,
    /** K14: which tracker [id] belongs to. */
    val trackerId: Long = TrackerManager.ANILIST,
)

/** One title with all the fields the title page needs. */
data class CatalogDetails(
    val id: Long,
    val isManga: Boolean,
    val title: String,
    val titleEnglish: String?,
    val titleNative: String?,
    val coverUrl: String?,
    val bannerUrl: String?,
    /** Raw tracker values, e.g. "TV_SHORT", "RELEASING", "FALL". */
    val format: String?,
    val status: String?,
    val season: String?,
    val year: Int?,
    /** Episodes for anime, chapters for manga. */
    val count: Int?,
    val genres: List<String>,
    val score: Int?,
    /** Plain text (HTML removed). */
    val description: String?,
    val studios: List<String>,
    val relations: List<CatalogRelation>,
    val url: String,
    /** Extra title variants, used to find the title in extensions (K6). */
    val titleRomaji: String? = null,
    val synonyms: List<String> = emptyList(),
    /** MyAnimeList ID, used for extra recommendation sources (C10). */
    val malId: Long? = null,
    /** K14: which tracker [id] belongs to. */
    val trackerId: Long = TrackerManager.ANILIST,
)

/** A related title, e.g. a sequel. [type] is the raw tracker value like "SEQUEL". */
data class CatalogRelation(val type: String, val media: CatalogMedia)

/** One recommended title. [rating] is how many users upvoted the recommendation (can be negative). */
data class CatalogRecommendation(val media: CatalogMedia, val rating: Int)

/** One episode in the airing calendar (D1). [airingAt] is in epoch seconds. */
data class CatalogAiring(val media: CatalogMedia, val episode: Int, val airingAt: Long, val onList: Boolean)

/** The user's own progress on a title. [status] is the raw tracker value like "CURRENT". */
data class CatalogUserEntry(val status: String, val progress: Int, val score: Double?)

/** Why loading failed, so the UI can show a helpful message. */
enum class CatalogError { RATE_LIMITED, OFFLINE, OTHER }

fun Throwable.toCatalogError(): CatalogError = when {
    this is HttpException && code == 429 -> CatalogError.RATE_LIMITED
    this is IOException -> CatalogError.OFFLINE
    else -> CatalogError.OTHER
}

/**
 * Discover filters. Empty/null fields are ignored. Values use AniList's names:
 * season WINTER/SPRING/SUMMER/FALL, format TV/MOVIE/MANGA/ONE_SHOT/…, status RELEASING/FINISHED/….
 */
data class CatalogFilter(
    val genres: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val year: Int? = null,
    val season: String? = null,
    val format: String? = null,
    val status: String? = null,
    val minScore: Int? = null,
    /** Komiyomi filters these out itself (AniList only can for signed-in users). */
    val hideInLibrary: Boolean = false,
) {
    val isEmpty: Boolean
        get() = genres.isEmpty() &&
            tags.isEmpty() &&
            year == null &&
            season == null &&
            format == null &&
            status == null &&
            minScore == null &&
            !hideInLibrary

    val activeCount: Int
        get() = genres.size +
            tags.size +
            listOfNotNull(year, season, format, status, minScore).size +
            (if (hideInLibrary) 1 else 0)
}
