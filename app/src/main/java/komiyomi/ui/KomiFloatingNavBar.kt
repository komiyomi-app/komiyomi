package komiyomi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 6D: a floating rounded bar with space around it (Material 3 Expressive style). */
@Composable
fun KomiFloatingNavBar(content: @Composable RowScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(34.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 6.dp,
            tonalElevation = 2.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 2.dp),
                content = content,
            )
        }
    }
}

/** A normal tab: icon in a pill that fills when selected, small label below. */
@Composable
fun RowScope.KomiNavItemLayout(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pill by animateColorAsState(
        if (selected) colors.secondaryContainer else colors.surfaceContainer,
        label = "pill",
    )
    val tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(20.dp))
            .selectable(selected = selected, onClick = onClick, role = Role.Tab),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(52.dp)
                .height(30.dp)
                .clip(CircleShape)
                .background(pill),
        ) {
            CompositionLocalProvider(LocalContentColor provides tint) { icon() }
        }
        Text(
            text = label,
            // No letter spacing and no ellipsis, so long labels like "Extensions" fit.
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Search: a bold rounded square in the middle of the bar, no label. */
@Composable
fun RowScope.KomiNavSearchButton(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) colors.tertiary else colors.primary, label = "searchBg")
    val fg = if (selected) colors.onTertiary else colors.onPrimary
    Box(
        contentAlignment = Alignment.Center,
        // Narrower slot than the labelled tabs, which need the room for their text.
        modifier = Modifier.weight(0.8f),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(bg)
                .selectable(selected = selected, onClick = onClick, role = Role.Tab)
                .semantics { contentDescription = label },
        ) {
            CompositionLocalProvider(LocalContentColor provides fg) { icon() }
        }
    }
}
