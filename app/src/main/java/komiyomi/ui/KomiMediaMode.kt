package komiyomi.ui

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * The app-wide Anime/Manga choice. Every Anime/Manga switch (Discover, Search, Library,
 * Extensions, History, Updates…) reads and writes this one preference, so they always agree.
 */
object KomiMediaMode {
    /** true = manga, false = anime. */
    val isManga: Preference<Boolean> by lazy {
        Injekt.get<PreferenceStore>().getBoolean("komi_media_is_manga", false)
    }
}
