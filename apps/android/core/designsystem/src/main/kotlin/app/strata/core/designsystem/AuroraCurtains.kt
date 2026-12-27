package app.strata.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.strata.design.tokens.StrataTokens

@Composable
fun AuroraCurtains(state: AuthVisualState = AuthVisualState.IDLE, modifier: Modifier = Modifier) {
    val colors = StrataTheme.colors
    val infiniteTransition = rememberInfiniteTransition(label = "aurora_curtains")
    val durationMs = if (state == AuthVisualState.SUBMITTING) 5_000 else 18_000
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
        infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_phase"
    )
    val scaleBoost = if (state == AuthVisualState.ENTERING) 1.25f else 1f
    val alphaBoost =
        when (state) {
            AuthVisualState.IDLE -> 0.9f
            AuthVisualState.SUBMITTING -> 1.15f
            AuthVisualState.ENTERING -> 1.3f
        }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val shift = (phase - 0.5f) * w * 0.22f
        drawRect(
            brush =
            Brush.radialGradient(
                colors = listOf(
                    colors.auroraA.copy(alpha = (colors.auroraA.alpha * alphaBoost).coerceAtMost(1f)),
                    Color.Transparent
                ),
                center = Offset(w * 0.78f + shift, h * 0.18f),
                radius = w * 0.95f * scaleBoost
            )
        )
        drawRect(
            brush =
            Brush.radialGradient(
                colors = listOf(
                    colors.auroraB.copy(alpha = (colors.auroraB.alpha * alphaBoost).coerceAtMost(1f)),
                    Color.Transparent
                ),
                center = Offset(w * 0.24f - shift * 0.8f, h * 0.52f),
                radius = w * 0.88f * scaleBoost
            )
        )
        drawRect(
            brush =
            Brush.radialGradient(
                colors = listOf(
                    colors.auroraC.copy(alpha = (colors.auroraC.alpha * alphaBoost).coerceAtMost(1f)),
                    Color.Transparent
                ),
                center = Offset(w * 0.62f + shift * 0.5f, h * 0.88f),
                radius = w * 0.92f * scaleBoost
            )
        )
    }
}

@Composable
fun AuthFlashOverlay(
    trigger: Int,
    accent: app.strata.core.model.AccentPalette,
    originFraction: Offset = Offset(0.5f, 0.5f),
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    val accentTokens = StrataTokens.accent(accent.toTokenKey(), colors.isDark)
    val progress = remember { Animatable(0f) }

    LaunchedEffect(trigger) {
        if (trigger > 0) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
            )
        }
    }

    val p = progress.value
    if (trigger <= 0 || p >= 1f) return

    val veilAlpha = (1f - p) * 0.92f
    val veilMid = Color(accentTokens.flashVeilMid)
    val bloomMid = Color(accentTokens.flashBloomMid)
    val bloomOuter = Color(accentTokens.flashBloomOuter)

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width * originFraction.x, size.height * originFraction.y)
        val radius = maxOf(size.width, size.height) * (0.25f + p * 1.45f)
        drawRect(color = veilMid.copy(alpha = veilAlpha * 0.55f))
        drawCircle(
            brush =
            Brush.radialGradient(
                colors =
                listOf(
                    bloomMid.copy(alpha = veilAlpha),
                    bloomOuter.copy(alpha = veilAlpha * 0.72f),
                    Color.Transparent
                ),
                center = center,
                radius = radius
            ),
            center = center,
            radius = radius
        )
    }
}
