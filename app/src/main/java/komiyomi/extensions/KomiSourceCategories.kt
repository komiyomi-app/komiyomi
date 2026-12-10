// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/browse/source/SourcesViewModel.kt
// (category sections) and SourceCategoryScreen / SourceCategoryDialogs @ c66aa22 (C8).
// SY keeps source categories in DB tables; Komiyomi keeps them in two preferences per item type
// (like SY did before its DB move): the category names, and "sourceId|name" memberships.
package komiyomi.extensions

import eu.kanade.tachiyomi.util.system.LAST_USED_KEY
import eu.kanade.tachiyomi.util.system.PINNED_KEY
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Header keys of category sections in the Sources list start with this. */
const val KOMI_SOURCE_CATEGORY_PREFIX = "komi_source_category:"

/** The category name for a Sources-list header key, or null if it is a language/pinned header. */
fun komiSourceCategoryName(headerKey: String?): String? =
    headerKey?.takeIf { it.startsWith(KOMI_SOURCE_CATEGORY_PREFIX) }?.removePrefix(KOMI_SOURCE_CATEGORY_PREFIX)

class KomiSourceCategories(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    private fun type(anime: Boolean) = if (anime) "anime" else "manga"

    private fun namesPref(anime: Boolean) =
        preferenceStore.getStringSet("komi_source_categories_${type(anime)}", emptySet())

    private fun membersPref(anime: Boolean) =
        preferenceStore.getStringSet("komi_source_category_members_${type(anime)}", emptySet())

    /** Emits when categories or memberships change, so the Sources list is rebuilt. */
    fun changes(anime: Boolean): Flow<Unit> = merge(
        namesPref(anime).changes().map { },
        membersPref(anime).changes().map { },
    )

    fun names(anime: Boolean): List<String> =
        namesPref(anime).get().sortedWith(String.CASE_INSENSITIVE_ORDER)

    /** All (sourceId, category name) pairs. */
    fun members(anime: Boolean): List<Pair<Long, String>> = membersPref(anime).get().mapNotNull {
        val id = it.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
        id to it.substringAfter('|')
    }

    fun categoriesOf(anime: Boolean, sourceId: Long): Set<String> =
        members(anime).filter { it.first == sourceId }.map { it.second }.toSet()

    fun setCategoriesOf(anime: Boolean, sourceId: Long, names: Set<String>) {
        val others = membersPref(anime).get().filterNot { it.startsWith("$sourceId|") }
        membersPref(anime).set((others + names.map { "$sourceId|$it" }).toSet())
    }

    fun add(anime: Boolean, name: String) {
        val clean = name.trim().replace("|", "")
        if (clean.isBlank()) return
        namesPref(anime).set(namesPref(anime).get() + clean)
    }

    fun delete(anime: Boolean, name: String) {
        namesPref(anime).set(namesPref(anime).get() - name)
        membersPref(anime).set(membersPref(anime).get().filterNot { it.substringAfter('|') == name }.toSet())
    }

    /** Merges categories into the existing ones (used by backup restore). */
    fun addAll(anime: Boolean, categories: Map<String, List<Long>>) {
        namesPref(anime).set(namesPref(anime).get() + categories.keys)
        membersPref(anime).set(
            membersPref(anime).get() + categories.flatMap { (name, ids) -> ids.map { "$it|$name" } },
        )
    }

    /**
     * Adds one section per category (sources stay in their language section too), placed after
     * the "Last used" and "Pinned" sections. [groups] = (header key, sources) in display order.
     */
    fun <S> withCategorySections(
        anime: Boolean,
        groups: List<Pair<String, List<S>>>,
        sources: List<S>,
        sourceId: (S) -> Long,
    ): List<Pair<String, List<S>>> {
        val names = names(anime)
        if (names.isEmpty()) return groups
        val byCategory = members(anime).groupBy({ it.second }, { it.first })
        val sections = names.mapNotNull { name ->
            val ids = byCategory[name].orEmpty().toSet()
            val inCategory = sources.filter { sourceId(it) in ids }
            if (inCategory.isEmpty()) null else "$KOMI_SOURCE_CATEGORY_PREFIX$name" to inCategory
        }
        val top = groups.takeWhile { it.first == LAST_USED_KEY || it.first == PINNED_KEY }
        return top + sections + groups.drop(top.size)
    }
}
