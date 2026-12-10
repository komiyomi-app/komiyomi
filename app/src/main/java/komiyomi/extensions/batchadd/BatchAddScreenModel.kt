// Ported from TachiyomiSY exh/ui/batchadd/BatchAddViewModel.kt @ c66aa22
// Komiyomi: no gallery-specific parsing; each line is a title URL resolved by the
// installed extensions (ResolvableSource / ResolvableAnimeSource), for anime and manga.
package komiyomi.extensions.batchadd

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.tachiyomi.animesource.online.ResolvableAnimeSource
import eu.kanade.tachiyomi.source.online.ResolvableSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import logcat.LogPriority
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import eu.kanade.tachiyomi.animesource.online.UriType as AnimeUriType
import eu.kanade.tachiyomi.source.online.UriType as MangaUriType

class BatchAddScreenModel(
    private val isAnime: Boolean,
    private val mangaSourceManager: MangaSourceManager = Injekt.get(),
    private val animeSourceManager: AnimeSourceManager = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val getMangaByUrlAndSourceId: GetMangaByUrlAndSourceId = Injekt.get(),
    private val getAnimeByUrlAndSourceId: GetAnimeByUrlAndSourceId = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val updateAnime: UpdateAnime = Injekt.get(),
) : StateScreenModel<BatchAddScreenModel.State>(State()) {

    private var job: Job? = null

    fun updateText(text: String) {
        mutableState.update { it.copy(text = text) }
    }

    fun dismissDialog() {
        mutableState.update { it.copy(showEmptyDialog = false) }
    }

    fun start() {
        val urls = state.value.text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (urls.isEmpty()) {
            mutableState.update { it.copy(showEmptyDialog = true) }
            return
        }

        mutableState.update {
            it.copy(adding = true, progress = 0, progressTotal = urls.size, events = emptyList())
        }

        job = screenModelScope.launchIO {
            urls.forEachIndexed { i, url ->
                ensureActive()
                val title = try {
                    if (isAnime) addAnime(url) else addManga(url)
                } catch (e: Exception) {
                    logcat(LogPriority.WARN, e) { "Batch add failed for $url" }
                    null
                }
                mutableState.update {
                    it.copy(
                        progress = i + 1,
                        events = it.events + Event(url = url, title = title),
                    )
                }
            }
        }
    }

    fun finish() {
        job?.cancel()
        job = null
        mutableState.update { State() }
    }

    /** Returns the added title, or null when no installed extension could open the URL. */
    private suspend fun addManga(url: String): String? {
        val source = mangaSourceManager.getCatalogueSources()
            .filterIsInstance<ResolvableSource>()
            .firstOrNull { it.getUriType(url) == MangaUriType.Manga }
            ?: return null
        val sManga = source.getManga(url) ?: return null
        val manga = getMangaByUrlAndSourceId.await(sManga.url, source.id)
            ?: networkToLocalManga.await(sManga.toDomainManga(source.id))
        if (!manga.favorite) updateManga.awaitUpdateFavorite(manga.id, true)
        return manga.title
    }

    private suspend fun addAnime(url: String): String? {
        val source = animeSourceManager.getAll()
            .filterIsInstance<ResolvableAnimeSource>()
            .firstOrNull { it.getUriType(url) == AnimeUriType.Anime }
            ?: return null
        val sAnime = source.getAnime(url) ?: return null
        val anime = getAnimeByUrlAndSourceId.await(sAnime.url, source.id)
            ?: networkToLocalAnime.await(sAnime.toDomainAnime(source.id))
        if (!anime.favorite) updateAnime.awaitUpdateFavorite(anime.id, true)
        return anime.title
    }

    @Immutable
    data class Event(val url: String, val title: String?) {
        val ok: Boolean get() = title != null
    }

    @Immutable
    data class State(
        val text: String = "",
        val adding: Boolean = false,
        val progress: Int = 0,
        val progressTotal: Int = 0,
        val events: List<Event> = emptyList(),
        val showEmptyDialog: Boolean = false,
    ) {
        val done: Boolean get() = adding && progress == progressTotal
    }
}
