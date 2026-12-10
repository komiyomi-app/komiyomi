package komiyomi.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Height of the floating bottom bar on the home screen. Tab content draws behind the bar (so only
 * the pill shows, not a strip); every Scaffold inside adds this to its bottom content padding so
 * lists can still scroll their last item above the pill, and FABs/snackbars sit above it.
 */
val LocalKomiBottomBarPadding = compositionLocalOf { 0.dp }
