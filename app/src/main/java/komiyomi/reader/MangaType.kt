// Ported from TachiyomiSY app/src/main/java/exh/util/MangaType.kt @ c66aa22
// Komiyomi: dropped SY's hard-coded site-name lists (no-sources policy); keeps genre tags
// plus generic words in the source name.
package komiyomi.reader

import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import tachiyomi.domain.entries.manga.model.Manga

/**
 * Returns [ReadingMode.WEBTOON]'s flag when the title looks like a long-strip comic
 * (webtoon / manhwa), else null.
 */
fun Manga.autoWebtoonReadingMode(sourceName: String?): Int? {
    val tags = genre.orEmpty()
    // An explicit "manga" tag wins, like in SY.
    if (tags.any { it.contains("manga", true) || it.contains("манга", true) }) return null
    val looksLongStrip = tags.any { isLongStripTag(it) } ||
        sourceName?.let { isLongStripSourceName(it) } == true
    return if (looksLongStrip) ReadingMode.WEBTOON.flagValue else null
}

private fun isLongStripTag(tag: String): Boolean {
    return tag.contains("long strip", true) ||
        tag.contains("webtoon", true) ||
        tag.contains("manhwa", true) ||
        tag.contains("манхва", true)
}

private fun isLongStripSourceName(name: String): Boolean {
    return name.contains("webtoon", true) ||
        name.contains("manhwa", true) ||
        name.contains("manwha", true)
}
