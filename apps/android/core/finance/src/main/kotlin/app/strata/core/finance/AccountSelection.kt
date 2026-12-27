package app.strata.core.finance

/**
 * Pure-Kotlin 1:1 port of `apps/web/src/lib/account-selection.ts`.
 */
object AccountSelection {
    private val TYPE_PRIORITY =
        mapOf(
            AccountType.DEBIT to 0,
            AccountType.CASH to 1,
            AccountType.CREDIT to 2,
            AccountType.SAVINGS to 3,
            AccountType.DEPOSIT to 4
        )

    private val BASE_COMPARATOR =
        compareBy<FinanceAccount>(
            { it.sortOrder },
            { it.createdAt.orEmpty() },
            { it.id }
        )

    fun sortAccountsForSelector(accounts: List<FinanceAccount>): List<FinanceAccount> = accounts.sortedWith(
        compareByDescending<FinanceAccount> { it.isDefault }.then(BASE_COMPARATOR)
    )

    fun pickDefaultAccount(accounts: List<FinanceAccount>): FinanceAccount? {
        val active = accounts.filter { it.deletedAt == null && it.isActive }
        if (active.isEmpty()) return null

        val explicitDefault = active.filter { it.isDefault }.minWithOrNull(BASE_COMPARATOR)
        if (explicitDefault != null) return explicitDefault

        return active.minWithOrNull(
            compareBy<FinanceAccount> { TYPE_PRIORITY[it.type] ?: 99 }.then(BASE_COMPARATOR)
        )
    }

    fun pickDefaultAccountId(accounts: List<FinanceAccount>): String = pickDefaultAccount(accounts)?.id.orEmpty()
}
