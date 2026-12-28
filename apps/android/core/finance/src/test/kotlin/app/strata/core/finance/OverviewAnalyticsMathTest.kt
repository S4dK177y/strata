package app.strata.core.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewAnalyticsMathTest {
    private fun point(month: Int, inc: Long, exp: Long, nw: Long? = null): MonthlySeriesPoint = MonthlySeriesPoint(
        month = month,
        incomeMinor = inc,
        passiveIncomeMinor = 0L,
        netExpenseMinor = exp,
        netBalanceMinor = inc - exp,
        savingsRate = if (inc > 0L) (inc - exp).toDouble() / inc.toDouble() else 0.0,
        netWorthMinor = nw
    )

    @Test
    fun compactAxisFormattingHandlesZeroNegativeAndHugeAmounts() {
        assertEquals("0", OverviewAnalyticsMath.formatCompactAxisAmount(0L, isRu = false))
        assertEquals("500", OverviewAnalyticsMath.formatCompactAxisAmount(50_000L, isRu = true))
        assertEquals("12.5k", OverviewAnalyticsMath.formatCompactAxisAmount(1_250_000L, isRu = false))
        assertEquals("12,5 тыс", OverviewAnalyticsMath.formatCompactAxisAmount(1_250_000L, isRu = true))
        assertEquals("−1.2M", OverviewAnalyticsMath.formatCompactAxisAmount(-120_000_000L, isRu = false))
        assertEquals("5 млрд", OverviewAnalyticsMath.formatCompactAxisAmount(500_000_000_000L, isRu = true))
    }

    @Test
    fun cashflowCeilingAndNetWorthBoundsHandleEmptySingleAndNegativeCases() {
        assertEquals(100L, OverviewAnalyticsMath.computeCashflowCeilingMinor(emptyList()))
        val ceiling =
            OverviewAnalyticsMath.computeCashflowCeilingMinor(
                listOf(point(1, 14_000_000L, 6_000_000L), point(2, 1_000_000L, 18_500_000L))
            )
        assertTrue(ceiling >= 18_500_000L)

        assertNull(OverviewAnalyticsMath.computeNetWorthBounds(listOf(point(1, 0L, 0L, null))))
        val single = OverviewAnalyticsMath.computeNetWorthBounds(listOf(point(1, 1000L, 500L, 500_000L)))
        assertNotNull(single)
        assertTrue(single!!.first < 500_000L && single.second > 500_000L)

        val negative =
            OverviewAnalyticsMath.computeNetWorthBounds(
                listOf(point(1, 0L, 10_000L, -500_000L), point(2, 0L, 20_000L, -100_000L))
            )
        assertNotNull(negative)
        assertTrue(negative!!.first < -500_000L && negative.second > -100_000L)
    }

    @Test
    fun donutSlicesHandleZeroOneAndOverflowingCategories() {
        assertTrue(OverviewAnalyticsMath.buildDonutSlices(emptyList(), "Other").isEmpty())

        val one =
            OverviewAnalyticsMath.buildDonutSlices(
                listOf(CategoryBreakdownItem("c1", "Food", 50_000L, null, null, 1.0, false)),
                "Other"
            )
        assertEquals(1, one.size)
        assertEquals(360f, one[0].sweepDegrees, 0.01f)

        val eight =
            (1..8).map { idx ->
                CategoryBreakdownItem("c$idx", "Cat $idx", (9 - idx) * 10_000L, null, null, 0.0, false)
            }
        val slices = OverviewAnalyticsMath.buildDonutSlices(eight, "Other", maxNamedSlices = 5)
        assertEquals(6, slices.size)
        assertTrue(slices.last().isOther)
        assertNull(slices.last().categoryId)
        assertEquals(360f, slices.sumOf { it.sweepDegrees.toDouble() }.toFloat(), 0.05f)
    }

    @Test
    fun savingsRateFormattingHandlesSignsAndNonFinite() {
        assertEquals("+32%", OverviewAnalyticsMath.formatSavingsRatePercent(0.324))
        assertEquals("−15%", OverviewAnalyticsMath.formatSavingsRatePercent(-0.148))
        assertEquals("0%", OverviewAnalyticsMath.formatSavingsRatePercent(0.0))
        assertEquals("0%", OverviewAnalyticsMath.formatSavingsRatePercent(Double.NaN))
        assertEquals("0%", OverviewAnalyticsMath.formatSavingsRatePercent(Double.POSITIVE_INFINITY))
    }

    @Test
    fun creditCoverageAndShortDueDateHandleEdgeCases() {
        val base =
            CreditCardSummary(
                hasCreditCards = true,
                totalLimitMinor = 100_000L,
                totalAvailableMinor = 80_000L,
                totalDebtMinor = 0L,
                totalMinPaymentMinor = 0L,
                liquidMinor = 0L,
                savingsMinor = 0L,
                totalOwnBufferMinor = 0L,
                shortfallMinor = 0L,
                coverageStatus = CreditCoverageStatus.NO_DEBT,
                nextDueDate = "2027-01-25",
                daysUntilDue = 28
            )
        assertEquals(100, OverviewAnalyticsMath.computeCreditCoveragePercent(base))
        assertEquals(
            100,
            OverviewAnalyticsMath.computeCreditCoveragePercent(
                base.copy(totalDebtMinor = 20_000L, totalOwnBufferMinor = 50_000L)
            )
        )
        assertEquals(
            40,
            OverviewAnalyticsMath.computeCreditCoveragePercent(
                base.copy(totalDebtMinor = 50_000L, totalOwnBufferMinor = 20_000L)
            )
        )
        assertEquals(
            0,
            OverviewAnalyticsMath.computeCreditCoveragePercent(
                base.copy(totalDebtMinor = 50_000L, totalOwnBufferMinor = -5_000L)
            )
        )

        assertEquals("25 Jan", OverviewAnalyticsMath.formatShortDueDate("2027-01-25", isRussian = false))
        assertEquals("25 янв", OverviewAnalyticsMath.formatShortDueDate("2027-01-25", isRussian = true))
        assertEquals("invalid", OverviewAnalyticsMath.formatShortDueDate("invalid", isRussian = false))
    }
}
