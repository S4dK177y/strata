package app.strata.feature.capital

import app.strata.core.finance.AccountType
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.model.AppLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapitalLogicTest {
    @Test
    fun portfolioSummaryComputesNetAllocationAndShares() {
        val accounts =
            listOf(
                FinanceAccount("d1", "Debit", AccountType.DEBIT, 0L, 0L, isActive = true),
                FinanceAccount("s1", "Savings", AccountType.SAVINGS, 0L, 0L, isActive = true),
                FinanceAccount("c1", "Credit", AccountType.CREDIT, 0L, 10_000_000L, isActive = true),
                FinanceAccount("old", "Archived", AccountType.DEBIT, 500_000L, 0L, isActive = false)
            )
        val balances = mapOf("d1" to 3_000_000L, "s1" to 5_000_000L, "c1" to -2_000_000L)
        val summary = CapitalLogic.computePortfolioSummary(accounts, balances)

        assertEquals(3_000_000L, summary.liquidMinor)
        assertEquals(5_000_000L, summary.savingsMinor)
        assertEquals(2_000_000L, summary.creditDebtMinor)
        assertEquals(8_000_000L, summary.creditAvailableMinor)
        assertEquals(6_000_000L, summary.netAccountsMinor)
        assertEquals(30, summary.liquidShare)
        assertEquals(50, summary.savingsShare)
        assertEquals(20, summary.debtShare)
        assertEquals(3, summary.activeCount)
    }

    @Test
    fun rateFormattingAndParsingHandleCommaAndBounds() {
        assertEquals("14", CapitalLogic.formatRatePercentInput(0.14))
        assertEquals("19.5", CapitalLogic.formatRatePercentInput(0.195))
        assertEquals("19,5%", CapitalLogic.formatRatePercentBadge(0.195, AppLocale.RU))
        assertEquals("19.5%", CapitalLogic.formatRatePercentBadge(0.195, AppLocale.EN))
        assertEquals(0.215, CapitalLogic.parsePercentRateToDecimal("21,5") ?: -1.0, 0.0001)
        assertNull(CapitalLogic.parsePercentRateToDecimal("105"))
        assertNull(CapitalLogic.parsePercentRateToDecimal("-1"))
    }

    @Test
    fun accountCategoryAndSavingsValidationCatchEdgeCases() {
        assertEquals(
            CapitalFormError.NAME_REQUIRED,
            CapitalLogic.validateAccountInput("  ", AccountType.DEBIT, "0", "0", "", "", "")
        )
        assertEquals(
            CapitalFormError.INVALID_LAST4,
            CapitalLogic.validateAccountInput("Card", AccountType.DEBIT, "100", "0", "", "", "12")
        )
        assertEquals(
            CapitalFormError.INVALID_DAY,
            CapitalLogic.validateAccountInput("Card", AccountType.CREDIT, "0", "100000", "32", "", "1234")
        )
        assertNull(
            CapitalLogic.validateAccountInput("Card", AccountType.CREDIT, "-500.5", "100000", "25", "5000", "1234")
        )
        assertEquals(
            CapitalFormError.INVALID_AMOUNT,
            CapitalLogic.validateCategoryInput("Food", "expense", "0")
        )
        assertNull(CapitalLogic.validateCategoryInput("Salary", "income", "0"))
        assertEquals(
            CapitalFormError.INVALID_RATE,
            CapitalLogic.validateSavingsRuleInput("s1", "120", "0", "1", "")
        )
        assertNull(CapitalLogic.validateSavingsRuleInput("s1", "14", "21", "15", "50000"))
    }

    @Test
    fun defaultInterestCategoryPrefersPassiveInterestOverCashback() {
        val cats =
            listOf(
                FinanceCategory("c1", "Кэшбэк", "income", isPassive = true),
                FinanceCategory("c2", "Проценты по вкладу", "income", isPassive = true),
                FinanceCategory("c3", "Зарплата", "income", isPassive = false)
            )
        assertEquals("c2", CapitalLogic.resolveDefaultInterestCategoryId(cats))
    }
}
