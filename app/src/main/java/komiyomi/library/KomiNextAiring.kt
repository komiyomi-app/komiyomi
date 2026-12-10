package komiyomi.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.anilist.AnilistCatalogProvider
import komiyomi.domain.link.MediaLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.presentation.core.components.Badge
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * "Next episode" badge on anime library covers ("Ep 5 · 2d"). Airing times come from AniList for
 * library anime linked to AniList (or MyAnimeList, mapped through AniList). Refreshed at most every
 * few hours when the anime library opens; kept in memory.
 */
object KomiNextAiring {

    /** Library anime ID → (episode, airs at epoch seconds). */
    private val _state = MutableStateFlow<Map<Long, Pair<Int, Long>>>(emptyMap())
    val state: StateFlow<Map<Long, Pair<Int, Long>>> = _state.asStateFlow()

    private var lastLoad = 0L
    private const val REFRESH_MS = 3 * 60 * 60 * 1000L
    private const val SHOW_WITHIN_S = 7 * 24 * 60 * 60L

    suspend fun refresh(force: Boolean = false) = withIOContext {
        val now = System.currentTimeMillis()
        if (!force && now - lastLoad < REFRESH_MS) return@withIOContext
        lastLoad = now
        try {
            val links = Injekt.get<MediaLinks>()
            val anilist = CatalogProvider.default as AnilistCatalogProvider
            // AniList ID → library anime ID
            val byAnilist = links.getFavoriteLinks(true, TrackerManager.ANILIST)
                .associate { it.remoteId to it.entryId }.toMutableMap()
            val malLinks = links.getFavoriteLinks(true, CatalogProvider.MAL)
                .filter { link -> byAnilist.values.none { it == link.entryId } }
            if (malLinks.isNotEmpty()) {
                val map = anilist.mapIds(malLinks.map { it.remoteId }, fromMal = true, isManga = false)
                malLinks.forEach { link -> map[link.remoteId]?.let { byAnilist[it] = link.entryId } }
            }
            if (byAnilist.isEmpty()) return@withIOContext
            val airing = anilist.nextAiring(byAnilist.keys.toList())
            _state.value = airing.mapNotNull { (anilistId, next) ->
                byAnilist[anilistId]?.let { it to next }
            }.toMap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastLoad = 0L // try again next time
            logcat(LogPriority.WARN, e) { "Next airing: could not load" }
        }
    }

    /** Short label like "Ep 5 · 2d", or null when nothing airs within a week. */
    fun label(next: Pair<Int, Long>?): String? {
        next ?: return null
        val left = next.second - System.currentTimeMillis() / 1000
        if (left > SHOW_WITHIN_S) return null
        val time = when {
            left <= 0 -> "now"
            left < 3600 -> "${left / 60}m"
            left < 86400 -> "${left / 3600}h"
            else -> "${left / 86400}d"
        }
        return "Ep ${next.first} · $time"
    }
}

/** The badge itself, for the library grids and list. Shows nothing when nothing airs soon. */
@Composable
fun KomiNextAiringBadge(next: Pair<Int, Long>?) {
    val text = KomiNextAiring.label(next) ?: return
    Badge(
        text = text,
        color = MaterialTheme.colorScheme.secondaryContainer,
        textColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}
