package app.strata.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.strata.design.tokens.StrataRadiiDp

@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val colors = StrataTheme.colors
    Box(
        modifier =
        modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    brush =
                    Brush.radialGradient(
                        colors = listOf(colors.auroraA, Color.Transparent),
                        center = Offset(w * 0.86f, h * 0.14f),
                        radius = w * 0.92f
                    )
                )
                drawRect(
                    brush =
                    Brush.radialGradient(
                        colors = listOf(colors.auroraB, Color.Transparent),
                        center = Offset(w * 0.48f, h * 0.46f),
                        radius = w * 0.85f
                    )
                )
                drawRect(
                    brush =
                    Brush.radialGradient(
                        colors = listOf(colors.auroraC, Color.Transparent),
                        center = Offset(w * 0.15f, h * 0.88f),
                        radius = w * 0.95f
                    )
                )
            },
        content = content
    )
}

@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = StrataRadiiDp.CARD.dp,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = StrataTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = colors.frostedBg,
        border = BorderStroke(1.dp, colors.frostedBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun AmountText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = StrataTheme.colors.textPrimary,
    style: TextStyle = LocalTextStyle.current,
    privacyBlurOverride: Boolean? = null
) {
    val shouldBlur = privacyBlurOverride ?: StrataTheme.privacyBlur
    val tabularStyle = style.copy(fontFeatureSettings = "tnum")
    val blurModifier =
        if (shouldBlur) {
            Modifier
                .blur(radius = 10.dp)
                .alpha(0.78f)
        } else {
            Modifier
        }
    Text(
        text = text,
        modifier = modifier.then(blurModifier),
        color = color,
        style = tabularStyle
    )
}
