package app.strata.feature.operations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.BulkUndoSnapshot
import app.strata.core.data.BulkUpdateSpec
import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.TransactionDraftInput
import app.strata.core.data.toExchangeRatesConfig
import app.strata.core.database.TransactionEntity
import app.strata.core.finance.AccountSelection
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OperationsUiState(
    val filterState: OperationsFilterState = OperationsFilterState(),
    val accounts: List<FinanceAccount> = emptyList(),
    val accountBalances: Map<String, Long> = emptyMap(),
    val accountCurrencies: Map<String, String> = emptyMap(),
    val categories: List<FinanceCategory> = emptyList(),
    val categoryIcons: Map<String, String?> = emptyMap(),
    val goals: List<FinanceGoal> = emptyList(),
    val debts: List<FinanceDebt> = emptyList(),
    val transactions: List<FinanceTransaction> = emptyList(),
    val exchangeRates: ExchangeRatesConfig? = null,
    val selectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet()
)

private data class OpsDataPartA(
    val accounts: List<FinanceAccount>,
    val accountCurrencies: Map<String, String>,
    val categories: List<FinanceCategory>,
    val categoryIcons: Map<String, String?>
)

private data class OpsDataPartB(
    val goals: List<FinanceGoal>,
    val debts: List<FinanceDebt>,
    val transactions: List<FinanceTransaction>,
    val exchangeRates: ExchangeRatesConfig?
)

@HiltViewModel
class OperationsViewModel
@Inject
constructor(private val financeRepository: FinanceLocalRepository) : ViewModel() {
    private val filterState = MutableStateFlow(OperationsFilterState())
    private val selectionState = MutableStateFlow<Pair<Boolean, Set<String>>>(false to emptySet())
    private var lastDeletedSnapshot: TransactionEntity? = null
    private var lastBulkUndoSnapshot: BulkUndoSnapshot? = null

    private val dataPartA =
        combine(
            financeRepository.accounts,
            financeRepository.accountCurrencies,
            financeRepository.categories,
            financeRepository.categoryIcons
        ) { accs, curs, cats, icons ->
            OpsDataPartA(
                accounts = AccountSelection.sortAccountsForSelector(accs),
                accountCurrencies = curs,
                categories = cats,
                categoryIcons = icons
            )
        }

    private val dataPartB =
        combine(
            financeRepository.goals,
            financeRepository.debts,
            financeRepository.transactions,
            financeRepository.cachedProfile
        ) { goals, debts, txs, profile ->
            OpsDataPartB(
                goals = goals,
                debts = debts,
                transactions = txs,
                exchangeRates = profile?.toExchangeRatesConfig()
            )
        }

    val uiState: StateFlow<OperationsUiState> =
        combine(filterState, selectionState, dataPartA, dataPartB) { filter, selection, partA, partB ->
            val balances = BalancesEngine.computeAllAccountBalances(partA.accounts, partB.transactions)
            OperationsUiState(
                filterState = filter,
                accounts = partA.accounts,
                accountBalances = balances,
                accountCurrencies = partA.accountCurrencies,
                categories = partA.categories,
                categoryIcons = partA.categoryIcons,
                goals = partB.goals,
                debts = partB.debts,
                transactions = partB.transactions,
                exchangeRates = partB.exchangeRates,
                selectionMode = selection.first,
                selectedIds = selection.second
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = OperationsUiState()
        )

    fun setPeriodMode(mode: OperationsPeriodMode) {
        filterState.update { it.copy(periodMode = mode) }
    }

    fun shiftPeriod(delta: Int) {
        filterState.update { current ->
            when (current.periodMode) {
                OperationsPeriodMode.YEAR -> current.copy(periodYear = current.periodYear + delta)
                OperationsPeriodMode.MONTH,
                OperationsPeriodMode.ALL_TIME -> {
                    val ym = YearMonth.of(current.periodYear, current.periodMonth).plusMonths(delta.toLong())
                    current.copy(
                        periodMode = OperationsPeriodMode.MONTH,
                        periodYear = ym.year,
                        periodMonth = ym.monthValue
                    )
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        filterState.update { it.copy(searchQuery = query) }
    }

    fun setTypeFilter(type: TransactionType?) {
        filterState.update { it.copy(typeFilter = type) }
    }

    fun setAccountFilter(accountId: String?) {
        filterState.update { it.copy(accountIdFilter = accountId) }
    }

    fun setCategoryFilter(categoryId: String?) {
        filterState.update { it.copy(categoryIdFilter = categoryId) }
    }

    fun focusCategoryForPeriod(categoryId: String, isWholeYear: Boolean, year: Int, month: Int) {
        filterState.update {
            OperationsFilterState(
                periodMode = if (isWholeYear) OperationsPeriodMode.YEAR else OperationsPeriodMode.MONTH,
                periodYear = year,
                periodMonth = month.coerceIn(1, 12),
                searchQuery = "",
                typeFilter = null,
                accountIdFilter = null,
                categoryIdFilter = categoryId,
                statusFilter = null,
                filtersExpanded = false
            )
        }
    }

    fun setStatusFilter(status: TransactionStatus?) {
        filterState.update { it.copy(statusFilter = status) }
    }

    fun toggleDraftsFilter() {
        filterState.update { current ->
            if (current.statusFilter == TransactionStatus.DRAFT && current.typeFilter == null) {
                current.copy(statusFilter = null)
            } else {
                current.copy(typeFilter = null, statusFilter = TransactionStatus.DRAFT)
            }
        }
    }

    fun selectQuickChip(chip: QuickFilterChip) {
        filterState.update { current ->
            when (chip) {
                QuickFilterChip.ALL -> current.copy(typeFilter = null, statusFilter = null)
                QuickFilterChip.EXPENSE ->
                    current.copy(
                        statusFilter = null,
                        typeFilter =
                        if (current.typeFilter == TransactionType.EXPENSE) null else TransactionType.EXPENSE
                    )
                QuickFilterChip.INCOME ->
                    current.copy(
                        statusFilter = null,
                        typeFilter = if (current.typeFilter == TransactionType.INCOME) null else TransactionType.INCOME
                    )
                QuickFilterChip.TRANSFER ->
                    current.copy(
                        statusFilter = null,
                        typeFilter =
                        if (current.typeFilter == TransactionType.TRANSFER) null else TransactionType.TRANSFER
                    )
                QuickFilterChip.DRAFT ->
                    current.copy(
                        typeFilter = null,
                        statusFilter =
                        if (current.statusFilter == TransactionStatus.DRAFT) null else TransactionStatus.DRAFT
                    )
            }
        }
    }

    fun toggleFiltersExpanded() {
        filterState.update { it.copy(filtersExpanded = !it.filtersExpanded) }
    }

    fun resetFilters() {
        val now = YearMonth.now()
        filterState.value =
            OperationsFilterState(
                periodMode = OperationsPeriodMode.MONTH,
                periodYear = now.year,
                periodMonth = now.monthValue
            )
    }

    fun confirmDraft(tx: FinanceTransaction, onNeedEdit: (FinanceTransaction) -> Unit, onConfirmed: () -> Unit) {
        viewModelScope.launch {
            val ok = financeRepository.confirmDraftTransactionOffline(tx.id)
            if (ok) onConfirmed() else onNeedEdit(tx)
        }
    }

    fun softDelete(transactionId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val snapshot = financeRepository.softDeleteTransactionOffline(transactionId)
            if (snapshot != null) {
                lastDeletedSnapshot = snapshot
                onDeleted()
            }
        }
    }

    fun undoLastDelete(onRestored: () -> Unit) {
        val snapshot = lastDeletedSnapshot ?: return
        lastDeletedSnapshot = null
        viewModelScope.launch {
            financeRepository.restoreSoftDeletedTransactionOffline(snapshot)
            onRestored()
        }
    }

    fun saveTransaction(userId: String, editingId: String?, input: TransactionDraftInput, onSaved: () -> Unit) {
        viewModelScope.launch {
            if (editingId != null) {
                financeRepository.updateTransactionOffline(userId, editingId, input)
            } else {
                financeRepository.createTransactionFullOffline(userId, input)
            }
            onSaved()
        }
    }

    fun enterSelectionMode(initialId: String? = null) {
        selectionState.value = true to (initialId?.let { setOf(it) } ?: emptySet())
    }

    fun toggleSelection(txId: String) {
        selectionState.update { (_, ids) ->
            val next = if (txId in ids) ids - txId else ids + txId
            true to next
        }
    }

    fun toggleSelectAllVisible(visibleIds: List<String>) {
        selectionState.update { (_, ids) ->
            val next = if (visibleIds.isNotEmpty() && ids.containsAll(visibleIds)) emptySet() else visibleIds.toSet()
            true to next
        }
    }

    fun clearSelection() {
        selectionState.value = false to emptySet()
    }

    fun bulkUpdate(spec: BulkUpdateSpec, onDone: (Int) -> Unit) {
        val ids = selectionState.value.second
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch {
            val res = financeRepository.bulkUpdateTransactionsOffline(ids, spec)
            onDone(res.affectedCount)
        }
    }

    fun bulkDelete(onDone: (Int) -> Unit) {
        val ids = selectionState.value.second
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch {
            val res = financeRepository.bulkSoftDeleteTransactionsOffline(ids)
            lastBulkUndoSnapshot = res.undoSnapshot
            onDone(res.affectedCount)
        }
    }

    fun undoLastBulkDelete(onRestored: (Int) -> Unit) {
        val snap = lastBulkUndoSnapshot ?: return
        lastBulkUndoSnapshot = null
        viewModelScope.launch {
            financeRepository.restoreBulkSnapshotOffline(snap)
            onRestored(snap.transactions.size)
        }
    }
}
