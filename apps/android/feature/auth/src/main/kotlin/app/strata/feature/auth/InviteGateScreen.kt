package app.strata.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.AuroraCurtains
import app.strata.core.designsystem.AuthVisualState
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme

@Composable
fun InviteGateScreen(email: String?, viewModel: InviteViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = StrataTheme.colors
    val emptyError = stringResource(R.string.invite_error_empty)

    AuroraBackground {
        AuroraCurtains(state = if (state.isSubmitting) AuthVisualState.SUBMITTING else AuthVisualState.IDLE)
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
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = colors.accentBrand,
                        modifier = Modifier.size(42.dp)
                    )
                    Text(
                        text = stringResource(R.string.invite_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.invite_subtitle),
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

                    StrataTextField(
                        value = state.code,
                        onValueChange = viewModel::onCodeChange,
                        label = stringResource(R.string.invite_code_label),
                        placeholder = stringResource(R.string.invite_code_placeholder),
                        enabled = !state.isSubmitting,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done
                        )
                    )

                    if (!state.errorText.isNullOrBlank()) {
                        StatusBanner(text = state.errorText.orEmpty(), isError = true)
                    }

                    StrataPrimaryButton(
                        text = stringResource(R.string.invite_submit),
                        loading = state.isSubmitting,
                        onClick = { viewModel.redeem(emptyError) }
                    )
                    StrataSecondaryButton(
                        text = stringResource(R.string.auth_sign_out),
                        onClick = viewModel::signOut
                    )
                }
            }
        }
    }
}
