package komiyomi.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.kanade.presentation.more.settings.Preference
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Settings → Reader → Advanced (Komiyomi power features, see BLUEPRINT §4.6).
 */
@Composable
fun komiReaderAdvancedGroup(): Preference.PreferenceGroup {
    val prefs = remember { KomiReaderPreferences() }
    return Preference.PreferenceGroup(
        title = stringResource(MR.strings.pref_category_advanced),
        preferenceItems = persistentListOf(
            // C15
            Preference.PreferenceItem.ListPreference(
                preference = prefs.preloadSize(),
                entries = KomiReaderPreferences.PRELOAD_SIZES
                    .associateWith { it.toString() }
                    .toImmutableMap(),
                title = stringResource(KMR.strings.reader_preload_size),
                subtitle = stringResource(KMR.strings.reader_preload_size_summary),
            ),
            // C14
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.pagePreview(),
                title = stringResource(KMR.strings.reader_page_preview),
                subtitle = stringResource(KMR.strings.reader_page_preview_summary),
            ),
        ),
    )
}
