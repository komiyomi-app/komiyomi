// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/source/online/all/MergedSource.kt @ c66aa22 (C1),
// as an anime variant (SY has no anime). Works like MergedMangaSource with Aniyomi's lib-17 anime API.
package komiyomi.merge

import eu.kanade.domain.entries.anime.model.toSAnime
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimeRelation
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SAnimeEpisodeUpdate
import eu.kanade.tachiyomi.animesource.model.SAnimeSeasonUpdate
import eu.kanade.tachiyomi.animesource.model.SEpisode
import komiyomi.data.merge.KomiMergeRepository
import komiyomi.domain.source.MergedSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * The merged anime source. Its entries only hold details (from the "info" entry); episodes stay on the
 * underlying entries and are shown merged by `EpisodeRepositoryImpl` (KOMI hook). An episode update
 * refreshes every underlying entry and returns no episodes (`SyncEpisodesWithSource` skips merged entries).
 */
class MergedAnimeSource : AnimeSource {

    private val repository: KomiMergeRepository by lazy { Injekt.get() }
    private val animeRepository: AnimeRepository by lazy { Injekt.get() }
    private val updateAnimeFromRemote: UpdateAnimeFromRemote by lazy { Injekt.get() }

    override val id: Long = MergedSource.ID
    override val name: String = "Merged"
    override val lang: String = "all"
    override val supportsLatest: Boolean = false
    override val supportsRelatedAnime: Boolean = false

    override suspend fun getPopularAnime(page: Int) = AnimesPage(emptyList(), false)
    override suspend fun getLatestUpdates(page: Int) = AnimesPage(emptyList(), false)
    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList) =
        AnimesPage(emptyList(), false)
    override suspend fun getRelatedAnimeList(anime: SAnime): List<AnimeRelation> = emptyList()
    override suspend fun getAnimeSeasonUpdate(
        anime: SAnime,
        seasons: List<SAnime>,
        fetchDetails: Boolean,
        fetchSeasons: Boolean,
    ) = SAnimeSeasonUpdate(anime, emptyList())

    override suspend fun getAnimeEpisodeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeEpisodeUpdate {
        val merged = animeRepository.getAnimeByUrlAndSourceId(anime.url, id)
            ?: return SAnimeEpisodeUpdate(anime, emptyList())
        val entries = repository.getEntries(anime = true, merged.id)
        require(entries.isNotEmpty()) { "Merged entry has no entries, the merge is likely corrupted" }

        if (fetchEpisodes) {
            val semaphore = Semaphore(5)
            val results = supervisorScope {
                entries.filter { it.fetchChapterUpdates }.map { entry ->
                    async {
                        semaphore.withPermit {
                            val child = runCatching { animeRepository.getAnimeById(entry.entryId) }.getOrNull()
                                ?: return@withPermit Result.success(Unit)
                            updateAnimeFromRemote.awaitEpisodesUpdate(child, fetchEpisodes = true).map { }
                        }
                    }
                }.awaitAll()
            }
            // Only fail when every entry failed.
            if (results.isNotEmpty() && results.all { it.isFailure }) throw results.first().exceptionOrNull()!!
        }

        val details = if (fetchDetails) {
            val infoId = repository.getSettings(anime = true, merged.id)?.infoEntryId
            val info = entries.firstOrNull { it.entryId == infoId } ?: entries.first()
            runCatching { animeRepository.getAnimeById(info.entryId) }.getOrNull()?.toSAnime()
                ?.also { it.url = anime.url }
                ?: anime
        } else {
            anime
        }
        return SAnimeEpisodeUpdate(details, emptyList())
    }

    override fun toString() = name
}
