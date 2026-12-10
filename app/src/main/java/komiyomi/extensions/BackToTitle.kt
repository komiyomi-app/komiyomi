package komiyomi.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import komiyomi.details.TitleDetailsScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * K8 "Back to title": remembers the title whose Watch/Read sent the user to add extensions.
 * Once an extension of that type is installed, the Extensions tab shows a banner that
 * reopens the title and its match sheet. Kept in memory only (lost if the app is killed).
 */
object BackToTitle {

    data class Pending(
        val id: Long,
        val isAnime: Boolean,
        val title: String,
        /** Installed extensions of that type when we sent the user away. */
        val installedBefore: Int,
        /** K14: which tracker [id] belongs to. */
        val trackerId: Long = TrackerManager.ANILIST,
    )

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending = _pending.asStateFlow()

    fun remember(id: Long, isAnime: Boolean, title: String, trackerId: Long = TrackerManager.ANILIST) {
        _pending.value = Pending(id, isAnime, title, installedCount(isAnime), trackerId)
        ExtensionsTab.show(manga = !isAnime) // open the right list when the user gets there
    }

    /** Forget the title (banner used or dismissed, or the user found a source anyway). */
    fun clear(id: Long? = null) {
        if (id == null || _pending.value?.id == id) _pending.value = null
    }

    private fun installedCount(isAnime: Boolean): Int =
        if (isAnime) {
            Injekt.get<AnimeExtensionManager>().installedExtensionsFlow.value.size
        } else {
            Injekt.get<MangaExtensionManager>().installedExtensionsFlow.value.size
        }
}

/** "Back to <title>" card for the Extensions tab; shows nothing until a new extension is installed. */
@Composable
fun BackToTitleBanner(modifier: Modifier = Modifier) {
    val pending by BackToTitle.pending.collectAsStateWithLifecycle()
    val p = pending ?: return
    val installed by (
        if (p.isAnime) {
            Injekt.get<AnimeExtensionManager>().installedExtensionsFlow
        } else {
            Injekt.get<MangaExtensionManager>().installedExtensionsFlow
        }
        ).collectAsState()
    if (installed.size <= p.installedBefore) return

    val navigator = LocalNavigator.currentOrThrow
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                BackToTitle.clear()
                navigator.push(
                    TitleDetailsScreen(p.id, isAnime = p.isAnime, openMatchSheet = true, trackerId = p.trackerId),
                )
            },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp),
        ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
            Text(
                text = stringResource(KMR.strings.repo_guide_back_to, p.title),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
            )
            IconButton(onClick = { BackToTitle.clear() }) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(MR.strings.action_close))
            }
        }
    }
}
