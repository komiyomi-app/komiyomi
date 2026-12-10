package komiyomi.catalog

import eu.kanade.tachiyomi.data.track.TrackerManager
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** K14 settings (Settings → Advanced → Discover data source). */
class KomiCatalogPreferences(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    /** Tracker ID of the Discover/Search/details provider: AniList (default) or MyAnimeList. */
    /** Search tab: last searches, newest first, one per line. */
    fun recentSearches() = preferenceStore.getString("komi_recent_searches", "")

    /** Search tab: search anime and manga together. */
    fun searchBoth() = preferenceStore.getBoolean("komi_search_both", false)

    /** Hide titles, previews and summaries of unwatched episodes / unread chapters. */
    fun spoilerGuard() = preferenceStore.getBoolean("komi_spoiler_guard", false)

    /** Title pages use colours from the cover. */
    fun coverColors() = preferenceStore.getBoolean("komi_cover_colors", true)

    /** How many next episodes / chapters to keep downloaded (0 = off). See KomiKeepAhead. */
    fun keepAhead() = preferenceStore.getInt("komi_keep_ahead", 0)

    /** List edits made offline, waiting to be sent (JSON). See KomiPendingEdits. */
    fun pendingEdits() = preferenceStore.getString("komi_pending_edits", "[]")

    fun dataSource() = preferenceStore.getLong("komi_catalog_data_source", TrackerManager.ANILIST)
}
