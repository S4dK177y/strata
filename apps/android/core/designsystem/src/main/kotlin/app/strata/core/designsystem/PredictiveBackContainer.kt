package app.strata.core.designsystem

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

/**
 * Full-screen overlay host that responds natively to Android 14–16 Predictive Back gestures.
 * On gesture cancellation the overlay snaps cleanly back to identity; on commit it invokes [onDismiss].
 */
@Composable
fun PredictiveBackContainer(
    enabled: Boolean = true,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var progress by remember { mutableFloatStateOf(0f) }
    var swipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    PredictiveBackHandler(enabled = enabled) { backEvents: Flow<BackEventCompat> ->
        try {
            backEvents.collect { event ->
                swipeEdge = event.swipeEdge
                progress = event.progress
            }
            progress = 0f
            onDismiss()
        } catch (_: CancellationException) {
            progress = 0f
        }
    }

    val frame = computePredictiveBackFrame(progress = progress, swipeEdge = swipeEdge)

    Box(modifier = modifier.fillMaxSize()) {
        if (progress > 0f) {
            Box(
                modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = frame.scrimAlpha))
            )
        }
        Box(
            modifier =
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = frame.scale
                    scaleY = frame.scale
                    translationX = size.width * frame.translationXFraction
                    if (frame.cornerRadiusDp > 0.5f) {
                        clip = true
                        shape = RoundedCornerShape(frame.cornerRadiusDp.dp)
                    }
                }
        ) {
            content()
        }
    }
}
