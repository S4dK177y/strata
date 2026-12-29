package app.strata.feature.operations

import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.PeriodSummary
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class OperationsPeriodMode { MONTH, YEAR, ALL_TIME }

enum class QuickFilterChip { ALL, EXPENSE, INCOME, TRANSFER, DRAFT }

data class OperationsFilterState(
    val periodMode: OperationsPeriodMode = OperationsPeriodMode.MONTH,
    val periodYear: Int = LocalDate.now().year,
    val periodMonth: Int = LocalDate.now().monthValue,
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val accountIdFilter: String? = null,
    val categoryIdFilter: String? = null,
    val statusFilter: TransactionStatus? = null,
    val filtersExpanded: Boolean = false
)

data class DayTransactionGroup(val dateKey: String, val dayNetMinor: Long, val items: List<FinanceTransaction>)

data class OperationsLedgerProjection(
    val filteredTransactions: List<FinanceTransaction> = emptyList(),
    val totalInPeriodCount: Int = 0,
    val draftsCount: Int = 0,
    val periodSummary: PeriodSummary =
        PeriodSummary(
            activeIncomeMinor = 0L,
            passiveIncomeMinor = 0L,
            totalIncomeMinor = 0L,
            grossExpenseMinor = 0L,
            compensationMinor = 0L,
            netExpenseMinor = 0L,
            netBalanceMinor = 0L,
            savingsRate = 0.0,
            transactionCount = 0
        ),
    val hasCashflowData: Boolean = false,
    val incomePct: Int = 0,
    val expensePct: Int = 0,
    val dayGroups: List<DayTransactionGroup> = emptyList(),
    val activeAdvancedCount: Int = 0,
    val hasActiveFilters: Boolean = false,
    val missingCurrencies: List<String> = emptyList()
)

object OperationsFilterEngine {
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

    fun localDateKey(occurredAt: String, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val instant = runCatching { Instant.parse(occurredAt) }.getOrNull()
        return instant?.atZone(zoneId)?.toLocalDate()?.toString() ?: occurredAt.take(10)
    }

    fun localTimeHm(occurredAt: String, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val instant = runCatching { Instant.parse(occurredAt) }.getOrNull() ?: return ""
        return instant.atZone(zoneId).toLocalTime().format(TIME_FORMATTER)
    }

    fun matchesPeriod(tx: FinanceTransaction, state: OperationsFilterState): Boolean = when (state.periodMode) {
        OperationsPeriodMode.ALL_TIME -> true
        OperationsPeriodMode.YEAR -> BalancesEngine.extractYearMonth(tx.occurredAt).year == state.periodYear
        OperationsPeriodMode.MONTH -> {
            val ym = BalancesEngine.extractYearMonth(tx.occurredAt)
            ym.year == state.periodYear && ym.month == state.periodMonth
        }
    }

    fun matchesSearch(
        tx: FinanceTransaction,
        query: String,
        categoryName: String,
        accountFromName: String,
        accountToName: String,
        typeLabel: String
    ): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        val needle = trimmed.lowercase()

        val activeSplits = tx.splits.filter { it.deletedAt == null }
        val textMatch =
            tx.comment.lowercase().contains(needle) ||
                categoryName.lowercase().contains(needle) ||
                accountFromName.lowercase().contains(needle) ||
                accountToName.lowercase().contains(needle) ||
                typeLabel.lowercase().contains(needle) ||
                activeSplits.any { it.comment.lowercase().contains(needle) }
        if (textMatch) return true

        val normalizedQuery = needle.replace(" ", "").replace("\u00A0", "").replace(",", ".")
        if (normalizedQuery.any { it.isDigit() }) {
            val absMinor = abs(tx.amountMinor)
            val whole = absMinor / 100L
            val frac = (absMinor % 100L).toString().padStart(2, '0')
            val wholeStr = whole.toString()
            val formattedDot = "$wholeStr.$frac"
            val minorStr = absMinor.toString()
            return wholeStr.contains(normalizedQuery) ||
                formattedDot.contains(normalizedQuery) ||
                minorStr.contains(normalizedQuery)
        }
        return false
    }

    fun activeQuickChip(state: OperationsFilterState): QuickFilterChip = when {
        state.statusFilter == TransactionStatus.DRAFT && state.typeFilter == null -> QuickFilterChip.DRAFT
        state.typeFilter == TransactionType.EXPENSE && state.statusFilter == null -> QuickFilterChip.EXPENSE
        state.typeFilter == TransactionType.INCOME && state.statusFilter == null -> QuickFilterChip.INCOME
        state.typeFilter == TransactionType.TRANSFER && state.statusFilter == null -> QuickFilterChip.TRANSFER
        state.typeFilter == null && state.statusFilter == null -> QuickFilterChip.ALL
        else -> QuickFilterChip.ALL
    }

    fun project(
        transactions: List<FinanceTransaction>,
        state: OperationsFilterState,
        categoryNames: Map<String, String>,
        accountNames: Map<String, String>,
        typeLabels: Map<TransactionType, String>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        accounts: List<FinanceAccount> = emptyList(),
        baseCurrency: String = "RUB",
        exchangeRates: ExchangeRatesConfig? = null
    ): OperationsLedgerProjection {
        val activeTxs = transactions.filter { it.deletedAt == null }
        val periodTxs = activeTxs.filter { matchesPeriod(it, state) }
        val draftsCount = periodTxs.count { it.status == TransactionStatus.DRAFT }

        val filtered =
            periodTxs
                .filter { tx ->
                    (state.typeFilter == null || tx.type == state.typeFilter) &&
                        (
                            state.accountIdFilter == null ||
                                tx.accountFromId == state.accountIdFilter ||
                                tx.accountToId == state.accountIdFilter
                            ) &&
                        (
                            state.categoryIdFilter == null ||
                                tx.categoryId == state.categoryIdFilter ||
                                tx.splits.any { it.deletedAt == null && it.categoryId == state.categoryIdFilter }
                            ) &&
                        (state.statusFilter == null || tx.status == state.statusFilter) &&
                        matchesSearch(
                            tx = tx,
                            query = state.searchQuery,
                            categoryName =
                            buildString {
                                append(tx.categoryId?.let { categoryNames[it] }.orEmpty())
                                tx.splits.filter { it.deletedAt == null }.forEach { sp ->
                                    sp.categoryId?.let { cid ->
                                        categoryNames[cid]?.let { cname ->
                                            append(' ')
                                            append(cname)
                                        }
                                    }
                                }
                            },
                            accountFromName = tx.accountFromId?.let { accountNames[it] }.orEmpty(),
                            accountToName = tx.accountToId?.let { accountNames[it] }.orEmpty(),
                            typeLabel = typeLabels[tx.type] ?: tx.type.wireName
                        )
                }.sortedWith(compareByDescending<FinanceTransaction> { it.occurredAt }.thenBy { it.id })

        val convResult =
            if (accounts.isNotEmpty()) {
                CurrencyConverter.convertTransactionsToBase(filtered, accounts, baseCurrency, exchangeRates)
            } else {
                null
            }
        val flowFiltered = convResult?.convertedTransactions ?: filtered

        val summary =
            when (state.periodMode) {
                OperationsPeriodMode.ALL_TIME -> BalancesEngine.computeAllTimePeriodSummary(flowFiltered)
                OperationsPeriodMode.YEAR -> BalancesEngine.computePeriodSummary(flowFiltered, state.periodYear, null)
                OperationsPeriodMode.MONTH ->
                    BalancesEngine.computePeriodSummary(flowFiltered, state.periodYear, state.periodMonth)
            }

        val totalFlow = summary.totalIncomeMinor + summary.netExpenseMinor
        val hasCashflowData = totalFlow > 0L
        val incomePct =
            if (hasCashflowData) {
                ((summary.totalIncomeMinor.toDouble() / totalFlow.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
            } else {
                0
            }
        val expensePct = if (hasCashflowData) max(0, 100 - incomePct) else 0

        val groups = groupByDay(filtered, zoneId, accounts, baseCurrency, exchangeRates)
        val activeAdvancedCount =
            listOfNotNull(
                state.typeFilter,
                state.accountIdFilter,
                state.categoryIdFilter,
                state.statusFilter
            ).size
        val hasActiveFilters =
            state.searchQuery.isNotBlank() ||
                activeAdvancedCount > 0 ||
                state.periodMode != OperationsPeriodMode.MONTH

        return OperationsLedgerProjection(
            filteredTransactions = filtered,
            totalInPeriodCount = periodTxs.size,
            draftsCount = draftsCount,
            periodSummary = summary,
            hasCashflowData = hasCashflowData,
            incomePct = incomePct,
            expensePct = expensePct,
            dayGroups = groups,
            activeAdvancedCount = activeAdvancedCount,
            hasActiveFilters = hasActiveFilters,
            missingCurrencies = convResult?.missingCurrencies.orEmpty()
        )
    }

    private fun groupByDay(
        transactions: List<FinanceTransaction>,
        zoneId: ZoneId,
        accounts: List<FinanceAccount>,
        baseCurrency: String,
        exchangeRates: ExchangeRatesConfig?
    ): List<DayTransactionGroup> {
        val accountCurrencyById = accounts.associate { it.id to it.currency }
        val grouped = LinkedHashMap<String, MutableList<FinanceTransaction>>()
        for (tx in transactions) {
            val key = localDateKey(tx.occurredAt, zoneId)
            grouped.getOrPut(key) { mutableListOf() }.add(tx)
        }
        return grouped.entries.map { (dateKey, items) ->
            var dayNet = 0L
            for (tx in items) {
                if (tx.status != TransactionStatus.CONFIRMED) continue
                val srcCurrency = tx.accountFromId?.let { accountCurrencyById[it] } ?: baseCurrency
                val convMinor =
                    if (accounts.isNotEmpty() && !srcCurrency.equals(baseCurrency, ignoreCase = true)) {
                        CurrencyConverter.convertMinorAmount(
                            tx.amountMinor,
                            srcCurrency,
                            baseCurrency,
                            exchangeRates
                        ).amountMinor
                    } else {
                        tx.amountMinor
                    }
                dayNet +=
                    when (tx.type) {
                        TransactionType.INCOME,
                        TransactionType.PASSIVE_INCOME,
                        TransactionType.COMPENSATION -> convMinor
                        TransactionType.EXPENSE -> -convMinor
                        else -> 0L
                    }
            }
            DayTransactionGroup(dateKey = dateKey, dayNetMinor = dayNet, items = items)
        }
    }
}
