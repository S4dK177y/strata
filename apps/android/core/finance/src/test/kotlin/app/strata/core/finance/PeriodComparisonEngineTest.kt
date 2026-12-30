package app.strata.core.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodComparisonEngineTest {
    private val categories =
        listOf(
            FinanceCategory(id = "groceries", name = "Groceries", kind = "expense", isPassive = false),
            FinanceCategory(id = "coffee", name = "Coffee", kind = "expense", isPassive = false)
        )

    private fun tx(
        id: String,
        occurredAt: String,
        type: TransactionType,
        amountMinor: Long,
        categoryId: String? = null
    ) = FinanceTransaction(
        id = id,
        occurredAt = occurredAt,
        type = type,
        amountMinor = amountMinor,
        categoryId = categoryId,
        accountFromId = if (type == TransactionType.EXPENSE) "acc-1" else null,
        accountToId = if (type == TransactionType.INCOME) "acc-1" else null,
        comment = id,
        status = TransactionStatus.CONFIRMED
    )

    @Test
    fun `resolves January MoM wrap and forces YoY in year mode`() {
        assertEquals(
            ComparisonBaseline(2025, 12, ComparisonMode.MOM),
            PeriodComparisonEngine.resolveComparisonPeriod(2026, 1, ComparisonMode.MOM)
        )
        assertEquals(
            ComparisonBaseline(2026, 11, ComparisonMode.MOM),
            PeriodComparisonEngine.resolveComparisonPeriod(2026, 12, ComparisonMode.MOM)
        )
        assertEquals(
            ComparisonBaseline(2025, 6, ComparisonMode.YOY),
            PeriodComparisonEngine.resolveComparisonPeriod(2026, 6, ComparisonMode.YOY)
        )
        assertEquals(
            ComparisonBaseline(2025, null, ComparisonMode.YOY),
            PeriodComparisonEngine.resolveComparisonPeriod(2026, null, ComparisonMode.MOM)
        )
    }

    @Test
    fun `computes deltas with inverted polarity and formatting`() {
        val inc = PeriodComparisonEngine.computeMetricDelta(20_000_000L, 10_000_000L, false)
        assertEquals(100.0, inc.percentChange!!, 1e-6)
        assertEquals(DeltaSentiment.POSITIVE, inc.sentiment)
        assertEquals("+100%", PeriodComparisonEngine.formatDeltaPercent(inc, "New"))

        val expDrop = PeriodComparisonEngine.computeMetricDelta(3_000_000L, 4_000_000L, true)
        assertEquals(-25.0, expDrop.percentChange!!, 1e-6)
        assertEquals(DeltaSentiment.POSITIVE, expDrop.sentiment)
        assertEquals("−25%", PeriodComparisonEngine.formatDeltaPercent(expDrop, "New"))

        val expUp = PeriodComparisonEngine.computeMetricDelta(4_500_000L, 4_000_000L, true)
        assertEquals(12.5, expUp.percentChange!!, 1e-6)
        assertEquals(DeltaSentiment.NEGATIVE, expUp.sentiment)
        assertEquals("+12,5%", PeriodComparisonEngine.formatDeltaPercent(expUp, "Новое", isRussian = true))

        val fresh = PeriodComparisonEngine.computeMetricDelta(500_000L, 0L, true)
        assertTrue(fresh.isNew)
        assertNull(fresh.percentChange)
        assertEquals(DeltaSentiment.NEGATIVE, fresh.sentiment)
        assertEquals("New", PeriodComparisonEngine.formatDeltaPercent(fresh, "New"))

        val flat = PeriodComparisonEngine.computeMetricDelta(0L, 0L, false)
        assertFalse(flat.isNew)
        assertEquals(0.0, flat.percentChange!!, 1e-6)
        assertEquals(DeltaSentiment.NEUTRAL, flat.sentiment)
        assertEquals("0%", PeriodComparisonEngine.formatDeltaPercent(flat, "New"))
    }

    @Test
    fun `matches TS golden values for MoM and YoY comparison`() {
        val txs =
            listOf(
                tx("c-inc", "2026-12-05T10:00:00Z", TransactionType.INCOME, 20_000_000L),
                tx("c-groc", "2026-12-06T10:00:00Z", TransactionType.EXPENSE, 3_000_000L, "groceries"),
                tx("c-cof", "2026-12-07T10:00:00Z", TransactionType.EXPENSE, 500_000L, "coffee"),
                tx("m-inc", "2026-11-05T10:00:00Z", TransactionType.INCOME, 10_000_000L),
                tx("m-groc", "2026-11-06T10:00:00Z", TransactionType.EXPENSE, 4_000_000L, "groceries"),
                tx("y-inc", "2025-12-05T10:00:00Z", TransactionType.INCOME, 16_000_000L),
                tx("y-groc", "2025-12-06T10:00:00Z", TransactionType.EXPENSE, 2_000_000L, "groceries")
            )

        val mom = PeriodComparisonEngine.computePeriodComparison(categories, txs, 2026, 12, ComparisonMode.MOM)
        assertTrue(mom.hasBaselineData)
        assertEquals(100.0, mom.income.percentChange!!, 1e-6)
        assertEquals(-12.5, mom.netExpense.percentChange!!, 1e-6)
        assertEquals(22.5, mom.savingsRateDeltaPp!!, 1e-6)
        assertEquals(-25.0, mom.categoryDeltas["groceries"]!!.percentChange!!, 1e-6)
        assertTrue(mom.categoryDeltas["coffee"]!!.isNew)
        assertEquals("+22,5 п.п.", PeriodComparisonEngine.formatDeltaPp(22.5, "п.п.", isRussian = true))

        val yoy = PeriodComparisonEngine.computePeriodComparison(categories, txs, 2026, 12, ComparisonMode.YOY)
        assertEquals(25.0, yoy.income.percentChange!!, 1e-6)
        assertEquals(75.0, yoy.netExpense.percentChange!!, 1e-6)
        assertEquals(-5.0, yoy.savingsRateDeltaPp!!, 1e-6)
        assertEquals(50.0, yoy.categoryDeltas["groceries"]!!.percentChange!!, 1e-6)
    }
}
