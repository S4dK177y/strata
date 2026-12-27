package app.strata.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun OtpCodeInput(
    value: String,
    onValueChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    status: OtpCodeStatus = OtpCodeStatus.IDLE,
    length: Int = 6,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var lastCompleted by remember { mutableStateOf("") }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(value) {
        if (value.length < length) {
            lastCompleted = ""
        }
    }

    LaunchedEffect(status) {
        if (status == OtpCodeStatus.ERROR) {
            for (target in listOf(14f, -14f, 10f, -10f, 5f, 0f)) {
                shakeOffset.animateTo(target, tween(45))
            }
        }
    }

    val isLocked = !enabled || status == OtpCodeStatus.VERIFYING || status == OtpCodeStatus.SUCCESS
    val activeIndex = value.length.coerceAtMost(length - 1)

    Box(
        modifier =
        modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                focusRequester.requestFocus()
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier =
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (idx in 0 until length) {
                val digit = value.getOrNull(idx)?.toString()
                val isCurrent = focused && idx == activeIndex && status == OtpCodeStatus.IDLE
                val borderColor =
                    when {
                        status == OtpCodeStatus.SUCCESS -> colors.accentBrand
                        status == OtpCodeStatus.ERROR -> colors.moneyExpense
                        isCurrent -> colors.accentBrand
                        digit != null -> colors.borderStrong
                        else -> colors.borderSubtle
                    }
                val bgColor =
                    when {
                        status == OtpCodeStatus.SUCCESS -> colors.bgSurface
                        isCurrent -> colors.bgSurface
                        digit != null -> colors.bgSurface
                        else -> colors.bgCanvas.copy(alpha = 0.7f)
                    }

                Box(
                    modifier =
                    Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(bgColor)
                        .border(
                            width = if (isCurrent ||
                                status == OtpCodeStatus.ERROR
                            ) {
                                1.5.dp
                            } else {
                                1.dp
                            },
                            color = borderColor,
                            shape = RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = digit,
                        transitionSpec = {
                            (fadeIn(tween(120)) + scaleIn(tween(140), initialScale = 0.65f))
                                .togetherWith(fadeOut(tween(80)))
                        },
                        label = "otp_slot_$idx"
                    ) { char ->
                        if (char != null) {
                            Text(
                                text = char,
                                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        } else {
                            Box(
                                modifier =
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCurrent) colors.accentBrand else colors.textMuted.copy(alpha = 0.55f)
                                    )
                            )
                        }
                    }
                }
            }
        }

        BasicTextField(
            value = value,
            onValueChange = { raw ->
                if (isLocked) return@BasicTextField
                val digits = raw.filter { it.isDigit() }.take(length)
                onValueChange(digits)
                if (digits.length < length) {
                    lastCompleted = ""
                } else if (digits.length == length && digits != lastCompleted) {
                    lastCompleted = digits
                    onComplete(digits)
                }
            },
            enabled = !isLocked,
            singleLine = true,
            keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            modifier =
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .alpha(0.01f)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
        )
    }
}
