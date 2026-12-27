package app.strata.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.data.UserPreferences
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataTheme
import app.strata.core.designsystem.toTokenKey
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.AppReleaseInfo
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import java.io.File

@Composable
fun StrataBootstrapScreen(
    preferences: UserPreferences,
    currentLocale: AppLocale,
    primaryAbi: String,
    updateState: UpdateCheckState,
    needsNotificationPermission: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onPrivacyBlurChange: (Boolean) -> Unit,
    onLocaleChange: (AppLocale) -> Unit,
    onCustomServerUrlSave: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit
) {
    val colors = StrataTheme.colors
    var versionTapCount by remember { mutableIntStateOf(0) }
    var showServerDialog by remember { mutableStateOf(false) }

    AuroraBackground {
        Column(
            modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HeaderCard(
                primaryAbi = primaryAbi,
                customServerUrl = preferences.customServerUrl,
                onVersionChipTap = {
                    val next = versionTapCount + 1
                    if (next >= DEV_DIALOG_TAP_THRESHOLD) {
                        versionTapCount = 0
                        showServerDialog = true
                    } else {
                        versionTapCount = next
                    }
                }
            )

            PrivacyPreviewCard(
                privacyBlur = preferences.privacyBlur,
                onPrivacyBlurChange = onPrivacyBlurChange
            )

            AppearanceCard(
                themeMode = preferences.themeMode,
                accentPalette = preferences.accentPalette,
                currentLocale = currentLocale,
                onThemeModeChange = onThemeModeChange,
                onAccentChange = onAccentChange,
                onLocaleChange = onLocaleChange
            )

            UpdatesCard(
                updateState = updateState,
                needsNotificationPermission = needsNotificationPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onCheckUpdates = onCheckUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onInstallApk = onInstallApk
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Strata · ${BuildConfig.GITHUB_REPO}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }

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
}

@Composable
private fun HeaderCard(primaryAbi: String, customServerUrl: String, onVersionChipTap: () -> Unit) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_strata_logo),
                contentDescription = stringResource(R.string.app_name),
                modifier =
                Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.bootstrap_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetaChip(
                text = "v${BuildConfig.VERSION_NAME}",
                highlighted = true,
                modifier = Modifier.clickable(onClick = onVersionChipTap)
            )
            MetaChip(text = stringResource(R.string.bootstrap_code_label, BuildConfig.VERSION_CODE))
            MetaChip(text = stringResource(R.string.bootstrap_abi_label, primaryAbi))
        }
        if (customServerUrl.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.bootstrap_custom_url_badge, customServerUrl),
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetaChip(text: String, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    val colors = StrataTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (highlighted) colors.accentBrand.copy(alpha = 0.16f) else colors.bgElevated,
        border =
        BorderStroke(
            width = 1.dp,
            color = if (highlighted) colors.accentBrand.copy(alpha = 0.45f) else colors.borderSubtle
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) colors.accentBrand else colors.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun PrivacyPreviewCard(privacyBlur: Boolean, onPrivacyBlurChange: (Boolean) -> Unit) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.bootstrap_sample_balance_label),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.height(4.dp))
        AmountText(
            text = stringResource(R.string.bootstrap_sample_balance_value),
            style = MaterialTheme.typography.displaySmall,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (privacyBlur) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = null,
                tint = colors.accentBrand
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.bootstrap_privacy_blur),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.bootstrap_privacy_blur_desc),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }
            Switch(
                checked = privacyBlur,
                onCheckedChange = onPrivacyBlurChange,
                colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.textOnAccent,
                    checkedTrackColor = colors.accentBrand,
                    uncheckedThumbColor = colors.textMuted,
                    uncheckedTrackColor = colors.bgElevated,
                    uncheckedBorderColor = colors.borderStrong
                )
            )
        }
    }
}

@Composable
private fun AppearanceCard(
    themeMode: ThemeMode,
    accentPalette: AccentPalette,
    currentLocale: AppLocale,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onLocaleChange: (AppLocale) -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.bootstrap_appearance_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.bootstrap_theme_label),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val themes =
                listOf(
                    ThemeMode.SYSTEM to R.string.bootstrap_theme_system,
                    ThemeMode.LIGHT to R.string.bootstrap_theme_light,
                    ThemeMode.DARK to R.string.bootstrap_theme_dark
                )
            for ((mode, labelRes) in themes) {
                SegmentedPill(
                    label = stringResource(labelRes),
                    selected = themeMode == mode,
                    onClick = { onThemeModeChange(mode) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.bootstrap_accent_label),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (accent in AccentPalette.entries) {
                val isSelected = accent == accentPalette
                val swatchColor = Color(accent.toTokenKey().swatch)
                Box(
                    modifier =
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(swatchColor.copy(alpha = if (isSelected) 0.22f else 0.10f))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) swatchColor else colors.borderSubtle,
                            shape = CircleShape
                        ).clickable { onAccentChange(accent) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier =
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(swatchColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = accent.wireName,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.bootstrap_language_label),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SegmentedPill(
                label = stringResource(R.string.bootstrap_lang_ru),
                selected = currentLocale == AppLocale.RU,
                onClick = { onLocaleChange(AppLocale.RU) },
                modifier = Modifier.weight(1f)
            )
            SegmentedPill(
                label = stringResource(R.string.bootstrap_lang_en),
                selected = currentLocale == AppLocale.EN,
                onClick = { onLocaleChange(AppLocale.EN) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SegmentedPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = StrataTheme.colors
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentBrand else colors.bgElevated,
        border = BorderStroke(1.dp, if (selected) colors.accentBrand else colors.borderSubtle)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.textOnAccent else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun UpdatesCard(
    updateState: UpdateCheckState,
    needsNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = colors.accentBrand
            )
            Text(
                text = stringResource(R.string.bootstrap_updates_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        when (updateState) {
            UpdateCheckState.Idle -> {
                Text(
                    text = stringResource(R.string.bootstrap_updates_idle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            UpdateCheckState.Checking -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentBrand
                    )
                    Text(
                        text = stringResource(R.string.bootstrap_updates_checking),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }

            is UpdateCheckState.UpToDate -> {
                Text(
                    text = stringResource(R.string.bootstrap_updates_up_to_date, updateState.currentVersion),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.moneyIncome
                )
            }

            is UpdateCheckState.UpdateAvailable -> {
                Text(
                    text = stringResource(R.string.bootstrap_updates_available, updateState.release.tagName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                updateState.release.apkAsset?.let { asset ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.bootstrap_updates_matched_abi, asset.name),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onDownloadUpdate(updateState.release) },
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.accentBrand,
                        contentColor = colors.textOnAccent
                    )
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.bootstrap_updates_download_button))
                }
            }

            is UpdateCheckState.Downloading -> {
                val pct = updateState.progressPercent
                Text(
                    text =
                    if (pct != null) {
                        stringResource(R.string.bootstrap_updates_downloading, pct)
                    } else {
                        stringResource(R.string.bootstrap_updates_downloading_unknown)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (pct != null) {
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.accentBrand,
                        trackColor = colors.bgElevated
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.accentBrand,
                        trackColor = colors.bgElevated
                    )
                }
            }

            is UpdateCheckState.Verifying -> {
                Text(
                    text = stringResource(R.string.bootstrap_updates_verifying),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.accentSecondary,
                    trackColor = colors.bgElevated
                )
            }

            is UpdateCheckState.ReadyToInstall -> {
                Text(
                    text = stringResource(R.string.bootstrap_updates_ready, updateState.release.tagName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.moneyIncome
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onInstallApk(File(updateState.apkPath)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.accentBrand,
                        contentColor = colors.textOnAccent
                    )
                ) {
                    Text(text = stringResource(R.string.bootstrap_updates_install_button))
                }
            }

            is UpdateCheckState.Error -> {
                Text(
                    text = updateState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.moneyExpense,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(
            onClick = onCheckUpdates,
            enabled = updateState !is UpdateCheckState.Checking && updateState !is UpdateCheckState.Downloading,
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.bootstrap_updates_check_button),
                color = colors.textPrimary
            )
        }

        if (needsNotificationPermission) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onRequestNotificationPermission,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = colors.accentSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.bootstrap_updates_notify_button),
                    color = colors.accentSecondary
                )
            }
        }
    }
}

@Composable
private fun CustomServerUrlDialog(initialUrl: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val colors = StrataTheme.colors
    var draft by remember { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = {
            Text(
                text = stringResource(R.string.bootstrap_dev_url_title),
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.bootstrap_dev_url_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(stringResource(R.string.bootstrap_dev_url_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) {
                Text(text = stringResource(R.string.bootstrap_save), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.bootstrap_cancel), color = colors.textSecondary)
            }
        }
    )
}

private const val DEV_DIALOG_TAP_THRESHOLD = 7
