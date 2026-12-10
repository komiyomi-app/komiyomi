package komiyomi.discover

import android.app.Application
import komiyomi.catalog.CatalogMedia
import komiyomi.catalog.DiscoverSection
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/**
 * Saves the last Discover rows on disk (one small JSON file per data source + Anime/Manga),
 * so Discover opens instantly and still works offline. Cover images are cached by the image loader.
 */
class DiscoverCache(app: Application = Injekt.get()) {

    private val dir = File(app.filesDir, DIR_NAME)
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class Entry(
        val savedAt: Long,
        val sections: Map<DiscoverSection, List<CatalogMedia>>,
        val forYou: List<CatalogMedia> = emptyList(),
    ) {
        val isFresh: Boolean get() = System.currentTimeMillis() - savedAt < FRESH_FOR_MS
    }

    // Disk + JSON work runs on the IO thread so opening Discover never stutters.
    suspend fun read(trackerId: Long, isManga: Boolean): Entry? = withIOContext {
        try {
            file(trackerId, isManga).takeIf { it.exists() }?.readText()?.let { json.decodeFromString<Entry>(it) }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to read Discover cache" }
            null
        }
    }

    suspend fun write(trackerId: Long, isManga: Boolean, entry: Entry) = withIOContext {
        try {
            dir.mkdirs()
            file(trackerId, isManga).writeText(json.encodeToString(Entry.serializer(), entry))
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to write Discover cache" }
        }
    }

    private fun file(trackerId: Long, isManga: Boolean) =
        File(dir, "discover_${trackerId}_${if (isManga) "manga" else "anime"}.json")

    companion object {
        const val DIR_NAME = "komi_discover_cache"

        /** Rows younger than this are shown without asking the internet again (pull down to refresh anyway). */
        private const val FRESH_FOR_MS = 6 * 60 * 60 * 1000L
    }
}
