package app.strata.feature.operations

import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.FinanceTransactionSplit
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OperationsFilterEngineTest {
    private val utc = ZoneId.of("UTC")
    private val categoryNames = mapOf("cat-food" to "Groceries", "cat-salary" to "Salary")
    private val accountNames = mapOf("acc-debit" to "Main Debit", "acc-sav" to "Savings Vault")
    private val typeLabels =
        mapOf(
            TransactionType.EXPENSE to "Expense",
            TransactionType.INCOME to "Income",
            TransactionType.TRANSFER to "Transfer"
        )

    private val transactions =
        listOf(
            FinanceTransaction(
                id = "tx-1",
                occurredAt = "2026-12-20T09:15:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 125_050L,
                categoryId = "cat-food",
                accountFromId = "acc-debit",
                comment = "Weekly groceries",
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-2",
                occurredAt = "2026-12-20T18:00:00Z",
                type = TransactionType.INCOME,
                amountMinor = 500_000L,
                categoryId = "cat-salary",
                accountFromId = "acc-debit",
                comment = "Bonus",
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-3",
                occurredAt = "2026-12-19T12:00:00Z",
                type = TransactionType.TRANSFER,
                amountMinor = 100_000L,
                accountFromId = "acc-debit",
                accountToId = "acc-sav",
                comment = "To savings",
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-4",
                occurredAt = "2026-12-19T13:00:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 35_000L,
                accountFromId = "acc-debit",
                comment = "Draft coffee",
                status = TransactionStatus.DRAFT
            ),
            FinanceTransaction(
                id = "tx-5",
                occurredAt = "2025-12-01T10:00:00Z",
                type = TransactionType.INCOME,
                amountMinor = 200_000L,
                accountFromId = "acc-debit",
                comment = "Last year income",
                status = TransactionStatus.CONFIRMED
            )
        )

    @Test
    fun monthProjectionComputesKpiRatioAndDayGroups() {
        val state = OperationsFilterState(periodMode = OperationsPeriodMode.MONTH, periodYear = 2026, periodMonth = 12)
        val proj = OperationsFilterEngine.project(transactions, state, categoryNames, accountNames, typeLabels, utc)

        assertEquals(4, proj.totalInPeriodCount)
        assertEquals(1, proj.draftsCount)
        assertEquals(500_000L, proj.periodSummary.totalIncomeMinor)
        assertEquals(125_050L, proj.periodSummary.netExpenseMinor)
        assertEquals(374_950L, proj.periodSummary.netBalanceMinor)
        assertTrue(proj.hasCashflowData)
        assertEquals(80, proj.incomePct)
        assertEquals(20, proj.expensePct)
        assertEquals(2, proj.dayGroups.size)
        assertEquals("2026-12-20", proj.dayGroups[0].dateKey)
        assertEquals(374_950L, proj.dayGroups[0].dayNetMinor)
        assertEquals("2026-12-19", proj.dayGroups[1].dateKey)
        assertEquals(0L, proj.dayGroups[1].dayNetMinor)
    }

    @Test
    fun allTimeProjectionIncludesPreviousYears() {
        val state = OperationsFilterState(periodMode = OperationsPeriodMode.ALL_TIME)
        val proj = OperationsFilterEngine.project(transactions, state, categoryNames, accountNames, typeLabels, utc)
        assertEquals(5, proj.totalInPeriodCount)
        assertEquals(700_000L, proj.periodSummary.totalIncomeMinor)
    }

    @Test
    fun searchMatchesCommentCategoryAndAmountWithCommaOrDot() {
        val tx = transactions[0]
        assertTrue(OperationsFilterEngine.matchesSearch(tx, "1250,50", "Groceries", "Main Debit", "", "Expense"))
        assertTrue(OperationsFilterEngine.matchesSearch(tx, "1250.50", "Groceries", "Main Debit", "", "Expense"))
        assertTrue(OperationsFilterEngine.matchesSearch(tx, "1 250", "Groceries", "Main Debit", "", "Expense"))
        assertTrue(OperationsFilterEngine.matchesSearch(tx, "groc", "Groceries", "Main Debit", "", "Expense"))
        assertFalse(OperationsFilterEngine.matchesSearch(tx, "9999", "Groceries", "Main Debit", "", "Expense"))
    }

    @Test
    fun accountFilterMatchesBothTransferSourceAndDestination() {
        val state =
            OperationsFilterState(
                periodMode = OperationsPeriodMode.MONTH,
                periodYear = 2026,
                periodMonth = 12,
                accountIdFilter = "acc-sav"
            )
        val proj = OperationsFilterEngine.project(transactions, state, categoryNames, accountNames, typeLabels, utc)
        assertEquals(listOf("tx-3"), proj.filteredTransactions.map { it.id })
        assertEquals(1, proj.activeAdvancedCount)
    }

    @Test
    fun splitTransactionsMatchCategoryFilterAndSearchAndSummary() {
        val splitTx =
            FinanceTransaction(
                id = "tx-split",
                occurredAt = "2026-12-21T14:00:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 50_000L,
                categoryId = null,
                accountFromId = "acc-debit",
                comment = "Hypermarket",
                status = TransactionStatus.CONFIRMED,
                splits =
                listOf(
                    FinanceTransactionSplit("s1", "tx-split", "cat-food", 35_000L, "Apples"),
                    FinanceTransactionSplit("s2", "tx-split", "cat-home", 15_000L, "Detergent")
                )
            )
        val cats = categoryNames + ("cat-home" to "Household")
        val byCat =
            OperationsFilterEngine.project(
                listOf(splitTx),
                OperationsFilterState(
                    periodMode = OperationsPeriodMode.MONTH,
                    periodYear = 2026,
                    periodMonth = 12,
                    categoryIdFilter = "cat-home"
                ),
                cats,
                accountNames,
                typeLabels,
                utc
            )
        assertEquals(listOf("tx-split"), byCat.filteredTransactions.map { it.id })

        val bySplitComment =
            OperationsFilterEngine.project(
                listOf(splitTx),
                OperationsFilterState(
                    periodMode = OperationsPeriodMode.MONTH,
                    periodYear = 2026,
                    periodMonth = 12,
                    searchQuery = "detergent"
                ),
                cats,
                accountNames,
                typeLabels,
                utc
            )
        assertEquals(listOf("tx-split"), bySplitComment.filteredTransactions.map { it.id })

        val rows =
            listOf(
                SplitDraftRow(categoryId = "cat-food", amountInput = "350"),
                SplitDraftRow(categoryId = "cat-home", amountInput = "150")
            )
        assertTrue(computeSplitRowsSummary(rows, 50_000L).matched)
        assertEquals(10_000L, computeSplitRowsSummary(rows, 60_000L).remainderMinor)
        assertEquals(-10_000L, computeSplitRowsSummary(rows, 40_000L).remainderMinor)
        assertFalse(computeSplitRowsSummary(rows, 60_000L).matched)
    }
}
