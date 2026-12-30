package app.strata.finance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.SpotlightStepId
import app.strata.core.model.SpotlightTourState
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun SpotlightAutoStartEffect(
    userId: String,
    tourCompletedAt: String?,
    isOverviewTab: Boolean,
    noOverlayOpen: Boolean,
    tourState: SpotlightTourState,
    onStart: () -> Unit
) {
    LaunchedEffect(userId, tourCompletedAt, isOverviewTab, noOverlayOpen) {
        if (
            noOverlayOpen &&
            tourState.shouldAutoStart(
                userId = userId,
                tourCompletedAt = tourCompletedAt,
                isOverviewTab = isOverviewTab
            )
        ) {
            delay(500L)
            if (
                tourState.shouldAutoStart(
                    userId = userId,
                    tourCompletedAt = tourCompletedAt,
                    isOverviewTab = isOverviewTab
                )
            ) {
                onStart()
            }
        }
    }
}

@Composable
fun SpotlightTourOverlay(
    state: SpotlightTourState,
    registry: SpotlightTargetRegistry,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit
) {
    if (!state.active) return

    val colors = StrataTheme.colors
    val density = LocalDensity.current
    val step = state.currentStep()
    val rawBounds = registry.boundsFor(step)
    val isLast = state.stepIndex >= state.totalSteps - 1
    val (titleRes, bodyRes) = stepCopyRes(step)

    BackHandler(enabled = true) {
        onSkip()
    }

    BoxWithConstraints(
        modifier =
        Modifier
            .fillMaxSize()
            .pointerInput(step) {
                detectTapGestures { /* absorb background taps so underlying controls stay locked */ }
            }
    ) {
        val rootHeightPx = with(density) { maxHeight.toPx() }
        val padPx = with(density) { 6.dp.toPx() }
        val radiusPx = with(density) { 18.dp.toPx() }
        val strokePx = with(density) { 2.5.dp.toPx() }

        Canvas(
            modifier =
            Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.74f))
            if (rawBounds != null) {
                val left = (rawBounds.left - padPx).coerceAtLeast(0f)
                val top = (rawBounds.top - padPx).coerceAtLeast(0f)
                val right = (rawBounds.right + padPx).coerceAtMost(size.width)
                val bottom = (rawBounds.bottom + padPx).coerceAtMost(size.height)
                val rectSize = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f))
                val topLeft = Offset(left, top)
                val corner = CornerRadius(radiusPx, radiusPx)
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = corner,
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = colors.accentBrand,
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = corner,
                    style = Stroke(width = strokePx)
                )
            }
        }

        val showBelow = rawBounds == null || rawBounds.center.y < rootHeightPx * 0.52f
        val gapPx = with(density) { 14.dp.toPx() }
        val minTopPx = with(density) { 80.dp.roundToPx() }
        val minBottomPx = with(density) { 96.dp.roundToPx() }
        val maxOffsetPx = (rootHeightPx * 0.65f).roundToInt().coerceAtLeast(minBottomPx)
        val verticalAlign = if (showBelow) Alignment.TopCenter else Alignment.BottomCenter
        val offsetY =
            if (rawBounds == null) {
                with(density) { 96.dp.roundToPx() }
            } else if (showBelow) {
                (rawBounds.bottom + padPx + gapPx).roundToInt().coerceIn(minTopPx, maxOffsetPx)
            } else {
                -((rootHeightPx - rawBounds.top) + padPx + gapPx).roundToInt().coerceIn(minBottomPx, maxOffsetPx)
            }

        Surface(
            modifier =
            Modifier
                .align(verticalAlign)
                .padding(horizontal = 16.dp)
                .offset { IntOffset(x = 0, y = offsetY) }
                .fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = colors.bgSurface,
            border = BorderStroke(1.dp, colors.accentBrand.copy(alpha = 0.55f)),
            shadowElevation = if (colors.isDark) 0.dp else 10.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tour_step_counter, state.stepIndex + 1, state.totalSteps),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.accentBrand
                    )
                    TextButton(onClick = onSkip) {
                        Text(
                            text = stringResource(R.string.tour_skip),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                }
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.stepIndex > 0) {
                        TextButton(onClick = onPrevious) {
                            Text(
                                text = stringResource(R.string.tour_back),
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Button(
                        onClick = if (isLast) onDone else onNext,
                        shape = RoundedCornerShape(12.dp),
                        colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colors.accentBrand,
                            contentColor = colors.textOnAccent
                        )
                    ) {
                        Text(
                            text = stringResource(if (isLast) R.string.tour_done else R.string.tour_next),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun stepCopyRes(step: SpotlightStepId): Pair<Int, Int> = when (step) {
    SpotlightStepId.HERO_BALANCE -> R.string.tour_hero_title to R.string.tour_hero_body
    SpotlightStepId.PRIVACY_BLUR -> R.string.tour_privacy_title to R.string.tour_privacy_body
    SpotlightStepId.QUICK_ADD -> R.string.tour_quick_add_title to R.string.tour_quick_add_body
    SpotlightStepId.CAPITAL_TAB -> R.string.tour_capital_title to R.string.tour_capital_body
    SpotlightStepId.SETTINGS_PUSH -> R.string.tour_settings_title to R.string.tour_settings_body
}
