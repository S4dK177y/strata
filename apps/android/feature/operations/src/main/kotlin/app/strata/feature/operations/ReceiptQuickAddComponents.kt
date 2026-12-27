package app.strata.feature.operations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.model.AppLocale
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
internal fun ReceiptSelectorRow(
    icon: ImageVector,
    label: String,
    value: String,
    isDefaultAccount: Boolean = false,
    onClick: () -> Unit
) {
    val colors = StrataTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp)
        ) {
            if (isDefaultAccount) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = colors.accentBrand,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun AccountPickerDialog(
    title: String,
    accounts: List<FinanceAccount>,
    balances: Map<String, Long>,
    currencies: Map<String, String>,
    baseCurrency: String,
    locale: AppLocale,
    selectedId: String?,
    allowNone: Boolean,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(text = title, color = colors.textPrimary) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (allowNone) {
                    item(key = "__none__") {
                        val isSel = selectedId.isNullOrBlank()
                        Row(
                            modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSel) colors.accentBrand.copy(alpha = 0.14f) else colors.bgElevated)
                                .clickable { onSelect(null) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.ops_no_account),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSel) colors.accentBrand else colors.textSecondary
                            )
                            if (isSel) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.accentBrand,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                items(accounts, key = { it.id }) { acc ->
                    val isSel = acc.id == selectedId
                    val cur = currencies[acc.id] ?: baseCurrency
                    val bal = balances[acc.id] ?: acc.initialBalanceMinor
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) colors.accentBrand.copy(alpha = 0.14f) else colors.bgElevated,
                        border = BorderStroke(1.dp, if (isSel) colors.accentBrand else colors.borderSubtle),
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(acc.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (acc.isDefault) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = colors.accentBrand,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Text(
                                        text = "${acc.name} ($cur)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSel) colors.accentBrand else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (acc.isDefault) {
                                    Text(
                                        text = stringResource(R.string.ops_primary_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accentBrand
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            AmountText(
                                text = MoneyFormatter.formatMinor(bal, cur, locale),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ops_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
internal fun SimpleIdPickerDialog(
    title: String,
    items: List<Triple<String?, String, String?>>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(text = title, color = colors.textPrimary) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(items) { (id, label, subtitle) ->
                    val isSel = id == selectedId
                    Row(
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSel) colors.accentBrand.copy(alpha = 0.14f) else colors.bgElevated)
                            .clickable { onSelect(id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSel) colors.accentBrand else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                        if (isSel) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accentBrand,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ops_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
internal fun GoalPickerDialog(
    goals: List<FinanceGoal>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val noneLabel = stringResource(R.string.ops_none_option)
    SimpleIdPickerDialog(
        title = stringResource(R.string.qa_goal),
        items = listOf(Triple(null, noneLabel, null)) + goals.map { Triple(it.id, it.name, null) },
        selectedId = selectedId,
        onSelect = onSelect,
        onDismiss = onDismiss
    )
}

@Composable
internal fun DebtPickerDialog(
    debts: List<FinanceDebt>,
    baseCurrency: String,
    locale: AppLocale,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val noneLabel = stringResource(R.string.ops_none_option)
    SimpleIdPickerDialog(
        title = stringResource(R.string.qa_debt),
        items =
        listOf(Triple(null, noneLabel, null)) +
            debts.map { debt ->
                Triple(
                    debt.id,
                    debt.counterparty,
                    MoneyFormatter.formatMinor(debt.amountMinor, baseCurrency, locale)
                )
            },
        selectedId = selectedId,
        onSelect = onSelect,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StrataDatePickerModal(initialDate: LocalDate, onSelectDate: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val colors = StrataTheme.colors
    val initialMillis = initialDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneId.of("UTC")).toLocalDate()
                        onSelectDate(picked)
                    }
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.ops_done), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ops_cancel), color = colors.textSecondary)
            }
        }
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StrataTimePickerModal(initialTime: LocalTime, onSelectTime: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val colors = StrataTheme.colors
    val state =
        rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(
                onClick = {
                    onSelectTime(LocalTime.of(state.hour, state.minute))
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.ops_done), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ops_cancel), color = colors.textSecondary)
            }
        }
    )
}
