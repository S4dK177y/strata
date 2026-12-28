package app.strata.feature.plans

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataProgressBar
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.EvaluatedRecurringPayment
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.RecurringCadence
import app.strata.core.finance.RecurringItemStatus
import app.strata.core.finance.RecurringPaidVia
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import kotlin.math.abs

@Composable
internal fun RecurringSection(
    uiState: PlansUiState,
    locale: AppLocale,
    onShiftMonth: (Int) -> Unit,
    onAdd: () -> Unit,
    onEdit: (FinanceRecurringPayment) -> Unit,
    onToggleActive: (String) -> Unit,
    onMarkPaid: (String, String) -> Unit,
    onUnmarkPaid: (String, String) -> Unit,
    onDelete: (FinanceRecurringPayment) -> Unit,
    onOpenQuickAdd: (QuickAddPreset) -> Unit,
    onEditTransaction: (FinanceTransaction) -> Unit
) {
    val colors = StrataTheme.colors
    val summary = uiState.recurringSummary
    val accountNames = remember(uiState.accounts) { uiState.accounts.associate { it.id to it.name } }
    val categoryNames = remember(uiState.categories) { uiState.categories.associate { it.id to it.name } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onShiftMonth(-1) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.ChevronLeft, null, tint = colors.textPrimary)
                        }
                        Text(
                            text = PlansLogic.formatPeriodTitle(uiState.recurringYear, uiState.recurringMonth, locale),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        IconButton(onClick = { onShiftMonth(1) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.ChevronRight, null, tint = colors.textPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.rec_monthly_total),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            AmountText(
                                text =
                                MoneyFormatter.formatMinor(
                                    summary.totalMonthlyEquivalentMinor,
                                    uiState.baseCurrency,
                                    locale
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.rec_safe_reserve),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            AmountText(
                                text =
                                MoneyFormatter.formatMinor(
                                    summary.unpaidActiveRecurringMinor,
                                    uiState.baseCurrency,
                                    locale
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color =
                                if (summary.unpaidActiveRecurringMinor > 0L) {
                                    colors.radarWarn
                                } else {
                                    colors.moneyIncome
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.rec_paid_count, summary.paidCount, summary.activeCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        PlansActionPill(
                            icon = Icons.Rounded.Add,
                            label = stringResource(R.string.rec_add),
                            primary = true,
                            onClick = onAdd
                        )
                    }
                }
            }
        }

        if (summary.items.isEmpty()) {
            item {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.rec_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(summary.items, key = { it.payment.id }) { item ->
                val matchedTx = item.matchedTransactionId?.let { uiState.transactionsById[it] }
                val currency = item.payment.accountId?.let { uiState.accountCurrencies[it] } ?: uiState.baseCurrency
                RecurringCard(
                    item = item,
                    currency = currency,
                    accountName = item.payment.accountId?.let { accountNames[it] },
                    categoryName = item.payment.categoryId?.let { categoryNames[it] },
                    matchedTx = matchedTx,
                    locale = locale,
                    onEdit = { onEdit(item.payment) },
                    onToggleActive = { onToggleActive(item.payment.id) },
                    onMarkPaid = { onMarkPaid(item.payment.id, item.periodKey) },
                    onUnmarkPaid = { onUnmarkPaid(item.payment.id, item.periodKey) },
                    onPay = { onOpenQuickAdd(PlansLogic.buildRecurringPayPreset(item)) },
                    onViewTx = { matchedTx?.let(onEditTransaction) },
                    onDelete = { onDelete(item.payment) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringCard(
    item: EvaluatedRecurringPayment,
    currency: String,
    accountName: String?,
    categoryName: String?,
    matchedTx: FinanceTransaction?,
    locale: AppLocale,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onMarkPaid: () -> Unit,
    onUnmarkPaid: () -> Unit,
    onPay: () -> Unit,
    onViewTx: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val (badgeBg, badgeFg, badgeLabel) =
        when (item.status) {
            RecurringItemStatus.OVERDUE ->
                Triple(
                    colors.radarExpired.copy(alpha = 0.16f),
                    colors.radarExpired,
                    stringResource(R.string.rec_overdue_badge)
                )
            RecurringItemStatus.DUE_SOON ->
                Triple(
                    colors.radarWarn.copy(alpha = 0.18f),
                    colors.radarWarn,
                    stringResource(R.string.rec_due_soon_badge)
                )
            RecurringItemStatus.UPCOMING ->
                Triple(colors.bgElevated, colors.textSecondary, stringResource(R.string.rec_upcoming_badge))
            RecurringItemStatus.PAID ->
                Triple(colors.radarOk.copy(alpha = 0.16f), colors.radarOk, stringResource(R.string.rec_paid_badge))
            RecurringItemStatus.PAUSED ->
                Triple(colors.bgElevated, colors.textMuted, stringResource(R.string.rec_paused_badge))
        }

    val metaLine =
        buildList {
            add(stringResource(cadenceLabelRes(item.payment.cadence)))
            add(stringResource(R.string.rec_due_date, item.dueDate))
            categoryName?.let { add(it) }
            accountName?.let { add(it) }
        }.joinToString(" · ")

    FrostedGlassCard(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onEdit),
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.payment.name,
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
                        StrataBadge(text = badgeLabel, containerColor = badgeBg, contentColor = badgeFg)
                        if (!item.isPaid && item.payment.isActive) {
                            val daysText =
                                if (item.daysUntilDue < 0) {
                                    val absDays = abs(item.daysUntilDue)
                                    pluralStringResource(R.plurals.plans_days_overdue, absDays, absDays)
                                } else {
                                    pluralStringResource(
                                        R.plurals.plans_days_left,
                                        item.daysUntilDue,
                                        item.daysUntilDue
                                    )
                                }
                            StrataBadge(
                                text = daysText,
                                containerColor = colors.bgElevated,
                                contentColor = if (item.daysUntilDue < 0) colors.radarExpired else colors.textSecondary
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    AmountText(
                        text = MoneyFormatter.formatMinor(item.targetAmountMinor, currency, locale),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.plans_more),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = colors.bgSurface
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.plans_edit), color = colors.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.textSecondary) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (item.payment.isActive) R.string.rec_pause else R.string.rec_resume
                                        ),
                                        color = colors.textPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (item.payment.isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        null,
                                        tint = colors.textSecondary
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onToggleActive()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.plans_delete), color = colors.moneyExpense) },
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

            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            item.payment.matchKeyword?.takeIf { it.isNotBlank() }?.let { kw ->
                Text(
                    text = stringResource(R.string.rec_keyword_prefix, kw),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }

            if (item.isPartial) {
                val paidMinor = item.paidAmountMinor ?: 0L
                val ratio = (paidMinor.toDouble() / maxOf(1L, item.targetAmountMinor).toDouble()).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AmountText(
                        text =
                        stringResource(
                            R.string.rec_partial_line,
                            MoneyFormatter.formatMinor(paidMinor, currency, locale),
                            MoneyFormatter.formatMinor(item.targetAmountMinor, currency, locale),
                            MoneyFormatter.formatMinor(item.remainingAmountMinor, currency, locale)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.radarWarn
                    )
                    StrataProgressBar(progress = ratio, color = colors.radarWarn, height = 6.dp)
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (!item.isPaid) {
                    PlansActionPill(
                        icon = Icons.Rounded.CreditCard,
                        label = stringResource(if (item.isPartial) R.string.rec_pay_remaining else R.string.rec_pay),
                        primary = true,
                        onClick = onPay
                    )
                    PlansActionPill(
                        icon = Icons.Rounded.Check,
                        label = stringResource(R.string.rec_mark_paid),
                        primary = false,
                        onClick = onMarkPaid
                    )
                } else if (item.paidVia == RecurringPaidVia.MARK) {
                    PlansActionPill(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        label = stringResource(R.string.rec_unmark),
                        primary = false,
                        onClick = onUnmarkPaid
                    )
                }
                if (matchedTx != null) {
                    TextButton(onClick = onViewTx) {
                        Text(stringResource(R.string.rec_view_tx), color = colors.accentBrand)
                    }
                }
            }
        }
    }
}

internal fun cadenceLabelRes(cadence: RecurringCadence): Int = when (cadence) {
    RecurringCadence.WEEKLY -> R.string.rec_cadence_weekly
    RecurringCadence.MONTHLY -> R.string.rec_cadence_monthly
    RecurringCadence.QUARTERLY -> R.string.rec_cadence_quarterly
    RecurringCadence.YEARLY -> R.string.rec_cadence_yearly
}
