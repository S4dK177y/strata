package app.strata.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.AuroraCurtains
import app.strata.core.designsystem.AuthFlashOverlay
import app.strata.core.designsystem.AuthVisualState
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.OtpCodeInput
import app.strata.core.designsystem.OtpCodeStatus
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AccentPalette

@Composable
fun MfaVerifyScreen(email: String?, accent: AccentPalette, viewModel: MfaViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = StrataTheme.colors
    val fallbackError = stringResource(R.string.mfa_error_invalid)
    val visualState =
        when (state.status) {
            OtpCodeStatus.VERIFYING -> AuthVisualState.SUBMITTING
            OtpCodeStatus.SUCCESS -> AuthVisualState.ENTERING
            else -> AuthVisualState.IDLE
        }

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground {
            AuroraCurtains(state = visualState)
            Column(
                modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colors.accentBrand,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.mfa_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.mfa_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (!email.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.bgElevated,
                                border = BorderStroke(1.dp, colors.borderSubtle)
                            ) {
                                Text(
                                    text = email,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }

                        OtpCodeInput(
                            value = state.code,
                            onValueChange = viewModel::onCodeChange,
                            onComplete = { code -> viewModel.verify(code, fallbackError) },
                            status = state.status,
                            length = 6,
                            enabled = true
                        )

                        when {
                            state.status == OtpCodeStatus.VERIFYING -> {
                                Text(
                                    text = stringResource(R.string.mfa_verifying),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.accentSecondary
                                )
                            }
                            state.status == OtpCodeStatus.SUCCESS -> {
                                Text(
                                    text = stringResource(R.string.mfa_success),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.moneyIncome
                                )
                            }
                            !state.errorText.isNullOrBlank() -> {
                                StatusBanner(text = state.errorText.orEmpty(), isError = true)
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        StrataPrimaryButton(
                            text = stringResource(R.string.mfa_verify_button),
                            enabled = state.code.length == 6,
                            loading = state.status == OtpCodeStatus.VERIFYING,
                            onClick = { viewModel.verify(state.code, fallbackError) }
                        )
                        StrataSecondaryButton(
                            text = stringResource(R.string.auth_sign_out),
                            onClick = viewModel::signOut
                        )
                    }
                }
            }
        }
        AuthFlashOverlay(trigger = state.flashTrigger, accent = accent)
    }
}
