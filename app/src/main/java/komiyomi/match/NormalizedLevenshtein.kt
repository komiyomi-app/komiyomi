package komiyomi.match

import kotlin.math.max
import kotlin.math.min

/**
 * Small replacement for `com.aallam.similarity.NormalizedLevenshtein` (used by Mihon),
 * so Komiyomi doesn't need an extra dependency.
 *
 * [similarity] is 1.0 for identical strings and 0.0 for completely different ones.
 */
object NormalizedLevenshtein {

    fun similarity(first: String, second: String): Double {
        val maxLength = max(first.length, second.length)
        if (maxLength == 0) return 1.0
        return 1.0 - distance(first, second).toDouble() / maxLength
    }

    private fun distance(first: String, second: String): Int {
        if (first == second) return 0
        if (first.isEmpty()) return second.length
        if (second.isEmpty()) return first.length

        var previous = IntArray(second.length + 1) { it }
        var current = IntArray(second.length + 1)
        for (i in first.indices) {
            current[0] = i + 1
            for (j in second.indices) {
                val cost = if (first[i] == second[j]) 0 else 1
                current[j + 1] = min(min(current[j] + 1, previous[j + 1] + 1), previous[j] + cost)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length]
    }
}
