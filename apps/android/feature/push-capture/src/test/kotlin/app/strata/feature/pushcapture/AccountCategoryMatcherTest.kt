package app.strata.feature.pushcapture

import app.strata.core.finance.AccountType
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountCategoryMatcherTest {
    private val accounts =
        listOf(
            MatchableAccount(
                account =
                FinanceAccount(
                    id = "acc-sber",
                    name = "Main Card",
                    type = AccountType.DEBIT,
                    initialBalanceMinor = 100_000,
                    creditLimitMinor = 0L,
                    isActive = true,
                    isDefault = false,
                    sortOrder = 2
                ),
                bankName = "Сбер",
                last4Digits = "4821",
                currency = "RUB"
            ),
            MatchableAccount(
                account =
                FinanceAccount(
                    id = "acc-alfa",
                    name = "Daily",
                    type = AccountType.DEBIT,
                    initialBalanceMinor = 200_000,
                    creditLimitMinor = 0L,
                    isActive = true,
                    isDefault = true,
                    sortOrder = 1
                ),
                bankName = "Alfa-Bank",
                last4Digits = "9901",
                currency = "RUB"
            ),
            MatchableAccount(
                account =
                FinanceAccount(
                    id = "acc-otp",
                    name = "OTP Credit",
                    type = AccountType.CREDIT,
                    initialBalanceMinor = 0,
                    creditLimitMinor = 100_000,
                    isActive = true,
                    isDefault = false,
                    sortOrder = 3
                ),
                bankName = "OTP",
                last4Digits = "3104",
                currency = "RUB"
            )
        )

    private val categories =
        listOf(
            FinanceCategory(id = "cat-food", name = "Продукты", kind = "expense", isPassive = false),
            FinanceCategory(id = "cat-coffee", name = "Кафе", kind = "expense", isPassive = false),
            FinanceCategory(id = "cat-cashback", name = "Кэшбэк", kind = "income", isPassive = true)
        )

    @Test
    fun matchesAccountByLast4FirstThenBankThenDefault() {
        val byLast4 = AccountCategoryMatcher.matchAccount(BankSource.ALFA, "4821", "RUB", accounts)
        assertEquals("acc-sber", byLast4?.account?.id)

        val byBank = AccountCategoryMatcher.matchAccount(BankSource.OTP, null, "RUB", accounts)
        assertEquals("acc-otp", byBank?.account?.id)

        val byDefault = AccountCategoryMatcher.matchAccount(BankSource.SBER, null, "USD", accounts.drop(1))
        assertEquals("acc-alfa", byDefault?.account?.id)
    }

    @Test
    fun matchesCategoryFromHistoryPassiveFlagOrKeywords() {
        val history =
            listOf(
                FinanceTransaction(
                    id = "tx-1",
                    occurredAt = "2026-12-20T10:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = 55_000,
                    categoryId = "cat-coffee",
                    accountFromId = "acc-alfa",
                    comment = "Cofix Арбат",
                    status = TransactionStatus.CONFIRMED
                )
            )
        assertEquals(
            "cat-coffee",
            AccountCategoryMatcher.matchCategoryId(TransactionType.EXPENSE, "COFIX", categories, history)
        )
        assertEquals(
            "cat-food",
            AccountCategoryMatcher.matchCategoryId(TransactionType.EXPENSE, "Пятёрочка", categories, history)
        )
        assertEquals(
            "cat-cashback",
            AccountCategoryMatcher.matchCategoryId(TransactionType.PASSIVE_INCOME, "Бонус", categories, history)
        )
    }
}
