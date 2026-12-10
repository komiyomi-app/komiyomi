package komiyomi.ui.download

import android.view.View
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.viewholders.FlexibleViewHolder
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.KomiDownloadGroupBinding
import eu.kanade.tachiyomi.util.view.popupMenu
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.komiyomi.KMR

/*
 * Collapsible groups for the download queue (manga and anime).
 * The list shown is: source row, then title rows, then the downloads of each title.
 * Each queue screen model keeps a [QueueCollapse] so folded groups stay folded while on the page.
 */

enum class QueueGroupLevel { SOURCE, TITLE }

enum class QueueGroupStatus { DOWNLOADING, ERROR, WAITING }

/** Which source and title groups are folded. */
data class QueueCollapse(
    val sources: Set<Long> = emptySet(),
    val titles: Set<Long> = emptySet(),
) {
    fun toggle(level: QueueGroupLevel, id: Long): QueueCollapse = when (level) {
        QueueGroupLevel.SOURCE -> copy(sources = sources.flip(id))
        QueueGroupLevel.TITLE -> copy(titles = titles.flip(id))
    }

    private fun Set<Long>.flip(id: Long) = if (id in this) this - id else this + id
}

/** What the group code needs to know about one download (manga chapter or anime episode). */
class QueueKeys<D>(
    val sourceId: (D) -> Long,
    val sourceName: (D) -> String,
    val titleId: (D) -> Long,
    val titleName: (D) -> String,
    val status: (D) -> QueueGroupStatus,
)

/** The queue in display order: grouped by source, then by title, keeping first-seen order. */
fun <D> orderBySourceAndTitle(downloads: List<D>, sourceId: (D) -> Long, titleId: (D) -> Long): List<D> {
    return downloads.groupBy(sourceId).values.flatMap { inSource -> inSource.groupBy(titleId).values.flatten() }
}

/**
 * Moves the items matching [selected] to the top or bottom of the block matching [parent].
 * [order] must already be in display order, so the parent block is one contiguous run.
 */
fun <D> moveWithinGroup(order: List<D>, selected: (D) -> Boolean, parent: (D) -> Boolean, toTop: Boolean): List<D> {
    val start = order.indexOfFirst(parent)
    if (start < 0) return order
    val end = order.indexOfLast(parent)
    val (picked, others) = order.subList(start, end + 1).partition(selected)
    val block = if (toTop) picked + others else others + picked
    return order.take(start) + block + order.drop(end + 1)
}

/** Replaces the contiguous run of items matching [inBlock] with [newBlock] (same items, new order). */
fun <D> replaceBlock(order: List<D>, inBlock: (D) -> Boolean, newBlock: List<D>): List<D> {
    val start = order.indexOfFirst(inBlock)
    if (start < 0) return order
    val end = order.indexOfLast(inBlock)
    if (end - start + 1 != newBlock.size) return order
    return order.take(start) + newBlock + order.drop(end + 1)
}

/**
 * Builds the flat list for the adapter: source rows, title rows and the download items
 * themselves ([items] must be adapter items). Folded groups hide what is under them.
 */
fun <D : AbstractFlexibleItem<*>> buildQueueRows(
    items: List<D>,
    keys: QueueKeys<D>,
    collapse: QueueCollapse,
    listener: QueueGroupListener,
): List<AbstractFlexibleItem<*>> {
    val rows = mutableListOf<AbstractFlexibleItem<*>>()
    items.groupBy(keys.sourceId).forEach { (sourceId, inSource) ->
        val sourceFolded = sourceId in collapse.sources
        rows += QueueGroupItem(
            level = QueueGroupLevel.SOURCE,
            id = sourceId,
            name = keys.sourceName(inSource.first()),
            collapsed = sourceFolded,
            count = inSource.size,
            liveStatus = { summarize(inSource.map(keys.status)) },
            listener = listener,
        )
        if (sourceFolded) return@forEach
        inSource.groupBy(keys.titleId).forEach { (titleId, inTitle) ->
            val titleFolded = titleId in collapse.titles
            rows += QueueGroupItem(
                level = QueueGroupLevel.TITLE,
                id = titleId,
                name = keys.titleName(inTitle.first()),
                collapsed = titleFolded,
                count = inTitle.size,
                liveStatus = { summarize(inTitle.map(keys.status)) },
                listener = listener,
            )
            if (!titleFolded) rows += inTitle
        }
    }
    return rows
}

private fun summarize(statuses: List<QueueGroupStatus>): QueueGroupStatus = when {
    QueueGroupStatus.DOWNLOADING in statuses -> QueueGroupStatus.DOWNLOADING
    QueueGroupStatus.ERROR in statuses -> QueueGroupStatus.ERROR
    else -> QueueGroupStatus.WAITING
}

/** Rebinds group rows so their status text follows download status changes. */
fun FlexibleAdapter<*>.refreshQueueGroups() {
    currentItems.forEachIndexed { index, item ->
        if (item is QueueGroupItem) notifyItemChanged(index)
    }
}

interface QueueGroupListener {
    fun onGroupToggle(level: QueueGroupLevel, id: Long)
    fun onGroupMenu(level: QueueGroupLevel, id: Long, menuItemId: Int)
}

class QueueGroupItem(
    val level: QueueGroupLevel,
    val id: Long,
    val name: String,
    val collapsed: Boolean,
    val count: Int,
    val liveStatus: () -> QueueGroupStatus,
    val listener: QueueGroupListener,
) : AbstractFlexibleItem<QueueGroupHolder>() {

    override fun getLayoutRes(): Int = R.layout.komi_download_group

    override fun createViewHolder(
        view: View,
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
    ): QueueGroupHolder = QueueGroupHolder(view, adapter)

    override fun bindViewHolder(
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
        holder: QueueGroupHolder,
        position: Int,
        payloads: MutableList<Any>?,
    ) {
        holder.bind(this)
    }

    override fun isDraggable(): Boolean = false

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QueueGroupItem) return false
        return level == other.level &&
            id == other.id &&
            name == other.name &&
            collapsed == other.collapsed &&
            count == other.count
    }

    // Stable per group (used as the RecyclerView item id), kept away from download ids.
    override fun hashCode(): Int = (level.ordinal + 1) * 1_000_003 xor id.hashCode().inv()
}

class QueueGroupHolder(view: View, adapter: FlexibleAdapter<*>) : FlexibleViewHolder(view, adapter) {

    private val binding = KomiDownloadGroupBinding.bind(view)
    private var item: QueueGroupItem? = null

    init {
        binding.container.setOnClickListener {
            item?.let { it.listener.onGroupToggle(it.level, it.id) }
        }
        binding.menu.setOnClickListener { anchor ->
            val current = item ?: return@setOnClickListener
            anchor.post {
                anchor.popupMenu(
                    menuRes = R.menu.komi_download_group,
                    onMenuItemClick = { current.listener.onGroupMenu(current.level, current.id, itemId) },
                )
            }
        }
    }

    fun bind(item: QueueGroupItem) {
        this.item = item
        val context = itemView.context
        val isSource = item.level == QueueGroupLevel.SOURCE
        val density = context.resources.displayMetrics.density
        binding.container.setPaddingRelative(((if (isSource) 8 else 28) * density).toInt(), 0, 0, 0)
        binding.title.text = item.name
        binding.title.setTextAppearance(
            if (isSource) {
                R.style.TextAppearance_Tachiyomi_SectionHeader
            } else {
                com.google.android.material.R.style.TextAppearance_Material3_TitleSmall
            },
        )
        binding.chevron.rotation = if (item.collapsed) -90f else 0f
        binding.chevron.isVisible = true

        val status = item.liveStatus()
        binding.status.text = context.stringResource(
            when (status) {
                QueueGroupStatus.DOWNLOADING -> KMR.strings.download_group_downloading
                QueueGroupStatus.ERROR -> KMR.strings.download_group_error
                QueueGroupStatus.WAITING -> KMR.strings.download_group_waiting
            },
            item.count,
        )
        val colorAttr = when (status) {
            QueueGroupStatus.DOWNLOADING -> androidx.appcompat.R.attr.colorPrimary
            QueueGroupStatus.ERROR -> androidx.appcompat.R.attr.colorError
            QueueGroupStatus.WAITING -> android.R.attr.textColorSecondary
        }
        binding.status.setTextColor(MaterialColors.getColor(binding.status, colorAttr))
    }
}
