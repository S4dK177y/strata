package app.strata.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.strata.core.data.SmartReminderSettings
import app.strata.core.data.SmartRemindersPlanner
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTheme

@Composable
internal fun SmartRemindersSettingsCard(
    settings: SmartReminderSettings,
    needsNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onUpdate: ((SmartReminderSettings) -> SmartReminderSettings, Boolean) -> Unit,
    onCheckNowToast: () -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = colors.accentBrand,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.reminders_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.reminders_card_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            if (needsNotificationPermission) {
                StrataSecondaryButton(
                    text = stringResource(R.string.updates_notify_button),
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            ReminderToggleRow(
                title = stringResource(R.string.reminders_master_toggle),
                checked = settings.enabled,
                onToggle = { enabled -> onUpdate({ it.copy(enabled = enabled) }, false) }
            )

            if (settings.enabled) {
                ReminderToggleRow(
                    title = stringResource(R.string.reminders_type_recurring),
                    checked = settings.recurringEnabled,
                    onToggle = { v -> onUpdate({ it.copy(recurringEnabled = v) }, false) }
                )
                ReminderToggleRow(
                    title = stringResource(R.string.reminders_type_credit),
                    checked = settings.creditEnabled,
                    onToggle = { v -> onUpdate({ it.copy(creditEnabled = v) }, false) }
                )
                ReminderToggleRow(
                    title = stringResource(R.string.reminders_type_promo),
                    checked = settings.promoRadarEnabled,
                    onToggle = { v -> onUpdate({ it.copy(promoRadarEnabled = v) }, false) }
                )

                Text(
                    stringResource(R.string.reminders_lead_days_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmartRemindersPlanner.ALLOWED_LEAD_DAYS.forEach { days ->
                        StrataSegmentedPill(
                            label = stringResource(R.string.reminders_lead_days_value, days),
                            selected = settings.leadDays == days,
                            onClick = { onUpdate({ it.copy(leadDays = days) }, false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                ReminderToggleRow(
                    title = stringResource(R.string.reminders_quiet_hours),
                    checked = settings.quietHoursEnabled,
                    onToggle = { v -> onUpdate({ it.copy(quietHoursEnabled = v) }, false) }
                )
                if (settings.quietHoursEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmartRemindersPlanner.QUIET_PRESETS.forEach { (start, end) ->
                            StrataSegmentedPill(
                                label = "%02d–%02d".format(start, end),
                                selected = settings.quietStartHour == start && settings.quietEndHour == end,
                                onClick = {
                                    onUpdate({ it.copy(quietStartHour = start, quietEndHour = end) }, false)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                StrataSecondaryButton(
                    text = stringResource(R.string.reminders_check_now),
                    onClick = {
                        onUpdate({ it }, true)
                        onCheckNowToast()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ReminderToggleRow(title: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = StrataTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = strataSwitchColors()
        )
    }
}
