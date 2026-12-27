package app.strata.core.finance

import java.time.YearMonth
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

data class GoalEnvelopeResult(
    val goalId: String,
    val name: String,
    val fromTransactionsMinor: Long,
    val fromGoalTransfersMinor: Long,
    val currentMinor: Long,
    val remainingMinor: Long,
    val progress: Double,
    val isAchieved: Boolean,
    val effectiveRate: Double,
    val monthsToGoal: Int?,
    val estimatedYearMonth: String?
)

data class GoalPortfolioItem(
    val goal: FinanceGoal,
    val envelope: GoalEnvelopeResult,
    val storageAccount: FinanceAccount?
)

data class StorageAccountAllocation(
    val accountId: String,
    val accountName: String,
    val accountBalanceMinor: Long,
    val allocatedMinor: Long,
    val freeMinor: Long
)

data class GoalsPortfolioSummary(
    val activeItems: List<GoalPortfolioItem>,
    val archivedItems: List<GoalPortfolioItem>,
    val totalSavedMinor: Long,
    val totalTargetMinor: Long,
    val totalRemainingMinor: Long,
    val totalMonthlyPlanMinor: Long,
    val overallProgress: Double,
    val activeCount: Int,
    val achievedCount: Int,
    val archivedCount: Int,
    val storageAllocation: Map<String, StorageAccountAllocation>
)

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `goals.ts`.
 */
object GoalsEngine {
    private val PRIORITY_RANK =
        mapOf(
            GoalPriority.HIGH to 0,
            GoalPriority.MEDIUM to 1,
            GoalPriority.LOW to 2
        )

    private fun isSavingsAccount(account: FinanceAccount?): Boolean =
        account?.type == AccountType.SAVINGS || account?.type == AccountType.DEPOSIT

    private fun addMonthsToDate(asOfDate: String, months: Int): String {
        val ym = YearMonth.parse(asOfDate.take(7)).plusMonths(months.toLong())
        return "${ym.year}-${ym.monthValue.toString().padStart(2, '0')}"
    }

    fun computeNperMonths(
        annualRate: Double,
        monthlyContributionMinor: Long,
        currentMinor: Long,
        targetMinor: Long
    ): Int? {
        if (targetMinor <= 0L) return null
        if (currentMinor >= targetMinor) return 0

        val pmt = max(0L, monthlyContributionMinor).toDouble()
        val pv = max(0L, currentMinor).toDouble()
        val fv = targetMinor.toDouble()
        val r = if (annualRate > 0.0) annualRate / 12.0 else 0.0

        if (r <= 0.0) {
            return if (pmt <= 0.0) null else ceil((fv - pv) / pmt).toInt()
        }
        if (pmt <= 0.0 && pv <= 0.0) return null

        val numerator = pmt + fv * r
        val denominator = pmt + pv * r
        if (numerator <= 0.0 || denominator <= 0.0) return null

        val nper = ln(numerator / denominator) / ln(1.0 + r)
        if (!nper.isFinite() || nper < 0.0) return null
        return ceil(nper).toInt()
    }

    fun computeGoalEnvelope(
        goal: FinanceGoal,
        accounts: List<FinanceAccount>,
        savingsRules: List<FinanceSavingsRule>,
        transactions: List<FinanceTransaction>,
        goalTransfers: List<FinanceGoalTransfer>,
        asOfDate: String
    ): GoalEnvelopeResult {
        val accountMap = accounts.filter { it.deletedAt == null }.associateBy { it.id }
        val ruleMap = savingsRules.filter { it.deletedAt == null }.associateBy { it.accountId }

        var fromTransactionsMinor = 0L
        for (tx in transactions) {
            if (!BalancesEngine.isConfirmedActiveTx(tx) || tx.goalId != goal.id) continue
            when (tx.type) {
                TransactionType.EXPENSE -> fromTransactionsMinor -= tx.amountMinor
                TransactionType.INCOME, TransactionType.PASSIVE_INCOME -> fromTransactionsMinor += tx.amountMinor
                TransactionType.TRANSFER -> {
                    val fromSav = isSavingsAccount(tx.accountFromId?.let { accountMap[it] })
                    val toSav = isSavingsAccount(tx.accountToId?.let { accountMap[it] })
                    if (toSav && !fromSav) {
                        fromTransactionsMinor += tx.amountMinor
                    } else if (fromSav && !toSav) {
                        fromTransactionsMinor -= tx.amountMinor
                    }
                }
                else -> Unit
            }
        }

        var fromGoalTransfersMinor = 0L
        for (gt in goalTransfers) {
            if (gt.deletedAt != null) continue
            if (gt.toGoalId == goal.id) fromGoalTransfersMinor += gt.amountMinor
            if (gt.fromGoalId == goal.id) fromGoalTransfersMinor -= gt.amountMinor
        }

        val currentMinor = max(0L, goal.initialAmountMinor + fromTransactionsMinor + fromGoalTransfersMinor)
        val remainingMinor = max(0L, goal.targetAmountMinor - currentMinor)
        val progress =
            if (goal.targetAmountMinor <= 0L) 0.0 else min(1.0, currentMinor.toDouble() / goal.targetAmountMinor)
        val isAchieved = goal.targetAmountMinor > 0L && currentMinor >= goal.targetAmountMinor

        val storageRule = goal.storageAccountId?.let { ruleMap[it] }
        val effectiveRate = storageRule?.let { SavingsEngine.getEffectiveRate(it, asOfDate) } ?: 0.0
        val monthsToGoal =
            computeNperMonths(effectiveRate, goal.monthlyPlanMinor, currentMinor, goal.targetAmountMinor)
        val estimatedYearMonth = monthsToGoal?.let { addMonthsToDate(asOfDate, it) }

        return GoalEnvelopeResult(
            goalId = goal.id,
            name = goal.name,
            fromTransactionsMinor = fromTransactionsMinor,
            fromGoalTransfersMinor = fromGoalTransfersMinor,
            currentMinor = currentMinor,
            remainingMinor = remainingMinor,
            progress = progress,
            isAchieved = isAchieved,
            effectiveRate = effectiveRate,
            monthsToGoal = monthsToGoal,
            estimatedYearMonth = estimatedYearMonth
        )
    }

    fun computeGoalsPortfolioSummary(
        goals: List<FinanceGoal>,
        accounts: List<FinanceAccount>,
        savingsRules: List<FinanceSavingsRule>,
        balances: Map<String, Long>,
        transactions: List<FinanceTransaction>,
        goalTransfers: List<FinanceGoalTransfer>,
        asOfDate: String
    ): GoalsPortfolioSummary {
        val accountMap = accounts.filter { it.deletedAt == null }.associateBy { it.id }
        val activeItems = mutableListOf<GoalPortfolioItem>()
        val archivedItems = mutableListOf<GoalPortfolioItem>()

        for (goal in goals) {
            if (goal.deletedAt != null) continue
            val envelope =
                computeGoalEnvelope(goal, accounts, savingsRules, transactions, goalTransfers, asOfDate)
            val storageAccount = goal.storageAccountId?.let { accountMap[it] }
            val item = GoalPortfolioItem(goal, envelope, storageAccount)
            if (goal.isArchived) archivedItems.add(item) else activeItems.add(item)
        }

        activeItems.sortWith(
            compareBy<GoalPortfolioItem>(
                { PRIORITY_RANK[it.goal.priority] ?: 99 },
                { it.goal.sortOrder },
                { it.goal.name }
            )
        )

        var totalSavedMinor = 0L
        var totalTargetMinor = 0L
        var totalRemainingMinor = 0L
        var totalMonthlyPlanMinor = 0L
        var achievedCount = 0
        val storageAllocation = mutableMapOf<String, StorageAccountAllocation>()

        for (item in activeItems) {
            totalSavedMinor += item.envelope.currentMinor
            totalTargetMinor += item.goal.targetAmountMinor
            totalRemainingMinor += item.envelope.remainingMinor
            if (item.envelope.isAchieved) achievedCount++ else totalMonthlyPlanMinor += item.goal.monthlyPlanMinor

            item.storageAccount?.let { acc ->
                val accountBalanceMinor = balances[acc.id] ?: acc.initialBalanceMinor
                val existing = storageAllocation[acc.id]
                if (existing != null) {
                    val allocated = existing.allocatedMinor + item.envelope.currentMinor
                    storageAllocation[acc.id] =
                        existing.copy(allocatedMinor = allocated, freeMinor = accountBalanceMinor - allocated)
                } else {
                    storageAllocation[acc.id] =
                        StorageAccountAllocation(
                            accountId = acc.id,
                            accountName = acc.name,
                            accountBalanceMinor = accountBalanceMinor,
                            allocatedMinor = item.envelope.currentMinor,
                            freeMinor = accountBalanceMinor - item.envelope.currentMinor
                        )
                }
            }
        }

        val overallProgress =
            if (totalTargetMinor <= 0L) 0.0 else min(1.0, totalSavedMinor.toDouble() / totalTargetMinor)

        return GoalsPortfolioSummary(
            activeItems = activeItems,
            archivedItems = archivedItems,
            totalSavedMinor = totalSavedMinor,
            totalTargetMinor = totalTargetMinor,
            totalRemainingMinor = totalRemainingMinor,
            totalMonthlyPlanMinor = totalMonthlyPlanMinor,
            overallProgress = overallProgress,
            activeCount = activeItems.size,
            achievedCount = achievedCount,
            archivedCount = archivedItems.size,
            storageAllocation = storageAllocation
        )
    }
}
