package komiyomi.reader

import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Komiyomi-only manga reader settings (Phase 7 SY ports).
 * Kept apart from upstream ReaderPreferences so upstream merges stay easy.
 * Cheap to create: it only wraps the shared PreferenceStore.
 */
class KomiReaderPreferences(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    // C11: open long-strip titles in the webtoon viewer (on by default, like SY)
    fun autoWebtoon() = preferenceStore.getBoolean("komi_reader_auto_webtoon", true)

    // C12: autoscroll button in the reader; seconds between steps
    fun autoScroll() = preferenceStore.getBoolean("komi_reader_auto_scroll", false)
    fun autoScrollInterval() = preferenceStore.getInt("komi_reader_auto_scroll_interval", 8)

    // C15: how many pages ahead to preload for online chapters (4 = upstream default)
    fun preloadSize() = preferenceStore.getInt("komi_reader_preload_size", DEFAULT_PRELOAD_SIZE)

    // C14: strip of page thumbnails on the manga title screen (off by default)
    fun pagePreview() = preferenceStore.getBoolean("komi_reader_page_preview", false)

    companion object {
        const val DEFAULT_PRELOAD_SIZE = 4
        val PRELOAD_SIZES = listOf(2, 4, 6, 8, 10, 15, 20)
        val AUTO_SCROLL_INTERVALS = 1..30
    }
}
