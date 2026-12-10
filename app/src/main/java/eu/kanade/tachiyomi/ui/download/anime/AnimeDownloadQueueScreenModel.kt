package eu.kanade.tachiyomi.ui.download.anime

import android.view.MenuItem
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.databinding.DownloadListBinding
import komiyomi.ui.download.QueueCollapse
import komiyomi.ui.download.QueueGroupLevel
import komiyomi.ui.download.QueueGroupListener
import komiyomi.ui.download.QueueGroupStatus
import komiyomi.ui.download.QueueKeys
import komiyomi.ui.download.buildQueueRows
import komiyomi.ui.download.moveWithinGroup
import komiyomi.ui.download.orderBySourceAndTitle
import komiyomi.ui.download.refreshQueueGroups
import komiyomi.ui.download.replaceBlock
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class AnimeDownloadQueueScreenModel(
    private val downloadManager: AnimeDownloadManager = Injekt.get(),
) : ScreenModel {

    private val _state = MutableStateFlow(emptyList<AnimeDownloadHeaderItem>())
    val state = _state.asStateFlow()

    lateinit var controllerBinding: DownloadListBinding

    /**
     * Adapter containing the active downloads.
     */
    var adapter: AnimeDownloadAdapter? = null

    /**
     * Map of jobs for active downloads.
     */
    private val progressJobs = mutableMapOf<AnimeDownload, Job>()

    // KOMI --> grouped queue: source rows, then title rows, then downloads (komiyomi.ui.download.QueueGroups)
    private val komiCollapse = MutableStateFlow(QueueCollapse())
    val collapse = komiCollapse.asStateFlow()

    private val komiKeys = QueueKeys<AnimeDownloadItem>(
        sourceId = { it.download.source.id },
        sourceName = { it.download.source.name },
        titleId = { it.download.anime.id },
        titleName = { it.download.anime.title },
        status = {
            when (it.download.status) {
                AnimeDownload.State.DOWNLOADING -> QueueGroupStatus.DOWNLOADING
                AnimeDownload.State.ERROR -> QueueGroupStatus.ERROR
                else -> QueueGroupStatus.WAITING
            }
        },
    )

    /** The flat list shown by the adapter. */
    fun groupedRows(headers: List<AnimeDownloadHeaderItem>, collapse: QueueCollapse) =
        buildQueueRows(headers.flatMap { it.subItems }, komiKeys, collapse, groupListener)

    /** The whole queue (folded groups included) in the order it is shown. */
    private fun displayOrder(): List<AnimeDownload> =
        orderBySourceAndTitle(downloadManager.queueState.value, { it.source.id }, { it.anime.id })

    private val groupListener = object : QueueGroupListener {
        override fun onGroupToggle(level: QueueGroupLevel, id: Long) {
            komiCollapse.update { it.toggle(level, id) }
        }

        override fun onGroupMenu(level: QueueGroupLevel, id: Long, menuItemId: Int) {
            val order = displayOrder()
            val inGroup: (AnimeDownload) -> Boolean = if (level == QueueGroupLevel.SOURCE) {
                { it.source.id == id }
            } else {
                { it.anime.id == id }
            }
            when (menuItemId) {
                R.id.komi_group_cancel -> cancel(order.filter(inGroup))
                R.id.komi_group_move_to_top, R.id.komi_group_move_to_bottom -> {
                    val sourceId = order.firstOrNull(inGroup)?.source?.id ?: return
                    val parent: (AnimeDownload) -> Boolean = if (level == QueueGroupLevel.SOURCE) {
                        { true }
                    } else {
                        { it.source.id == sourceId }
                    }
                    val toTop = menuItemId == R.id.komi_group_move_to_top
                    reorder(moveWithinGroup(order, inGroup, parent, toTop))
                }
            }
        }
    }

    val listener = object : AnimeDownloadAdapter.DownloadItemListener {
        /** Episodes can only be dragged inside their own title group. */
        override fun onItemReleased(position: Int) {
            val adapter = adapter ?: return
            val animeId = (adapter.getItem(position) as? AnimeDownloadItem)?.download?.anime?.id ?: return
            val newBlock = adapter.currentItems
                .filterIsInstance<AnimeDownloadItem>()
                .map { it.download }
                .filter { it.anime.id == animeId }
            reorder(replaceBlock(displayOrder(), { it.anime.id == animeId }, newBlock))
        }

        override fun onMenuItemClick(position: Int, menuItem: MenuItem) {
            val download = (adapter?.getItem(position) as? AnimeDownloadItem)?.download ?: return
            val order = displayOrder()
            val sameTitle: (AnimeDownload) -> Boolean = { it.anime.id == download.anime.id }
            when (menuItem.itemId) {
                R.id.move_to_top, R.id.move_to_bottom -> {
                    val toTop = menuItem.itemId == R.id.move_to_top
                    reorder(moveWithinGroup(order, { it === download }, sameTitle, toTop))
                }
                R.id.move_to_top_series, R.id.move_to_bottom_series -> {
                    val toTop = menuItem.itemId == R.id.move_to_top_series
                    reorder(moveWithinGroup(order, sameTitle, { it.source.id == download.source.id }, toTop))
                }
                R.id.cancel_download -> cancel(listOf(download))
                R.id.cancel_series -> cancel(order.filter(sameTitle))
            }
        }
    }
    // KOMI <--

    init {
        screenModelScope.launch {
            downloadManager.queueState
                .map { downloads ->
                    downloads
                        .groupBy { it.source }
                        .map { entry ->
                            AnimeDownloadHeaderItem(entry.key.id, entry.key.name, entry.value.size).apply {
                                addSubItems(0, entry.value.map { AnimeDownloadItem(it, this) })
                            }
                        }
                }
                .collect { newList -> _state.update { newList } }
        }
    }

    override fun onDispose() {
        for (job in progressJobs.values) {
            job.cancel()
        }
        progressJobs.clear()
        adapter = null
    }

    val isDownloaderRunning = downloadManager.isDownloaderRunning
        .stateIn(screenModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun getDownloadStatusFlow() = downloadManager.statusFlow()
    fun getDownloadProgressFlow() = downloadManager.progressFlow()

    fun startDownloads() {
        downloadManager.startDownloads()
    }

    fun pauseDownloads() {
        downloadManager.pauseDownloads()
    }

    fun clearQueue() {
        downloadManager.clearQueue()
    }

    fun reorder(downloads: List<AnimeDownload>) {
        downloadManager.reorderQueue(downloads)
    }

    fun cancel(downloads: List<AnimeDownload>) {
        downloadManager.cancelQueuedDownloads(downloads)
    }

    // KOMI --> sort inside each title group, keeping the shown group order
    fun <R : Comparable<R>> reorderQueue(
        selector: (AnimeDownloadItem) -> R,
        reverse: Boolean = false,
    ) {
        val items = orderBySourceAndTitle(_state.value.flatMap { it.subItems }, komiKeys.sourceId, komiKeys.titleId)
        val sorted = items.groupBy(komiKeys.titleId).values.flatMap { group ->
            group.sortedBy(selector).let { if (reverse) it.reversed() else it }
        }
        reorder(sorted.map { it.download })
    }
    // KOMI <--

    /**
     * Called when the status of a download changes.
     *
     * @param download the download whose status has changed.
     */
    fun onStatusChange(download: AnimeDownload) {
        adapter?.refreshQueueGroups() // KOMI: group rows show live status
        when (download.status) {
            AnimeDownload.State.DOWNLOADING -> {
                // Initial update of the downloaded pages
                onUpdateProgress(download)
                onUpdateDownloadedPages(download)
            }
            AnimeDownload.State.DOWNLOADED -> {
                cancelProgressJob(download)
                onUpdateProgress(download)
                onUpdateDownloadedPages(download)
            }
            AnimeDownload.State.ERROR -> cancelProgressJob(download)
            else -> {
                /* unused */
            }
        }
    }

    /**
     * Unsubscribes the given download from the progress subscriptions.
     *
     * @param download the download to unsubscribe.
     */
    private fun cancelProgressJob(download: AnimeDownload) {
        progressJobs.remove(download)?.cancel()
    }

    /**
     * Called when the progress of a download changes.
     *
     * @param download the download whose progress has changed.
     */
    private fun onUpdateProgress(download: AnimeDownload) {
        getHolder(download)?.notifyProgress()
        getHolder(download)?.notifyDownloadedPages()
    }

    /**
     * Called when a page of a download is downloaded.
     *
     * @param download the download whose page has been downloaded.
     */
    fun onUpdateDownloadedPages(download: AnimeDownload) {
        getHolder(download)?.notifyDownloadedPages()
        getHolder(download)?.notifyProgress()
    }

    /**
     * Returns the holder for the given download.
     *
     * @param download the download to find.
     * @return the holder of the download or null if it's not bound.
     */
    private fun getHolder(download: AnimeDownload): AnimeDownloadHolder? {
        return controllerBinding.root.findViewHolderForItemId(download.episode.id) as? AnimeDownloadHolder
    }
}
