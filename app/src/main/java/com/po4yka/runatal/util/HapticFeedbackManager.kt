package com.po4yka.runatal.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Use system touch feedback so the user's haptics setting also applies to confirmations. */
@Composable
internal fun rememberHapticFeedback(): RunatalHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { RunatalHaptics(feedback) }
}

/** Maps app actions to platform effects without direct vibrator access. */
internal class RunatalHaptics(private val feedback: HapticFeedback) {
    fun lightToggle() = feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
    fun mediumAction() = feedback.performHapticFeedback(HapticFeedbackType.GestureEnd)
    fun successPattern() = feedback.performHapticFeedback(HapticFeedbackType.Confirm)
}
