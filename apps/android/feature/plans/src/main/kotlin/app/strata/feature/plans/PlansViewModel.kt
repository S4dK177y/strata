package app.strata.feature.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.DebtDraftInput
import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.GoalDraftInput
import app.strata.core.data.PlansRepository
import app.strata.core.data.RecurringPaymentDraftInput
import app.strata.core.database.CachedProfileEntity
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.DebtsEngine
import app.strata.core.finance.DebtsLedgerSummary
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceGoalTransfer
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceRecurringPaymentMark
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.GoalsEngine
import app.strata.core.finance.GoalsPortfolioSummary
import app.strata.core.finance.RecurringEngine
import app.strata.core.finance.RecurringMonthSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PlansTab { SAVINGS, RECURRING, GOALS, DEBTS, FORECAST }

enum class DebtFilter { ALL, LENT, BORROWED }

data class PlansUiState(
    val userId: String = "",
    val baseCurrency: String = "RUB",
    val selectedTab: PlansTab = PlansTab.SAVINGS,
    val recurringYear: Int = LocalDate.now().year,
    val recurringMonth: Int = LocalDate.now().monthValue,
    val debtFilter: DebtFilter = DebtFilter.ALL,
    val showArchivedGoals: Boolean = false,
    val showClosedDebts: Boolean = false,
    val asOfDate: String = LocalDate.now().toString(),
    val accounts: List<FinanceAccount> = emptyList(),
    val accountCurrencies: Map<String, String> = emptyMap(),
    val balances: Map<String, Long> = emptyMap(),
    val categories: List<FinanceCategory> = emptyList(),
    val savingsRules: List<FinanceSavingsRule> = emptyList(),
    val recurringPayments: List<FinanceRecurringPayment> = emptyList(),
    val recurringMarks: List<FinanceRecurringPaymentMark> = emptyList(),
    val transactions: List<FinanceTransaction> = emptyList(),
    val transactionsById: Map<String, FinanceTransaction> = emptyMap(),
    val debtsById: Map<String, FinanceDebt> = emptyMap(),
    val recurringSummary: RecurringMonthSummary =
        RecurringMonthSummary("", emptyList(), 0, 0, 0, 0, 0, 0L, 0L, 0L),
    val goalsSummary: GoalsPortfolioSummary =
        GoalsPortfolioSummary(emptyList(), emptyList(), 0L, 0L, 0L, 0L, 0.0, 0, 0, 0, emptyMap()),
    val debtsSummary: DebtsLedgerSummary =
        DebtsLedgerSummary(emptyList(), 0L, 0L, 0L, 0, 0, 0, 0)
)

private data class PlansToggles(
    val selectedTab: PlansTab = PlansTab.SAVINGS,
    val recurringYear: Int = LocalDate.now().year,
    val recurringMonth: Int = LocalDate.now().monthValue,
    val debtFilter: DebtFilter = DebtFilter.ALL,
    val showArchivedGoals: Boolean = false,
    val showClosedDebts: Boolean = false
)

private data class PlansRawA(
    val profile: CachedProfileEntity?,
    val accounts: List<FinanceAccount>,
    val accountCurrencies: Map<String, String>,
    val categories: List<FinanceCategory>,
    val savingsRules: List<FinanceSavingsRule>
)

private data class PlansRawB(
    val recurringPayments: List<FinanceRecurringPayment>,
    val recurringMarks: List<FinanceRecurringPaymentMark>,
    val goals: List<FinanceGoal>,
    val goalTransfers: List<FinanceGoalTransfer>,
    val debts: List<FinanceDebt>,
    val transactions: List<FinanceTransaction>
)

@HiltViewModel
class PlansViewModel
@Inject
constructor(
    private val financeRepository: FinanceLocalRepository,
    private val capitalPlansRepository: PlansRepository
) : ViewModel() {
    private val toggles = MutableStateFlow(PlansToggles())

    private val rawA =
        combine(
            financeRepository.cachedProfile,
            financeRepository.accounts,
            financeRepository.accountCurrencies,
            financeRepository.categories,
            financeRepository.savingsRules
        ) { profile, accs, currencies, cats, rules ->
            PlansRawA(profile, accs, currencies, cats, rules)
        }

    private val rawBPart1 =
        combine(
            financeRepository.recurringPayments,
            financeRepository.recurringPaymentMarks,
            financeRepository.goals
        ) { recs, marks, goals -> Triple(recs, marks, goals) }

    private val rawBPart2 =
        combine(
            financeRepository.goalTransfers,
            financeRepository.debts,
            financeRepository.transactions
        ) { gts, debts, txs -> Triple(gts, debts, txs) }

    private val rawB =
        combine(rawBPart1, rawBPart2) { p1, p2 ->
            PlansRawB(p1.first, p1.second, p1.third, p2.first, p2.second, p2.third)
        }

    val uiState: StateFlow<PlansUiState> =
        combine(rawA, rawB, toggles) { a, b, t ->
            buildState(a, b, t)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PlansUiState()
        )

    fun selectTab(tab: PlansTab) {
        toggles.value = toggles.value.copy(selectedTab = tab)
    }

    fun shiftRecurringMonth(delta: Int) {
        val next = YearMonth.of(toggles.value.recurringYear, toggles.value.recurringMonth).plusMonths(delta.toLong())
        toggles.value = toggles.value.copy(recurringYear = next.year, recurringMonth = next.monthValue)
    }

    fun selectDebtFilter(filter: DebtFilter) {
        toggles.value = toggles.value.copy(debtFilter = filter)
    }

    fun toggleShowArchivedGoals() {
        toggles.value = toggles.value.copy(showArchivedGoals = !toggles.value.showArchivedGoals)
    }

    fun toggleShowClosedDebts() {
        toggles.value = toggles.value.copy(showClosedDebts = !toggles.value.showClosedDebts)
    }

    fun saveRecurringPayment(paymentId: String?, input: RecurringPaymentDraftInput, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            capitalPlansRepository.saveRecurringPaymentOffline(userId, paymentId, input)
            onDone()
        }
    }

    fun toggleRecurringActive(paymentId: String) {
        viewModelScope.launch { capitalPlansRepository.toggleRecurringActiveOffline(paymentId) }
    }

    fun deleteRecurringPayment(paymentId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.softDeleteRecurringPaymentOffline(paymentId)) onDone()
        }
    }

    fun markRecurringPaid(paymentId: String, periodKey: String, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            capitalPlansRepository.markRecurringPaidOffline(userId, paymentId, periodKey)
            onDone()
        }
    }

    fun unmarkRecurringPaid(paymentId: String, periodKey: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.unmarkRecurringPaidOffline(paymentId, periodKey)) onDone()
        }
    }

    fun saveGoal(goalId: String?, input: GoalDraftInput, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            capitalPlansRepository.saveGoalOffline(userId, goalId, input)
            onDone()
        }
    }

    fun toggleGoalArchive(goalId: String) {
        viewModelScope.launch { capitalPlansRepository.toggleGoalArchiveOffline(goalId) }
    }

    fun deleteGoal(goalId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.softDeleteGoalOffline(goalId)) onDone()
        }
    }

    fun transferBetweenGoals(
        fromGoalId: String,
        toGoalId: String,
        amountMinor: Long,
        comment: String,
        onDone: () -> Unit
    ) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            val id =
                capitalPlansRepository.createGoalTransferOffline(
                    userId = userId,
                    fromGoalId = fromGoalId,
                    toGoalId = toGoalId,
                    amountMinor = amountMinor,
                    comment = comment
                )
            if (id != null) onDone()
        }
    }

    fun saveDebt(debtId: String?, input: DebtDraftInput, linkedAccountId: String?, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            capitalPlansRepository.saveDebtOffline(userId, debtId, input, linkedAccountId)
            onDone()
        }
    }

    fun closeDebtManually(debtId: String, repaidFromTransactionsMinor: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.closeDebtManuallyOffline(debtId, repaidFromTransactionsMinor)) onDone()
        }
    }

    fun reopenDebt(debtId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.reopenDebtOffline(debtId)) onDone()
        }
    }

    fun promoteToDebt(
        sourceTxId: String,
        direction: DebtDirection,
        counterparty: String,
        amountMinor: Long,
        openedAt: String,
        comment: String,
        onDone: () -> Unit
    ) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            val id =
                capitalPlansRepository.promoteTransactionToDebtOffline(
                    userId = userId,
                    sourceTransactionId = sourceTxId,
                    direction = direction,
                    counterparty = counterparty,
                    amountMinor = amountMinor,
                    openedAt = openedAt,
                    comment = comment
                )
            if (id != null) onDone()
        }
    }

    fun deleteDebt(debtId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.softDeleteDebtOffline(debtId)) onDone()
        }
    }

    private fun buildState(a: PlansRawA, b: PlansRawB, t: PlansToggles): PlansUiState {
        val asOfDate = LocalDate.now().toString()
        val balances = BalancesEngine.computeAllAccountBalances(a.accounts, b.transactions)
        val recurringSummary =
            RecurringEngine.evaluateRecurringPayments(
                payments = b.recurringPayments,
                marks = b.recurringMarks,
                transactions = b.transactions,
                year = t.recurringYear,
                month = t.recurringMonth,
                asOfDate = asOfDate
            )
        val goalsSummary =
            GoalsEngine.computeGoalsPortfolioSummary(
                goals = b.goals,
                accounts = a.accounts,
                savingsRules = a.savingsRules,
                balances = balances,
                transactions = b.transactions,
                goalTransfers = b.goalTransfers,
                asOfDate = asOfDate
            )
        val debtsSummary = DebtsEngine.computeDebtsLedger(b.debts, b.transactions, asOfDate = asOfDate)

        return PlansUiState(
            userId = a.profile?.id.orEmpty(),
            baseCurrency = a.profile?.baseCurrency ?: "RUB",
            selectedTab = t.selectedTab,
            recurringYear = t.recurringYear,
            recurringMonth = t.recurringMonth,
            debtFilter = t.debtFilter,
            showArchivedGoals = t.showArchivedGoals,
            showClosedDebts = t.showClosedDebts,
            asOfDate = asOfDate,
            accounts = a.accounts,
            accountCurrencies = a.accountCurrencies,
            balances = balances,
            categories = a.categories,
            savingsRules = a.savingsRules,
            recurringPayments = b.recurringPayments,
            recurringMarks = b.recurringMarks,
            transactions = b.transactions,
            transactionsById = b.transactions.associateBy { it.id },
            debtsById = b.debts.associateBy { it.id },
            recurringSummary = recurringSummary,
            goalsSummary = goalsSummary,
            debtsSummary = debtsSummary
        )
    }
}
