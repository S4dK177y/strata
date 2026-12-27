package app.strata.feature.auth

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.StrataTheme

@Composable
fun AppLockScreen(viewModel: AppLockViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val colors = StrataTheme.colors
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    val biometricTitle = stringResource(R.string.applock_biometric_title)
    val biometricSubtitle = stringResource(R.string.applock_biometric_subtitle)
    val biometricCancel = stringResource(R.string.applock_biometric_cancel)
    val canBiometric =
        settings.isBiometricEnabled &&
            activity != null &&
            BiometricManager
                .from(context)
                .canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun promptBiometric() {
        if (activity == null || !canBiometric) return
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt =
            BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        viewModel.onBiometricSuccess()
                    }
                }
            )
        val info =
            BiometricPrompt.PromptInfo
                .Builder()
                .setTitle(biometricTitle)
                .setSubtitle(biometricSubtitle)
                .setNegativeButtonText(biometricCancel)
                .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric && state.lockoutRemainingSec <= 0) {
            promptBiometric()
        }
    }

    AuroraBackground {
        Column(
            modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier =
                    Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(colors.bgElevated)
                        .border(1.dp, colors.borderStrong, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.accentBrand,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.applock_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.applock_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                PinDotsRow(filledCount = state.enteredPin.length, isError = state.errorKind != null)
                val statusMessage =
                    when (state.errorKind) {
                        "wrong_pin" -> stringResource(R.string.applock_wrong_pin, state.remainingAttempts)
                        "locked_out" -> stringResource(R.string.applock_locked_out, state.lockoutRemainingSec)
                        else -> null
                    }
                if (statusMessage != null) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.moneyExpense
                    )
                } else {
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            PinKeypad(
                canBiometric = canBiometric,
                enabled = state.lockoutRemainingSec <= 0,
                onDigit = viewModel::onDigit,
                onBackspace = viewModel::onBackspace,
                onBiometricClick = ::promptBiometric
            )

            TextButton(onClick = viewModel::signOut) {
                Text(
                    text = stringResource(R.string.applock_forgot_sign_out),
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PinDotsRow(filledCount: Int, isError: Boolean) {
    val colors = StrataTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        for (i in 0 until 4) {
            val filled = i < filledCount
            Box(
                modifier =
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isError -> colors.moneyExpense
                            filled -> colors.accentBrand
                            else -> colors.bgElevated
                        }
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (filled || isError) colors.accentBrand else colors.borderStrong,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun PinKeypad(
    canBiometric: Boolean,
    enabled: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometricClick: () -> Unit
) {
    val rows =
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9")
        )
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (digit in row) {
                    KeypadDigitButton(digit = digit, enabled = enabled, onClick = { onDigit(digit) })
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canBiometric) {
                KeypadIconButton(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = stringResource(R.string.applock_biometric_button),
                            tint = StrataTheme.colors.accentBrand,
                            modifier = Modifier.size(30.dp)
                        )
                    },
                    onClick = onBiometricClick
                )
            } else {
                Spacer(modifier = Modifier.size(72.dp))
            }
            KeypadDigitButton(digit = "0", enabled = enabled, onClick = { onDigit("0") })
            val deleteDesc = stringResource(R.string.applock_backspace)
            KeypadIconButton(
                modifier = Modifier.semantics { contentDescription = deleteDesc },
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = deleteDesc,
                        tint = StrataTheme.colors.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                },
                onClick = onBackspace
            )
        }
    }
}

@Composable
private fun KeypadDigitButton(digit: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = StrataTheme.colors
    Surface(
        modifier =
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = colors.frostedBg,
        border = BorderStroke(1.dp, colors.frostedBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = if (enabled) colors.textPrimary else colors.textMuted,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun KeypadIconButton(icon: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier =
        modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
