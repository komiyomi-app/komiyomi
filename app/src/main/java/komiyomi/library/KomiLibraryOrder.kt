package komiyomi.library

import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * C19 "Custom order" for the library: the order you set by dragging, stored as a list of entry IDs
 * (one list for anime, one for manga). A setting instead of a database column: no migration, and it
 * is part of the app settings in backups. Titles that are not in the list sort after it, A–Z.
 */
object KomiLibraryOrder {

    private val store by lazy { Injekt.get<PreferenceStore>() }

    private fun pref(isManga: Boolean) =
        store.getString(if (isManga) "komi_library_order_manga" else "komi_library_order_anime", "")

    private fun ids(isManga: Boolean): List<Long> =
        pref(isManga).get().split(',').mapNotNull { it.trim().toLongOrNull() }

    /** Entry ID → position. */
    fun positions(isManga: Boolean): Map<Long, Int> =
        ids(isManga).withIndex().associate { (index, id) -> id to index }

    /**
     * Saves the dragged order of one category's titles. Other titles keep their order; the dragged
     * ones are placed together where the first of them used to be (or at the end if none was saved).
     */
    fun save(isManga: Boolean, orderedIds: List<Long>) {
        val moved = orderedIds.toSet()
        val current = ids(isManga)
        val insertAt = current.indexOfFirst { it in moved }.takeIf { it >= 0 }
        val rest = current.filterNot { it in moved }.toMutableList()
        val at = insertAt?.let { first -> current.take(first).count { it !in moved } } ?: rest.size
        rest.addAll(at, orderedIds)
        pref(isManga).set(rest.joinToString(","))
    }
}
