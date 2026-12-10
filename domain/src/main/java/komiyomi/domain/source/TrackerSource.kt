package komiyomi.domain.source

import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga

/**
 * K12: the virtual "Tracker" source. Library entries in it only hold tracker metadata
 * (title, cover, description, genres, status) and a tracker link, but no episodes/chapters.
 * Linking a real source later migrates the entry (see `komiyomi.trackeronly.TrackerOnlyEntries`).
 *
 * The entry's url is the tracker title's id (e.g. the AniList media id), so it is unique per title.
 */
object TrackerSource {
    /** Reserved source id, same in both databases. "KOMI" in hex, far from extension hash ids. */
    const val ID = 0x4B4F4D49L

    /** Never an enabled language, so browse lists and global search skip this source. */
    const val LANG = "komi-tracker"
}

fun Anime.isTrackerOnly(): Boolean = source == TrackerSource.ID

fun Manga.isTrackerOnly(): Boolean = source == TrackerSource.ID
