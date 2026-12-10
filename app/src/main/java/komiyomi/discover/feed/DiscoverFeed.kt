// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/browse/feed/FeedViewModel.kt @ c66aa22 (C3).
// Komiyomi: the feed is an optional Discover section ("From your sources"), for anime and manga.
// Results are only saved to the DB when the user opens one (SY saved every result).
package komiyomi.discover.feed

import androidx.compose.runtime.Immutable
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import komiyomi.browse.KomiFilterSerializer
import komiyomi.data.feed.KomiFeed
import komiyomi.data.feed.KomiFeedRepository
import komiyomi.data.savedsearch.KomiSavedSearch
import komiyomi.data.savedsearch.KomiSavedSearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.entries.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Komiyomi preferences for the Discover feed. */
class KomiFeedPreferences(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    /** "From your sources" on Discover; off by default (§4.6 level 2). */
    fun enabled() = preferenceStore.getBoolean("komi_discover_feed_enabled", false)
}

/** A source the user can build a feed from. */
@Immutable
data class FeedSource(val id: Long, val name: String, val lang: String, val supportsLatest: Boolean)

/** One cover in a feed row. Kept as the source's own data until the user opens it. */
@Immutable
data class FeedItem(
    val sourceId: Long,
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    internal val sManga: SManga? = null,
    internal val sAnime: SAnime? = null,
)

/** One feed row; [items] null = still loading, empty = nothing (or an error). */
@Immutable
data class FeedRow(
    val feed: KomiFeed,
    val title: String,
    val items: List<FeedItem>?,
)

/** Loads feed rows and turns a tapped item into a local entry id. */
class DiscoverFeedLoader(
    private val repository: KomiFeedRepository = Injekt.get(),
    private val savedSearchRepository: KomiSavedSearchRepository = Injekt.get(),
    private val mangaSourceManager: MangaSourceManager = Injekt.get(),
    private val animeSourceManager: AnimeSourceManager = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val getMangaByUrlAndSourceId: GetMangaByUrlAndSourceId = Injekt.get(),
    private val getAnimeByUrlAndSourceId: GetAnimeByUrlAndSourceId = Injekt.get(),
) {

    fun feeds(anime: Boolean) = repository.subscribeGlobal(anime)

    /** Installed, enabled sources (pinned first), like SY's "add feed" list. Local source excluded. */
    fun sources(anime: Boolean): List<FeedSource> {
        val languages = sourcePreferences.enabledLanguages().get()
        val disabled: Set<String>
        val pinned: Set<String>
        val all = if (anime) {
            disabled = sourcePreferences.disabledAnimeSources().get()
            pinned = sourcePreferences.pinnedAnimeSources().get()
            animeSourceManager.getAll().filterIsInstance<AnimeCatalogueSource>()
                .map { FeedSource(it.id, it.name, it.lang, it.supportsLatest) }
        } else {
            disabled = sourcePreferences.disabledMangaSources().get()
            pinned = sourcePreferences.pinnedMangaSources().get()
            mangaSourceManager.getCatalogueSources()
                .map { FeedSource(it.id, it.name, it.lang, it.supportsLatest) }
        }
        return all
            .filter { it.id != LOCAL_SOURCE_ID && it.lang in languages && it.id.toString() !in disabled }
            .sortedWith(
                compareBy<FeedSource> { it.id.toString() !in pinned }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
    }

    suspend fun savedSearches(anime: Boolean, sourceId: Long): List<KomiSavedSearch> =
        savedSearchRepository.getAll(anime).filter { it.source == sourceId }

    suspend fun add(anime: Boolean, sourceId: Long, savedSearchId: Long?) =
        repository.insertGlobal(anime, sourceId, savedSearchId)

    suspend fun delete(anime: Boolean, feedId: Long) = repository.delete(anime, feedId)

    suspend fun reorder(anime: Boolean, ids: List<Long>) = repository.reorder(anime, ids)

    fun sourceName(anime: Boolean, sourceId: Long): String = if (anime) {
        animeSourceManager.get(sourceId)?.name
    } else {
        mangaSourceManager.get(sourceId)?.name
    } ?: sourceId.toString()

    /** Row title: "Source" for Latest/Popular, "Source · saved search" otherwise. */
    fun rowTitle(anime: Boolean, feed: KomiFeed): String {
        val source = sourceName(anime, feed.source)
        return if (feed.name == null) source else "$source · ${feed.name}"
    }

    /** First page of the feed. Throws on network errors (the caller shows an empty row). */
    suspend fun load(anime: Boolean, feed: KomiFeed): List<FeedItem> = withContext(Dispatchers.IO) {
        if (anime) {
            val source = animeSourceManager.get(feed.source) as? AnimeCatalogueSource ?: return@withContext emptyList()
            val page = when {
                feed.savedSearchId != null -> {
                    val filters = source.getFilterList()
                    applyFilters(filters, feed.filtersJson)
                    source.getSearchAnime(1, feed.query.orEmpty(), filters)
                }
                source.supportsLatest -> source.getLatestUpdates(1)
                else -> source.getPopularAnime(1)
            }
            page.animes.map { FeedItem(source.id, it.url, it.title, it.thumbnail_url, sAnime = it) }
        } else {
            val source = mangaSourceManager.get(feed.source) as? CatalogueSource ?: return@withContext emptyList()
            val page = when {
                feed.savedSearchId != null -> {
                    val filters = source.getFilterList()
                    applyFilters(filters, feed.filtersJson)
                    source.getSearchManga(1, feed.query.orEmpty(), filters)
                }
                source.supportsLatest -> source.getLatestUpdates(1)
                else -> source.getPopularManga(1)
            }
            page.mangas.map { FeedItem(source.id, it.url, it.title, it.thumbnail_url, sManga = it) }
        }
    }

    /** Saves the tapped item (not in the library) and returns its local id for the title screen. */
    suspend fun toLocalId(item: FeedItem): Long? = withContext(Dispatchers.IO) {
        val sAnime = item.sAnime
        val sManga = item.sManga
        when {
            sAnime != null -> {
                val anime = getAnimeByUrlAndSourceId.await(sAnime.url, item.sourceId)
                    ?: networkToLocalAnime.await(sAnime.toDomainAnime(item.sourceId))
                anime.id
            }
            sManga != null -> {
                val manga = getMangaByUrlAndSourceId.await(sManga.url, item.sourceId)
                    ?: networkToLocalManga.await(sManga.toDomainManga(item.sourceId))
                manga.id
            }
            else -> null
        }
    }

    private fun applyFilters(filters: FilterList, json: String?) {
        runCatching { KomiFilterSerializer.parse(json)?.let { KomiFilterSerializer.deserialize(filters, it) } }
    }

    private fun applyFilters(filters: AnimeFilterList, json: String?) {
        runCatching { KomiFilterSerializer.parse(json)?.let { KomiFilterSerializer.deserialize(filters, it) } }
    }

    companion object {
        /** Same cap as TachiyomiSY. */
        const val MAX_FEEDS = 10
        private const val LOCAL_SOURCE_ID = 0L
    }
}
