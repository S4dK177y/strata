package app.strata.finance

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.data.UserPreferences
import app.strata.core.designsystem.AccentSwatchRow
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.OtpCodeInput
import app.strata.core.designsystem.OtpCodeStatus
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.SafeToSpendCreditMode
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.AppReleaseInfo
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import app.strata.core.security.AppLockSettings
import app.strata.feature.auth.CustomServerUrlDialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File

private const val DEV_TAP_COUNT = 7

internal data class SettingsSecurityActions(
    val onLoadSessions: () -> Unit = {},
    val onUpdateDisplayProfile: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    val onUpdateCreditMode: (SafeToSpendCreditMode, (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    val onRefreshExchangeRates: (
        String,
        Map<String, Long>,
        (Result<app.strata.core.network.ExchangeRatesSettingsDto>) -> Unit
    ) -> Unit = { _, _, _ -> },
    val onSaveExchangeRates: (
        app.strata.core.network.ExchangeRatesSettingsDto,
        (Result<Unit>) -> Unit
    ) -> Unit = { _, _ -> },
    val onStartTotpEnroll: () -> Unit = {},
    val onCancelTotpEnroll: () -> Unit = {},
    val onVerifyTotpEnroll: (String, (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    val onRevokeOtherSessions: ((Result<Int>) -> Unit) -> Unit = {},
    val onRevokeSession: (String, (Result<Boolean>) -> Unit) -> Unit = { _, _ -> },
    val onExportJson: ((Result<File>) -> Unit) -> Unit = {},
    val onExportCsv: ((Result<File>) -> Unit) -> Unit = {},
    val onLoadBackupForPreview: (String, String) -> Unit = { _, _ -> },
    val onUpdateBackupOptions: (String?, Boolean?) -> Unit = { _, _ -> },
    val onApplyLoadedBackup: ((Result<app.strata.core.network.ImportBackupResponseDto>) -> Unit) -> Unit = {},
    val onClearBackupPreview: () -> Unit = {},
    val onChangeEmail: (String, Boolean, String?, String?, (Result<Unit>) -> Unit) -> Unit = { _, _, _, _, _ -> },
    val onChangePassword: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    val onUnenrollTotp: (String?, (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    val onDeleteAccount: (String, String?, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> }
)

@Composable
fun SettingsScreen(
    snapshot: OverviewSnapshot,
    preferences: UserPreferences,
    currentLocale: AppLocale,
    primaryAbi: String,
    appLockSettings: AppLockSettings,
    updateState: UpdateCheckState,
    needsNotificationPermission: Boolean,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onPrivacyBlurChange: (Boolean) -> Unit,
    onBackgroundSyncEnabledChange: (Boolean) -> Unit = {},
    onBackgroundSyncWifiOnlyChange: (Boolean) -> Unit = {},
    onBackgroundSyncIntervalChange: (Int) -> Unit = {},
    onUpdateSmartReminders: (
        (app.strata.core.data.SmartReminderSettings) -> app.strata.core.data.SmartReminderSettings,
        Boolean
    ) -> Unit = { _, _ -> },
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
    onShareFile: (File, String) -> Unit,
    onOpenPushCapture: () -> Unit,
    onOpenAdmin: () -> Unit,
    onReplayTour: () -> Unit = {},
    onToast: (String, Boolean) -> Unit,
    onSignOut: () -> Unit,
    securityViewModel: AccountSecurityViewModel = hiltViewModel()
) {
    val secState by securityViewModel.state.collectAsStateWithLifecycle()
    val actions =
        remember(securityViewModel) {
            SettingsSecurityActions(
                onLoadSessions = securityViewModel::loadSessions,
                onUpdateDisplayProfile = securityViewModel::updateDisplayProfile,
                onUpdateCreditMode = securityViewModel::updateCreditMode,
                onRefreshExchangeRates = securityViewModel::refreshExchangeRates,
                onSaveExchangeRates = securityViewModel::saveExchangeRates,
                onStartTotpEnroll = securityViewModel::startTotpEnroll,
                onCancelTotpEnroll = securityViewModel::cancelTotpEnroll,
                onVerifyTotpEnroll = securityViewModel::verifyTotpEnroll,
                onRevokeOtherSessions = securityViewModel::revokeOtherSessions,
                onRevokeSession = securityViewModel::revokeSession,
                onExportJson = securityViewModel::exportJson,
                onExportCsv = securityViewModel::exportCsv,
                onLoadBackupForPreview = securityViewModel::loadBackupForPreview,
                onUpdateBackupOptions = securityViewModel::updateBackupOptions,
                onApplyLoadedBackup = securityViewModel::applyLoadedBackup,
                onClearBackupPreview = securityViewModel::clearBackupPreview,
                onChangeEmail = securityViewModel::changeEmail,
                onChangePassword = securityViewModel::changePassword,
                onUnenrollTotp = securityViewModel::unenrollTotp,
                onDeleteAccount = securityViewModel::deleteAccount
            )
        }
    SettingsScreenContent(
        snapshot = snapshot,
        preferences = preferences,
        currentLocale = currentLocale,
        primaryAbi = primaryAbi,
        appLockSettings = appLockSettings,
        updateState = updateState,
        needsNotificationPermission = needsNotificationPermission,
        secState = secState,
        securityActions = actions,
        onBack = onBack,
        onThemeModeChange = onThemeModeChange,
        onAccentChange = onAccentChange,
        onPrivacyBlurChange = onPrivacyBlurChange,
        onBackgroundSyncEnabledChange = onBackgroundSyncEnabledChange,
        onBackgroundSyncWifiOnlyChange = onBackgroundSyncWifiOnlyChange,
        onBackgroundSyncIntervalChange = onBackgroundSyncIntervalChange,
        onUpdateSmartReminders = onUpdateSmartReminders,
        onLocaleChange = onLocaleChange,
        onEnableAppLock = onEnableAppLock,
        onSetBiometricEnabled = onSetBiometricEnabled,
        onSetLockTimeout = onSetLockTimeout,
        onDisableAppLock = onDisableAppLock,
        onLockNow = onLockNow,
        onCustomServerUrlSave = onCustomServerUrlSave,
        onRequestNotificationPermission = onRequestNotificationPermission,
        onCheckUpdates = onCheckUpdates,
        onDownloadUpdate = onDownloadUpdate,
        onInstallApk = onInstallApk,
        onShareFile = onShareFile,
        onOpenPushCapture = onOpenPushCapture,
        onOpenAdmin = onOpenAdmin,
        onReplayTour = onReplayTour,
        onToast = onToast,
        onSignOut = onSignOut
    )
}

@Composable
internal fun SettingsScreenContent(
    snapshot: OverviewSnapshot,
    preferences: UserPreferences,
    currentLocale: AppLocale,
    primaryAbi: String,
    appLockSettings: AppLockSettings,
    updateState: UpdateCheckState,
    needsNotificationPermission: Boolean,
    secState: SecurityUiState,
    securityActions: SettingsSecurityActions = SettingsSecurityActions(),
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onPrivacyBlurChange: (Boolean) -> Unit,
    onBackgroundSyncEnabledChange: (Boolean) -> Unit = {},
    onBackgroundSyncWifiOnlyChange: (Boolean) -> Unit = {},
    onBackgroundSyncIntervalChange: (Int) -> Unit = {},
    onUpdateSmartReminders: (
        (app.strata.core.data.SmartReminderSettings) -> app.strata.core.data.SmartReminderSettings,
        Boolean
    ) -> Unit = { _, _ -> },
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
    onShareFile: (File, String) -> Unit,
    onOpenPushCapture: () -> Unit,
    onOpenAdmin: () -> Unit,
    onReplayTour: () -> Unit = {},
    onToast: (String, Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)
    val colors = StrataTheme.colors
    val context = LocalContext.current

    var displayName by remember(snapshot.displayName) { mutableStateOf(snapshot.displayName) }
    var baseCurrency by remember(snapshot.baseCurrency) { mutableStateOf(snapshot.baseCurrency) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var showServerDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showEmailDialog by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showUnenrollDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val savedMsg = stringResource(R.string.sec_toast_saved)
    val errGeneric = stringResource(R.string.sec_toast_error)

    LaunchedEffect(Unit) {
        securityActions.onLoadSessions()
    }

    val currentCreditMode =
        SafeToSpendCreditMode.fromWireName(snapshot.wrappedSettings.safeToSpendCreditMode)

    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    stringResource(R.string.common_close),
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (!snapshot.email.isNullOrBlank()) {
                    Text(
                        text = snapshot.email,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.7f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Profile & Preferences
            item(key = "profile") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.sec_profile_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        StrataTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = stringResource(R.string.sec_display_name)
                        )
                        listOf("RUB", "USD", "EUR", "KZT", "TRY", "GBP").chunked(3).forEach { rowCurrencies ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowCurrencies.forEach { cur ->
                                    StrataSegmentedPill(
                                        label = cur,
                                        selected = baseCurrency.equals(cur, true),
                                        onClick = { baseCurrency = cur },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        StrataPrimaryButton(
                            text = stringResource(R.string.common_save),
                            onClick = {
                                securityActions.onUpdateDisplayProfile(displayName, baseCurrency) { res ->
                                    onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                                }
                            }
                        )
                        HorizontalDivider(color = colors.borderSubtle)
                        Text(
                            stringResource(R.string.sec_credit_mode_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StrataSegmentedPill(
                                label = stringResource(R.string.sec_credit_exclude),
                                selected = currentCreditMode == SafeToSpendCreditMode.EXCLUDE_CREDIT,
                                onClick = {
                                    securityActions.onUpdateCreditMode(SafeToSpendCreditMode.EXCLUDE_CREDIT) { res ->
                                        onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            StrataSegmentedPill(
                                label = stringResource(R.string.sec_credit_min),
                                selected = currentCreditMode == SafeToSpendCreditMode.DEDUCT_MIN_PAYMENT,
                                onClick = {
                                    securityActions.onUpdateCreditMode(
                                        SafeToSpendCreditMode.DEDUCT_MIN_PAYMENT
                                    ) { res ->
                                        onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            StrataSegmentedPill(
                                label = stringResource(R.string.sec_credit_full),
                                selected = currentCreditMode == SafeToSpendCreditMode.DEDUCT_FULL_DEBT,
                                onClick = {
                                    securityActions.onUpdateCreditMode(SafeToSpendCreditMode.DEDUCT_FULL_DEBT) { res ->
                                        onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 1b. Multi-currency Exchange Rates
            item(key = "exchange_rates") {
                ExchangeRatesSettingsCard(
                    baseCurrency = baseCurrency,
                    currentRates = snapshot.wrappedSettings.exchangeRates,
                    busy = secState.busy,
                    onRefresh = { overrides, onDone ->
                        securityActions.onRefreshExchangeRates(baseCurrency, overrides, onDone)
                    },
                    onSave = { next, onDone ->
                        securityActions.onSaveExchangeRates(next, onDone)
                    },
                    onToast = onToast
                )
            }

            // 2. Theme, Accent, Language, Privacy Blur
            item(key = "appearance") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.settings_theme),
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
                            stringResource(R.string.settings_accent),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        AccentSwatchRow(selected = preferences.accentPalette, onSelect = onAccentChange)
                        Text(
                            stringResource(R.string.settings_language),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPrivacyBlurChange(!preferences.privacyBlur) }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_privacy_blur),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    stringResource(R.string.settings_privacy_blur_desc),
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
                    }
                }
            }

            // 2b. Background Sync (WorkManager)
            item(key = "background_sync") {
                BackgroundSyncSettingsCard(
                    preferences = preferences,
                    onEnabledChange = onBackgroundSyncEnabledChange,
                    onWifiOnlyChange = onBackgroundSyncWifiOnlyChange,
                    onIntervalChange = onBackgroundSyncIntervalChange
                )
            }

            item(key = "smart_reminders") {
                val checkedMsg = stringResource(R.string.reminders_checked_toast)
                SmartRemindersSettingsCard(
                    settings = preferences.smartReminders,
                    needsNotificationPermission = needsNotificationPermission,
                    onRequestPermission = onRequestNotificationPermission,
                    onUpdate = onUpdateSmartReminders,
                    onCheckNowToast = { onToast(checkedMsg, true) }
                )
            }

            // 3. Push & SMS Auto-Capture
            item(key = "push_capture") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPushCapture)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, null, tint = colors.accentBrand)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.settings_push_capture_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                stringResource(R.string.settings_push_capture_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }

            // 4. App Lock
            item(key = "applock") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    AppLockSettingsSection(
                        settings = appLockSettings,
                        onSetupPinClick = { showPinSetupDialog = true },
                        onBiometricToggle = onSetBiometricEnabled,
                        onTimeoutSelect = onSetLockTimeout,
                        onLockNow = onLockNow,
                        onDisable = onDisableAppLock
                    )
                }
            }

            // 5. Account Security (2FA TOTP, Email, Password)
            item(key = "security") {
                SettingsSecurityCard(
                    mfaEnabled = snapshot.mfaEnabled,
                    secState = secState,
                    savedMsg = savedMsg,
                    onStartEnroll = securityActions.onStartTotpEnroll,
                    onCancelEnroll = securityActions.onCancelTotpEnroll,
                    onVerifyEnroll = { code ->
                        securityActions.onVerifyTotpEnroll(code) { res ->
                            onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                        }
                    },
                    onOpenDisable = { showUnenrollDialog = true },
                    onOpenEmail = { showEmailDialog = true },
                    onOpenPassword = { showPasswordDialog = true },
                    onToast = onToast
                )
            }

            // 6. Active Sessions
            item(key = "sessions") {
                SettingsSessionsCard(
                    sessions = secState.sessions,
                    onRevokeOthers = {
                        securityActions.onRevokeOtherSessions { res ->
                            onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                        }
                    },
                    onRevokeSession = { id ->
                        securityActions.onRevokeSession(id) { res ->
                            onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                        }
                    }
                )
            }

            // 7. Data Export (JSON v1.0 & CSV UTF-8 BOM)
            item(key = "export") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = colors.accentBrand)
                            Text(
                                stringResource(R.string.sec_export_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StrataSecondaryButton(
                                text = "JSON v1.0",
                                onClick = {
                                    securityActions.onExportJson { res ->
                                        res.onSuccess { file -> onShareFile(file, "application/json") }
                                            .onFailure { onToast(it.message ?: errGeneric, false) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            StrataSecondaryButton(
                                text = "CSV (BOM)",
                                onClick = {
                                    securityActions.onExportCsv { res ->
                                        res.onSuccess { file -> onShareFile(file, "text/csv") }
                                            .onFailure { onToast(it.message ?: errGeneric, false) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        val restoredFmt = stringResource(R.string.backup_restore_success_toast)
                        BackupRestoreTrigger(
                            secState = secState,
                            onFileLoaded = securityActions.onLoadBackupForPreview,
                            onError = { msg -> onToast(msg, false) },
                            onStrategyChange = { strategy ->
                                securityActions.onUpdateBackupOptions(strategy, null)
                            },
                            onRestoreProfileChange = { flag ->
                                securityActions.onUpdateBackupOptions(null, flag)
                            },
                            onApply = {
                                securityActions.onApplyLoadedBackup { res ->
                                    res.onSuccess { data ->
                                        onToast(
                                            String.format(
                                                restoredFmt,
                                                data.summary.toCreate,
                                                data.summary.toUpdate
                                            ),
                                            true
                                        )
                                    }.onFailure { err -> onToast(err.message ?: errGeneric, false) }
                                }
                            },
                            onDismiss = securityActions.onClearBackupPreview
                        )
                    }
                }
            }

            // 8. Updates
            item(key = "updates") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    UpdatesCardContent(
                        updateState = updateState,
                        needsNotificationPermission = needsNotificationPermission,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onCheckUpdates = onCheckUpdates,
                        onDownloadUpdate = onDownloadUpdate,
                        onInstallApk = onInstallApk
                    )
                }
            }

            // 8.5 Replay Spotlight Tour
            item(key = "replay_tour") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    StrataSecondaryButton(
                        text = stringResource(R.string.tour_replay_button),
                        onClick = onReplayTour,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 9. Stealth Admin Console (ONLY rendered for role == "admin")
            if (snapshot.role == "admin") {
                item(key = "admin_stealth") {
                    FrostedGlassCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAdmin)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = colors.accentBrand)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.sec_admin_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    stringResource(R.string.sec_admin_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }
            }

            // 10. Sign Out + Danger Zone + Version
            item(key = "danger") {
                val context = LocalContext.current
                val installedVersionCode = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
                    }.getOrDefault(BuildConfig.VERSION_CODE.toLong())
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, colors.borderStrong),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_sign_out), color = colors.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, colors.moneyExpense.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteForever,
                            null,
                            tint = colors.moneyExpense,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.sec_delete_account), color = colors.moneyExpense)
                    }
                    Surface(
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = versionTapCount + 1
                                if (next >= DEV_TAP_COUNT) {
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
                            text = "v${BuildConfig.VERSION_NAME} ($installedVersionCode) · $primaryAbi",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }

    if (showServerDialog) {
        CustomServerUrlDialog(
            initialUrl = preferences.customServerUrl.ifBlank { BuildConfig.STRATA_API_BASE_URL },
            onDismiss = { showServerDialog = false },
            onSave = {
                onCustomServerUrlSave(it)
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

    if (showEmailDialog) {
        ChangeEmailDialog(
            mfaEnabled = snapshot.mfaEnabled,
            onDismiss = { showEmailDialog = false },
            onSubmit = { newEmail, pw, totp ->
                securityActions.onChangeEmail(newEmail, snapshot.mfaEnabled, pw, totp) { res ->
                    if (res.isSuccess) showEmailDialog = false
                    onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                }
            }
        )
    }

    if (showPasswordDialog) {
        ChangePasswordDialog(
            onDismiss = { showPasswordDialog = false },
            onSubmit = { cur, next ->
                securityActions.onChangePassword(cur, next) { res ->
                    if (res.isSuccess) showPasswordDialog = false
                    onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                }
            }
        )
    }

    if (showUnenrollDialog) {
        ConfirmTotpActionDialog(
            title = stringResource(R.string.sec_2fa_disable),
            requirePassword = false,
            requireTotp = true,
            onDismiss = { showUnenrollDialog = false },
            onConfirm = { _, code ->
                securityActions.onUnenrollTotp(code) { res ->
                    if (res.isSuccess) showUnenrollDialog = false
                    onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                }
            }
        )
    }

    if (showDeleteDialog) {
        ConfirmTotpActionDialog(
            title = stringResource(R.string.sec_delete_account),
            requirePassword = true,
            requireTotp = snapshot.mfaEnabled,
            onDismiss = { showDeleteDialog = false },
            onConfirm = { pw, code ->
                securityActions.onDeleteAccount(pw.orEmpty(), code) { res ->
                    if (res.isSuccess) showDeleteDialog = false
                    onToast(res.exceptionOrNull()?.message ?: savedMsg, res.isSuccess)
                }
            }
        )
    }
}

@Composable
private fun ChangeEmailDialog(
    mfaEnabled: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String?, String?) -> Unit
) {
    val colors = StrataTheme.colors
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var totp by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.sec_change_email), color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataTextField(value = email, onValueChange = { email = it }, label = "New email")
                if (mfaEnabled) {
                    StrataTextField(
                        value = totp,
                        onValueChange = { totp = it.filter(Char::isDigit).take(6) },
                        label = "6-digit TOTP",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                } else {
                    StrataTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Current password",
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (email.contains("@")) onSubmit(email, password, totp) }) {
                Text(stringResource(R.string.common_save), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun ChangePasswordDialog(onDismiss: () -> Unit, onSubmit: (String, String) -> Unit) {
    val colors = StrataTheme.colors
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.sec_change_password), color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataTextField(
                    value = current,
                    onValueChange = { current = it },
                    label = "Current password",
                    visualTransformation = PasswordVisualTransformation()
                )
                StrataTextField(
                    value = next,
                    onValueChange = { next = it },
                    label = "New password (min 8)",
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (current.isNotBlank() && next.length >= 8) onSubmit(current, next) }) {
                Text(stringResource(R.string.common_save), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun ConfirmTotpActionDialog(
    title: String,
    requirePassword: Boolean,
    requireTotp: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String?, String?) -> Unit
) {
    val colors = StrataTheme.colors
    var password by remember { mutableStateOf("") }
    var totp by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(title, color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (requirePassword) {
                    StrataTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Current password",
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
                if (requireTotp) {
                    StrataTextField(
                        value = totp,
                        onValueChange = { totp = it.filter(Char::isDigit).take(6) },
                        label = "6-digit TOTP",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pwOk = !requirePassword || password.isNotBlank()
                    val totpOk = !requireTotp || totp.length == 6
                    if (pwOk && totpOk) onConfirm(password, totp)
                }
            ) {
                Text(stringResource(R.string.common_save), color = colors.moneyExpense)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun SettingsSecurityCard(
    mfaEnabled: Boolean,
    secState: SecurityUiState,
    savedMsg: String,
    onStartEnroll: () -> Unit,
    onCancelEnroll: () -> Unit,
    onVerifyEnroll: (String) -> Unit,
    onOpenDisable: () -> Unit,
    onOpenEmail: () -> Unit,
    onOpenPassword: () -> Unit,
    onToast: (String, Boolean) -> Unit
) {
    val colors = StrataTheme.colors
    val context = LocalContext.current
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Shield, null, tint = colors.accentBrand)
                    Text(
                        stringResource(R.string.sec_2fa_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                StrataBadge(
                    text = stringResource(if (mfaEnabled) R.string.sec_2fa_enabled else R.string.sec_2fa_disabled),
                    containerColor = if (mfaEnabled) colors.radarOk.copy(alpha = 0.14f) else colors.bgElevated,
                    contentColor = if (mfaEnabled) colors.radarOk else colors.textMuted
                )
            }

            if (!secState.error.isNullOrBlank()) {
                Text(
                    secState.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.moneyExpense
                )
            }

            val enroll = secState.pendingEnroll
            if (enroll != null) {
                val totpUri = enroll.totp?.uri.orEmpty()
                val secret = enroll.totp?.secret.orEmpty()
                val qrBitmap = remember(totpUri) { generateQrBitmap(totpUri) }
                var otpCode by remember { mutableStateOf("") }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(app.strata.design.tokens.StrataLightHex.SURFACE_QR),
                            modifier = Modifier.padding(4.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "2FA QR",
                                modifier = Modifier.size(184.dp).aspectRatio(1f).padding(10.dp)
                            )
                        }
                    }
                    if (secret.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.bgElevated,
                            modifier =
                            Modifier.fillMaxWidth().clickable {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("TOTP Secret", secret))
                                onToast(savedMsg, true)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    secret,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    null,
                                    tint = colors.accentBrand,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    OtpCodeInput(
                        value = otpCode,
                        onValueChange = { otpCode = it },
                        onComplete = onVerifyEnroll,
                        enabled = !secState.busy,
                        status = when {
                            secState.busy -> OtpCodeStatus.VERIFYING
                            secState.error != null -> OtpCodeStatus.ERROR
                            else -> OtpCodeStatus.IDLE
                        }
                    )
                    TextButton(onClick = onCancelEnroll) {
                        Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
                    }
                }
            } else if (mfaEnabled) {
                StrataSecondaryButton(text = stringResource(R.string.sec_2fa_disable), onClick = onOpenDisable)
            } else {
                StrataPrimaryButton(text = stringResource(R.string.sec_2fa_enable), onClick = onStartEnroll)
            }

            HorizontalDivider(color = colors.borderSubtle)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSecondaryButton(
                    text = stringResource(R.string.sec_change_email),
                    onClick = onOpenEmail,
                    modifier = Modifier.weight(1f)
                )
                StrataSecondaryButton(
                    text = stringResource(R.string.sec_change_password),
                    onClick = onOpenPassword,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SettingsSessionsCard(
    sessions: List<app.strata.core.network.ActiveSessionDto>,
    onRevokeOthers: () -> Unit,
    onRevokeSession: (String) -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Devices, null, tint = colors.accentBrand)
                    Text(
                        stringResource(R.string.sec_sessions_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                if (sessions.count { !it.isCurrent } > 0) {
                    TextButton(onClick = onRevokeOthers) {
                        Text(stringResource(R.string.sec_revoke_others), color = colors.moneyExpense)
                    }
                }
            }
            sessions.forEach { sess ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sess.deviceLabel + if (sess.isCurrent) " · Current" else "",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = listOfNotNull(sess.browser, sess.os, sess.ip).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!sess.isCurrent) {
                            TextButton(onClick = { onRevokeSession(sess.id) }) {
                                Text(stringResource(R.string.sec_revoke), color = colors.moneyExpense)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
    if (content.isBlank()) return null
    return runCatching {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE)
            }
        }
        bmp
    }.getOrNull()
}
