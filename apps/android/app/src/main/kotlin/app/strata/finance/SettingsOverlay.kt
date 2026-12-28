package app.strata.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.data.UserPreferences
import app.strata.core.designsystem.AccentSwatchRow
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.AppReleaseInfo
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import app.strata.core.security.AppLockSettings
import app.strata.feature.auth.CustomServerUrlDialog
import java.io.File

private const val SETTINGS_DEV_TAP_THRESHOLD = 7

@Composable
fun SettingsDialog(
    email: String?,
    preferences: UserPreferences,
    currentLocale: AppLocale,
    primaryAbi: String,
    appLockSettings: AppLockSettings,
    updateState: UpdateCheckState,
    needsNotificationPermission: Boolean,
    onDismiss: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onPrivacyBlurChange: (Boolean) -> Unit,
    onLocaleChange: (AppLocale) -> Unit,
    onEnableAppLock: (String, Boolean) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetLockTimeout: (Int) -> Unit,
    onDisableAppLock: () -> Unit,
    onLockNow: () -> Unit,
    onCustomServerUrlSave: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenPushCapture: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val colors = StrataTheme.colors
    var versionTapCount by remember { mutableIntStateOf(0) }
    var showServerDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = {
            Column {
                Text(stringResource(R.string.settings_title), color = colors.textPrimary)
                if (!email.isNullOrBlank()) {
                    Text(
                        text = email,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StrataSegmentedPill(
                        label = stringResource(R.string.settings_theme_light),
                        selected = preferences.themeMode == ThemeMode.LIGHT,
                        onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                    StrataSegmentedPill(
                        label = stringResource(R.string.settings_theme_dark),
                        selected = preferences.themeMode == ThemeMode.DARK,
                        onClick = { onThemeModeChange(ThemeMode.DARK) },
                        modifier = Modifier.weight(1f)
                    )
                    StrataSegmentedPill(
                        label = stringResource(R.string.settings_theme_system),
                        selected = preferences.themeMode == ThemeMode.SYSTEM,
                        onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.settings_accent),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                AccentSwatchRow(selected = preferences.accentPalette, onSelect = onAccentChange)

                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StrataSegmentedPill(
                        label = "Русский",
                        selected = currentLocale == AppLocale.RU,
                        onClick = { onLocaleChange(AppLocale.RU) },
                        modifier = Modifier.weight(1f)
                    )
                    StrataSegmentedPill(
                        label = "English",
                        selected = currentLocale == AppLocale.EN,
                        onClick = { onLocaleChange(AppLocale.EN) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_privacy_blur),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_privacy_blur_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    Switch(
                        checked = preferences.privacyBlur,
                        onCheckedChange = onPrivacyBlurChange,
                        colors = strataSwitchColors()
                    )
                }

                HorizontalDivider(color = colors.borderSubtle)

                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPushCapture),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = colors.accentBrand,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_push_capture_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_push_capture_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.borderSubtle)

                AppLockSettingsSection(
                    settings = appLockSettings,
                    onSetupPinClick = { showPinSetupDialog = true },
                    onBiometricToggle = onSetBiometricEnabled,
                    onTimeoutSelect = onSetLockTimeout,
                    onLockNow = onLockNow,
                    onDisable = onDisableAppLock
                )

                HorizontalDivider(color = colors.borderSubtle)

                UpdatesCardContent(
                    updateState = updateState,
                    needsNotificationPermission = needsNotificationPermission,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onCheckUpdates = onCheckUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onInstallApk = onInstallApk
                )

                HorizontalDivider(color = colors.borderSubtle)

                Surface(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = versionTapCount + 1
                            if (next >= SETTINGS_DEV_TAP_THRESHOLD) {
                                versionTapCount = 0
                                showServerDialog = true
                            } else {
                                versionTapCount = next
                            }
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · $primaryAbi",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, colors.moneyExpense.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = colors.moneyExpense,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_sign_out), color = colors.moneyExpense)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = colors.accentBrand)
            }
        }
    )

    if (showServerDialog) {
        CustomServerUrlDialog(
            initialUrl = preferences.customServerUrl,
            onDismiss = { showServerDialog = false },
            onSave = { url ->
                onCustomServerUrlSave(url)
                showServerDialog = false
            }
        )
    }

    if (showPinSetupDialog) {
        SetPinDialog(
            onDismiss = { showPinSetupDialog = false },
            onSavePin = { pin ->
                onEnableAppLock(pin, true)
                showPinSetupDialog = false
            }
        )
    }
}

@Composable
internal fun AppLockSettingsSection(
    settings: AppLockSettings,
    onSetupPinClick: () -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onTimeoutSelect: (Int) -> Unit,
    onLockNow: () -> Unit,
    onDisable: () -> Unit
) {
    val colors = StrataTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.settings_applock_title),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary
        )
        if (!settings.isLockEnabled || !settings.hasPin) {
            StrataSecondaryButton(
                text = stringResource(R.string.settings_applock_enable),
                onClick = onSetupPinClick
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_applock_biometric),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                Switch(
                    checked = settings.isBiometricEnabled,
                    onCheckedChange = onBiometricToggle,
                    colors = strataSwitchColors()
                )
            }
            Text(
                text = stringResource(R.string.settings_applock_timeout),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (sec in listOf(0, 30, 60)) {
                    StrataSegmentedPill(
                        label = "${sec}s",
                        selected = settings.timeoutSeconds == sec,
                        onClick = { onTimeoutSelect(sec) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onLockNow,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accentBrand.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.accentBrand,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.settings_applock_lock_now),
                        color = colors.accentBrand,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onDisable,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.borderStrong)
                ) {
                    Text(
                        stringResource(R.string.settings_applock_disable),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun SetPinDialog(onDismiss: () -> Unit, onSavePin: (String) -> Unit) {
    val colors = StrataTheme.colors
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val lenError = stringResource(R.string.settings_pin_len_error)
    val matchError = stringResource(R.string.settings_pin_match_error)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.settings_applock_enable)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = pin,
                    onValueChange = {
                        pin = it.filter { c -> c.isDigit() }.take(4)
                        errorMsg = null
                    },
                    label = stringResource(R.string.settings_pin_label),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                StrataTextField(
                    value = confirmPin,
                    onValueChange = {
                        confirmPin = it.filter { c -> c.isDigit() }.take(4)
                        errorMsg = null
                    },
                    label = stringResource(R.string.settings_pin_confirm_label),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg.orEmpty(), style = MaterialTheme.typography.labelSmall, color = colors.moneyExpense)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        pin.length != 4 -> errorMsg = lenError
                        pin != confirmPin -> errorMsg = matchError
                        else -> onSavePin(pin)
                    }
                }
            ) {
                Text(stringResource(R.string.common_save), color = colors.accentBrand)
            }
        }
    )
}

@Composable
fun UpdatesCardContent(
    updateState: UpdateCheckState,
    needsNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit
) {
    val colors = StrataTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.settings_updates_title),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary
        )
        when (updateState) {
            UpdateCheckState.Idle -> {
                Text(
                    text = stringResource(R.string.updates_idle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
            UpdateCheckState.Checking -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.updates_checking),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            is UpdateCheckState.UpToDate -> {
                Text(
                    text = stringResource(R.string.updates_up_to_date, updateState.currentVersion),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyIncome
                )
            }
            is UpdateCheckState.UpdateAvailable -> {
                Text(
                    text = stringResource(R.string.updates_available, updateState.release.tagName),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentBrand
                )
                Button(
                    onClick = { onDownloadUpdate(updateState.release) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentBrand,
                        contentColor = colors.textOnAccent
                    )
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.updates_download_button))
                }
            }
            is UpdateCheckState.Downloading -> {
                val pct = updateState.progressPercent
                Text(
                    text = if (pct != null) {
                        stringResource(R.string.updates_downloading, pct)
                    } else {
                        stringResource(R.string.updates_downloading_unknown)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (pct != null) {
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            is UpdateCheckState.Verifying -> {
                Text(
                    text = stringResource(R.string.updates_verifying),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accentSecondary
                )
            }
            is UpdateCheckState.ReadyToInstall -> {
                Text(
                    text = stringResource(R.string.updates_ready, updateState.release.tagName),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyIncome
                )
                Button(
                    onClick = { onInstallApk(File(updateState.apkPath)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentBrand,
                        contentColor = colors.textOnAccent
                    )
                ) {
                    Text(stringResource(R.string.updates_install_button))
                }
            }
            is UpdateCheckState.Error -> {
                Text(
                    text = updateState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyExpense,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        OutlinedButton(
            onClick = onCheckUpdates,
            modifier = Modifier.fillMaxWidth(),
            enabled = updateState !is UpdateCheckState.Checking && updateState !is UpdateCheckState.Downloading,
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.updates_check_button), color = colors.textPrimary)
        }
        if (needsNotificationPermission) {
            OutlinedButton(
                onClick = onRequestNotificationPermission,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.updates_notify_button), color = colors.textSecondary)
            }
        }
    }
}

@Composable
internal fun strataSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = StrataTheme.colors.textOnAccent,
    checkedTrackColor = StrataTheme.colors.accentBrand,
    uncheckedThumbColor = StrataTheme.colors.textSecondary,
    uncheckedTrackColor = StrataTheme.colors.bgElevated,
    uncheckedBorderColor = StrataTheme.colors.borderStrong
)
