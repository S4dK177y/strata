package app.strata.feature.pushcapture

import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantRuleEngineTest {
    private val groceries =
        FinanceCategory(id = "cat-groceries", name = "Продукты", kind = "expense", isPassive = false)
    private val office =
        FinanceCategory(id = "cat-office", name = "Офис", kind = "expense", isPassive = false)
    private val salary =
        FinanceCategory(id = "cat-salary", name = "Зарплата", kind = "income", isPassive = false)

    @Test
    fun `custom merchant rule overrides history and keyword heuristics`() {
        val history =
            listOf(
                FinanceTransaction(
                    id = "tx-1",
                    occurredAt = "2026-12-01T12:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = 50000L,
                    categoryId = groceries.id,
                    comment = "ВкусВилл",
                    status = TransactionStatus.CONFIRMED
                )
            )
        val rules =
            listOf(
                MerchantCategoryRule(
                    id = "r1",
                    pattern = "ВкусВилл",
                    categoryId = office.id,
                    matchType = MerchantMatchMode.CONTAINS
                )
            )

        val matched =
            AccountCategoryMatcher.matchCategoryId(
                type = TransactionType.EXPENSE,
                merchant = "ВкусВилл",
                categories = listOf(groceries, office, salary),
                recentTransactions = history,
                merchantRules = rules
            )
        assertEquals(office.id, matched)
    }

    @Test
    fun `normalizes yo to e and ignores case`() {
        val rules =
            listOf(
                MerchantCategoryRule(
                    id = "r1",
                    pattern = "пятёрочка",
                    categoryId = office.id,
                    matchType = MerchantMatchMode.EXACT
                )
            )
        val matched =
            MerchantRuleEngine.matchCategoryId(
                rules = rules,
                merchant = "  ПЯТЕРОЧКА  ",
                rawText = "",
                allowedCategoryIds = setOf(office.id)
            )
        assertEquals(office.id, matched)
    }

    @Test
    fun `supports starts with and exact and contains rawText fallback`() {
        val startsWith =
            MerchantCategoryRule(
                id = "s",
                pattern = "ozon",
                categoryId = office.id,
                matchType = MerchantMatchMode.STARTS_WITH
            )
        val exact =
            MerchantCategoryRule(
                id = "e",
                pattern = "ozon",
                categoryId = office.id,
                matchType = MerchantMatchMode.EXACT
            )
        val contains =
            MerchantCategoryRule(
                id = "c",
                pattern = "vkusvill",
                categoryId = office.id,
                matchType = MerchantMatchMode.CONTAINS
            )

        assertTrue(MerchantRuleEngine.matches(startsWith, merchant = "Ozon Fresh"))
        assertEquals(false, MerchantRuleEngine.matches(startsWith, merchant = "Shop Ozon"))
        assertTrue(MerchantRuleEngine.matches(exact, merchant = "Ozon"))
        assertEquals(false, MerchantRuleEngine.matches(exact, merchant = "Ozon Fresh"))
        assertTrue(MerchantRuleEngine.matches(contains, merchant = "", rawText = "Покупка 850 ₽ VKUSVILL"))
    }

    @Test
    fun `skips disabled rules and wrong kind or deleted categories`() {
        val rules =
            listOf(
                MerchantCategoryRule(id = "disabled", pattern = "вкусвилл", categoryId = office.id, enabled = false),
                MerchantCategoryRule(id = "wrong-kind", pattern = "вкусвилл", categoryId = salary.id),
                MerchantCategoryRule(id = "deleted", pattern = "вкусвилл", categoryId = "cat-deleted")
            )
        val matched =
            AccountCategoryMatcher.matchCategoryId(
                type = TransactionType.EXPENSE,
                merchant = "ВкусВилл",
                categories = listOf(groceries, office, salary),
                recentTransactions = emptyList(),
                merchantRules = rules
            )
        // Falls back to built-in heuristic ("вкусвилл" -> Продукты)
        assertEquals(groceries.id, matched)
    }

    @Test
    fun `first matching enabled rule wins`() {
        val rules =
            listOf(
                MerchantCategoryRule(id = "first", pattern = "вкус", categoryId = office.id),
                MerchantCategoryRule(id = "second", pattern = "вкусвилл", categoryId = groceries.id)
            )
        val matched =
            MerchantRuleEngine.matchCategoryId(
                rules = rules,
                merchant = "ВкусВилл",
                rawText = "",
                allowedCategoryIds = setOf(office.id, groceries.id)
            )
        assertEquals(office.id, matched)
    }

    @Test
    fun `json roundtrip and malformed json resilience`() {
        val rules =
            listOf(
                MerchantCategoryRule(
                    id = "r1",
                    pattern = "ВкусВилл",
                    categoryId = office.id,
                    matchType = MerchantMatchMode.STARTS_WITH,
                    enabled = false
                )
            )
        val encoded = MerchantRuleEngine.encodeRules(rules)
        assertEquals(rules, MerchantRuleEngine.decodeRules(encoded))
        assertTrue(MerchantRuleEngine.decodeRules("not-json").isEmpty())
        assertTrue(MerchantRuleEngine.decodeRules(null).isEmpty())
        assertNull(MerchantRuleEngine.validatePattern("ВкусВилл"))
        assertEquals("empty", MerchantRuleEngine.validatePattern("   "))
    }
}
