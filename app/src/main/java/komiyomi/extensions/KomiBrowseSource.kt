package komiyomi.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.util.system.LocaleHelper
import komiyomi.ui.KomiBottomSheet
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data class KomiBrowseSource(val id: Long, val name: String, val lang: String)

/**
 * Tap on an installed extension: browse it. One usable source opens right away, several (usually one
 * per language) show a picker, and none (all switched off) opens the extension's settings page.
 */
@Composable
fun komiBrowseExtension(
    isAnime: Boolean,
    onBrowse: (sourceId: Long) -> Unit,
    onOpenSettings: (pkgName: String) -> Unit,
): (pkgName: String, sources: List<KomiBrowseSource>) -> Unit {
    var choices by remember { mutableStateOf<List<KomiBrowseSource>>(emptyList()) }
    if (choices.isNotEmpty()) {
        SourcePicker(
            sources = choices,
            onPick = {
                choices = emptyList()
                onBrowse(it.id)
            },
            onDismissRequest = { choices = emptyList() },
        )
    }

    return { pkgName, sources ->
        val usable = usableSources(isAnime, sources)
        when (usable.size) {
            0 -> onOpenSettings(pkgName)
            1 -> onBrowse(usable.single().id)
            else -> choices = usable
        }
    }
}

/** Sources that are switched on, in the user's languages if there are any of those. */
private fun usableSources(isAnime: Boolean, sources: List<KomiBrowseSource>): List<KomiBrowseSource> {
    val prefs = Injekt.get<SourcePreferences>()
    val disabled = (if (isAnime) prefs.disabledAnimeSources() else prefs.disabledMangaSources()).get()
    val languages = prefs.enabledLanguages().get()
    val on = sources.filter { it.id.toString() !in disabled }
    return on.filter { it.lang in languages }.ifEmpty { on }
}

@Composable
private fun SourcePicker(
    sources: List<KomiBrowseSource>,
    onPick: (KomiBrowseSource) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    KomiBottomSheet(onDismissRequest = onDismissRequest) {
        Text(
            text = stringResource(KMR.strings.feed_pick_source),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(modifier = Modifier.heightIn(max = 520.dp).padding(bottom = 16.dp)) {
            items(sources, key = { it.id }) { source ->
                ListItem(
                    headlineContent = { Text(source.name) },
                    supportingContent = { Text(LocaleHelper.getSourceDisplayName(source.lang, context)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .clickable { onPick(source) }
                        .padding(horizontal = 8.dp),
                )
            }
        }
    }
}
