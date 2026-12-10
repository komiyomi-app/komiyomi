package komiyomi.reader

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/**
 * Komiyomi rows at the end of the reader sheet's General tab.
 */
@Composable
internal fun ColumnScope.KomiReaderSheetSettings() {
    val prefs = remember { KomiReaderPreferences() }

    // C11
    CheckboxItem(
        label = stringResource(KMR.strings.reader_auto_webtoon),
        pref = prefs.autoWebtoon(),
    )

    // C12
    val autoScrollPref = remember { prefs.autoScroll() }
    val autoScroll by autoScrollPref.collectAsState()
    CheckboxItem(
        label = stringResource(KMR.strings.reader_auto_scroll),
        pref = autoScrollPref,
    )
    if (autoScroll) {
        val intervalPref = remember { prefs.autoScrollInterval() }
        val interval by intervalPref.collectAsState()
        SliderItem(
            value = interval,
            valueRange = KomiReaderPreferences.AUTO_SCROLL_INTERVALS,
            label = stringResource(KMR.strings.reader_auto_scroll_interval),
            valueText = stringResource(KMR.strings.reader_auto_scroll_interval_value, interval),
            onChange = { intervalPref.set(it) },
            pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}
