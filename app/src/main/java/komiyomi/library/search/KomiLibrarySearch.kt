// Ported from TachiyomiSY app/src/main/java/mihon/feature/library/QueryNodeExtensions.kt @ c66aa22
// (C7 advanced library search + C6 search by tracker/tracking status).
// Komiyomi: works on a small [SearchEntry] so one matcher serves the anime and the manga library;
// SY metadata tags/titles left out.
package komiyomi.library.search

import android.app.Application
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryItem
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import komiyomi.library.KomiTrackStatus
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.track.anime.model.AnimeTrack
import tachiyomi.domain.track.manga.model.MangaTrack
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Library search with a small query language, e.g.
 * `-romance "slice of life" genre:action author:oda unread>5 added>=2024-01-01 status:reading (a || b)`.
 * Parse once per query, then call [matches] for every entry.
 */
class KomiLibrarySearch(query: String) {
    private val root = QueryNode.from(query)

    fun matches(item: MangaLibraryItem, tracks: List<MangaTrack>): Boolean {
        val lm = item.libraryManga
        val manga = lm.manga
        return root.matches(
            SearchEntry(
                id = lm.id,
                title = manga.title,
                author = manga.author,
                artist = manga.artist,
                description = manga.description,
                genre = manga.genre,
                sourceId = manga.source,
                sourceName = { mangaSources.getOrStub(manga.source).name },
                sourceLanguage = { mangaSources.getOrStub(manga.source).lang },
                trackLabels = { trackLabels(tracks.map { it.trackerId to it.status }, anime = false) },
                dateAdded = manga.dateAdded,
                nextUpdate = manga.nextUpdate,
                fetchInterval = manga.fetchInterval,
                unread = lm.unreadCount,
                read = lm.readCount,
                total = lm.totalChapters,
            ),
        )
    }

    fun matches(item: AnimeLibraryItem, tracks: List<AnimeTrack>): Boolean {
        val la = item.libraryAnime
        val anime = la.anime
        return root.matches(
            SearchEntry(
                id = la.id,
                title = anime.title,
                author = anime.author,
                artist = anime.artist,
                description = anime.description,
                genre = anime.genre,
                sourceId = anime.source,
                sourceName = { animeSources.getOrStub(anime.source).name },
                sourceLanguage = { animeSources.getOrStub(anime.source).lang },
                trackLabels = { trackLabels(tracks.map { it.trackerId to it.status }, anime = true) },
                dateAdded = anime.dateAdded,
                nextUpdate = anime.nextUpdate,
                fetchInterval = anime.fetchInterval,
                unread = la.unseenCount,
                read = la.seenCount,
                total = la.totalCount,
            ),
        )
    }

    private val mangaSources: MangaSourceManager by lazy { Injekt.get() }
    private val animeSources: AnimeSourceManager by lazy { Injekt.get() }
    private val trackerManager: TrackerManager by lazy { Injekt.get() }
    private val context: Application by lazy { Injekt.get() }

    /** Tracker names plus their status labels in the app language, e.g. ["AniList", "Watching"]. */
    private fun trackLabels(tracks: List<Pair<Long, Long>>, anime: Boolean): List<String> =
        tracks.flatMap { (trackerId, status) ->
            val tracker = trackerManager.get(trackerId) ?: return@flatMap emptyList()
            val label = KomiTrackStatus.of(tracker, status, anime)
                ?.let { context.stringResource(if (anime) it.animeLabel else it.mangaLabel) }
            listOfNotNull(tracker.name, label)
        }
}

/** The searchable parts of one library entry (anime or manga). */
private class SearchEntry(
    val id: Long,
    val title: String,
    val author: String?,
    val artist: String?,
    val description: String?,
    val genre: List<String>?,
    val sourceId: Long,
    sourceName: () -> String,
    sourceLanguage: () -> String,
    trackLabels: () -> List<String>,
    val dateAdded: Long,
    val nextUpdate: Long,
    val fetchInterval: Int,
    val unread: Long,
    val read: Long,
    val total: Long,
) {
    val sourceName by lazy(sourceName)
    val sourceLanguage by lazy(sourceLanguage)
    val trackLabels by lazy(trackLabels)
    val isLocal get() = sourceId == LOCAL_SOURCE_ID
}

// Local anime and local manga both use source id 0
private const val LOCAL_SOURCE_ID = 0L

private fun QueryNode.matches(entry: SearchEntry): Boolean {
    return when (this) {
        is AndNode -> children.all { it.matches(entry) }
        is OrNode -> children.any { it.matches(entry) }
        is NotNode -> !child.matches(entry)
        is EmptyQueryNode -> true
        is GeneralQueryNode -> matches(entry)
        is FieldQueryNode -> matches(entry)
        is ComparisonQueryNode -> matches(entry)
    }
}

private fun GeneralQueryNode.matches(entry: SearchEntry): Boolean {
    // Use when so each added field has to be handled explicitly
    val match = EntryField.entries.any { field ->
        if (field.fieldOnly) return@any false

        when (field) {
            EntryField.TITLE -> entry.title.contains(value, ignoreCase = true)
            EntryField.AUTHOR -> entry.author?.contains(value, ignoreCase = true) ?: false
            EntryField.ARTIST -> entry.artist?.contains(value, ignoreCase = true) ?: false
            EntryField.DESCRIPTION -> entry.description?.contains(value, ignoreCase = true) ?: false
            EntryField.GENRE -> entry.genre?.any { it.contains(value, ignoreCase = true) } ?: false
            EntryField.SOURCE -> {
                entry.sourceName.contains(value, ignoreCase = true) ||
                    (value.equals("local", ignoreCase = true) && entry.isLocal)
            }
            EntryField.TRACK -> entry.trackLabels.any { it.equals(value, ignoreCase = true) }

            // field-only queries; unreachable; added here to make `when` exhaustive
            EntryField.LANGUAGE, EntryField.SOURCE_ID -> error("How did we get here?")
        }
    } ||
        (!entry.isLocal && entry.sourceId.toString() == value)
    return if (negated) !match else match
}

private fun FieldQueryNode.matches(entry: SearchEntry): Boolean {
    val match = when (field) {
        EntryField.GENRE -> {
            if (value.isEmpty()) {
                entry.genre.isNullOrEmpty()
            } else {
                entry.genre?.any { it.contains(value, ignoreCase = true) } ?: false
            }
        }

        EntryField.SOURCE -> {
            if (value.isEmpty()) {
                entry.sourceName.isEmpty()
            } else {
                entry.sourceName.contains(value, ignoreCase = true) ||
                    (value.equals("local", ignoreCase = true) && entry.isLocal)
            }
        }

        EntryField.SOURCE_ID -> {
            value.toLongOrNull()?.let { it == entry.sourceId } ?: false
        }

        EntryField.TRACK -> {
            if (value.isEmpty()) {
                entry.trackLabels.isEmpty()
            } else {
                entry.trackLabels.any { it.contains(value, ignoreCase = true) }
            }
        }

        else -> {
            val text = when (field) {
                EntryField.TITLE -> entry.title
                EntryField.AUTHOR -> entry.author
                EntryField.ARTIST -> entry.artist
                EntryField.DESCRIPTION -> entry.description
                EntryField.LANGUAGE -> entry.sourceLanguage

                // unreachable; added here to make `when` exhaustive
                EntryField.GENRE, EntryField.SOURCE, EntryField.SOURCE_ID, EntryField.TRACK ->
                    error("How did we get here?")
            }

            if (value.isEmpty()) {
                text.isNullOrEmpty()
            } else {
                text?.contains(value, ignoreCase = true) ?: false
            }
        }
    }

    return if (negated) !match else match
}

private fun ComparisonQueryNode.matches(entry: SearchEntry): Boolean {
    // Dates are typed as yyyy-MM-dd and compared by day
    fun compareDates(epochMillis: Long, value: String): Boolean? {
        if (epochMillis <= 0L) return null
        val inputDay = runCatching { LocalDate.parse(value) }.getOrNull()?.toEpochDay() ?: return null
        val entryDay = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        return queryComparator.apply(entryDay, inputDay)
    }

    val match = when (field) {
        ComparisonField.ID -> value.toLongOrNull()?.let { queryComparator.apply(entry.id, it) }
        ComparisonField.DATE_ADDED -> compareDates(entry.dateAdded, value)
        ComparisonField.FETCH_INTERVAL -> value.toIntOrNull()
            ?.let { queryComparator.apply(abs(entry.fetchInterval), it) }
        ComparisonField.NEXT_UPDATE -> compareDates(entry.nextUpdate, value)
        ComparisonField.UNREAD -> value.toLongOrNull()?.let { queryComparator.apply(entry.unread, it) }
        ComparisonField.READ -> value.toLongOrNull()?.let { queryComparator.apply(entry.read, it) }
        ComparisonField.TOTAL -> value.toLongOrNull()?.let { queryComparator.apply(entry.total, it) }
    } ?: false

    return if (negated) !match else match
}
