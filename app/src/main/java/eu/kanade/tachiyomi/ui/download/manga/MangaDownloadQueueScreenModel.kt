package eu.kanade.tachiyomi.ui.download.manga

import android.view.MenuItem
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.databinding.DownloadListBinding
import eu.kanade.tachiyomi.source.model.Page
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MangaDownloadQueueScreenModel(
    private val downloadManager: MangaDownloadManager = Injekt.get(),
) : ScreenModel {

    private val _state = MutableStateFlow(emptyList<MangaDownloadHeaderItem>())
    val state = _state.asStateFlow()

    lateinit var controllerBinding: DownloadListBinding

    /**
     * Adapter containing the active downloads.
     */
    var adapter: MangaDownloadAdapter? = null

    /**
     * Map of jobs for active downloads.
     */
    private val progressJobs = mutableMapOf<MangaDownload, Job>()

    // KOMI --> grouped queue: source rows, then title rows, then downloads (komiyomi.ui.download.QueueGroups)
    private val komiCollapse = MutableStateFlow(QueueCollapse())
    val collapse = komiCollapse.asStateFlow()

    private val komiKeys = QueueKeys<MangaDownloadItem>(
        sourceId = { it.download.source.id },
        sourceName = { it.download.source.name },
        titleId = { it.download.manga.id },
        titleName = { it.download.manga.title },
        status = {
            when (it.download.status) {
                MangaDownload.State.DOWNLOADING -> QueueGroupStatus.DOWNLOADING
                MangaDownload.State.ERROR -> QueueGroupStatus.ERROR
                else -> QueueGroupStatus.WAITING
            }
        },
    )

    /** The flat list shown by the adapter. */
    fun groupedRows(headers: List<MangaDownloadHeaderItem>, collapse: QueueCollapse) =
        buildQueueRows(headers.flatMap { it.subItems }, komiKeys, collapse, groupListener)

    /** The whole queue (folded groups included) in the order it is shown. */
    private fun displayOrder(): List<MangaDownload> =
        orderBySourceAndTitle(downloadManager.queueState.value, { it.source.id }, { it.manga.id })

    private val groupListener = object : QueueGroupListener {
        override fun onGroupToggle(level: QueueGroupLevel, id: Long) {
            komiCollapse.update { it.toggle(level, id) }
        }

        override fun onGroupMenu(level: QueueGroupLevel, id: Long, menuItemId: Int) {
            val order = displayOrder()
            val inGroup: (MangaDownload) -> Boolean = if (level == QueueGroupLevel.SOURCE) {
                { it.source.id == id }
            } else {
                { it.manga.id == id }
            }
            when (menuItemId) {
                R.id.komi_group_cancel -> cancel(order.filter(inGroup))
                R.id.komi_group_move_to_top, R.id.komi_group_move_to_bottom -> {
                    val sourceId = order.firstOrNull(inGroup)?.source?.id ?: return
                    val parent: (MangaDownload) -> Boolean = if (level == QueueGroupLevel.SOURCE) {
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

    val listener = object : MangaDownloadAdapter.DownloadItemListener {
        /** Chapters can only be dragged inside their own title group. */
        override fun onItemReleased(position: Int) {
            val adapter = adapter ?: return
            val mangaId = (adapter.getItem(position) as? MangaDownloadItem)?.download?.manga?.id ?: return
            val newBlock = adapter.currentItems
                .filterIsInstance<MangaDownloadItem>()
                .map { it.download }
                .filter { it.manga.id == mangaId }
            reorder(replaceBlock(displayOrder(), { it.manga.id == mangaId }, newBlock))
        }

        override fun onMenuItemClick(position: Int, menuItem: MenuItem) {
            val download = (adapter?.getItem(position) as? MangaDownloadItem)?.download ?: return
            val order = displayOrder()
            val sameTitle: (MangaDownload) -> Boolean = { it.manga.id == download.manga.id }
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
                            MangaDownloadHeaderItem(entry.key.id, entry.key.name, entry.value.size).apply {
                                addSubItems(0, entry.value.map { MangaDownloadItem(it, this) })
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

    fun reorder(downloads: List<MangaDownload>) {
        downloadManager.reorderQueue(downloads)
    }

    fun cancel(downloads: List<MangaDownload>) {
        downloadManager.cancelQueuedDownloads(downloads)
    }

    // KOMI --> sort inside each title group, keeping the shown group order
    fun <R : Comparable<R>> reorderQueue(
        selector: (MangaDownloadItem) -> R,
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
    fun onStatusChange(download: MangaDownload) {
        adapter?.refreshQueueGroups() // KOMI: group rows show live status
        when (download.status) {
            MangaDownload.State.DOWNLOADING -> {
                launchProgressJob(download)
                // Initial update of the downloaded pages
                onUpdateDownloadedPages(download)
            }
            MangaDownload.State.DOWNLOADED -> {
                cancelProgressJob(download)
                onUpdateProgress(download)
                onUpdateDownloadedPages(download)
            }
            MangaDownload.State.ERROR -> cancelProgressJob(download)
            else -> {
                /* unused */
            }
        }
    }

    /**
     * Observe the progress of a download and notify the view.
     *
     * @param download the download to observe its progress.
     */
    private fun launchProgressJob(download: MangaDownload) {
        val job = screenModelScope.launch {
            while (download.pages == null) {
                delay(50)
            }

            val progressFlows = download.pages!!.map(Page::progressFlow)
            combine(progressFlows, Array<Int>::sum)
                .distinctUntilChanged()
                .debounce(50)
                .collectLatest {
                    onUpdateProgress(download)
                }
        }

        // Avoid leaking jobs
        progressJobs.remove(download)?.cancel()

        progressJobs[download] = job
    }

    /**
     * Unsubscribes the given download from the progress subscriptions.
     *
     * @param download the download to unsubscribe.
     */
    private fun cancelProgressJob(download: MangaDownload) {
        progressJobs.remove(download)?.cancel()
    }

    /**
     * Called when the progress of a download changes.
     *
     * @param download the download whose progress has changed.
     */
    private fun onUpdateProgress(download: MangaDownload) {
        getHolder(download)?.notifyProgress()
    }

    /**
     * Called when a page of a download is downloaded.
     *
     * @param download the download whose page has been downloaded.
     */
    fun onUpdateDownloadedPages(download: MangaDownload) {
        getHolder(download)?.notifyDownloadedPages()
    }

    /**
     * Returns the holder for the given download.
     *
     * @param download the download to find.
     * @return the holder of the download or null if it's not bound.
     */
    private fun getHolder(download: MangaDownload): MangaDownloadHolder? {
        return controllerBinding.root.findViewHolderForItemId(download.chapter.id) as? MangaDownloadHolder
    }
}
