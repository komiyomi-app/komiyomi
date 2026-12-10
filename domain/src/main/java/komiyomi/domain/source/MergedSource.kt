package komiyomi.domain.source

import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga

/**
 * C1: the virtual "merged" source. A merged entry lives in this source; its chapters/episodes stay on
 * the underlying entries (tables komi_merge / komi_merged_entry).
 */
object MergedSource {
    /**
     * Reserved source id, the same as TachiyomiSY's MERGED_SOURCE_ID (LEWD_SOURCE_SERIES + 69 = 6969)
     * so merged entries in restored SY backups map. Same id in both databases.
     */
    const val ID = 6969L
}

fun Anime.isMerged(): Boolean = source == MergedSource.ID

fun Manga.isMerged(): Boolean = source == MergedSource.ID
