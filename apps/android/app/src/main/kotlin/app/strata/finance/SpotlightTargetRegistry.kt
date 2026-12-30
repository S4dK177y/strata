package app.strata.finance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import app.strata.core.model.SpotlightStepId

@Stable
class SpotlightTargetRegistry {
    private val targets = mutableStateMapOf<SpotlightStepId, Rect>()

    fun register(stepId: SpotlightStepId, bounds: Rect) {
        if (bounds.width > 0f && bounds.height > 0f) {
            targets[stepId] = bounds
        }
    }

    fun boundsFor(stepId: SpotlightStepId): Rect? = targets[stepId]
}

@Composable
fun rememberSpotlightTargetRegistry(): SpotlightTargetRegistry = remember { SpotlightTargetRegistry() }

fun Modifier.spotlightTarget(stepId: SpotlightStepId, registry: SpotlightTargetRegistry): Modifier =
    onGloballyPositioned { coords ->
        registry.register(stepId, coords.boundsInRoot())
    }
