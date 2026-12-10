// Ported from TachiyomiSY app/src/main/java/eu/kanade/domain/source/interactor/ToggleExcludeFromDataSaver.kt
// and the source options dialog in app/src/main/java/eu/kanade/presentation/browse/SourcesScreen.kt @ c66aa22 (C22).
// SY keeps per-source flags as string sets of source ids; Komiyomi does the same, one set per
// flag and item type. (Aniyomi already has SY's data-saver exclusion for manga sources.)
package komiyomi.extensions

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Advanced per-source settings (Extensions → Sources → long-press → Source settings). */
class KomiSourceSettings(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    private fun type(anime: Boolean) = if (anime) "anime" else "manga"

    /** Sources left out of global search and of the Watch/Read source matching. */
    private fun hiddenPref(anime: Boolean) =
        preferenceStore.getStringSet("komi_source_hide_search_${type(anime)}", emptySet())

    /** Sources whose entries are skipped by the library update. */
    private fun noUpdatesPref(anime: Boolean) =
        preferenceStore.getStringSet("komi_source_skip_updates_${type(anime)}", emptySet())

    fun hiddenFromSearch(anime: Boolean): Set<String> = hiddenPref(anime).get()

    fun skippedInUpdates(anime: Boolean): Set<String> = noUpdatesPref(anime).get()

    fun isHiddenFromSearch(anime: Boolean, sourceId: Long) = "$sourceId" in hiddenFromSearch(anime)

    fun isSkippedInUpdates(anime: Boolean, sourceId: Long) = "$sourceId" in skippedInUpdates(anime)

    fun setHiddenFromSearch(anime: Boolean, sourceId: Long, hidden: Boolean) =
        hiddenPref(anime).set(hiddenPref(anime).get().toggled("$sourceId", hidden))

    fun setSkippedInUpdates(anime: Boolean, sourceId: Long, skipped: Boolean) =
        noUpdatesPref(anime).set(noUpdatesPref(anime).get().toggled("$sourceId", skipped))

    private fun Set<String>.toggled(id: String, on: Boolean) = if (on) this + id else this - id
}

/** Two switches for one source. Changes are saved right away. */
@Composable
fun KomiSourceSettingsDialog(
    anime: Boolean,
    sourceId: Long,
    sourceName: String,
    onDismissRequest: () -> Unit,
) {
    val settings = remember { KomiSourceSettings() }
    var hidden by remember { mutableStateOf(settings.isHiddenFromSearch(anime, sourceId)) }
    var skipped by remember { mutableStateOf(settings.isSkippedInUpdates(anime, sourceId)) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(sourceName) },
        text = {
            Column {
                LabeledCheckbox(
                    label = stringResource(KMR.strings.source_settings_hide_search),
                    checked = hidden,
                    onCheckedChange = {
                        hidden = it
                        settings.setHiddenFromSearch(anime, sourceId, it)
                    },
                )
                LabeledCheckbox(
                    label = stringResource(KMR.strings.source_settings_skip_updates),
                    checked = skipped,
                    onCheckedChange = {
                        skipped = it
                        settings.setSkippedInUpdates(anime, sourceId, it)
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_ok)) }
        },
    )
}
