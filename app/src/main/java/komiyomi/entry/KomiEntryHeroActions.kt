package komiyomi.entry

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import komiyomi.ui.rememberKomiHaptics
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Library title page (layout 1): one row with a wide Continue/Start button, a heart (in library;
 * long-press = categories) and a tracking button (badge = number of trackers). WebView and Copy link
 * are in the top bar ⋮. When nothing is left to read, the heart and tracking buttons get labels.
 */
@Composable
fun KomiEntryHeroActions(
    continueLabel: String?,
    onContinue: () -> Unit,
    favorite: Boolean,
    onLibrary: () -> Unit,
    onLibraryLong: (() -> Unit)?,
    trackingCount: Int,
    onTracking: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberKomiHaptics()
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    ) {
        val compact = continueLabel != null
        if (continueLabel != null) {
            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text(
                    text = continueLabel,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        RowAction(
            icon = if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            label = stringResource(if (favorite) MR.strings.in_library else MR.strings.add_to_library),
            showLabel = !compact,
            active = favorite,
            onClick = {
                haptics.toggle(!favorite)
                onLibrary()
            },
            onLongClick = onLibraryLong?.let {
                {
                    haptics.longPress()
                    it()
                }
            },
            modifier = if (compact) Modifier.size(56.dp) else Modifier.weight(1f).height(56.dp),
        )
        if (onTracking != null) {
            RowAction(
                icon = if (trackingCount == 0) Icons.Outlined.Sync else Icons.Outlined.Done,
                label = if (trackingCount == 0) {
                    stringResource(MR.strings.manga_tracking_tab)
                } else {
                    pluralStringResource(MR.plurals.num_trackers, count = trackingCount, trackingCount)
                },
                showLabel = !compact,
                active = trackingCount > 0,
                badge = trackingCount.takeIf { compact && it > 0 },
                onClick = onTracking,
                modifier = if (compact) Modifier.size(56.dp) else Modifier.weight(1f).height(56.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowAction(
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
    badge: Int? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (active) 28.dp else 20.dp)
    Surface(
        shape = shape,
        color = if (active) colors.primaryContainer else colors.secondaryContainer,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSecondaryContainer,
        modifier = modifier
            .clip(shape)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            BadgedBox(badge = { if (badge != null) Badge { Text("$badge") } }) {
                Icon(icon, contentDescription = if (showLabel) null else label)
            }
            if (showLabel) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/**
 * Library title page (layout 1): "54 chapters" above the list, with the next expected update on
 * the right (tap to set the update interval). Sort and filter stay in the top bar.
 */
@Composable
fun KomiChapterHeader(
    count: Int,
    isManga: Boolean,
    nextUpdate: Instant?,
    isUserIntervalMode: Boolean,
    onClickNextUpdate: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val days = remember(nextUpdate) {
        nextUpdate?.let { Instant.now().until(it, ChronoUnit.DAYS).toInt().coerceAtLeast(0) }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 0.dp),
    ) {
        Text(
            text = pluralStringResource(
                if (isManga) MR.plurals.manga_num_chapters else AYMR.plurals.anime_num_episodes,
                count,
                count,
            ),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (days != null) {
            TextButton(onClick = { onClickNextUpdate?.invoke() }, enabled = onClickNextUpdate != null) {
                Icon(
                    Icons.Outlined.HourglassEmpty,
                    contentDescription = null,
                    tint = if (isUserIntervalMode) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (days == 0) {
                        stringResource(MR.strings.manga_interval_expected_update_soon)
                    } else {
                        pluralStringResource(MR.plurals.day, count = days, days)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}
