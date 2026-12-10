// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateWorker.kt
// (error log grouped by error message) @ c66aa22 (C24), shown as a screen instead of a text file.
package komiyomi.updates

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.ui.komiGroupedItem
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Updates ⋮ → "Update errors": entries that failed in the last library update, grouped by error. */
class KomiUpdateErrorsScreen(private val anime: Boolean) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val store = remember { KomiUpdateErrors() }
        val errors by remember { store.changes(anime) }.collectAsState(initial = store.get(anime))

        fun retry(ids: List<Long>) {
            val started = if (anime) {
                AnimeLibraryUpdateJob.startNow(context, komiRetryIds = ids)
            } else {
                MangaLibraryUpdateJob.startNow(context, komiRetryIds = ids)
            }
            context.toast(if (started) MR.strings.updating_library else MR.strings.update_already_running)
        }

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.update_errors),
                    navigateUp = navigator::pop,
                    actions = {
                        if (errors.isNotEmpty()) {
                            IconButton(onClick = { retry(errors.map { it.id }) }) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = stringResource(KMR.strings.update_errors_retry_all),
                                )
                            }
                        }
                    },
                )
            },
        ) { contentPadding ->
            if (errors.isEmpty()) {
                EmptyScreen(KMR.strings.update_errors_empty, modifier = Modifier.padding(contentPadding))
                return@Scaffold
            }
            val unknown = stringResource(MR.strings.unknown_error)
            val groups = remember(errors) { errors.groupBy { it.error }.toList() }
            LazyColumn(contentPadding = contentPadding) {
                groups.forEach { (error, entries) ->
                    item(key = "header:$error") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                        ) {
                            Icon(
                                Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.errorContainer)
                                    .padding(6.dp),
                            )
                            Text(
                                text = error ?: unknown,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    itemsIndexed(entries, key = { _, it -> "entry:${it.id}" }) { index, entry ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(entry.title) },
                            supportingContent = { Text(sourceName(entry.sourceId)) },
                            trailingContent = {
                                IconButton(onClick = { retry(listOf(entry.id)) }) {
                                    Icon(
                                        Icons.Outlined.Refresh,
                                        contentDescription = stringResource(KMR.strings.update_errors_retry),
                                    )
                                }
                            },
                            modifier = Modifier
                                .komiGroupedItem((index == 0) to (index == entries.lastIndex))
                                .clickable {
                                    navigator.push(if (anime) AnimeScreen(entry.id) else MangaScreen(entry.id))
                                },
                        )
                    }
                }
            }
        }
    }

    private fun sourceName(sourceId: Long): String =
        if (anime) {
            Injekt.get<AnimeSourceManager>().getOrStub(sourceId).name
        } else {
            Injekt.get<MangaSourceManager>().getOrStub(sourceId).name
        }
}
