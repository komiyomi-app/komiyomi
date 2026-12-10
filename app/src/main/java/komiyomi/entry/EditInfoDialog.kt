// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/ui/manga/EditMangaDialog.kt @ c66aa22.
// Simplified: plain text fields (genres comma separated) instead of SY's chip editor and tracker
// autofill, and it works for anime too (C4). The cover image itself is still changed by tapping
// the cover (Aniyomi's own "Edit cover"); here only the cover URL can be overridden.
package komiyomi.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import komiyomi.data.custominfo.KomiCustomInfo
import komiyomi.data.custominfo.KomiCustomInfos
import komiyomi.ui.KomiDialogSheet
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.MangaUpdate
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The values shown in the dialog (source values with any earlier edits applied). */
private data class EntryInfo(
    val title: String,
    val author: String,
    val artist: String,
    val thumbnailUrl: String,
    val description: String,
    val genre: String,
    val status: Long,
)

private suspend fun loadInfo(entryId: Long, isAnime: Boolean): EntryInfo? = withIOContext {
    if (isAnime) {
        Injekt.get<GetAnime>().await(entryId)?.let {
            EntryInfo(
                it.title,
                it.author.orEmpty(),
                it.artist.orEmpty(),
                it.thumbnailUrl.orEmpty(),
                it.description.orEmpty(),
                it.genre.orEmpty().joinToString(", "),
                it.status,
            )
        }
    } else {
        Injekt.get<GetManga>().await(entryId)?.let {
            EntryInfo(
                it.title,
                it.author.orEmpty(),
                it.artist.orEmpty(),
                it.thumbnailUrl.orEmpty(),
                it.description.orEmpty(),
                it.genre.orEmpty().joinToString(", "),
                it.status,
            )
        }
    }
}

/**
 * Saves only the fields the user changed, on top of earlier edits. [newInfo] null = reset all.
 * A tiny DB update afterwards makes the open screens re-read the entry (and reload the cover).
 */
private suspend fun saveInfo(entryId: Long, isAnime: Boolean, shown: EntryInfo, newInfo: EntryInfo?) = withIOContext {
    val store = if (isAnime) KomiCustomInfos.anime else KomiCustomInfos.manga
    if (newInfo == null) {
        store.remove(entryId)
    } else {
        val old = store.get(entryId) ?: KomiCustomInfo(entryId)
        fun pick(new: String, shownValue: String, oldValue: String?): String? =
            if (new.trim() != shownValue) new.trim().ifBlank { null } else oldValue
        val newGenre = newInfo.genre.split(",").map { it.trim() }.filter { it.isNotBlank() }
        store.set(
            KomiCustomInfo(
                id = entryId,
                title = pick(newInfo.title, shown.title, old.title),
                author = pick(newInfo.author, shown.author, old.author),
                artist = pick(newInfo.artist, shown.artist, old.artist),
                thumbnailUrl = pick(newInfo.thumbnailUrl, shown.thumbnailUrl, old.thumbnailUrl),
                description = pick(newInfo.description, shown.description, old.description),
                genre = if (newInfo.genre.trim() != shown.genre) newGenre.ifEmpty { null } else old.genre,
                status = if (newInfo.status != shown.status) newInfo.status else old.status,
            ),
        )
    }
    val now = System.currentTimeMillis()
    if (isAnime) {
        Injekt.get<UpdateAnime>().await(AnimeUpdate(id = entryId, coverLastModified = now))
    } else {
        Injekt.get<UpdateManga>().await(MangaUpdate(id = entryId, coverLastModified = now))
    }
}

// Same order and values as SManga/SAnime status constants (0..6).
private val statusLabels: List<StringResource> = listOf(
    MR.strings.unknown,
    MR.strings.ongoing,
    MR.strings.completed,
    MR.strings.licensed,
    MR.strings.publishing_finished,
    MR.strings.cancelled,
    MR.strings.on_hiatus,
)

@Composable
fun EditInfoDialog(
    entryId: Long,
    isAnime: Boolean,
    onDismissRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf<EntryInfo?>(null) }
    var edit by remember { mutableStateOf<EntryInfo?>(null) }
    LaunchedEffect(entryId, isAnime) {
        val info = loadInfo(entryId, isAnime)
        shown = info
        edit = info
    }
    val current = edit
    val hasEdits = remember(entryId, isAnime) {
        (if (isAnime) KomiCustomInfos.anime else KomiCustomInfos.manga).get(entryId) != null
    }

    KomiDialogSheet(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KMR.strings.entry_edit_info)) },
        text = {
            if (current != null) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    InfoField(current.title, MR.strings.title) { edit = current.copy(title = it) }
                    InfoField(current.author, MR.strings.author) { edit = current.copy(author = it) }
                    InfoField(current.artist, MR.strings.artist) { edit = current.copy(artist = it) }
                    InfoField(current.thumbnailUrl, KMR.strings.edit_info_cover_url) {
                        edit = current.copy(thumbnailUrl = it)
                    }
                    InfoField(current.description, KMR.strings.edit_info_description, singleLine = false) {
                        edit = current.copy(description = it)
                    }
                    InfoField(current.genre, KMR.strings.edit_info_genres, singleLine = false) {
                        edit = current.copy(genre = it)
                    }
                    StatusPicker(current.status) { edit = current.copy(status = it) }
                    if (hasEdits) {
                        OutlinedButton(
                            onClick = {
                                val base = shown ?: return@OutlinedButton
                                scope.launch { saveInfo(entryId, isAnime, base, null) }
                                onDismissRequest()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(KMR.strings.edit_info_reset))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = current != null,
                onClick = {
                    val base = shown
                    val changed = edit
                    if (base != null && changed != null && changed != base) {
                        scope.launch { saveInfo(entryId, isAnime, base, changed) }
                    }
                    onDismissRequest()
                },
            ) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
    )
}

@Composable
private fun InfoField(
    value: String,
    label: StringResource,
    singleLine: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 6,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun StatusPicker(status: Long, onSelect: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val index = status.toInt().takeIf { it in statusLabels.indices } ?: 0
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("${stringResource(MR.strings.status)}: ${stringResource(statusLabels[index])}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            statusLabels.forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        expanded = false
                        onSelect(i.toLong())
                    },
                )
            }
        }
    }
}
