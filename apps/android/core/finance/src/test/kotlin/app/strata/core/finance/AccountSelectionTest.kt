package app.strata.core.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountSelectionTest {
    private fun acc(
        id: String,
        type: AccountType,
        sortOrder: Int = 0,
        isDefault: Boolean = false,
        isActive: Boolean = true,
        createdAt: String = "2026-01-01T00:00:00.000Z",
        deletedAt: String? = null
    ) = FinanceAccount(
        id = id,
        name = id,
        type = type,
        initialBalanceMinor = 0L,
        creditLimitMinor = 0L,
        isActive = isActive,
        isDefault = isDefault,
        sortOrder = sortOrder,
        createdAt = createdAt,
        deletedAt = deletedAt
    )

    @Test
    fun appliesSmartDefaultPriorityAndIgnoresInactiveOrDeleted() {
        assertEquals(
            "debit-1",
            AccountSelection.pickDefaultAccountId(
                listOf(acc("c", AccountType.CREDIT), acc("debit-1", AccountType.DEBIT, 1))
            )
        )
        assertEquals(
            "cash-1",
            AccountSelection.pickDefaultAccountId(
                listOf(
                    acc("c", AccountType.CREDIT),
                    acc("s", AccountType.SAVINGS, 1),
                    acc("cash-1", AccountType.CASH, 5)
                )
            )
        )
        assertEquals(
            "credit-1",
            AccountSelection.pickDefaultAccountId(
                listOf(
                    acc("d", AccountType.DEPOSIT),
                    acc("s", AccountType.SAVINGS, 1),
                    acc("credit-1", AccountType.CREDIT, 2)
                )
            )
        )
        assertEquals(
            "c-def",
            AccountSelection.pickDefaultAccountId(
                listOf(acc("d", AccountType.DEBIT), acc("c-def", AccountType.CREDIT, 5, isDefault = true))
            )
        )
        assertEquals(
            "cash-1",
            AccountSelection.pickDefaultAccountId(
                listOf(
                    acc("del", AccountType.DEBIT, isDefault = true, deletedAt = "2026-02-01T00:00:00Z"),
                    acc("arch", AccountType.DEBIT, isDefault = true, isActive = false),
                    acc("cash-1", AccountType.CASH, 2)
                )
            )
        )
        assertNull(AccountSelection.pickDefaultAccount(listOf(acc("arch", AccountType.DEBIT, isActive = false))))
    }

    @Test
    fun sortsSelectorWithPrimaryFirstThenSortOrderThenCreatedAt() {
        val list =
            listOf(
                acc("a1", AccountType.DEBIT, sortOrder = 2, createdAt = "2026-01-01T00:00:00Z"),
                acc("a2", AccountType.CREDIT, sortOrder = 0, createdAt = "2026-01-02T00:00:00Z"),
                acc("a3", AccountType.DEBIT, sortOrder = 10, isDefault = true, createdAt = "2026-01-03T00:00:00Z"),
                acc("a4", AccountType.CREDIT, sortOrder = 0, createdAt = "2026-01-01T00:00:00Z")
            )
        assertEquals(listOf("a3", "a4", "a2", "a1"), AccountSelection.sortAccountsForSelector(list).map { it.id })
    }
}
