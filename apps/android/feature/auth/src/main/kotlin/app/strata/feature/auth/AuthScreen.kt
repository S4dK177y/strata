package app.strata.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.AuroraCurtains
import app.strata.core.designsystem.AuthFlashOverlay
import app.strata.core.designsystem.AuthVisualState
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AppLocale
import app.strata.core.model.ThemeMode

private const val DEV_DIALOG_TAP_THRESHOLD = 7

@Composable
fun AuthScreen(
    currentLocale: AppLocale,
    sessionReason: String?,
    onLocaleChange: (AppLocale) -> Unit,
    onCheckUpdatesClick: (() -> Unit)? = null,
    brandLogo: (@Composable () -> Unit)? = null,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val colors = StrataTheme.colors

    var passwordVisible by remember { mutableStateOf(false) }
    var tapCount by remember { mutableIntStateOf(0) }
    var showServerDialog by remember { mutableStateOf(false) }

    val invalidEmailMsg = stringResource(R.string.auth_error_invalid_email)
    val shortPasswordMsg = stringResource(R.string.auth_error_password_short)
    val mismatchMsg = stringResource(R.string.auth_error_password_mismatch)

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground {
            AuroraCurtains(state = state.visualState)
            Column(
                modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TopControlsRow(
                    themeMode = prefs.themeMode,
                    currentLocale = currentLocale,
                    onThemeChange = viewModel::setThemeMode,
                    onLocaleChange = onLocaleChange
                )

                AuthBrandHeader(
                    customServerUrl = prefs.customServerUrl,
                    brandLogo = brandLogo,
                    onTap = {
                        val next = tapCount + 1
                        if (next >= DEV_DIALOG_TAP_THRESHOLD) {
                            tapCount = 0
                            showServerDialog = true
                        } else {
                            tapCount = next
                        }
                    }
                )

                if (sessionReason == "session_revoked") {
                    StatusBanner(
                        text = stringResource(R.string.auth_error_session_revoked),
                        isError = true
                    )
                }

                AuthFormCard(
                    state = state,
                    passwordVisible = passwordVisible,
                    onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                    onModeChange = viewModel::setMode,
                    onEmailChange = viewModel::onEmailChange,
                    onPasswordChange = viewModel::onPasswordChange,
                    onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
                    onSubmit = {
                        viewModel.submit(
                            invalidEmailMsg = invalidEmailMsg,
                            shortPasswordMsg = shortPasswordMsg,
                            mismatchMsg = mismatchMsg
                        )
                    }
                )

                if (onCheckUpdatesClick != null) {
                    TextButton(
                        onClick = onCheckUpdatesClick,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.auth_check_updates),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        AuthFlashOverlay(trigger = state.flashTrigger, accent = prefs.accentPalette)
    }

    if (showServerDialog) {
        CustomServerUrlDialog(
            initialUrl = prefs.customServerUrl,
            onDismiss = { showServerDialog = false },
            onSave = { url ->
                viewModel.setCustomServerUrl(url)
                showServerDialog = false
            }
        )
    }
}

@Composable
private fun TopControlsRow(
    themeMode: ThemeMode,
    currentLocale: AppLocale,
    onThemeChange: (ThemeMode) -> Unit,
    onLocaleChange: (AppLocale) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StrataSegmentedPill(
            label = stringResource(R.string.auth_theme_light),
            selected = themeMode == ThemeMode.LIGHT,
            onClick = { onThemeChange(ThemeMode.LIGHT) },
            modifier = Modifier.weight(1f)
        )
        StrataSegmentedPill(
            label = stringResource(R.string.auth_theme_dark),
            selected = themeMode == ThemeMode.DARK,
            onClick = { onThemeChange(ThemeMode.DARK) },
            modifier = Modifier.weight(1f)
        )
        StrataSegmentedPill(
            label = stringResource(R.string.auth_theme_system),
            selected = themeMode == ThemeMode.SYSTEM,
            onClick = { onThemeChange(ThemeMode.SYSTEM) },
            modifier = Modifier.weight(1f)
        )
        StrataSegmentedPill(
            label = stringResource(R.string.auth_lang_ru),
            selected = currentLocale == AppLocale.RU,
            onClick = { onLocaleChange(AppLocale.RU) },
            modifier = Modifier.weight(0.75f)
        )
        StrataSegmentedPill(
            label = stringResource(R.string.auth_lang_en),
            selected = currentLocale == AppLocale.EN,
            onClick = { onLocaleChange(AppLocale.EN) },
            modifier = Modifier.weight(0.75f)
        )
    }
}

@Composable
private fun AuthBrandHeader(customServerUrl: String, brandLogo: (@Composable () -> Unit)?, onTap: () -> Unit) {
    val colors = StrataTheme.colors
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (brandLogo != null) {
            brandLogo()
        } else {
            Box(
                modifier =
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(colors.accentBrand, colors.accentSecondary))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = stringResource(R.string.auth_brand_name),
                    tint = colors.textOnAccent,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Text(
            text = stringResource(R.string.auth_brand_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Text(
            text = stringResource(R.string.auth_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        if (customServerUrl.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.bgElevated,
                border = BorderStroke(1.dp, colors.accentSecondary.copy(alpha = 0.45f))
            ) {
                Text(
                    text = stringResource(R.string.auth_custom_server_badge, customServerUrl),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accentSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun AuthFormCard(
    state: AuthUiState,
    passwordVisible: Boolean,
    onTogglePasswordVisible: () -> Unit,
    onModeChange: (AuthMode) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val colors = StrataTheme.colors
    val busy = state.visualState != AuthVisualState.IDLE

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.mode != AuthMode.RESET) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StrataSegmentedPill(
                        label = stringResource(R.string.auth_mode_sign_in),
                        selected = state.mode == AuthMode.SIGN_IN,
                        onClick = { onModeChange(AuthMode.SIGN_IN) },
                        modifier = Modifier.weight(1f)
                    )
                    StrataSegmentedPill(
                        label = stringResource(R.string.auth_mode_sign_up),
                        selected = state.mode == AuthMode.SIGN_UP,
                        onClick = { onModeChange(AuthMode.SIGN_UP) },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.auth_mode_reset),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            StrataTextField(
                value = state.email,
                onValueChange = onEmailChange,
                label = stringResource(R.string.auth_email_label),
                placeholder = stringResource(R.string.auth_email_placeholder),
                enabled = !busy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = if (state.mode == AuthMode.RESET) ImeAction.Done else ImeAction.Next
                )
            )

            if (state.mode != AuthMode.RESET) {
                StrataTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = stringResource(R.string.auth_password_label),
                    enabled = !busy,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (state.mode == AuthMode.SIGN_UP) ImeAction.Next else ImeAction.Done
                    ),
                    trailingIcon = {
                        IconButton(onClick = onTogglePasswordVisible) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = stringResource(
                                    if (passwordVisible) R.string.auth_hide_password else R.string.auth_show_password
                                ),
                                tint = colors.textMuted
                            )
                        }
                    }
                )
            }

            if (state.mode == AuthMode.SIGN_UP) {
                StrataTextField(
                    value = state.confirmPassword,
                    onValueChange = onConfirmPasswordChange,
                    label = stringResource(R.string.auth_password_confirm_label),
                    enabled = !busy,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    )
                )
            }

            if (!state.errorText.isNullOrBlank()) {
                StatusBanner(text = state.errorText, isError = true)
            }
            if (state.infoIsConfirmation) {
                StatusBanner(text = stringResource(R.string.auth_signup_confirmation_sent), isError = false)
            }
            if (state.infoIsReset) {
                StatusBanner(text = stringResource(R.string.auth_reset_sent), isError = false)
            }

            Spacer(modifier = Modifier.height(2.dp))
            StrataPrimaryButton(
                text = stringResource(
                    when (state.mode) {
                        AuthMode.SIGN_IN -> R.string.auth_submit_sign_in
                        AuthMode.SIGN_UP -> R.string.auth_submit_sign_up
                        AuthMode.RESET -> R.string.auth_submit_reset
                    }
                ),
                loading = busy,
                onClick = onSubmit
            )

            TextButton(
                onClick = {
                    onModeChange(if (state.mode == AuthMode.RESET) AuthMode.SIGN_IN else AuthMode.RESET)
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = stringResource(
                        if (state.mode == AuthMode.RESET) {
                            R.string.auth_back_to_sign_in
                        } else {
                            R.string.auth_forgot_password
                        }
                    ),
                    color = colors.accentSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
internal fun StatusBanner(text: String, isError: Boolean, modifier: Modifier = Modifier) {
    val colors = StrataTheme.colors
    val tint = if (isError) colors.moneyExpense else colors.moneyIncome
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) colors.moneyExpense else colors.textPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

@Composable
fun CustomServerUrlDialog(initialUrl: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val colors = StrataTheme.colors
    var urlDraft by remember(initialUrl) { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(stringResource(R.string.auth_dev_url_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.auth_dev_url_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                StrataTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = stringResource(R.string.auth_dev_url_hint),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.auth_cancel), color = colors.textSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(urlDraft.trim()) }) {
                Text(stringResource(R.string.auth_save), color = colors.accentBrand)
            }
        }
    )
}
