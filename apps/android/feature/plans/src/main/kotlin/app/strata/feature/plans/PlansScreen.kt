package app.strata.feature.plans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.data.DebtDraftInput
import app.strata.core.data.GoalDraftInput
import app.strata.core.data.RecurringPaymentDraftInput
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceTransaction
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset

private sealed interface PlansDeleteTarget {
    data class Recurring(val payment: FinanceRecurringPayment) : PlansDeleteTarget

    data class Goal(val goal: FinanceGoal) : PlansDeleteTarget

    data class Debt(val debt: FinanceDebt) : PlansDeleteTarget
}

@Composable
fun PlansScreen(
    uiState: PlansUiState,
    locale: AppLocale,
    savingsTabContent: @Composable () -> Unit,
    onSelectTab: (PlansTab) -> Unit,
    onShiftRecurringMonth: (Int) -> Unit,
    onSelectDebtFilter: (DebtFilter) -> Unit,
    onToggleShowArchivedGoals: () -> Unit,
    onToggleShowClosedDebts: () -> Unit,
    onSaveRecurring: (String?, RecurringPaymentDraftInput) -> Unit,
    onToggleRecurringActive: (String) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    onMarkRecurringPaid: (String, String) -> Unit,
    onUnmarkRecurringPaid: (String, String) -> Unit,
    onSaveGoal: (String?, GoalDraftInput) -> Unit,
    onToggleGoalArchive: (String) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onTransferBetweenGoals: (String, String, Long, String) -> Unit,
    onSaveDebt: (String?, DebtDraftInput, String?) -> Unit,
    onCloseDebtManually: (String, Long) -> Unit,
    onReopenDebt: (String) -> Unit,
    onPromoteToDebt: (String, DebtDirection, String, Long, String, String) -> Unit,
    onDeleteDebt: (String) -> Unit,
    onOpenQuickAdd: (QuickAddPreset) -> Unit,
    onEditTransaction: (FinanceTransaction) -> Unit,
    exchangeRates: ExchangeRatesConfig? = null
) {
    val colors = StrataTheme.colors
    var recurringEditor by remember { mutableStateOf<Pair<Boolean, FinanceRecurringPayment?>?>(null) }
    var goalEditor by remember { mutableStateOf<Pair<Boolean, FinanceGoal?>?>(null) }
    var transferFromGoalId by remember { mutableStateOf<String?>(null) }
    var showTransferSheet by remember { mutableStateOf(false) }
    var debtEditor by remember { mutableStateOf<Pair<Boolean, FinanceDebt?>?>(null) }
    var deleteTarget by remember { mutableStateOf<PlansDeleteTarget?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PlansTabPill(
                label = stringResource(R.string.plans_tab_savings),
                selected = uiState.selectedTab == PlansTab.SAVINGS,
                onClick = { onSelectTab(PlansTab.SAVINGS) }
            )
            PlansTabPill(
                label = stringResource(R.string.plans_tab_recurring),
                selected = uiState.selectedTab == PlansTab.RECURRING,
                onClick = { onSelectTab(PlansTab.RECURRING) }
            )
            PlansTabPill(
                label = stringResource(R.string.plans_tab_goals),
                selected = uiState.selectedTab == PlansTab.GOALS,
                onClick = { onSelectTab(PlansTab.GOALS) }
            )
            PlansTabPill(
                label = stringResource(R.string.plans_tab_debts),
                selected = uiState.selectedTab == PlansTab.DEBTS,
                onClick = { onSelectTab(PlansTab.DEBTS) }
            )
            PlansTabPill(
                label = stringResource(R.string.plans_tab_forecast),
                selected = uiState.selectedTab == PlansTab.FORECAST,
                onClick = { onSelectTab(PlansTab.FORECAST) }
            )
        }

        when (uiState.selectedTab) {
            PlansTab.SAVINGS -> savingsTabContent()
            PlansTab.RECURRING ->
                RecurringSection(
                    uiState = uiState,
                    locale = locale,
                    onShiftMonth = onShiftRecurringMonth,
                    onAdd = { recurringEditor = true to null },
                    onEdit = { recurringEditor = true to it },
                    onToggleActive = onToggleRecurringActive,
                    onMarkPaid = onMarkRecurringPaid,
                    onUnmarkPaid = onUnmarkRecurringPaid,
                    onDelete = { deleteTarget = PlansDeleteTarget.Recurring(it) },
                    onOpenQuickAdd = onOpenQuickAdd,
                    onEditTransaction = onEditTransaction
                )

            PlansTab.GOALS ->
                GoalsSection(
                    uiState = uiState,
                    locale = locale,
                    onAdd = { goalEditor = true to null },
                    onEdit = { goalEditor = true to it },
                    onOpenTransfer = { fromId ->
                        transferFromGoalId = fromId
                        showTransferSheet = true
                    },
                    onToggleArchive = onToggleGoalArchive,
                    onToggleShowArchived = onToggleShowArchivedGoals,
                    onDelete = { deleteTarget = PlansDeleteTarget.Goal(it) },
                    onOpenQuickAdd = onOpenQuickAdd
                )

            PlansTab.DEBTS ->
                DebtsSection(
                    uiState = uiState,
                    locale = locale,
                    onSelectFilter = onSelectDebtFilter,
                    onToggleShowClosed = onToggleShowClosedDebts,
                    onAdd = { debtEditor = true to null },
                    onEdit = { debtEditor = true to it },
                    onCloseManually = onCloseDebtManually,
                    onReopen = onReopenDebt,
                    onPromoteToDebt = onPromoteToDebt,
                    onDelete = { deleteTarget = PlansDeleteTarget.Debt(it) },
                    onOpenQuickAdd = onOpenQuickAdd,
                    onEditTransaction = onEditTransaction
                )

            PlansTab.FORECAST ->
                CashflowForecastSection(
                    uiState = uiState,
                    locale = locale,
                    exchangeRates = exchangeRates
                )
        }
    }

    recurringEditor?.let { (_, editing) ->
        RecurringEditorSheet(
            editing = editing,
            accounts = uiState.accounts,
            categories = uiState.categories,
            onDismiss = { recurringEditor = null },
            onSave = { input ->
                recurringEditor = null
                onSaveRecurring(editing?.id, input)
            }
        )
    }

    goalEditor?.let { (_, editing) ->
        GoalEditorSheet(
            editing = editing,
            accounts = uiState.accounts,
            savingsRules = uiState.savingsRules,
            baseCurrency = uiState.baseCurrency,
            locale = locale,
            asOfDate = uiState.asOfDate,
            onDismiss = { goalEditor = null },
            onSave = { input ->
                goalEditor = null
                onSaveGoal(editing?.id, input)
            }
        )
    }

    if (showTransferSheet) {
        GoalTransferSheet(
            goals = uiState.goalsSummary.activeItems,
            presetFromGoalId = transferFromGoalId,
            baseCurrency = uiState.baseCurrency,
            locale = locale,
            onDismiss = { showTransferSheet = false },
            onTransfer = { fromId, toId, amountMinor, comment ->
                showTransferSheet = false
                onTransferBetweenGoals(fromId, toId, amountMinor, comment)
            }
        )
    }

    debtEditor?.let { (_, editing) ->
        DebtEditorSheet(
            editing = editing,
            accounts = uiState.accounts,
            asOfDate = uiState.asOfDate,
            onDismiss = { debtEditor = null },
            onSave = { input, linkedAccId ->
                debtEditor = null
                onSaveDebt(editing?.id, input, linkedAccId)
            }
        )
    }

    deleteTarget?.let { target ->
        val titleName =
            when (target) {
                is PlansDeleteTarget.Recurring -> target.payment.name
                is PlansDeleteTarget.Goal -> target.goal.name
                is PlansDeleteTarget.Debt -> target.debt.counterparty
            }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = colors.bgSurface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.plans_delete_title)) },
            text = { Text(stringResource(R.string.plans_delete_body, titleName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (target) {
                            is PlansDeleteTarget.Recurring -> onDeleteRecurring(target.payment.id)
                            is PlansDeleteTarget.Goal -> onDeleteGoal(target.goal.id)
                            is PlansDeleteTarget.Debt -> onDeleteDebt(target.debt.id)
                        }
                        deleteTarget = null
                    }
                ) {
                    Text(stringResource(R.string.plans_delete), color = colors.moneyExpense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.plans_cancel), color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun PlansTabPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = StrataTheme.colors
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentBrand else colors.bgElevated,
        border = BorderStroke(1.dp, if (selected) colors.accentBrand else colors.borderSubtle)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.textOnAccent else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun PlansActionPill(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (primary) colors.accentBrand else colors.bgElevated,
        border = BorderStroke(1.dp, if (primary) colors.accentBrand else colors.borderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) colors.textOnAccent else colors.textPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (primary) colors.textOnAccent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
