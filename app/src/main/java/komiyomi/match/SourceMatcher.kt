package komiyomi.match

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.anime.isLocalOrStub
import eu.kanade.tachiyomi.source.manga.isLocalOrStub
import eu.kanade.tachiyomi.source.model.SManga
import komiyomi.catalog.CatalogDetails
import komiyomi.extensions.KomiSourceSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One search result from one extension, with how well it matches the tracker title. */
data class MatchCandidate(
    val sourceId: Long,
    val sourceName: String,
    val sourceLang: String,
    val title: String,
    val thumbnailUrl: String?,
    /** 0.0–1.0, higher is better. */
    val score: Double,
    /** Exactly one of these is set, depending on anime or manga. */
    val anime: SAnime? = null,
    val manga: SManga? = null,
) {
    val url: String get() = anime?.url ?: manga?.url.orEmpty()
    val key: String get() = "$sourceId|$url"
    val isBestMatch: Boolean get() = score >= BaseSmartSearchEngine.BEST_MATCH_THRESHOLD
}

/** What one source returned. [error] is set if every query to that source failed. */
data class SourceMatchResult(
    val sourceId: Long,
    val candidates: List<MatchCandidate>,
    val error: Throwable? = null,
)

/**
 * Komiyomi matching engine (BLUEPRINT §5.4): searches the user's installed extensions for a
 * tracker title, using all its title variants, and streams ranked results per source.
 */
class SourceMatcher(
    private val animeSourceManager: AnimeSourceManager = Injekt.get(),
    private val mangaSourceManager: MangaSourceManager = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
) {
    private val animeEngine = AnimeSmartSearchEngine()
    private val mangaEngine = MangaSmartSearchEngine()

    /** Installed, enabled anime sources (no local source), pinned first. Same filter as global search. */
    fun animeSources(): List<AnimeSource> {
        val languages = sourcePreferences.enabledLanguages().get()
        val disabled = sourcePreferences.disabledAnimeSources().get() +
            KomiSourceSettings().hiddenFromSearch(anime = true) // C22
        val pinned = sourcePreferences.pinnedAnimeSources().get()
        return animeSourceManager.getAll()
            .filter { !it.isLocalOrStub() && it.lang in languages && "${it.id}" !in disabled }
            .sortedWith(compareBy({ "${it.id}" !in pinned }, { "${it.name.lowercase()} (${it.lang})" }))
    }

    /** Installed, enabled manga sources (no local source), pinned first. Same filter as global search. */
    fun mangaSources(): List<CatalogueSource> {
        val languages = sourcePreferences.enabledLanguages().get()
        val disabled = sourcePreferences.disabledMangaSources().get() +
            KomiSourceSettings().hiddenFromSearch(anime = false) // C22
        val pinned = sourcePreferences.pinnedMangaSources().get()
        return mangaSourceManager.getCatalogueSources()
            .filter { !it.isLocalOrStub() && it.lang in languages && "${it.id}" !in disabled }
            .sortedWith(compareBy({ "${it.id}" !in pinned }, { "${it.name.lowercase()} (${it.lang})" }))
    }

    fun sourceCount(isAnime: Boolean): Int = if (isAnime) animeSources().size else mangaSources().size

    /**
     * Searches every source with [titles] (at most [MAX_PARALLEL] sources at once) and emits each
     * source's result as soon as it is done.
     */
    fun search(isAnime: Boolean, titles: List<String>): Flow<SourceMatchResult> = channelFlow {
        val semaphore = Semaphore(MAX_PARALLEL)
        if (isAnime) {
            animeSources().forEach { source ->
                launch {
                    semaphore.withPermit {
                        send(
                            runSource(source.id) {
                                animeEngine.search(source, titles).take(MAX_PER_SOURCE).map {
                                    MatchCandidate(
                                        sourceId = source.id,
                                        sourceName = source.name,
                                        sourceLang = source.lang,
                                        title = it.entry.title,
                                        thumbnailUrl = it.entry.thumbnail_url,
                                        score = it.distance,
                                        anime = it.entry,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        } else {
            mangaSources().forEach { source ->
                launch {
                    semaphore.withPermit {
                        send(
                            runSource(source.id) {
                                mangaEngine.search(source, titles).take(MAX_PER_SOURCE).map {
                                    MatchCandidate(
                                        sourceId = source.id,
                                        sourceName = source.name,
                                        sourceLang = source.lang,
                                        title = it.entry.title,
                                        thumbnailUrl = it.entry.thumbnail_url,
                                        score = it.distance,
                                        manga = it.entry,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    private suspend fun runSource(sourceId: Long, block: suspend () -> List<MatchCandidate>): SourceMatchResult {
        return try {
            SourceMatchResult(sourceId, block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Matching failed for source $sourceId" }
            SourceMatchResult(sourceId, emptyList(), e)
        }
    }

    companion object {
        const val MAX_PARALLEL = 5
        const val MAX_PER_SOURCE = 3
        private const val MAX_VARIANTS = 5

        /**
         * Title variants to search with, most useful first: English and romaji are what most
         * extensions index; native and synonyms help with the rest. Duplicates are removed.
         */
        fun titleVariants(details: CatalogDetails): List<String> {
            return (
                listOfNotNull(details.titleEnglish, details.titleRomaji, details.title, details.titleNative) +
                    details.synonyms
                )
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(MAX_VARIANTS)
        }
    }
}
