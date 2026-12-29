package app.strata.core.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CashflowForecastEngineTest {
    private val baseDebit =
        FinanceAccount(
            id = "acc-debit",
            name = "Main Debit",
            type = AccountType.DEBIT,
            currency = "RUB",
            initialBalanceMinor = 500_000L,
            creditLimitMinor = 0L,
            isActive = true
        )

    private val baseSavings =
        FinanceAccount(
            id = "acc-sav",
            name = "Promo Vault",
            type = AccountType.SAVINGS,
            currency = "RUB",
            initialBalanceMinor = 12_000_000L,
            creditLimitMinor = 0L,
            isActive = true
        )

    @Test
    fun emptyStateProducesZeroPointsWithoutCashGap() {
        val res =
            CashflowForecastEngine.computeCashflowForecast(
                horizonDays = 30,
                asOfDate = "2026-03-10",
                accounts = emptyList(),
                transactions = emptyList(),
                recurringPayments = emptyList(),
                recurringMarks = emptyList(),
                savingsRules = emptyList(),
                baseCurrency = "RUB"
            )
        assertEquals(0L, res.startingLiquidMinor)
        assertEquals(0L, res.endingLiquidMinor)
        assertFalse(res.hasCashGap)
        assertNull(res.firstCashGapDate)
        assertEquals(31, res.points.size)
        assertTrue(res.events.isEmpty())
    }

    @Test
    fun detectsCashGapAndHonorsPaidAndPartialRecurring() {
        val payments =
            listOf(
                FinanceRecurringPayment(
                    id = "rec-rent",
                    name = "Rent",
                    categoryId = null,
                    accountId = baseDebit.id,
                    amountMinor = 700_000L,
                    dayOfMonth = 25,
                    cadence = RecurringCadence.MONTHLY,
                    matchKeyword = null,
                    isActive = true
                ),
                FinanceRecurringPayment(
                    id = "rec-paid",
                    name = "Internet",
                    categoryId = null,
                    accountId = baseDebit.id,
                    amountMinor = 100_000L,
                    dayOfMonth = 22,
                    cadence = RecurringCadence.MONTHLY,
                    matchKeyword = null,
                    isActive = true
                ),
                FinanceRecurringPayment(
                    id = "rec-partial",
                    name = "Utilities",
                    categoryId = null,
                    accountId = baseDebit.id,
                    amountMinor = 200_000L,
                    dayOfMonth = 20,
                    cadence = RecurringCadence.MONTHLY,
                    matchKeyword = null,
                    isActive = true
                )
            )
        val marks =
            listOf(
                FinanceRecurringPaymentMark(
                    id = "mark-1",
                    recurringPaymentId = "rec-paid",
                    periodKey = "2026-03",
                    markedAt = "2026-03-05T10:00:00Z"
                )
            )
        val txs =
            listOf(
                FinanceTransaction(
                    id = "tx-part",
                    occurredAt = "2026-03-08T10:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = 80_000L,
                    categoryId = null,
                    accountFromId = baseDebit.id,
                    accountToId = null,
                    goalId = null,
                    recurringPaymentId = "rec-partial",
                    comment = "Utilities part",
                    status = TransactionStatus.CONFIRMED
                )
            )

        val res =
            CashflowForecastEngine.computeCashflowForecast(
                horizonDays = 30,
                asOfDate = "2026-03-10",
                accounts = listOf(baseDebit),
                transactions = txs,
                recurringPayments = payments,
                recurringMarks = marks,
                savingsRules = emptyList(),
                baseCurrency = "RUB"
            )

        assertEquals(420_000L, res.startingLiquidMinor)
        assertTrue(res.events.none { it.sourceId == "rec-paid" && it.date.startsWith("2026-03") })
        val partial = res.events.first { it.sourceId == "rec-partial" && it.date.startsWith("2026-03") }
        assertEquals(-120_000L, partial.amountMinor)
        assertTrue(partial.isPartial)
        assertTrue(res.hasCashGap)
        assertEquals("2026-03-25", res.firstCashGapDate)
        assertEquals(-400_000L, res.minBalanceMinor)
        assertEquals(400_000L, res.cashGapShortfallMinor)
    }

    @Test
    fun dropsSavingsPromoRateMidHorizonAndClampsLeapYearDates() {
        val rule =
            FinanceSavingsRule(
                id = "rule-1",
                accountId = baseSavings.id,
                accrualType = SavingsAccrualType.DAILY_BALANCE,
                baseRate = 0.10,
                promoRate = 0.20,
                promoEndDate = "2026-02-28",
                capitalization = false,
                minBalanceOverrideMinor = null,
                payoutDay = 31,
                lastAccruedPeriod = "2026-01"
            )
        val res =
            CashflowForecastEngine.computeCashflowForecast(
                horizonDays = 90,
                asOfDate = "2026-01-15",
                accounts = listOf(baseSavings),
                transactions = emptyList(),
                recurringPayments = emptyList(),
                recurringMarks = emptyList(),
                savingsRules = listOf(rule),
                baseCurrency = "RUB"
            )
        assertEquals(2, res.events.size)
        assertEquals("2026-02-28", res.events[0].date)
        assertEquals(200_000L, res.events[0].amountMinor)
        assertEquals("2026-03-31", res.events[1].date)
        assertEquals(100_000L, res.events[1].amountMinor)

        val ccMin =
            FinanceAccount(
                id = "cc-min",
                name = "MinPay Card",
                type = AccountType.CREDIT,
                currency = "RUB",
                initialBalanceMinor = -120_000L,
                creditLimitMinor = 500_000L,
                isActive = true,
                creditPaymentDueDay = 29,
                creditMinPaymentMinor = 50_000L
            )
        val ccRes =
            CashflowForecastEngine.computeCashflowForecast(
                horizonDays = 90,
                asOfDate = "2024-02-01",
                accounts = listOf(baseDebit, ccMin),
                transactions = emptyList(),
                recurringPayments = emptyList(),
                recurringMarks = emptyList(),
                savingsRules = emptyList(),
                baseCurrency = "RUB"
            )
        assertEquals(500_000L, ccRes.startingLiquidMinor)
        assertEquals(
            listOf("2024-02-29" to -50_000L, "2024-03-29" to -50_000L, "2024-04-29" to -20_000L),
            ccRes.events.map { it.date to it.amountMinor }
        )
    }

    @Test
    fun convertsForeignCurrencyWithExchangeRates() {
        val usdAcc =
            FinanceAccount(
                id = "acc-usd",
                name = "USD Card",
                type = AccountType.DEBIT,
                currency = "USD",
                initialBalanceMinor = 10_000L,
                creditLimitMinor = 0L,
                isActive = true
            )
        val usdRec =
            FinanceRecurringPayment(
                id = "rec-usd",
                name = "Cloud",
                categoryId = null,
                accountId = "acc-usd",
                amountMinor = 2_000L,
                dayOfMonth = 15,
                cadence = RecurringCadence.MONTHLY,
                matchKeyword = null,
                isActive = true
            )
        val fx =
            ExchangeRatesConfig(
                baseCurrency = "RUB",
                ratesMicro = mapOf("USD" to 90_000_000L),
                manualOverridesMicro = emptyMap()
            )
        val res =
            CashflowForecastEngine.computeCashflowForecast(
                horizonDays = 30,
                asOfDate = "2026-04-01",
                accounts = listOf(baseDebit, usdAcc),
                transactions = emptyList(),
                recurringPayments = listOf(usdRec),
                recurringMarks = emptyList(),
                savingsRules = emptyList(),
                baseCurrency = "RUB",
                exchangeRates = fx
            )
        assertEquals(1_400_000L, res.startingLiquidMinor)
        assertEquals(-180_000L, res.events.single().amountMinor)
        assertEquals(1_220_000L, res.endingLiquidMinor)
        assertTrue(res.missingCurrencies.isEmpty())
    }
}
