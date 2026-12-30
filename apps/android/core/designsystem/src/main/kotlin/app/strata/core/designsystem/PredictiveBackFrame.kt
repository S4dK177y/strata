package app.strata.core.designsystem

import androidx.compose.runtime.Immutable

@Immutable
data class PredictiveBackFrame(
    val scale: Float,
    val translationXFraction: Float,
    val cornerRadiusDp: Float,
    val scrimAlpha: Float
)

/**
 * Computes the visual transform frame for an in-app Predictive Back gesture.
 * Progress is clamped to [0f, 1f]. Swipe edge matches BackEventCompat constants:
 * 0 = EDGE_LEFT (shifts right), 1 = EDGE_RIGHT (shifts left).
 */
fun computePredictiveBackFrame(progress: Float, swipeEdge: Int): PredictiveBackFrame {
    val clamped = progress.coerceIn(0f, 1f)
    val eased = 1f - (1f - clamped) * (1f - clamped)
    val direction = if (swipeEdge == EDGE_RIGHT) -1f else 1f
    return PredictiveBackFrame(
        scale = 1f - (MAX_SCALE_DELTA * eased),
        translationXFraction = direction * MAX_TRANSLATION_FRACTION * eased,
        cornerRadiusDp = MAX_CORNER_RADIUS_DP * eased,
        scrimAlpha = MAX_SCRIM_ALPHA * (1f - clamped)
    )
}

private const val EDGE_RIGHT = 1
private const val MAX_SCALE_DELTA = 0.08f
private const val MAX_TRANSLATION_FRACTION = 0.085f
private const val MAX_CORNER_RADIUS_DP = 28f
private const val MAX_SCRIM_ALPHA = 0.38f
