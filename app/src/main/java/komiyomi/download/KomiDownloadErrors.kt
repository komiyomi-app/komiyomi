package komiyomi.download

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * A small log of failed downloads, shown in Downloads → Error log.
 * Each entry says which source, title and chapter/episode failed, the error message,
 * and the technical details (error type and where in the code it happened), so it can be
 * copied into a bug report. Keeps the newest [MAX_ENTRIES]; repeats of the same error
 * (for example every page of one chapter) are counted instead of added again.
 */
class KomiDownloadErrors(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    @Serializable
    data class Entry(
        val time: Long,
        val anime: Boolean,
        val source: String,
        val title: String,
        val item: String,
        val message: String,
        val details: String,
        val count: Int = 1,
    )

    private val pref get() = preferenceStore.getString("komi_download_errors", "")

    private fun decode(raw: String): List<Entry> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<Entry>>(raw) }.getOrDefault(emptyList())
        }

    fun get(): List<Entry> = decode(pref.get())

    fun changes(): Flow<List<Entry>> = pref.changes().map(::decode)

    fun clear() = pref.set("")

    /** Text for "Copy all": newest first, ready to paste into a bug report. */
    fun asText(entries: List<Entry> = get()): String = entries.joinToString("\n\n") { it.asText() }

    @Synchronized
    fun record(
        anime: Boolean,
        source: String?,
        title: String?,
        item: String?,
        message: String?,
        error: Throwable? = null,
    ) {
        val entry = Entry(
            time = System.currentTimeMillis(),
            anime = anime,
            source = source.orEmpty(),
            title = title.orEmpty(),
            item = item.orEmpty(),
            message = message ?: error?.let { it.message ?: it::class.java.simpleName } ?: "Unknown error",
            details = error?.let(::details).orEmpty(),
        )
        val old = get()
        val first = old.firstOrNull()
        val all = if (
            first != null && first.title == entry.title && first.item == entry.item && first.message == entry.message
        ) {
            listOf(first.copy(time = entry.time, count = first.count + 1)) + old.drop(1)
        } else {
            (listOf(entry) + old).take(MAX_ENTRIES)
        }
        pref.set(json.encodeToString(all))
    }

    companion object {
        private const val MAX_ENTRIES = 50
        private const val MAX_DETAILS = 3000
        private val json = Json { ignoreUnknownKeys = true }

        /** Error type, message and the first lines of the stack trace, including causes. */
        private fun details(error: Throwable): String =
            error.stackTraceToString().lines().take(40).joinToString("\n").take(MAX_DETAILS)

        fun Entry.asText(): String = buildString {
            appendLine(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time)))
            appendLine("${if (anime) "Anime" else "Manga"} · $source")
            appendLine("$title — $item")
            append(message)
            if (count > 1) append(" (×$count)")
            if (details.isNotBlank()) append("\n").append(details)
        }
    }
}
