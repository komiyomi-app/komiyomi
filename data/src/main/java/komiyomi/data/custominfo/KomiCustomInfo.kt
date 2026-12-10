// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaViewModel.kt
// (updateMangaInfo / setMangaUserInfo) @ c66aa22. SY keeps user edits in extra `user_*` columns of
// the manga table; Komiyomi keeps them in a small local JSON file per item type (like SY's older
// CustomMangaManager), so no upstream table changes are needed. The DB mappers apply them (C4).
package komiyomi.data.custominfo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** User-edited info for one library entry. A null field means "use the source's value". */
@Serializable
data class KomiCustomInfo(
    val id: Long,
    val title: String? = null,
    val author: String? = null,
    val artist: String? = null,
    val thumbnailUrl: String? = null,
    val description: String? = null,
    val genre: List<String>? = null,
    val status: Long? = null,
) {
    val isEmpty: Boolean
        get() = title == null &&
            author == null &&
            artist == null &&
            thumbnailUrl == null &&
            description == null &&
            genre == null &&
            status == null
}

/** One JSON file of [KomiCustomInfo], kept in memory so the DB mappers can read it synchronously. */
class KomiCustomInfoStore(private val file: File?) {

    private val json = Json { ignoreUnknownKeys = true }
    private val edits = ConcurrentHashMap<Long, KomiCustomInfo>()

    init {
        try {
            file?.takeIf { it.exists() }?.readText()?.let { text ->
                json.decodeFromString<List<KomiCustomInfo>>(text).forEach { edits[it.id] = it }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Could not read ${file?.name}" }
        }
    }

    fun get(id: Long): KomiCustomInfo? = edits[id]

    fun getAll(): List<KomiCustomInfo> = edits.values.toList()

    /** Saves (or, when [info] is empty, removes) the edits for [KomiCustomInfo.id]. */
    @Synchronized
    fun set(info: KomiCustomInfo) {
        if (info.isEmpty) edits.remove(info.id) else edits[info.id] = info
        save()
    }

    @Synchronized
    fun remove(id: Long) {
        if (edits.remove(id) != null) save()
    }

    private fun save() {
        val target = file ?: return
        try {
            target.parentFile?.mkdirs()
            target.writeText(json.encodeToString(edits.values.toList()))
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Could not write ${target.name}" }
        }
    }
}

/** Entry point used by the DB mappers. [init] is called once from the app's DI setup. */
object KomiCustomInfos {
    @Volatile
    var manga: KomiCustomInfoStore = KomiCustomInfoStore(null)
        private set

    @Volatile
    var anime: KomiCustomInfoStore = KomiCustomInfoStore(null)
        private set

    fun init(filesDir: File) {
        manga = KomiCustomInfoStore(File(filesDir, "komi_custom_manga_info.json"))
        anime = KomiCustomInfoStore(File(filesDir, "komi_custom_anime_info.json"))
    }

    fun apply(manga: Manga): Manga {
        val info = this.manga.get(manga.id) ?: return manga
        return manga.copy(
            title = info.title ?: manga.title,
            author = info.author ?: manga.author,
            artist = info.artist ?: manga.artist,
            thumbnailUrl = info.thumbnailUrl ?: manga.thumbnailUrl,
            description = info.description ?: manga.description,
            genre = info.genre ?: manga.genre,
            status = info.status ?: manga.status,
        )
    }

    fun apply(anime: Anime): Anime {
        val info = this.anime.get(anime.id) ?: return anime
        return anime.copy(
            title = info.title ?: anime.title,
            author = info.author ?: anime.author,
            artist = info.artist ?: anime.artist,
            thumbnailUrl = info.thumbnailUrl ?: anime.thumbnailUrl,
            description = info.description ?: anime.description,
            genre = info.genre ?: anime.genre,
            status = info.status ?: anime.status,
        )
    }
}
