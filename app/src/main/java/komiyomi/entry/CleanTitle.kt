// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt
// (cleanTitles) @ c66aa22. SY only cleans gallery sources from the library selection; Komiyomi
// offers it for any library entry from the title screen ⋮ menu (C26).
package komiyomi.entry

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.manga.model.MangaUpdate
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val squareBrackets = Regex("\\[.*?]")
private val roundBrackets = Regex("\\(.*?\\)")
private val curlyBrackets = Regex("\\{.*?\\}")
private val beforeBar = Regex(".*\\|")

/**
 * Strips noise like "[Official]", "(Dub)" or "{Group}" from a title, and anything before a "|".
 * Returns null when there is nothing to clean (or cleaning would leave it empty).
 */
fun cleanTitle(title: String): String? {
    val cleaned = title
        .replace(squareBrackets, "").trim()
        .replace(roundBrackets, "").trim()
        .replace(curlyBrackets, "").trim()
        .let { if (it.contains("|")) it.replace(beforeBar, "").trim() else it }
        .replace(Regex("\\s{2,}"), " ")
    return cleaned.takeIf { it.isNotBlank() && it != title }
}

/**
 * Saves the cleaned title. Library (favorite) titles are not overwritten by source refreshes,
 * so the clean title stays.
 */
suspend fun saveCleanTitle(entryId: Long, isAnime: Boolean, newTitle: String): Boolean {
    return if (isAnime) {
        Injekt.get<UpdateAnime>().await(AnimeUpdate(id = entryId, title = newTitle))
    } else {
        Injekt.get<UpdateManga>().await(MangaUpdate(id = entryId, title = newTitle))
    }
}
