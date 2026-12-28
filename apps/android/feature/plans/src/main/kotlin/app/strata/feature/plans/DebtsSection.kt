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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.MoreVert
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
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.DebtLedgerRow
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceTransaction
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import kotlin.math.abs

@Composable
internal fun DebtsSection(
    uiState: PlansUiState,
    locale: AppLocale,
    onSelectFilter: (DebtFilter) -> Unit,
    onToggleShowClosed: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (FinanceDebt) -> Unit,
    onCloseManually: (String, Long) -> Unit,
    onReopen: (String) -> Unit,
    onPromoteToDebt: (String, DebtDirection, String, Long, String, String) -> Unit,
    onDelete: (FinanceDebt) -> Unit,
    onOpenQuickAdd: (QuickAddPreset) -> Unit,
    onEditTransaction: (FinanceTransaction) -> Unit
) {
    val colors = StrataTheme.colors
    val summary = uiState.debtsSummary
    val unnamed = stringResource(R.string.debt_unnamed)

    val filtered =
        remember(summary.rows, uiState.debtFilter) {
            when (uiState.debtFilter) {
                DebtFilter.ALL -> summary.rows
                DebtFilter.LENT -> summary.rows.filter { it.direction == DebtDirection.LENT }
                DebtFilter.BORROWED -> summary.rows.filter { it.direction == DebtDirection.BORROWED }
            }
        }
    val openRows = remember(filtered) { filtered.filter { it.status == "open" } }
    val closedRows = remember(filtered) { filtered.filter { it.status == "closed" } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.debt_summary_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.debt_lent_total),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            AmountText(
                                text =
                                MoneyFormatter.formatMinor(
                                    summary.totalLentRemainingMinor,
                                    uiState.baseCurrency,
                                    locale
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.debtLent
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.debt_borrowed_total),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            AmountText(
                                text =
                                MoneyFormatter.formatMinor(
                                    summary.totalBorrowedRemainingMinor,
                                    uiState.baseCurrency,
                                    locale
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.debtBorrowed
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.debt_net_total),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            AmountText(
                                text =
                                MoneyFormatter.formatMinor(
                                    summary.netDebtBalanceMinor,
                                    uiState.baseCurrency,
                                    locale,
                                    showSign = true
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                        }
                        PlansActionPill(
                            icon = Icons.Rounded.Add,
                            label = stringResource(R.string.debt_add),
                            primary = true,
                            onClick = onAdd
                        )
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.debt_filter_all),
                    selected = uiState.debtFilter == DebtFilter.ALL,
                    onClick = { onSelectFilter(DebtFilter.ALL) },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.debt_filter_lent),
                    selected = uiState.debtFilter == DebtFilter.LENT,
                    onClick = { onSelectFilter(DebtFilter.LENT) },
                    modifier = Modifier.weight(1.2f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.debt_filter_borrowed),
                    selected = uiState.debtFilter == DebtFilter.BORROWED,
                    onClick = { onSelectFilter(DebtFilter.BORROWED) },
                    modifier = Modifier.weight(1.1f)
                )
            }
        }

        if (openRows.isEmpty()) {
            item {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.debt_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(openRows, key = { it.debtId }) { row ->
                val apiDebt = uiState.debtsById[row.debtId]
                val lastTx = row.repaymentTransactionIds.lastOrNull()?.let { uiState.transactionsById[it] }
                DebtCard(
                    row = row,
                    apiDebt = apiDebt,
                    lastTx = lastTx,
                    currency = uiState.baseCurrency,
                    locale = locale,
                    onEdit = { apiDebt?.let(onEdit) },
                    onRecordRepayment = { onOpenQuickAdd(PlansLogic.buildDebtRepaymentPreset(row)) },
                    onViewLastTx = { lastTx?.let(onEditTransaction) },
                    onCloseManually = { apiDebt?.let { onCloseManually(it.id, row.repaidFromTransactionsMinor) } },
                    onReopen = { apiDebt?.let { onReopen(it.id) } },
                    onPromote = {
                        row.sourceTransactionId?.let { txId ->
                            onPromoteToDebt(
                                txId,
                                row.direction,
                                row.counterparty.ifBlank { unnamed },
                                row.amountMinor,
                                row.openedAt,
                                row.comment
                            )
                        }
                    },
                    onDelete = { apiDebt?.let(onDelete) }
                )
            }
        }

        if (closedRows.isNotEmpty()) {
            item {
                Row(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleShowClosed)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.debt_closed_header, closedRows.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                    Icon(
                        imageVector =
                        if (uiState.showClosedDebts) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                }
            }
            if (uiState.showClosedDebts) {
                items(closedRows, key = { "closed_${it.debtId}" }) { row ->
                    val apiDebt = uiState.debtsById[row.debtId]
                    val lastTx = row.repaymentTransactionIds.lastOrNull()?.let { uiState.transactionsById[it] }
                    DebtCard(
                        row = row,
                        apiDebt = apiDebt,
                        lastTx = lastTx,
                        currency = uiState.baseCurrency,
                        locale = locale,
                        onEdit = { apiDebt?.let(onEdit) },
                        onRecordRepayment = {},
                        onViewLastTx = { lastTx?.let(onEditTransaction) },
                        onCloseManually = {},
                        onReopen = { apiDebt?.let { onReopen(it.id) } },
                        onPromote = {},
                        onDelete = { apiDebt?.let(onDelete) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebtCard(
    row: DebtLedgerRow,
    apiDebt: FinanceDebt?,
    lastTx: FinanceTransaction?,
    currency: String,
    locale: AppLocale,
    onEdit: () -> Unit,
    onRecordRepayment: () -> Unit,
    onViewLastTx: () -> Unit,
    onCloseManually: () -> Unit,
    onReopen: () -> Unit,
    onPromote: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val isLent = row.direction == DebtDirection.LENT
    val dirColor = if (isLent) colors.debtLent else colors.debtBorrowed
    val dirLabel = stringResource(if (isLent) R.string.debt_filter_lent else R.string.debt_filter_borrowed)
    val displayCounterparty = row.counterparty.ifBlank { stringResource(R.string.debt_unnamed) }
    val showComment =
        row.comment.isNotBlank() && row.comment.trim().lowercase() != displayCounterparty.trim().lowercase()

    FrostedGlassCard(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = apiDebt != null) { onEdit() },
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
                        text = displayCounterparty,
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
                        StrataBadge(
                            text = dirLabel,
                            containerColor = dirColor.copy(alpha = 0.16f),
                            contentColor = dirColor
                        )
                        if (row.isFromTransaction) {
                            StrataBadge(
                                text = stringResource(R.string.debt_from_tx_badge),
                                containerColor = colors.radarWarn.copy(alpha = 0.18f),
                                contentColor = colors.radarWarn
                            )
                        }
                        if (row.isOverdue) {
                            val absDays = abs(row.daysUntilDue ?: 0)
                            StrataBadge(
                                text = pluralStringResource(R.plurals.plans_days_overdue, absDays, absDays),
                                containerColor = colors.radarExpired.copy(alpha = 0.16f),
                                contentColor = colors.radarExpired
                            )
                        } else if (row.status == "open" && row.daysUntilDue != null) {
                            val d = row.daysUntilDue!!
                            StrataBadge(
                                text = pluralStringResource(R.plurals.plans_days_left, d, d),
                                containerColor = colors.bgElevated,
                                contentColor = colors.textSecondary
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    AmountText(
                        text = MoneyFormatter.formatMinor(row.remainingMinor, currency, locale),
                        style = MaterialTheme.typography.bodyLarge,
                        color = dirColor
                    )
                    if (apiDebt != null) {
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
                                if (row.status == "open") {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.debt_close_manual), color = colors.textPrimary)
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.CheckCircleOutline, null, tint = colors.radarOk)
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onCloseManually()
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.debt_reopen), color = colors.textPrimary)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Undo,
                                                null,
                                                tint = colors.textSecondary
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onReopen()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.plans_delete), color = colors.moneyExpense) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.DeleteOutline, null, tint = colors.moneyExpense)
                                    },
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

            StrataProgressBar(
                progress = row.progress.toFloat(),
                color = if (row.status == "closed") colors.radarOk else dirColor,
                height = 6.dp
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.debt_opened_line, row.openedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                row.dueDate?.let { due ->
                    Text(
                        text = stringResource(R.string.debt_due_line, due),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (row.isOverdue) colors.radarExpired else colors.textMuted
                    )
                }
                if (row.repaidFromTransactionsMinor > 0L) {
                    Text(
                        text =
                        stringResource(
                            R.string.debt_repaid_hint,
                            MoneyFormatter.formatMinor(row.repaidFromTransactionsMinor, currency, locale)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                if (row.manualRepaidMinor > 0L) {
                    Text(
                        text =
                        stringResource(
                            R.string.debt_manual_hint,
                            MoneyFormatter.formatMinor(row.manualRepaidMinor, currency, locale)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            if (showComment) {
                Text(
                    text = row.comment,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (row.status == "open") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    PlansActionPill(
                        icon = Icons.Rounded.Handshake,
                        label = stringResource(R.string.debt_record_repay),
                        primary = true,
                        onClick = onRecordRepayment
                    )
                    if (row.isFromTransaction) {
                        PlansActionPill(
                            icon = Icons.Rounded.Add,
                            label = stringResource(R.string.debt_promote),
                            primary = false,
                            onClick = onPromote
                        )
                    } else if (lastTx != null) {
                        TextButton(onClick = onViewLastTx) {
                            Text(stringResource(R.string.debt_view_last), color = colors.accentBrand)
                        }
                    }
                }
            }
        }
    }
}
