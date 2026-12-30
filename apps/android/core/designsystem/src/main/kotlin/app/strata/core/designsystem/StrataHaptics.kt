package app.strata.core.designsystem

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

enum class StrataHapticType {
    TAB_SWITCH,
    KEYPAD_TAP,
    SWAP,
    CONFIRM,
    TOGGLE_ON,
    TOGGLE_OFF,
    REJECT
}

@Stable
class StrataHaptics(private val view: View) {
    fun perform(type: StrataHapticType) {
        view.performHapticFeedback(resolveConstant(type))
    }

    private fun resolveConstant(type: StrataHapticType): Int = when (type) {
        StrataHapticType.TAB_SWITCH ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }

        StrataHapticType.KEYPAD_TAP -> HapticFeedbackConstants.KEYBOARD_TAP

        StrataHapticType.SWAP ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.GESTURE_END
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }

        StrataHapticType.CONFIRM ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }

        StrataHapticType.TOGGLE_ON ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_ON
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }

        StrataHapticType.TOGGLE_OFF ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_OFF
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }

        StrataHapticType.REJECT ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
    }
}

@Composable
fun rememberStrataHaptics(): StrataHaptics {
    val view = LocalView.current
    return remember(view) { StrataHaptics(view) }
}
