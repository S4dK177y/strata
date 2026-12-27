package app.strata.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class StrataToastKind { INFO, SUCCESS, ERROR }

data class StrataToastMessage(
    val id: Long,
    val text: String,
    val kind: StrataToastKind = StrataToastKind.INFO,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

@Stable
class StrataToastState {
    var current: StrataToastMessage? by mutableStateOf(null)
        private set

    private var counter = 0L

    fun show(
        text: String,
        kind: StrataToastKind = StrataToastKind.INFO,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        counter++
        current = StrataToastMessage(
            id = counter,
            text = text,
            kind = kind,
            actionLabel = actionLabel,
            onAction = onAction
        )
    }

    fun dismiss() {
        current = null
    }
}

@Composable
fun rememberStrataToastState(): StrataToastState = remember { StrataToastState() }

@Composable
fun StrataToastHost(state: StrataToastState, modifier: Modifier = Modifier) {
    val message = state.current
    LaunchedEffect(message?.id) {
        if (message != null) {
            delay(if (message.actionLabel != null) 6_000L else 3_200L)
            state.dismiss()
        }
    }

    Box(
        modifier =
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically { -it / 2 }
        ) {
            if (message != null) {
                val colors = StrataTheme.colors
                val (icon, tint) =
                    when (message.kind) {
                        StrataToastKind.SUCCESS -> Icons.Rounded.CheckCircle to colors.moneyIncome
                        StrataToastKind.ERROR -> Icons.Rounded.ErrorOutline to colors.moneyExpense
                        StrataToastKind.INFO -> Icons.Rounded.Info to colors.accentSecondary
                    }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.bgSurface,
                    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                    tonalElevation = 0.dp,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val actionLabel = message.actionLabel
                        if (!actionLabel.isNullOrBlank() && message.onAction != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.accentBrand.copy(alpha = 0.14f),
                                modifier =
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        message.onAction.invoke()
                                        state.dismiss()
                                    }
                            ) {
                                Text(
                                    text = actionLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accentBrand,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StrataSkeletonBox(modifier: Modifier = Modifier, height: Dp = 18.dp, cornerRadius: Dp = 10.dp) {
    val colors = StrataTheme.colors
    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec =
        infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    Box(
        modifier =
        modifier
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(colors.bgElevated.copy(alpha = alpha))
    )
}

@Composable
fun StrataSkeletonCard(modifier: Modifier = Modifier) {
    FrostedGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StrataSkeletonBox(modifier = Modifier.fillMaxWidth(0.45f), height = 14.dp)
            StrataSkeletonBox(modifier = Modifier.fillMaxWidth(0.7f), height = 28.dp)
            StrataSkeletonBox(modifier = Modifier.fillMaxWidth(), height = 14.dp)
        }
    }
}
