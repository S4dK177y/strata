package app.strata.core.finance

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

enum class CreditCoverageStatus(val wireName: String) {
    NO_DEBT("no_debt"),
    COVERED_LIQUID("covered_liquid"),
    COVERED_WITH_SAVINGS("covered_with_savings"),
    SHORTFALL("shortfall")
}

data class YearMonthParts(val year: Int, val month: Int, val dateStr: String)

data class CreditCardSummary(
    val hasCreditCards: Boolean,
    val totalLimitMinor: Long,
    val totalAvailableMinor: Long,
    val totalDebtMinor: Long,
    val totalMinPaymentMinor: Long,
    val liquidMinor: Long,
    val savingsMinor: Long,
    val totalOwnBufferMinor: Long,
    val shortfallMinor: Long,
    val coverageStatus: CreditCoverageStatus,
    val nextDueDate: String?,
    val daysUntilDue: Int?
)

data class PeriodSummary(
    val activeIncomeMinor: Long,
    val passiveIncomeMinor: Long,
    val totalIncomeMinor: Long,
    val grossExpenseMinor: Long,
    val compensationMinor: Long,
    val netExpenseMinor: Long,
    val netBalanceMinor: Long,
    val savingsRate: Double,
    val transactionCount: Int
)

data class CategoryBreakdownItem(
    val categoryId: String,
    val categoryName: String,
    val netSpentMinor: Long,
    val monthlyLimitMinor: Long?,
    val periodLimitMinor: Long?,
    val share: Double,
    val isOverLimit: Boolean
)

data class MonthlySeriesPoint(
    val month: Int,
    val incomeMinor: Long,
    val passiveIncomeMinor: Long,
    val netExpenseMinor: Long,
    val netBalanceMinor: Long,
    val savingsRate: Double,
    val netWorthMinor: Long?
)

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `balances.ts`.
 */
object BalancesEngine {
    fun isConfirmedActiveTx(tx: FinanceTransaction): Boolean =
        tx.deletedAt == null && tx.status == TransactionStatus.CONFIRMED

    fun extractYearMonth(occurredAt: String): YearMonthParts {
        val dateStr = occurredAt.take(10)
        val parts = dateStr.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return YearMonthParts(year = year, month = month, dateStr = dateStr)
    }

    fun getAccountDeltaForTx(accountId: String, tx: FinanceTransaction): Long {
        var delta = 0L
        if (tx.accountFromId == accountId) {
            delta +=
                when (tx.type) {
                    TransactionType.INCOME,
                    TransactionType.PASSIVE_INCOME,
                    TransactionType.COMPENSATION,
                    TransactionType.TRANSIT_IN,
                    TransactionType.DEBT_RECEIVED_BACK,
                    TransactionType.DEBT_BORROWED -> tx.amountMinor

                    TransactionType.EXPENSE,
                    TransactionType.TRANSFER,
                    TransactionType.TRANSIT_OUT,
                    TransactionType.DEBT_GIVEN,
                    TransactionType.DEBT_PAID_BACK -> -tx.amountMinor
                }
        }
        if (tx.type == TransactionType.TRANSFER && tx.accountToId == accountId) {
            delta += tx.amountMinor
        }
        return delta
    }

    fun computeAccountBalance(account: FinanceAccount, transactions: List<FinanceTransaction>): Long {
        var balance = account.initialBalanceMinor
        for (tx in transactions) {
            if (!isConfirmedActiveTx(tx)) continue
            balance += getAccountDeltaForTx(account.id, tx)
        }
        return balance
    }

    fun computeAllAccountBalances(
        accounts: List<FinanceAccount>,
        transactions: List<FinanceTransaction>
    ): Map<String, Long> = accounts
        .filter { it.deletedAt == null }
        .associate { acc -> acc.id to computeAccountBalance(acc, transactions) }

    fun computeCreditCardDebt(accounts: List<FinanceAccount>, balances: Map<String, Long>): Long {
        var creditSum = 0L
        for (acc in accounts) {
            if (acc.deletedAt != null || acc.type != AccountType.CREDIT) continue
            creditSum += balances[acc.id] ?: 0L
        }
        return max(0L, -creditSum)
    }

    fun computeCreditCardAvailable(account: FinanceAccount, currentBalanceMinor: Long): Long =
        max(0L, account.creditLimitMinor + currentBalanceMinor)

    fun computeNetWorth(
        accounts: List<FinanceAccount>,
        balances: Map<String, Long>,
        totalBorrowedRemainingMinor: Long
    ): Long {
        var sumAccounts = 0L
        for (acc in accounts) {
            if (acc.deletedAt != null) continue
            sumAccounts += balances[acc.id] ?: 0L
        }
        return sumAccounts - totalBorrowedRemainingMinor
    }

    fun computeCreditCardSummary(
        accounts: List<FinanceAccount>,
        balances: Map<String, Long>,
        asOfDate: String
    ): CreditCardSummary {
        val activeAccounts = accounts.filter { it.deletedAt == null && it.isActive }
        val creditAccounts = activeAccounts.filter { it.type == AccountType.CREDIT }

        var liquidMinor = 0L
        var savingsMinor = 0L
        for (acc in activeAccounts) {
            val bal = balances[acc.id] ?: acc.initialBalanceMinor
            when (acc.type) {
                AccountType.DEBIT, AccountType.CASH -> liquidMinor += bal
                AccountType.SAVINGS, AccountType.DEPOSIT -> savingsMinor += bal
                AccountType.CREDIT -> Unit
            }
        }

        var totalLimitMinor = 0L
        var totalAvailableMinor = 0L
        var totalDebtMinor = 0L
        var totalMinPaymentMinor = 0L
        val cardsWithDebt = mutableListOf<FinanceAccount>()

        for (acc in creditAccounts) {
            val bal = balances[acc.id] ?: acc.initialBalanceMinor
            val debt = max(0L, -bal)
            totalLimitMinor += max(0L, acc.creditLimitMinor)
            totalAvailableMinor += computeCreditCardAvailable(acc, bal)
            totalDebtMinor += debt
            if (debt > 0L) {
                totalMinPaymentMinor += min(debt, max(0L, acc.creditMinPaymentMinor ?: 0L))
                cardsWithDebt.add(acc)
            }
        }

        val positiveLiquid = max(0L, liquidMinor)
        val positiveSavings = max(0L, savingsMinor)
        val totalOwnBufferMinor = positiveLiquid + positiveSavings
        val shortfallMinor = max(0L, totalDebtMinor - totalOwnBufferMinor)

        val coverageStatus =
            when {
                totalDebtMinor <= 0L -> CreditCoverageStatus.NO_DEBT
                positiveLiquid >= totalDebtMinor -> CreditCoverageStatus.COVERED_LIQUID
                totalOwnBufferMinor >= totalDebtMinor -> CreditCoverageStatus.COVERED_WITH_SAVINGS
                else -> CreditCoverageStatus.SHORTFALL
            }

        val dueCandidates =
            if (cardsWithDebt.isNotEmpty()) {
                cardsWithDebt.map { it to true }
            } else {
                creditAccounts.map { it to false }
            }

        val (nextDueDate, daysUntilDue) = resolveNextCreditDueDate(dueCandidates, asOfDate)

        return CreditCardSummary(
            hasCreditCards = creditAccounts.isNotEmpty(),
            totalLimitMinor = totalLimitMinor,
            totalAvailableMinor = totalAvailableMinor,
            totalDebtMinor = totalDebtMinor,
            totalMinPaymentMinor = totalMinPaymentMinor,
            liquidMinor = liquidMinor,
            savingsMinor = savingsMinor,
            totalOwnBufferMinor = totalOwnBufferMinor,
            shortfallMinor = shortfallMinor,
            coverageStatus = coverageStatus,
            nextDueDate = nextDueDate,
            daysUntilDue = daysUntilDue
        )
    }

    fun computeSafeToSpend(
        accounts: List<FinanceAccount>,
        balances: Map<String, Long>,
        unpaidActiveRecurringMinor: Long,
        creditMode: SafeToSpendCreditMode = SafeToSpendCreditMode.EXCLUDE_CREDIT
    ): Long {
        var liquidSum = 0L
        for (acc in accounts) {
            if (acc.deletedAt != null) continue
            if (acc.type == AccountType.DEBIT || acc.type == AccountType.CASH) {
                liquidSum += balances[acc.id] ?: 0L
            }
        }

        return when (creditMode) {
            SafeToSpendCreditMode.EXCLUDE_CREDIT -> liquidSum - unpaidActiveRecurringMinor
            SafeToSpendCreditMode.DEDUCT_FULL_DEBT -> {
                val creditDebt = computeCreditCardDebt(accounts, balances)
                liquidSum - unpaidActiveRecurringMinor - creditDebt
            }
            SafeToSpendCreditMode.DEDUCT_MIN_PAYMENT -> {
                var minPaymentTotal = 0L
                for (acc in accounts) {
                    if (acc.deletedAt != null || acc.type != AccountType.CREDIT) continue
                    val debt = max(0L, -(balances[acc.id] ?: 0L))
                    if (debt > 0L) {
                        minPaymentTotal += min(debt, max(0L, acc.creditMinPaymentMinor ?: 0L))
                    }
                }
                liquidSum - unpaidActiveRecurringMinor - minPaymentTotal
            }
        }
    }

    fun computePeriodSummary(transactions: List<FinanceTransaction>, year: Int, month: Int? = null): PeriodSummary =
        summarizeConfirmedActive(transactions) { tx ->
            val ym = extractYearMonth(tx.occurredAt)
            ym.year == year && (month == null || month == 0 || ym.month == month)
        }

    fun computeAllTimePeriodSummary(transactions: List<FinanceTransaction>): PeriodSummary =
        summarizeConfirmedActive(transactions) { true }

    private fun summarizeConfirmedActive(
        transactions: List<FinanceTransaction>,
        predicate: (FinanceTransaction) -> Boolean
    ): PeriodSummary {
        var activeIncomeMinor = 0L
        var passiveIncomeMinor = 0L
        var grossExpenseMinor = 0L
        var compensationMinor = 0L
        var transactionCount = 0

        for (tx in transactions) {
            if (!isConfirmedActiveTx(tx) || !predicate(tx)) continue

            transactionCount++
            when (tx.type) {
                TransactionType.INCOME -> activeIncomeMinor += tx.amountMinor
                TransactionType.PASSIVE_INCOME -> passiveIncomeMinor += tx.amountMinor
                TransactionType.EXPENSE -> grossExpenseMinor += tx.amountMinor
                TransactionType.COMPENSATION -> compensationMinor += tx.amountMinor
                else -> Unit
            }
        }

        val totalIncomeMinor = activeIncomeMinor + passiveIncomeMinor
        val netExpenseMinor = max(0L, grossExpenseMinor - compensationMinor)
        val netBalanceMinor = totalIncomeMinor - netExpenseMinor
        val savingsRate = if (totalIncomeMinor <= 0L) 0.0 else netBalanceMinor.toDouble() / totalIncomeMinor.toDouble()

        return PeriodSummary(
            activeIncomeMinor = activeIncomeMinor,
            passiveIncomeMinor = passiveIncomeMinor,
            totalIncomeMinor = totalIncomeMinor,
            grossExpenseMinor = grossExpenseMinor,
            compensationMinor = compensationMinor,
            netExpenseMinor = netExpenseMinor,
            netBalanceMinor = netBalanceMinor,
            savingsRate = savingsRate,
            transactionCount = transactionCount
        )
    }

    val SPLITTABLE_TRANSACTION_TYPES: Set<TransactionType> =
        setOf(
            TransactionType.EXPENSE,
            TransactionType.COMPENSATION,
            TransactionType.INCOME,
            TransactionType.PASSIVE_INCOME
        )

    const val MAX_TRANSACTION_SPLITS = 20

    data class SplitValidationResult(val valid: Boolean, val reason: String? = null, val sumMinor: Long = 0L)

    fun validateTransactionSplits(
        type: TransactionType,
        amountMinor: Long,
        splits: List<FinanceTransactionSplit>
    ): SplitValidationResult {
        val active = splits.filter { it.deletedAt == null }
        if (active.isEmpty()) return SplitValidationResult(valid = true, sumMinor = 0L)
        if (type !in SPLITTABLE_TRANSACTION_TYPES) {
            return SplitValidationResult(valid = false, reason = "unsupported_type", sumMinor = 0L)
        }
        if (active.size < 2) {
            return SplitValidationResult(
                valid = false,
                reason = "too_few_splits",
                sumMinor = active.sumOf {
                    it.amountMinor
                }
            )
        }
        if (active.size > MAX_TRANSACTION_SPLITS) {
            return SplitValidationResult(
                valid = false,
                reason = "too_many_splits",
                sumMinor = active.sumOf {
                    it.amountMinor
                }
            )
        }
        var sum = 0L
        for (s in active) {
            if (s.amountMinor <= 0L) {
                return SplitValidationResult(valid = false, reason = "non_positive_amount", sumMinor = sum)
            }
            sum += s.amountMinor
        }
        return if (sum == amountMinor) {
            SplitValidationResult(valid = true, sumMinor = sum)
        } else {
            SplitValidationResult(valid = false, reason = "sum_mismatch", sumMinor = sum)
        }
    }

    fun computeCategoryBreakdown(
        categories: List<FinanceCategory>,
        transactions: List<FinanceTransaction>,
        year: Int,
        month: Int? = null
    ): List<CategoryBreakdownItem> {
        val expenseCats = categories.filter { it.deletedAt == null && it.kind == "expense" }
        val grossByCat = mutableMapOf<String, Long>()
        val compByCat = mutableMapOf<String, Long>()

        for (tx in transactions) {
            if (!isConfirmedActiveTx(tx)) continue
            if (tx.type != TransactionType.EXPENSE && tx.type != TransactionType.COMPENSATION) continue
            val ym = extractYearMonth(tx.occurredAt)
            if (ym.year != year) continue
            if (month != null && month != 0 && ym.month != month) continue

            val targetMap = if (tx.type == TransactionType.EXPENSE) grossByCat else compByCat
            val activeSplits = tx.splits.filter { it.deletedAt == null }
            if (activeSplits.isNotEmpty()) {
                for (split in activeSplits) {
                    val splitCat = split.categoryId ?: continue
                    targetMap[splitCat] = (targetMap[splitCat] ?: 0L) + split.amountMinor
                }
            } else {
                val catId = tx.categoryId ?: continue
                targetMap[catId] = (targetMap[catId] ?: 0L) + tx.amountMinor
            }
        }

        val isWholeYear = month == null || month == 0
        val raw =
            expenseCats.map { cat ->
                val netSpent = max(0L, (grossByCat[cat.id] ?: 0L) - (compByCat[cat.id] ?: 0L))
                val periodLimit =
                    cat.monthlyLimitMinor?.let { if (isWholeYear) it * 12L else it }
                CategoryBreakdownItem(
                    categoryId = cat.id,
                    categoryName = cat.name,
                    netSpentMinor = netSpent,
                    monthlyLimitMinor = cat.monthlyLimitMinor,
                    periodLimitMinor = periodLimit,
                    share = 0.0,
                    isOverLimit = periodLimit != null && netSpent > periodLimit
                )
            }

        val totalNet = raw.sumOf { it.netSpentMinor }
        return raw.map { item ->
            item.copy(share = if (totalNet <= 0L) 0.0 else item.netSpentMinor.toDouble() / totalNet.toDouble())
        }
    }

    fun computeMonthlySeries(
        accounts: List<FinanceAccount>,
        transactions: List<FinanceTransaction>,
        debts: List<FinanceDebt>,
        year: Int,
        currencyOptions: CurrencyConversionOptions? = null
    ): List<MonthlySeriesPoint> {
        val flowTransactions =
            currencyOptions?.let { opts ->
                CurrencyConverter.convertTransactionsToBase(
                    transactions = transactions,
                    accounts = accounts,
                    baseCurrency = opts.baseCurrency,
                    config = opts.exchangeRates
                ).convertedTransactions
            } ?: transactions

        return (1..12).map { m ->
            val summary = computePeriodSummary(flowTransactions, year, m)
            val hasAnyTxInMonth =
                transactions.any { tx ->
                    isConfirmedActiveTx(tx) &&
                        extractYearMonth(tx.occurredAt).let { it.year == year && it.month == m }
                }

            val netWorthMinor =
                if (!hasAnyTxInMonth) {
                    null
                } else {
                    val eomKey = "$year-${m.toString().padStart(2, '0')}-31"
                    val txUpToEom =
                        transactions.filter { tx ->
                            isConfirmedActiveTx(tx) && extractYearMonth(tx.occurredAt).dateStr <= eomKey
                        }
                    val balancesEom = computeAllAccountBalances(accounts, txUpToEom)
                    val borrowedInitial =
                        debts
                            .filter { it.deletedAt == null && it.direction == DebtDirection.BORROWED }
                            .filter { it.openedAt.take(10) <= eomKey }
                            .sumOf { max(0L, it.amountMinor - it.manualRepaidMinor) }
                    val borrowedRepaid =
                        txUpToEom
                            .filter { it.type == TransactionType.DEBT_PAID_BACK }
                            .sumOf { it.amountMinor }
                    val borrowedRemaining = max(0L, borrowedInitial - borrowedRepaid)
                    if (currencyOptions != null) {
                        val convEom =
                            CurrencyConverter.convertAccountBalancesToBase(
                                accounts = accounts,
                                nativeBalances = balancesEom,
                                baseCurrency = currencyOptions.baseCurrency,
                                config = currencyOptions.exchangeRates
                            )
                        computeNetWorth(convEom.convertedAccounts, convEom.convertedBalances, borrowedRemaining)
                    } else {
                        computeNetWorth(accounts, balancesEom, borrowedRemaining)
                    }
                }

            MonthlySeriesPoint(
                month = m,
                incomeMinor = summary.totalIncomeMinor,
                passiveIncomeMinor = summary.passiveIncomeMinor,
                netExpenseMinor = summary.netExpenseMinor,
                netBalanceMinor = summary.netBalanceMinor,
                savingsRate = summary.savingsRate,
                netWorthMinor = netWorthMinor
            )
        }
    }

    private fun resolveNextCreditDueDate(
        candidates: List<Pair<FinanceAccount, Boolean>>,
        asOfDate: String
    ): Pair<String?, Int?> {
        val asOf = LocalDate.parse(asOfDate.take(10))
        var nextDueDate: String? = null
        var daysUntilDue: Int? = null

        for ((acc, hasDebt) in candidates) {
            var cardDue: String? = null
            if (!acc.creditGraceEndDate.isNullOrBlank()) {
                val graceDate = acc.creditGraceEndDate.take(10)
                val graceDiff = ChronoUnit.DAYS.between(asOf, LocalDate.parse(graceDate)).toInt()
                if (graceDiff >= 0 || (hasDebt && graceDiff >= -30)) {
                    cardDue = graceDate
                }
            }

            if (cardDue == null && acc.creditPaymentDueDay != null) {
                val dueDay = acc.creditPaymentDueDay.coerceIn(1, 31)
                val currentMonthDays = YearMonth.of(asOf.year, asOf.monthValue).lengthOfMonth()
                val currentClamped = min(dueDay, currentMonthDays)
                cardDue =
                    if (currentClamped >= asOf.dayOfMonth) {
                        LocalDate.of(asOf.year, asOf.monthValue, currentClamped).toString()
                    } else {
                        val nextYm = YearMonth.of(asOf.year, asOf.monthValue).plusMonths(1)
                        val nextClamped = min(dueDay, nextYm.lengthOfMonth())
                        LocalDate.of(nextYm.year, nextYm.monthValue, nextClamped).toString()
                    }
            }

            if (cardDue != null && (nextDueDate == null || cardDue < nextDueDate)) {
                nextDueDate = cardDue
                daysUntilDue = ChronoUnit.DAYS.between(asOf, LocalDate.parse(cardDue)).toInt()
            }
        }
        return nextDueDate to daysUntilDue
    }
}
