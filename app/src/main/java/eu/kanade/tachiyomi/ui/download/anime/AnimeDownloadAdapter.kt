package eu.kanade.tachiyomi.ui.download.anime

import android.view.MenuItem
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem

/**
 * Adapter storing a list of downloads.
 *
 * @param downloadItemListener Listener called when an item of the list is released.
 */
class AnimeDownloadAdapter(val downloadItemListener: DownloadItemListener) : FlexibleAdapter<AbstractFlexibleItem<*>>(
    null,
    downloadItemListener,
    true,
) {

    override fun shouldMove(fromPosition: Int, toPosition: Int): Boolean {
        // KOMI --> downloads only move inside their own title group
        val from = getItem(fromPosition) as? AnimeDownloadItem ?: return false
        val to = getItem(toPosition) as? AnimeDownloadItem ?: return false
        return from.download.anime.id == to.download.anime.id
        // KOMI <--
    }

    interface DownloadItemListener {
        fun onItemReleased(position: Int)
        fun onMenuItemClick(position: Int, menuItem: MenuItem)
    }
}
