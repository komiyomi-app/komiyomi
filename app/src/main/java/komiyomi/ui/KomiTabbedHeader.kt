package komiyomi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The one top bar for Discover, Library, Extensions, Categories and the other Anime/Manga screens.
 * Row 1: big title, the compact Anime/Manga switch and the ⋮ menu (every [AppBar.OverflowAction]).
 * Row 2: every [AppBar.Action] as a chip with icon + text, so each button says what it does.
 * An action with an `iconTint` is shown as "on" (filled chip), e.g. an active filter.
 */
@Composable
fun KomiTabbedHeader(
    title: String,
    navigateUp: (() -> Unit)?,
    switch: (@Composable () -> Unit)?,
    actions: ImmutableList<AppBar.AppBarAction>,
    modifier: Modifier = Modifier,
    statusBarPadding: Boolean = true,
) {
    val chips = actions.filterIsInstance<AppBar.Action>()
    val overflow = actions.filterIsInstance<AppBar.OverflowAction>().toImmutableList()
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (statusBarPadding) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .padding(start = if (navigateUp != null) 4.dp else 16.dp, top = 8.dp, end = 4.dp),
            ) {
                if (navigateUp != null) {
                    IconButton(onClick = navigateUp) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(MR.strings.action_bar_up_description),
                        )
                    }
                }
                Box(Modifier.weight(1f)) { KomiTabTitle(title) }
                if (switch != null) {
                    Box(Modifier.padding(start = 8.dp, end = if (overflow.isEmpty()) 12.dp else 0.dp)) { switch() }
                }
                if (overflow.isNotEmpty()) AppBarActions(overflow)
            }
            if (chips.isNotEmpty()) {
                KomiActionChips(chips, Modifier.padding(bottom = 8.dp))
            }
        }
    }
}

/** A scrollable row of labeled action chips (icon + text). */
@Composable
fun KomiActionChips(actions: List<AppBar.Action>, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        actions.forEach { KomiActionChip(it) }
    }
}

@Composable
private fun KomiActionChip(action: AppBar.Action) {
    val on = action.iconTint != null
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = action.onClick,
        enabled = action.enabled,
        shape = CircleShape,
        color = if (on) colors.secondaryContainer else colors.surface,
        contentColor = if (on) colors.onSecondaryContainer else colors.onSurface,
        border = if (on) null else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 12.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        ) {
            Icon(action.icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(action.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
