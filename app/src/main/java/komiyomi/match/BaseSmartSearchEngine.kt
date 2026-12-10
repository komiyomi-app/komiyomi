// Ported from Mihon app/src/main/java/mihon/feature/migration/list/search/BaseSmartSearchEngine.kt @ 0ea2a8a
// KOMI: uses our own NormalizedLevenshtein (no extra dependency) and adds score() + rankedSearch(),
// which return every good result (ranked) instead of only the single best one.
package komiyomi.match

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import java.util.Locale

typealias SearchAction<T> = suspend (String) -> List<T>

abstract class BaseSmartSearchEngine<T>(
    private val extraSearchParams: String? = null,
    private val eligibleThreshold: Double = MIN_ELIGIBLE_THRESHOLD,
) {
    private val normalizedLevenshtein = NormalizedLevenshtein

    protected abstract fun getTitle(result: T): String

    /** Identifies one result, so the same result found by two queries is only kept once. */
    protected open fun getKey(result: T): String = getTitle(result)

    protected suspend fun regularSearch(searchAction: SearchAction<T>, title: String): T? {
        return baseSearch(searchAction, listOf(title)) {
            normalizedLevenshtein.similarity(title, getTitle(it))
        }
    }

    protected suspend fun deepSearch(searchAction: SearchAction<T>, title: String): T? {
        val cleanedTitle = cleanDeepSearchTitle(title)

        val queries = getDeepSearchQueries(cleanedTitle)

        return baseSearch(searchAction, queries) {
            val cleanedMangaTitle = cleanDeepSearchTitle(getTitle(it))
            normalizedLevenshtein.similarity(cleanedTitle, cleanedMangaTitle)
        }
    }

    // KOMI -->

    /** How similar [candidate] is to [title] (0.0–1.0), after cleaning both like deep search does. */
    fun score(title: String, candidate: String): Double {
        val cleanedTitle = cleanDeepSearchTitle(title)
        val cleanedCandidate = cleanDeepSearchTitle(candidate)
        if (cleanedTitle.isEmpty() || cleanedCandidate.isEmpty()) {
            val locale = Locale.getDefault()
            return normalizedLevenshtein.similarity(title.lowercase(locale), candidate.lowercase(locale))
        }
        return normalizedLevenshtein.similarity(cleanedTitle, cleanedCandidate)
    }

    /**
     * Searches with each of [titles] in order (best title variant first) and returns every result
     * that scores at least the eligible threshold against any of the titles, best first.
     * Stops early once a result scores [stopAt] or more, so a good first query saves requests.
     * Only throws if every query failed.
     */
    protected suspend fun rankedSearch(
        searchAction: SearchAction<T>,
        titles: List<String>,
        stopAt: Double = BEST_MATCH_THRESHOLD,
    ): List<SearchEntry<T>> {
        val found = LinkedHashMap<String, SearchEntry<T>>()
        var firstError: Exception? = null
        var anySucceeded = false

        for (title in titles) {
            currentCoroutineContext().ensureActive()
            val query = if (!extraSearchParams.isNullOrBlank()) "$title $extraSearchParams" else title
            val candidates = try {
                searchAction(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (firstError == null) firstError = e
                continue
            }
            anySucceeded = true

            for (candidate in candidates) {
                val candidateTitle = getTitle(candidate)
                val best = titles.maxOf { score(it, candidateTitle) }
                if (best < eligibleThreshold) continue
                val key = getKey(candidate)
                val previous = found[key]
                if (previous == null || previous.distance < best) {
                    found[key] = SearchEntry(candidate, best)
                }
            }

            if (found.values.any { it.distance >= stopAt }) break
        }

        if (!anySucceeded) firstError?.let { throw it }
        return found.values.sortedByDescending { it.distance }
    }
    // KOMI <--

    private suspend fun baseSearch(
        searchAction: SearchAction<T>,
        queries: List<String>,
        calculateDistance: (T) -> Double,
    ): T? {
        val eligibleManga = supervisorScope {
            queries.map { query ->
                async(Dispatchers.IO) {
                    val builtQuery = if (!extraSearchParams.isNullOrBlank()) {
                        "$query $extraSearchParams"
                    } else {
                        query
                    }

                    val candidates = searchAction(builtQuery)
                    candidates
                        .map {
                            val distance = if (queries.size > 1 || candidates.size > 1) {
                                calculateDistance(it)
                            } else {
                                1.0
                            }
                            SearchEntry(it, distance)
                        }
                        .filter { it.distance >= eligibleThreshold }
                }
            }
                .flatMap { it.await() }
        }

        return eligibleManga.maxByOrNull { it.distance }?.entry
    }

    private fun cleanDeepSearchTitle(title: String): String {
        val preTitle = title.lowercase(Locale.getDefault())

        // Remove text in brackets
        var cleanedTitle = removeTextInBrackets(preTitle, true)
        if (cleanedTitle.length <= 5) { // Title is suspiciously short, try parsing it backwards
            cleanedTitle = removeTextInBrackets(preTitle, false)
        }

        // Strip chapter reference RU
        cleanedTitle = cleanedTitle.replace(chapterRefCyrillicRegexp, " ").trim()

        // Strip non-special characters
        val cleanedTitleEng = cleanedTitle.replace(titleRegex, " ")

        // Do not strip foreign language letters if cleanedTitle is too short
        cleanedTitle = if (cleanedTitleEng.length <= 5) {
            cleanedTitle.replace(titleCyrillicRegex, " ")
        } else {
            cleanedTitleEng
        }

        // Strip splitters and consecutive spaces
        cleanedTitle = cleanedTitle.trim().replace(" - ", " ").replace(consecutiveSpacesRegex, " ").trim()

        return cleanedTitle
    }

    private fun removeTextInBrackets(text: String, readForward: Boolean): String {
        val openingChars = if (readForward) "([<{" else ")]}>"
        val closingChars = if (readForward) ")]}>" else "([<{"
        var depth = 0

        return buildString {
            for (char in (if (readForward) text else text.reversed())) {
                when (char) {
                    in openingChars -> depth++
                    in closingChars -> if (depth > 0) depth-- // Avoid depth going negative on mismatched closing
                    else -> if (depth == 0) {
                        // If reading backward, the result is reversed, so prepend
                        if (readForward) append(char) else insert(0, char)
                    }
                }
            }
        }
    }

    private fun getDeepSearchQueries(cleanedTitle: String): List<String> {
        val splitCleanedTitle = cleanedTitle.split(" ")
        val splitSortedByLargest = splitCleanedTitle.sortedByDescending { it.length }

        if (splitCleanedTitle.isEmpty()) {
            return emptyList()
        }

        // Search cleaned title
        // Search two largest words
        // Search largest word
        // Search first two words
        // Search first word
        val searchQueries = listOf(
            listOf(cleanedTitle),
            splitSortedByLargest.take(2),
            splitSortedByLargest.take(1),
            splitCleanedTitle.take(2),
            splitCleanedTitle.take(1),
        )

        return searchQueries
            .map { it.joinToString(" ").trim() }
            .distinct()
    }

    companion object {
        const val MIN_ELIGIBLE_THRESHOLD = 0.4

        // KOMI: results at or above this are shown as "Best match"
        const val BEST_MATCH_THRESHOLD = 0.9

        private val titleRegex = Regex("[^a-zA-Z0-9- ]")
        private val titleCyrillicRegex = Regex("[^\\p{L}0-9- ]")
        private val consecutiveSpacesRegex = Regex(" +")
        private val chapterRefCyrillicRegexp = Regex("""((- часть|- глава) \d*)""")
    }
}

data class SearchEntry<T>(val entry: T, val distance: Double)
