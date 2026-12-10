// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateWorker.kt
// (writeErrorFile: failed entries grouped by error) @ c66aa22 (C24).
// SY only writes a text file; Komiyomi also keeps the list so Updates ⋮ → Update errors can show it.
package komiyomi.updates

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Entries that failed in the last library update, one list for anime and one for manga. */
class KomiUpdateErrors(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    @Serializable
    data class Entry(
        val id: Long,
        val title: String,
        val sourceId: Long,
        val error: String?,
    )

    private fun pref(anime: Boolean) =
        preferenceStore.getString("komi_update_errors_${if (anime) "anime" else "manga"}", "")

    private fun decode(raw: String): List<Entry> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching {
                json.decodeFromString<List<Entry>>(raw)
            }.getOrDefault(emptyList())
        }

    fun get(anime: Boolean): List<Entry> = decode(pref(anime).get())

    fun changes(anime: Boolean): Flow<List<Entry>> = pref(anime).changes().map(::decode)

    /**
     * Saves the result of an update run. A normal run replaces the list; a retry run
     * ([retriedIds] set) only replaces the retried entries.
     */
    fun save(anime: Boolean, errors: List<Entry>, retriedIds: Set<Long>? = null) {
        val kept = if (retriedIds == null) emptyList() else get(anime).filterNot { it.id in retriedIds }
        val all = (kept + errors).distinctBy { it.id }
        pref(anime).set(if (all.isEmpty()) "" else json.encodeToString(all))
    }

    fun clear(anime: Boolean) = pref(anime).set("")

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
