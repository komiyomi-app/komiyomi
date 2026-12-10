package komiyomi.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Small vibrations for key actions (add/remove from library, scores, drag to reorder).
 * Android skips them when the user turned touch vibration off in system settings.
 */
class KomiHaptics(private val haptic: HapticFeedback) {
    /** Library heart and other on/off buttons. */
    fun toggle(on: Boolean) = haptic.performHapticFeedback(
        if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
    )

    /** A save or "done" action. */
    fun confirm() = haptic.performHapticFeedback(HapticFeedbackType.Confirm)

    /** Small steps: a score chip, +1, a drag passing another row. */
    fun tick() = haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** Picking something up (start of a drag, a long-press menu). */
    fun longPress() = haptic.performHapticFeedback(HapticFeedbackType.LongPress)
}

@Composable
fun rememberKomiHaptics(): KomiHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { KomiHaptics(haptic) }
}
