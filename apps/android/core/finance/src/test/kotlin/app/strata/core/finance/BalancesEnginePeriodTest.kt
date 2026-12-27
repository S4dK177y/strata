package app.strata.core.finance

import org.junit.Assert.assertEquals
import org.junit.Test

class BalancesEnginePeriodTest {
    private val sampleTransactions =
        listOf(
            FinanceTransaction(
                id = "tx-1",
                occurredAt = "2025-11-10T10:00:00Z",
                type = TransactionType.INCOME,
                amountMinor = 100_000L,
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-2",
                occurredAt = "2026-01-05T12:00:00Z",
                type = TransactionType.PASSIVE_INCOME,
                amountMinor = 5_000L,
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-3",
                occurredAt = "2026-12-01T14:00:00Z",
                type = TransactionType.INCOME,
                amountMinor = 200_000L,
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-4",
                occurredAt = "2026-12-02T14:00:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 40_000L,
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-5",
                occurredAt = "2026-12-03T14:00:00Z",
                type = TransactionType.COMPENSATION,
                amountMinor = 60_000L,
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-draft",
                occurredAt = "2026-12-04T14:00:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 99_999L,
                status = TransactionStatus.DRAFT
            ),
            FinanceTransaction(
                id = "tx-deleted",
                occurredAt = "2026-12-05T14:00:00Z",
                type = TransactionType.INCOME,
                amountMinor = 88_888L,
                status = TransactionStatus.CONFIRMED,
                deletedAt = "2026-12-06T00:00:00Z"
            ),
            FinanceTransaction(
                id = "tx-transfer",
                occurredAt = "2026-12-06T14:00:00Z",
                type = TransactionType.TRANSFER,
                amountMinor = 50_000L,
                status = TransactionStatus.CONFIRMED
            )
        )

    @Test
    fun monthSummaryExcludesDraftDeletedAndClampsCompensation() {
        val month = BalancesEngine.computePeriodSummary(sampleTransactions, year = 2026, month = 12)
        assertEquals(200_000L, month.activeIncomeMinor)
        assertEquals(0L, month.passiveIncomeMinor)
        assertEquals(200_000L, month.totalIncomeMinor)
        assertEquals(40_000L, month.grossExpenseMinor)
        assertEquals(60_000L, month.compensationMinor)
        assertEquals(0L, month.netExpenseMinor)
        assertEquals(200_000L, month.netBalanceMinor)
        assertEquals(1.0, month.savingsRate, 0.0001)
        assertEquals(4, month.transactionCount)
    }

    @Test
    fun yearSummaryIncludesPassiveIncomeAcrossMonths() {
        val year = BalancesEngine.computePeriodSummary(sampleTransactions, year = 2026, month = null)
        assertEquals(200_000L, year.activeIncomeMinor)
        assertEquals(5_000L, year.passiveIncomeMinor)
        assertEquals(205_000L, year.totalIncomeMinor)
        assertEquals(0L, year.netExpenseMinor)
        assertEquals(205_000L, year.netBalanceMinor)
        assertEquals(5, year.transactionCount)
    }

    @Test
    fun allTimeSummaryAggregatesAcrossAllYears() {
        val all = BalancesEngine.computeAllTimePeriodSummary(sampleTransactions)
        assertEquals(300_000L, all.activeIncomeMinor)
        assertEquals(5_000L, all.passiveIncomeMinor)
        assertEquals(305_000L, all.totalIncomeMinor)
        assertEquals(40_000L, all.grossExpenseMinor)
        assertEquals(60_000L, all.compensationMinor)
        assertEquals(0L, all.netExpenseMinor)
        assertEquals(305_000L, all.netBalanceMinor)
        assertEquals(6, all.transactionCount)
    }

    @Test
    fun emptyOrZeroIncomeProducesZeroSavingsRate() {
        val onlyExpense =
            listOf(
                FinanceTransaction(
                    id = "tx-exp",
                    occurredAt = "2026-12-01T00:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = 15_000L,
                    status = TransactionStatus.CONFIRMED
                )
            )
        val summary = BalancesEngine.computeAllTimePeriodSummary(onlyExpense)
        assertEquals(0L, summary.totalIncomeMinor)
        assertEquals(15_000L, summary.netExpenseMinor)
        assertEquals(-15_000L, summary.netBalanceMinor)
        assertEquals(0.0, summary.savingsRate, 0.0001)
    }
}
