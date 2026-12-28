package app.strata.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.strata.core.data.BackgroundSyncPolicy
import app.strata.core.data.UserPreferences
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTheme

@Composable
internal fun BackgroundSyncSettingsCard(
    preferences: UserPreferences,
    onEnabledChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onIntervalChange: (Int) -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.settings_bg_sync_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEnabledChange(!preferences.backgroundSyncEnabled) }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_bg_sync_enabled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.settings_bg_sync_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Switch(
                    checked = preferences.backgroundSyncEnabled,
                    onCheckedChange = onEnabledChange,
                    colors = strataSwitchColors()
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = preferences.backgroundSyncEnabled) {
                        onWifiOnlyChange(!preferences.backgroundSyncWifiOnly)
                    }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_bg_sync_wifi_only),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (preferences.backgroundSyncEnabled) colors.textPrimary else colors.textMuted
                    )
                    Text(
                        stringResource(R.string.settings_bg_sync_wifi_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Switch(
                    checked = preferences.backgroundSyncWifiOnly,
                    onCheckedChange = onWifiOnlyChange,
                    enabled = preferences.backgroundSyncEnabled,
                    colors = strataSwitchColors()
                )
            }
            if (preferences.backgroundSyncEnabled) {
                Text(
                    stringResource(R.string.settings_bg_sync_interval),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BackgroundSyncPolicy.ALLOWED_INTERVAL_HOURS.forEach { hours ->
                        StrataSegmentedPill(
                            label = stringResource(R.string.settings_bg_sync_interval_hours, hours),
                            selected = preferences.backgroundSyncIntervalHours == hours,
                            onClick = { onIntervalChange(hours) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
