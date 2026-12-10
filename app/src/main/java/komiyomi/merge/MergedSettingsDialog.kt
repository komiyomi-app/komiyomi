// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/manga/merged/EditMergedSettingsDialog.kt @ c66aa22 (C1),
// simplified: one dialog with up/down buttons instead of drag & drop, and a D5 "Source order" mode.
package komiyomi.merge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import dev.icerock.moko.resources.StringResource
import komiyomi.data.merge.KomiMergeRepository
import komiyomi.data.merge.MergeSettings
import komiyomi.data.merge.MergedEntry
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private data class MergeRow(val entry: MergedEntry, val title: String, val sourceName: String)

private val sortModes: List<Pair<Int, StringResource>> = listOf(
    MergeSettings.CHAPTER_SORT_NONE to KMR.strings.merged_sort_none,
    MergeSettings.CHAPTER_SORT_NO_DEDUPE to KMR.strings.merged_sort_no_dedupe,
    MergeSettings.CHAPTER_SORT_PRIORITY to KMR.strings.merged_sort_priority,
    MergeSettings.CHAPTER_SORT_MOST_CHAPTERS to KMR.strings.merged_sort_most_chapters,
    MergeSettings.CHAPTER_SORT_HIGHEST_CHAPTER_NUMBER to KMR.strings.merged_sort_highest_number,
)

/**
 * Settings of the merged entry [mergeId]. With [sourceOrderOnly] (D5 "Source order") only the
 * entry order is shown: it is the merge priority, and the order the reader/player falls back in.
 */
@Composable
fun MergedSettingsDialog(
    mergeId: Long,
    isAnime: Boolean,
    sourceOrderOnly: Boolean,
    onDismissRequest: () -> Unit,
) {
    val repository = remember { Injekt.get<KomiMergeRepository>() }
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<MergeRow>?>(null) }
    var removed by remember { mutableStateOf(emptySet<Long>()) }
    var settings by remember { mutableStateOf(MergeSettings(mergeId, MergeSettings.CHAPTER_SORT_NONE, null)) }

    LaunchedEffect(mergeId) {
        withIOContext {
            repository.getSettings(isAnime, mergeId)?.let { settings = it }
            rows = repository.getEntries(isAnime, mergeId).map { entry ->
                if (isAnime) {
                    val anime = Injekt.get<GetAnime>().await(entry.entryId)
                    val source = anime?.let { Injekt.get<AnimeSourceManager>().getOrStub(it.source).toString() }
                    MergeRow(entry, anime?.title.orEmpty(), source.orEmpty())
                } else {
                    val manga = Injekt.get<GetManga>().await(entry.entryId)
                    val source = manga?.let { Injekt.get<MangaSourceManager>().getOrStub(it.source).toString() }
                    MergeRow(entry, manga?.title.orEmpty(), source.orEmpty())
                }
            }
        }
    }

    fun move(index: Int, by: Int) {
        val list = rows?.toMutableList() ?: return
        val to = index + by
        if (to !in list.indices) return
        list.add(to, list.removeAt(index))
        rows = list
    }

    fun update(index: Int, block: (MergedEntry) -> MergedEntry) {
        rows = rows?.mapIndexed { i, row -> if (i == index) row.copy(entry = block(row.entry)) else row }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                stringResource(
                    if (sourceOrderOnly) KMR.strings.entry_source_order else KMR.strings.entry_merged_settings,
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (sourceOrderOnly) {
                    Text(stringResource(KMR.strings.source_order_summary), style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(stringResource(KMR.strings.merged_sort_mode), style = MaterialTheme.typography.titleSmall)
                    sortModes.forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = settings.chapterSortMode == mode,
                                    onClick = { settings = settings.copy(chapterSortMode = mode) },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.chapterSortMode == mode, onClick = null)
                            Text(stringResource(label))
                        }
                    }
                }
                HorizontalDivider()
                val visible = rows.orEmpty().filter { it.entry.id !in removed }
                visible.forEachIndexed { index, row ->
                    val realIndex = rows!!.indexOf(row)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(row.sourceName, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { move(realIndex, -1) }, enabled = index > 0) {
                                Icon(Icons.Outlined.ArrowUpward, stringResource(KMR.strings.merged_move_up))
                            }
                            IconButton(onClick = { move(realIndex, 1) }, enabled = index < visible.lastIndex) {
                                Icon(Icons.Outlined.ArrowDownward, stringResource(KMR.strings.merged_move_down))
                            }
                        }
                        if (!sourceOrderOnly) {
                            CheckRow(KMR.strings.merged_info_source, settings.infoEntryId == row.entry.entryId) {
                                settings = settings.copy(infoEntryId = row.entry.entryId)
                            }
                            CheckRow(KMR.strings.merged_fetch_updates, row.entry.fetchChapterUpdates) {
                                update(realIndex) { it.copy(fetchChapterUpdates = !it.fetchChapterUpdates) }
                            }
                            CheckRow(KMR.strings.merged_download, row.entry.downloadChapters) {
                                update(realIndex) { it.copy(downloadChapters = !it.downloadChapters) }
                            }
                            if (visible.size > 2) {
                                TextButton(onClick = { removed = removed + row.entry.id }) {
                                    Icon(Icons.Outlined.Delete, null)
                                    Text(stringResource(KMR.strings.merged_remove_entry))
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = rows != null,
                onClick = {
                    val current = rows.orEmpty()
                    scope.launch {
                        withIOContext {
                            val merger = KomiMerger()
                            removed.forEach { merger.removeEntry(isAnime, mergeId, it) }
                            repository.updateEntries(isAnime, current.map { it.entry }.filter { it.id !in removed })
                            if (!sourceOrderOnly) repository.saveSettings(isAnime, settings)
                        }
                        onDismissRequest()
                    }
                },
            ) { Text(stringResource(MR.strings.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) }
        },
    )
}

@Composable
private fun CheckRow(label: StringResource, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = checked, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label.let { stringResource(it) }, style = MaterialTheme.typography.bodyMedium)
    }
}
