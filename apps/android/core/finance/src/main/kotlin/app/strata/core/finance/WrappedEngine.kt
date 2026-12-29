package app.strata.core.finance

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.floor
import kotlin.math.max

enum class FinancialTitleKey(val wireName: String) {
    STARTER("starter"),
    LIVE_ONCE("live_once"),
    ON_THE_EDGE("on_the_edge"),
    BUILDER("builder"),
    MONEY_MASTER("money_master"),
    FINANCIAL_NINJA("financial_ninja")
}

enum class DisciplineRankKey(val wireName: String) {
    OBSERVER("observer"),
    APPRENTICE("apprentice"),
    TRACKER("tracker"),
    LEGEND("legend")
}

data class CounterpartyStats(
    val counterparty: String,
    val count: Int,
    val totalAmountMinor: Long,
    val remainingMinor: Long
)

data class WrappedCategoryItem(
    val categoryId: String,
    val categoryName: String,
    val netSpentMinor: Long,
    val shareOfTotalExpense: Double
)

data class WrappedTopPurchase(
    val amountMinor: Long,
    val categoryName: String,
    val accountName: String,
    val comment: String,
    val dateStr: String,
    val workHoursCost: Double?
)

data class WrappedFavoriteCard(val accountId: String, val accountName: String, val expenseCount: Int)

data class WrappedLentHallOfFame(
    val totalLentMinor: Long,
    val totalReturnedMinor: Long,
    val returnRate: Double,
    val totalRemainingMinor: Long,
    val mostFrequentBorrower: CounterpartyStats?,
    val biggestBorrower: CounterpartyStats?,
    val biggestPendingDebtor: CounterpartyStats?
)

data class WrappedBorrowedHallOfFame(
    val totalBorrowedMinor: Long,
    val totalRepaidMinor: Long,
    val repayRate: Double,
    val totalRemainingMinor: Long,
    val mainSavior: CounterpartyStats?,
    val biggestCreditor: CounterpartyStats?,
    val biggestPendingCreditor: CounterpartyStats?
)

data class YearlyWrappedReport(
    val year: Int,
    val titleKey: FinancialTitleKey,
    val totalIncomeMinor: Long,
    val avgMonthlyIncomeMinor: Long,
    val netExpenseMinor: Long,
    val avgMonthlyExpenseMinor: Long,
    val netBalanceMinor: Long,
    val positiveMonthsCount: Int,
    val savingsRate: Double,
    val transactionCount: Int,
    val disciplineRankKey: DisciplineRankKey,
    val topCategories: List<WrappedCategoryItem>,
    val mostProfitableMonth: Pair<Int, Long>?,
    val highestSpendMonth: Pair<Int, Long>?,
    val mostFrugalMonth: Pair<Int, Long>?,
    val bestBalanceMonth: Pair<Int, Long>?,
    val topPurchase: WrappedTopPurchase?,
    val passiveIncomeMinor: Long,
    val freeCoffeesCount: Long,
    val freeShawarmasCount: Long,
    val freeSubscriptionMonths: Double,
    val favoriteCard: WrappedFavoriteCard?,
    val avgExpenseCheckMinor: Long,
    val costPerDayMinor: Long,
    val antiFakeFilteredMinor: Long,
    val autonomyMonths: Double?,
    val lentHallOfFame: WrappedLentHallOfFame,
    val borrowedHallOfFame: WrappedBorrowedHallOfFame
)

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `wrapped.ts`.
 */
object WrappedEngine {
    val DEFAULT_WRAPPED_SETTINGS = FinanceWrappedSettings()

    private fun toOneDecimal(value: Double): Double =
        BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).toDouble()

    fun resolveFinancialTitle(totalIncomeMinor: Long, savingsRate: Double): FinancialTitleKey = when {
        totalIncomeMinor <= 0L -> FinancialTitleKey.STARTER
        savingsRate < 0.0 -> FinancialTitleKey.LIVE_ONCE
        savingsRate < 0.1 -> FinancialTitleKey.ON_THE_EDGE
        savingsRate < 0.2 -> FinancialTitleKey.BUILDER
        savingsRate < 0.35 -> FinancialTitleKey.MONEY_MASTER
        else -> FinancialTitleKey.FINANCIAL_NINJA
    }

    fun resolveDisciplineRank(transactionCount: Int): DisciplineRankKey = when {
        transactionCount == 0 -> DisciplineRankKey.OBSERVER
        transactionCount < 30 -> DisciplineRankKey.APPRENTICE
        transactionCount < 100 -> DisciplineRankKey.TRACKER
        else -> DisciplineRankKey.LEGEND
    }

    private fun resolveTopPurchaseCategoryId(tx: FinanceTransaction): String? = tx.categoryId
        ?: tx.splits
            .filter { it.deletedAt == null && it.categoryId != null }
            .maxByOrNull { it.amountMinor }
            ?.categoryId

    fun computeYearlyWrapped(
        year: Int,
        accounts: List<FinanceAccount>,
        categories: List<FinanceCategory>,
        transactions: List<FinanceTransaction>,
        debts: List<FinanceDebt>,
        currentNetWorthMinor: Long,
        settings: FinanceWrappedSettings = DEFAULT_WRAPPED_SETTINGS
    ): YearlyWrappedReport {
        val yearSummary = BalancesEngine.computePeriodSummary(transactions, year, null)
        val monthly = BalancesEngine.computeMonthlySeries(accounts, transactions, debts, year)
        val categoryBreakdown = BalancesEngine.computeCategoryBreakdown(categories, transactions, year, null)

        val activeIncomeMonths = max(1, monthly.count { it.incomeMinor > 0L })
        val activeExpenseMonths = max(1, monthly.count { it.netExpenseMinor > 0L })
        val positiveMonthsCount = monthly.count { it.netBalanceMinor > 0L }

        val avgMonthlyIncomeMinor = jsRound(yearSummary.totalIncomeMinor.toDouble() / activeIncomeMonths)
        val avgMonthlyExpenseMinor = jsRound(yearSummary.netExpenseMinor.toDouble() / activeExpenseMonths)

        val topCategories =
            categoryBreakdown
                .filter { it.netSpentMinor > 0L }
                .sortedByDescending { it.netSpentMinor }
                .take(5)
                .map {
                    WrappedCategoryItem(
                        categoryId = it.categoryId,
                        categoryName = it.categoryName,
                        netSpentMinor = it.netSpentMinor,
                        shareOfTotalExpense =
                        if (yearSummary.netExpenseMinor <= 0L) {
                            0.0
                        } else {
                            it.netSpentMinor.toDouble() / yearSummary.netExpenseMinor.toDouble()
                        }
                    )
                }

        val maxIncomeMonth = monthly.maxByOrNull { it.incomeMinor }?.takeIf { it.incomeMinor > 0L }
        val maxSpendMonth = monthly.maxByOrNull { it.netExpenseMinor }?.takeIf { it.netExpenseMinor > 0L }
        val minSpendMonth = monthly.filter { it.netExpenseMinor > 0L }.minByOrNull { it.netExpenseMinor }
        val maxBalanceMonth = monthly.maxByOrNull { it.netBalanceMinor }?.takeIf { it.netBalanceMinor > 0L }

        val accountMap = accounts.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }
        val yearTxs =
            transactions.filter { tx ->
                BalancesEngine.isConfirmedActiveTx(tx) && BalancesEngine.extractYearMonth(tx.occurredAt).year == year
            }
        val expenseTxs = yearTxs.filter { it.type == TransactionType.EXPENSE }
        val topExpenseTx = expenseTxs.maxByOrNull { it.amountMinor }

        val hourlyRateMinor =
            if (avgMonthlyIncomeMinor > 0L && settings.workHoursPerMonth > 0) {
                avgMonthlyIncomeMinor.toDouble() / settings.workHoursPerMonth.toDouble()
            } else {
                0.0
            }

        val topPurchase =
            topExpenseTx?.let { tx ->
                val resolvedCategoryId = resolveTopPurchaseCategoryId(tx)
                WrappedTopPurchase(
                    amountMinor = tx.amountMinor,
                    categoryName = resolvedCategoryId?.let { categoryMap[it]?.name } ?: "—",
                    accountName = tx.accountFromId?.let { accountMap[it]?.name } ?: "—",
                    comment = tx.comment,
                    dateStr = tx.occurredAt.take(10),
                    workHoursCost =
                    if (hourlyRateMinor > 0.0) toOneDecimal(tx.amountMinor.toDouble() / hourlyRateMinor) else null
                )
            }

        val accountExpenseCounts = mutableMapOf<String, Int>()
        var totalGrossExpense = 0L
        var antiFakeFilteredMinor = 0L
        for (tx in yearTxs) {
            when (tx.type) {
                TransactionType.EXPENSE -> {
                    totalGrossExpense += tx.amountMinor
                    tx.accountFromId?.let { accId ->
                        accountExpenseCounts[accId] = (accountExpenseCounts[accId] ?: 0) + 1
                    }
                }
                TransactionType.TRANSFER,
                TransactionType.TRANSIT_IN,
                TransactionType.TRANSIT_OUT,
                TransactionType.DEBT_GIVEN,
                TransactionType.DEBT_RECEIVED_BACK,
                TransactionType.DEBT_BORROWED,
                TransactionType.DEBT_PAID_BACK -> antiFakeFilteredMinor += tx.amountMinor
                TransactionType.COMPENSATION -> antiFakeFilteredMinor += 2L * tx.amountMinor
                TransactionType.INCOME, TransactionType.PASSIVE_INCOME -> Unit
            }
        }

        val favEntry = accountExpenseCounts.entries.maxByOrNull { it.value }
        val favoriteCard =
            favEntry?.let { (id, count) ->
                WrappedFavoriteCard(id, accountMap[id]?.name ?: "—", count)
            }

        val avgExpenseCheckMinor =
            if (expenseTxs.isEmpty()) 0L else jsRound(totalGrossExpense.toDouble() / expenseTxs.size)
        val costPerDayMinor =
            if (yearSummary.netExpenseMinor <= 0L) {
                0L
            } else {
                jsRound(yearSummary.netExpenseMinor.toDouble() / (activeExpenseMonths.toDouble() * 30.4))
            }
        val autonomyMonths =
            if (yearSummary.netExpenseMinor > 0L) {
                toOneDecimal(
                    currentNetWorthMinor.toDouble() /
                        (yearSummary.netExpenseMinor.toDouble() / activeExpenseMonths.toDouble())
                )
            } else {
                null
            }

        val yearRows =
            DebtsEngine
                .computeDebtsLedger(debts, transactions)
                .rows
                .filter { it.openedAt.take(4).toIntOrNull() == year }
        val lentHall = buildHall(yearRows, DebtDirection.LENT)
        val borrowedHall = buildHall(yearRows, DebtDirection.BORROWED)

        return YearlyWrappedReport(
            year = year,
            titleKey = resolveFinancialTitle(yearSummary.totalIncomeMinor, yearSummary.savingsRate),
            totalIncomeMinor = yearSummary.totalIncomeMinor,
            avgMonthlyIncomeMinor = avgMonthlyIncomeMinor,
            netExpenseMinor = yearSummary.netExpenseMinor,
            avgMonthlyExpenseMinor = avgMonthlyExpenseMinor,
            netBalanceMinor = yearSummary.netBalanceMinor,
            positiveMonthsCount = positiveMonthsCount,
            savingsRate = yearSummary.savingsRate,
            transactionCount = yearSummary.transactionCount,
            disciplineRankKey = resolveDisciplineRank(yearSummary.transactionCount),
            topCategories = topCategories,
            mostProfitableMonth = maxIncomeMonth?.let { it.month to it.incomeMinor },
            highestSpendMonth = maxSpendMonth?.let { it.month to it.netExpenseMinor },
            mostFrugalMonth = minSpendMonth?.let { it.month to it.netExpenseMinor },
            bestBalanceMonth = maxBalanceMonth?.let { it.month to it.netBalanceMinor },
            topPurchase = topPurchase,
            passiveIncomeMinor = yearSummary.passiveIncomeMinor,
            freeCoffeesCount =
            if (settings.coffeePriceMinor > 0L) {
                floor(yearSummary.passiveIncomeMinor.toDouble() / settings.coffeePriceMinor).toLong()
            } else {
                0L
            },
            freeShawarmasCount =
            if (settings.shawarmaPriceMinor > 0L) {
                floor(yearSummary.passiveIncomeMinor.toDouble() / settings.shawarmaPriceMinor).toLong()
            } else {
                0L
            },
            freeSubscriptionMonths =
            if (settings.subscriptionAvgMinor > 0L) {
                toOneDecimal(yearSummary.passiveIncomeMinor.toDouble() / settings.subscriptionAvgMinor)
            } else {
                0.0
            },
            favoriteCard = favoriteCard,
            avgExpenseCheckMinor = avgExpenseCheckMinor,
            costPerDayMinor = costPerDayMinor,
            antiFakeFilteredMinor = antiFakeFilteredMinor,
            autonomyMonths = autonomyMonths,
            lentHallOfFame =
            WrappedLentHallOfFame(
                totalLentMinor = lentHall.totalAmountMinor,
                totalReturnedMinor = lentHall.settledMinor,
                returnRate = lentHall.settleRate,
                totalRemainingMinor = lentHall.totalRemainingMinor,
                mostFrequentBorrower = lentHall.byFreq,
                biggestBorrower = lentHall.byTotal,
                biggestPendingDebtor = lentHall.byPending
            ),
            borrowedHallOfFame =
            WrappedBorrowedHallOfFame(
                totalBorrowedMinor = borrowedHall.totalAmountMinor,
                totalRepaidMinor = borrowedHall.settledMinor,
                repayRate = borrowedHall.settleRate,
                totalRemainingMinor = borrowedHall.totalRemainingMinor,
                mainSavior = borrowedHall.byFreq,
                biggestCreditor = borrowedHall.byTotal,
                biggestPendingCreditor = borrowedHall.byPending
            )
        )
    }

    private data class DirectionHall(
        val totalAmountMinor: Long,
        val settledMinor: Long,
        val settleRate: Double,
        val totalRemainingMinor: Long,
        val byFreq: CounterpartyStats?,
        val byTotal: CounterpartyStats?,
        val byPending: CounterpartyStats?
    )

    private fun buildHall(yearRows: List<DebtLedgerRow>, direction: DebtDirection): DirectionHall {
        val map = mutableMapOf<String, CounterpartyStats>()
        var totalAmountMinor = 0L
        var totalRemainingMinor = 0L

        for (row in yearRows) {
            if (row.direction != direction) continue
            totalAmountMinor += row.amountMinor
            totalRemainingMinor += row.remainingMinor
            val existing = map[row.counterparty]
            map[row.counterparty] =
                if (existing == null) {
                    CounterpartyStats(row.counterparty, 1, row.amountMinor, row.remainingMinor)
                } else {
                    existing.copy(
                        count = existing.count + 1,
                        totalAmountMinor = existing.totalAmountMinor + row.amountMinor,
                        remainingMinor = existing.remainingMinor + row.remainingMinor
                    )
                }
        }

        val list = map.values.toList()
        val settledMinor = max(0L, totalAmountMinor - totalRemainingMinor)
        val settleRate = if (totalAmountMinor <= 0L) 1.0 else settledMinor.toDouble() / totalAmountMinor
        return DirectionHall(
            totalAmountMinor = totalAmountMinor,
            settledMinor = settledMinor,
            settleRate = settleRate,
            totalRemainingMinor = totalRemainingMinor,
            byFreq = list.maxByOrNull { it.count },
            byTotal = list.maxByOrNull { it.totalAmountMinor },
            byPending = list.filter { it.remainingMinor > 0L }.maxByOrNull { it.remainingMinor }
        )
    }
}
