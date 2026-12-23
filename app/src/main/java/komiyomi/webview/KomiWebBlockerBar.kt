package komiyomi.webview

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/** The two blocking switches in the WebView's bottom panel. Filled with a check = blocking. */
@Composable
fun KomiWebBlockerBar(blocker: KomiWebBlocker, onReload: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        val ads = blocker.adsBlocked
        BlockChip(
            selected = blocker.blockAds,
            label = if (blocker.blockAds && ads > 0) {
                stringResource(KMR.strings.webview_block_ads_count, ads)
            } else {
                stringResource(KMR.strings.webview_block_ads)
            },
            onClick = {
                blocker.toggleAds()
                onReload()
            },
        )
        BlockChip(
            selected = blocker.blockRedirects,
            label = stringResource(KMR.strings.webview_block_redirects),
            onClick = blocker::toggleRedirects,
        )
    }
}

@Composable
private fun BlockChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            }
        } else {
            null
        },
    )
}
