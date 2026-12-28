package app.strata.feature.capital

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.data.SavingsRuleDraftInput
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.AccountType
import app.strata.core.finance.PromoRadarStatus
import app.strata.core.finance.SavingsAccrualType
import app.strata.core.finance.SavingsAutoAccrualMode
import app.strata.core.finance.SavingsPortfolioItem
import app.strata.core.finance.TransactionType
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import app.strata.core.network.SavingsAccrualRunResponseDto

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavingsRadarSection(
    uiState: CapitalUiState,
    locale: AppLocale,
    onUpdatePromoWarningDays: (Int) -> Unit,
    onRunSavingsAccrual: (String?, (Result<SavingsAccrualRunResponseDto>) -> Unit) -> Unit,
    onSaveSavingsRule: (String?, SavingsRuleDraftInput) -> Unit,
    onDeleteSavingsRule: (String) -> Unit,
    onOpenQuickAdd: (QuickAddPreset) -> Unit
) {
    val colors = StrataTheme.colors
    var ruleEditor by remember { mutableStateOf<RuleEditorTarget?>(null) }
    var deletingItem by remember { mutableStateOf<SavingsPortfolioItem?>(null) }

    val configuredAccountIds =
        remember(uiState.savingsRules) { uiState.savingsRules.map { it.accountId }.toSet() }
    val unconfiguredAccounts =
        remember(uiState.accounts, configuredAccountIds) {
            uiState.accounts.filter { acc ->
                val eligibleType =
                    acc.type == AccountType.SAVINGS ||
                        acc.type == AccountType.DEPOSIT ||
                        acc.type == AccountType.DEBIT
                acc.isActive && eligibleType && acc.id !in configuredAccountIds
            }
        }
    val summary = uiState.savingsSummary

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cap_savings_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        StrataBadge(
                            text = CapitalLogic.formatRatePercentBadge(summary.weightedEffectiveRate, locale),
                            containerColor = colors.accentBrand.copy(alpha = 0.16f),
                            contentColor = colors.accentBrand
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SummaryMetricColumn(
                            label = stringResource(R.string.cap_savings_tracked_balance),
                            value = MoneyFormatter.formatMinor(
                                summary.totalTrackedBalanceMinor,
                                uiState.baseCurrency,
                                locale
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetricColumn(
                            label = stringResource(R.string.cap_savings_monthly_est),
                            value = MoneyFormatter.formatMinor(
                                summary.totalMonthlyInterestMinor,
                                uiState.baseCurrency,
                                locale
                            ),
                            valueColor = colors.moneyIncome,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.cap_savings_annual_est),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            AmountText(
                                text =
                                MoneyFormatter.formatMinor(
                                    summary.totalAnnualInterestMinor,
                                    uiState.baseCurrency,
                                    locale
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (summary.expiringSoonCount > 0) {
                                StrataBadge(
                                    text = "${summary.expiringSoonCount}!",
                                    containerColor = colors.radarWarn.copy(alpha = 0.18f),
                                    contentColor = colors.radarWarn
                                )
                            }
                            if (summary.expiredCount > 0) {
                                StrataBadge(
                                    text = "${summary.expiredCount}×",
                                    containerColor = colors.radarExpired.copy(alpha = 0.18f),
                                    contentColor = colors.radarExpired
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.cap_savings_warning_window),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                7 to R.string.cap_savings_days_7,
                                14 to R.string.cap_savings_days_14,
                                30 to R.string.cap_savings_days_30
                            ).forEach { (days, labelRes) ->
                                StrataSegmentedPill(
                                    label = stringResource(labelRes),
                                    selected = uiState.promoWarningDays == days,
                                    onClick = { onUpdatePromoWarningDays(days) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionPillButton(
                    icon = Icons.Rounded.Add,
                    label = stringResource(R.string.cap_savings_add_rule),
                    primary = true,
                    onClick = { ruleEditor = RuleEditorTarget(null, null) }
                )
                Surface(
                    modifier =
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !uiState.accrualAllBusy && uiState.accrualBusyRuleId == null) {
                            onRunSavingsAccrual(null) {}
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (uiState.accrualAllBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentBrand
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.cap_savings_check_accrual),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        if (summary.items.isEmpty()) {
            item {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.cap_savings_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(summary.items, key = { it.rule.id }) { item ->
                SavingsRuleCard(
                    item = item,
                    currency = uiState.accountCurrencies[item.account.id] ?: uiState.baseCurrency,
                    locale = locale,
                    isBusy = uiState.accrualBusyRuleId == item.rule.id,
                    onRecordInterest = {
                        onOpenQuickAdd(
                            QuickAddPreset(
                                typeWireName = TransactionType.PASSIVE_INCOME.wireName,
                                amountMinor = item.forecast.monthlyInterestMinor.takeIf { it > 0L },
                                accountFromId = item.rule.payoutAccountId ?: item.account.id,
                                categoryId = uiState.defaultInterestCategoryId,
                                comment = item.account.name
                            )
                        )
                    },
                    onAccrueNow = { onRunSavingsAccrual(item.rule.id) {} },
                    onEdit = { ruleEditor = RuleEditorTarget(item.rule, null) },
                    onDelete = { deletingItem = item }
                )
            }
        }

        if (unconfiguredAccounts.isNotEmpty()) {
            item {
                GroupHeader(stringResource(R.string.cap_savings_unconfigured))
            }
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    unconfiguredAccounts.forEach { acc ->
                        Surface(
                            modifier =
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { ruleEditor = RuleEditorTarget(null, acc.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.bgElevated,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = colors.accentBrand,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = acc.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    ruleEditor?.let { target ->
        SavingsRuleEditorSheet(
            editing = target.rule,
            presetAccountId = target.presetAccountId,
            accounts = uiState.accounts,
            accountBalances = uiState.accountBalances,
            accountCurrencies = uiState.accountCurrencies,
            existingRules = uiState.savingsRules,
            baseCurrency = uiState.baseCurrency,
            locale = locale,
            promoWarningDays = uiState.promoWarningDays,
            asOfDate = uiState.asOfDate,
            onDismiss = { ruleEditor = null },
            onSave = { input ->
                ruleEditor = null
                onSaveSavingsRule(target.rule?.id, input)
            }
        )
    }

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = colors.bgSurface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.cap_delete_confirm_title)) },
            text = { Text(stringResource(R.string.cap_delete_rule_body, item.account.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSavingsRule(item.rule.id)
                        deletingItem = null
                    }
                ) {
                    Text(stringResource(R.string.cap_delete), color = colors.moneyExpense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text(stringResource(R.string.cap_cancel), color = colors.textSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavingsRuleCard(
    item: SavingsPortfolioItem,
    currency: String,
    locale: AppLocale,
    isBusy: Boolean,
    onRecordInterest: () -> Unit,
    onAccrueNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    val rule = item.rule
    val radar = item.forecast.radar
    var menuOpen by remember { mutableStateOf(false) }
    val (badgeBg, badgeFg) = radarToneColors(radar.status)
    val statusLabel =
        when (radar.status) {
            PromoRadarStatus.ACTIVE -> stringResource(R.string.cap_savings_status_active)
            PromoRadarStatus.EXPIRING_SOON -> stringResource(R.string.cap_savings_status_soon)
            PromoRadarStatus.EXPIRED -> stringResource(R.string.cap_savings_status_expired)
            PromoRadarStatus.BASE -> stringResource(R.string.cap_savings_status_base)
        }

    FrostedGlassCard(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onEdit),
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = item.account.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StrataBadge(text = statusLabel, containerColor = badgeBg, contentColor = badgeFg)
                        radar.daysLeft?.takeIf { it > 0 }?.let { days ->
                            StrataBadge(
                                text = pluralStringResource(R.plurals.cap_days_left, days, days),
                                containerColor = colors.bgElevated,
                                contentColor = colors.textSecondary
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = CapitalLogic.formatRatePercentBadge(radar.effectiveRate, locale),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                    AmountText(
                        text = MoneyFormatter.formatMinor(item.balanceMinor, currency, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text =
                    stringResource(
                        R.string.cap_savings_rates_line,
                        CapitalLogic.formatRatePercentBadge(rule.baseRate, locale),
                        CapitalLogic.formatRatePercentBadge(rule.promoRate, locale)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                rule.promoEndDate?.takeIf { it.isNotBlank() }?.let { endDate ->
                    Text(
                        text = stringResource(R.string.cap_savings_promo_until, endDate),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Text(
                    text =
                    stringResource(
                        if (rule.accrualType == SavingsAccrualType.MIN_BALANCE) {
                            R.string.cap_savings_accrual_min
                        } else {
                            R.string.cap_savings_accrual_daily
                        }
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }

            if (rule.autoAccrual) {
                val modeLabel =
                    stringResource(
                        if (rule.autoAccrualMode == SavingsAutoAccrualMode.CONFIRMED) {
                            R.string.cap_savings_auto_mode_confirmed
                        } else {
                            R.string.cap_savings_auto_mode_draft
                        }
                    )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoMode,
                        contentDescription = null,
                        tint = colors.accentBrand,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.cap_savings_auto_badge, rule.payoutDay, modeLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentBrand
                    )
                    rule.lastAccruedPeriod?.let { period ->
                        Text(
                            text = "· ${stringResource(R.string.cap_savings_last_accrued, period)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryMetricColumn(
                    label = stringResource(R.string.cap_savings_monthly_est),
                    value = MoneyFormatter.formatMinor(item.forecast.monthlyInterestMinor, currency, locale),
                    valueColor = colors.moneyIncome,
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricColumn(
                    label = stringResource(R.string.cap_savings_annual_est),
                    value = MoneyFormatter.formatMinor(item.forecast.annualInterestMinor, currency, locale),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onRecordInterest),
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accentBrand.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.accentBrand.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = colors.accentBrand,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.cap_savings_record_interest),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentBrand
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentBrand
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cap_more_actions),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = colors.bgSurface
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(R.string.cap_savings_accrue_now), color = colors.textPrimary)
                            },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = colors.accentBrand) },
                            onClick = {
                                menuOpen = false
                                onAccrueNow()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cap_edit), color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.textSecondary) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cap_delete), color = colors.moneyExpense) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.moneyExpense) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = StrataTheme.colors.textPrimary
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = StrataTheme.colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        AmountText(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = valueColor
        )
    }
}
