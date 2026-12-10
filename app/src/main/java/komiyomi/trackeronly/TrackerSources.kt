package komiyomi.trackeronly

import android.content.Context
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeRelation
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SAnimeEpisodeUpdate
import eu.kanade.tachiyomi.animesource.model.SAnimeSeasonUpdate
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import komiyomi.domain.source.TrackerSource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.komiyomi.KMR

// K12: virtual sources for tracker-only entries, registered next to the local source in
// AndroidAnimeSourceManager / AndroidMangaSourceManager. They never touch the network: details
// come from the tracker when the entry is created, and there are no episodes/chapters.

class TrackerAnimeSource(context: Context) : AnimeSource {
    override val id: Long = TrackerSource.ID
    override val name: String = context.stringResource(KMR.strings.tracker_source_name)
    override val lang: String = TrackerSource.LANG
    override val supportsLatest: Boolean = false

    override suspend fun getPopularAnime(page: Int) = AnimesPage(emptyList(), false)
    override suspend fun getLatestUpdates(page: Int) = AnimesPage(emptyList(), false)
    override suspend fun getSearchAnime(
        page: Int,
        query: String,
        filters: eu.kanade.tachiyomi.animesource.model.AnimeFilterList,
    ) = AnimesPage(emptyList(), false)

    override suspend fun getAnimeEpisodeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ) = SAnimeEpisodeUpdate(anime, emptyList())

    override suspend fun getAnimeSeasonUpdate(
        anime: SAnime,
        seasons: List<SAnime>,
        fetchDetails: Boolean,
        fetchSeasons: Boolean,
    ) = SAnimeSeasonUpdate(anime, emptyList())

    override suspend fun getRelatedAnimeList(anime: SAnime): List<AnimeRelation> = emptyList()

    override fun toString() = name
}

class TrackerMangaSource(context: Context) : MangaSource {
    override val id: Long = TrackerSource.ID
    override val name: String = context.stringResource(KMR.strings.tracker_source_name)
    override val lang: String = TrackerSource.LANG

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ) = SMangaUpdate(manga, emptyList())

    override fun toString() = name
}
