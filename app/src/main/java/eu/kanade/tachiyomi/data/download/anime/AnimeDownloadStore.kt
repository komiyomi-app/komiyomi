package eu.kanade.tachiyomi.data.download.anime

import android.content.Context
import androidx.core.content.edit
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * This class is used to persist active downloads across application restarts.
 */
class AnimeDownloadStore(
    context: Context,
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val json: Json = Injekt.get(),
    private val getAnime: GetAnime = Injekt.get(),
    private val getEpisode: GetEpisode = Injekt.get(),
) {

    /**
     * Preference file where active downloads are stored.
     */
    private val preferences = context.getSharedPreferences("active_downloads", Context.MODE_PRIVATE)

    /**
     * Counter used to keep the queue order.
     */
    // KOMI --> start after the saved orders, so items added before restore finishes keep their place
    private var counter = preferences.all.values
        .mapNotNull { (it as? String)?.let(::deserialize)?.order }
        .maxOrNull()?.plus(1) ?: 0
    // KOMI <--

    /**
     * Adds a list of downloads to the store.
     *
     * @param downloads the list of downloads to add.
     */
    fun addAll(downloads: List<AnimeDownload>) {
        preferences.edit(commit = true) {
            // KOMI: write now so a crash or kill keeps the queue
            downloads.forEach { putString(getKey(it), serialize(it)) }
        }
    }

    /**
     * Removes a download from the store.
     *
     * @param download the download to remove.
     */
    fun remove(download: AnimeDownload) {
        preferences.edit(commit = true) {
            // KOMI: write now so a crash or kill keeps the queue
            remove(getKey(download))
        }
    }

    /**
     * Removes a list of downloads from the store.
     *
     * @param downloads the download to remove.
     */
    fun removeAll(downloads: List<AnimeDownload>) {
        preferences.edit(commit = true) {
            // KOMI: write now so a crash or kill keeps the queue
            downloads.forEach { remove(getKey(it)) }
        }
    }

    /**
     * Removes all the downloads from the store.
     */
    fun clear() {
        preferences.edit(commit = true) {
            // KOMI: write now so a crash or kill keeps the queue
            clear()
        }
    }

    /**
     * Returns the preference's key for the given download.
     *
     * @param download the download.
     */
    private fun getKey(download: AnimeDownload): String {
        return download.episode.id.toString()
    }

    /**
     * Returns the list of downloads to restore. It should be called in a background thread.
     */
    // KOMI --> wait for extensions to load; before that every source looks missing
    // and the whole saved queue was dropped and wiped.
    suspend fun restore(): List<AnimeDownload> {
        withTimeoutOrNull(SOURCES_TIMEOUT_MS) { sourceManager.isInitialized.first { it } }
        val stored = preferences.all
            .mapNotNull { (key, value) -> (value as? String)?.let(::deserialize)?.let { key to it } }
            .sortedBy { it.second.order }
        val objs = stored.map { it.second }
        // KOMI <--

        val downloads = mutableListOf<AnimeDownload>()
        if (objs.isNotEmpty()) {
            val cachedAnime = mutableMapOf<Long, Anime?>()
            for ((animeId, episodeId) in objs) {
                val anime = cachedAnime.getOrPut(animeId) {
                    runBlocking { getAnime.await(animeId) }
                } ?: continue
                val source = sourceManager.get(anime.source) as? AnimeHttpSource ?: continue
                val episode = runBlocking { getEpisode.await(episodeId) } ?: continue
                downloads.add(AnimeDownload(source, anime, episode))
            }
        }

        // KOMI --> only drop entries that can no longer be resolved; the rest are rewritten
        // in order by the downloader. Clearing everything lost the queue on a bad start.
        val kept = downloads.map { it.episode.id.toString() }.toSet()
        val dropped = stored.map { it.first }.filterNot { it in kept }
        if (dropped.isNotEmpty()) preferences.edit(commit = true) { dropped.forEach { remove(it) } }
        // KOMI <--
        return downloads
    }

    /**
     * Converts a download to a string.
     *
     * @param download the download to serialize.
     */
    private fun serialize(download: AnimeDownload): String {
        val obj = AnimeDownloadObject(download.anime.id, download.episode.id!!, counter++)
        return json.encodeToString(obj)
    }

    /**
     * Restore a download from a string.
     *
     * @param string the download as string.
     */
    private fun deserialize(string: String): AnimeDownloadObject? {
        return try {
            json.decodeFromString<AnimeDownloadObject>(string)
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * Class used for download serialization
 *
 * @param animeId the id of the anime.
 * @param episodeId the id of the episode.
 * @param order the order of the download in the queue.
 */
@Serializable
private data class AnimeDownloadObject(val animeId: Long, val episodeId: Long, val order: Int)

// KOMI
private const val SOURCES_TIMEOUT_MS = 30_000L
