package eu.kanade.tachiyomi.ui.download.manga

import android.view.MenuItem
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem

/**
 * Adapter storing a list of downloads.
 *
 * @param downloadItemListener Listener called when an item of the list is released.
 */
class MangaDownloadAdapter(val downloadItemListener: DownloadItemListener) : FlexibleAdapter<AbstractFlexibleItem<*>>(
    null,
    downloadItemListener,
    true,
) {

    override fun shouldMove(fromPosition: Int, toPosition: Int): Boolean {
        // KOMI --> downloads only move inside their own title group
        val from = getItem(fromPosition) as? MangaDownloadItem ?: return false
        val to = getItem(toPosition) as? MangaDownloadItem ?: return false
        return from.download.manga.id == to.download.manga.id
        // KOMI <--
    }

    interface DownloadItemListener {
        fun onItemReleased(position: Int)
        fun onMenuItemClick(position: Int, menuItem: MenuItem)
    }
}
