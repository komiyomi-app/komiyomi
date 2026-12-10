// Ported from Mihon app/src/main/java/mihon/feature/migration/list/search/SmartSourceSearchEngine.kt @ 0ea2a8a
// KOMI: split into an anime and a manga variant, and returns ranked results via rankedSearch().
package komiyomi.match

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AnimeSmartSearchEngine(extraSearchParams: String? = null) : BaseSmartSearchEngine<SAnime>(extraSearchParams) {

    override fun getTitle(result: SAnime) = result.title

    override fun getKey(result: SAnime) = result.url

    /** All good matches for any of [titles] in [source], best first. */
    suspend fun search(source: AnimeSource, titles: List<String>): List<SearchEntry<SAnime>> {
        return rankedSearch(makeSearchAction(source), titles)
    }

    // Sources aren't main-safe: their default implementations block on the network
    private fun makeSearchAction(source: AnimeSource): SearchAction<SAnime> = { query ->
        withContext(Dispatchers.IO) { source.getSearchAnime(1, query, source.getFilterList()).animes }
    }
}

class MangaSmartSearchEngine(extraSearchParams: String? = null) : BaseSmartSearchEngine<SManga>(extraSearchParams) {

    override fun getTitle(result: SManga) = result.title

    override fun getKey(result: SManga) = result.url

    /** All good matches for any of [titles] in [source], best first. */
    suspend fun search(source: CatalogueSource, titles: List<String>): List<SearchEntry<SManga>> {
        return rankedSearch(makeSearchAction(source), titles)
    }

    // Sources aren't main-safe: their default implementations block on the network
    private fun makeSearchAction(source: CatalogueSource): SearchAction<SManga> = { query ->
        withContext(Dispatchers.IO) { source.getSearchManga(1, query, source.getFilterList()).mangas }
    }
}
