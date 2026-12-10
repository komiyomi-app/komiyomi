// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/source/online/all/MergedSource.kt @ c66aa22 (C1).
// Changes: a plain MangaSource (not a catalogue, so it never shows in Browse), Metro DI → Injekt,
// chapters are synced per underlying entry with Aniyomi's SyncChaptersWithSource.
package komiyomi.merge

import eu.kanade.domain.entries.manga.model.toSManga
import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import komiyomi.data.merge.KomiMergeRepository
import komiyomi.domain.source.MergedSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * The merged source. Its entries only hold details (copied from the "info" entry); chapters stay on
 * the underlying entries and are shown merged by `ChapterRepositoryImpl` (KOMI hook).
 *
 * [getChapterList] refreshes every underlying entry and returns nothing: `SyncChaptersWithSource`
 * skips merged entries (KOMI hook), so the merged entry itself never gets chapters.
 */
class MergedMangaSource(
    private val sourceManager: MangaSourceManager,
) : MangaSource {

    private val repository: KomiMergeRepository by lazy { Injekt.get() }
    private val getManga: GetManga by lazy { Injekt.get() }
    private val mangaRepository: MangaRepository by lazy { Injekt.get() }
    private val syncChaptersWithSource: SyncChaptersWithSource by lazy { Injekt.get() }

    override val id: Long = MergedSource.ID
    override val name: String = "Merged"
    override val lang: String = "all"

    override suspend fun getMangaDetails(manga: SManga): SManga = withIOContext {
        val merged = requireNotNull(mangaRepository.getMangaByUrlAndSourceId(manga.url, id)) {
            "merged manga not in db"
        }
        val entries = repository.getEntries(anime = false, merged.id)
        require(entries.isNotEmpty()) { "Merged entry has no entries, the merge is likely corrupted" }
        val infoId = repository.getSettings(anime = false, merged.id)?.infoEntryId
        val info = entries.firstOrNull { it.entryId == infoId } ?: entries.first()
        val details = getManga.await(info.entryId)?.toSManga() ?: merged.toSManga()
        details.url = manga.url
        details
    }

    override suspend fun getChapterList(manga: SManga): List<SChapter> {
        val merged = mangaRepository.getMangaByUrlAndSourceId(manga.url, id) ?: return emptyList()
        fetchChaptersAndSync(merged)
        return emptyList()
    }

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate = SMangaUpdate(
        if (fetchDetails) getMangaDetails(manga) else manga,
        if (fetchChapters) getChapterList(manga) else emptyList(),
    )

    override suspend fun getPageList(chapter: SChapter): List<Page> =
        throw UnsupportedOperationException("Merged chapters are loaded from their own source")

    /** Refreshes the chapters of every underlying entry that has "fetch updates" on. */
    suspend fun fetchChaptersAndSync(manga: Manga): List<Chapter> {
        val entries = repository.getEntries(anime = false, manga.id)
        require(entries.isNotEmpty()) { "Merged entry has no entries, the merge is likely corrupted" }

        val semaphore = Semaphore(5)
        var exception: Exception? = null
        return supervisorScope {
            entries
                .filter { it.fetchChapterUpdates }
                .map { entry ->
                    async {
                        semaphore.withPermit {
                            try {
                                val child = getManga.await(entry.entryId) ?: return@withPermit emptyList()
                                val source = sourceManager.getOrStub(child.source)
                                val chapters = source.getChapterList(child.toSManga())
                                syncChaptersWithSource.await(chapters, child, source)
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                logcat(LogPriority.WARN, e) { "Merged entry ${entry.entryId} failed to update" }
                                exception = e
                                emptyList()
                            }
                        }
                    }
                }
                .awaitAll()
                .flatten()
        }.also { result ->
            // Only fail when nothing could be updated.
            if (result.isEmpty()) exception?.let { throw it }
        }
    }

    override fun toString() = name
}
