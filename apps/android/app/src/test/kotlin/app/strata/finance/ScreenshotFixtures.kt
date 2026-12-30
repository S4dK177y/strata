package app.strata.finance

import app.strata.core.data.UserPreferences
import app.strata.core.database.AccountEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.finance.AccountType
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.ComparisonMode
import app.strata.core.finance.DebtsEngine
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.GoalPriority
import app.strata.core.finance.GoalsEngine
import app.strata.core.finance.PeriodComparisonEngine
import app.strata.core.finance.RecurringCadence
import app.strata.core.finance.RecurringEngine
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import app.strata.core.finance.WrappedEngine
import app.strata.core.finance.YearlyWrappedReport
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.ThemeMode
import app.strata.core.network.WrappedSettingsDto
import app.strata.core.security.AppLockSettings
import app.strata.feature.capital.CapitalPortfolioSummary
import app.strata.feature.capital.CapitalTab
import app.strata.feature.capital.CapitalUiState
import app.strata.feature.operations.OperationsFilterState
import app.strata.feature.operations.OperationsPeriodMode
import app.strata.feature.operations.OperationsUiState
import app.strata.feature.plans.PlansTab
import app.strata.feature.plans.PlansUiState

internal object ScreenshotFixtures {
    const val AS_OF_DATE = "2026-12-15"
    private const val YEAR = 2026
    private const val MONTH = 12
    private const val USER_ID = "user-snapshot-1"
    private const val STAMP = "2026-12-15T10:00:00Z"

    fun accounts(locale: AppLocale): List<FinanceAccount> {
        val isRu = locale == AppLocale.RU
        return listOf(
            FinanceAccount(
                id = "acc-debit",
                name = if (isRu) "Основная карта" else "Main Card",
                type = AccountType.DEBIT,
                initialBalanceMinor = 12_500_000L,
                creditLimitMinor = 0L,
                isActive = true,
                isDefault = true,
                sortOrder = 0
            ),
            FinanceAccount(
                id = "acc-savings",
                name = if (isRu) "Накопительный" else "Savings",
                type = AccountType.SAVINGS,
                initialBalanceMinor = 25_000_000L,
                creditLimitMinor = 0L,
                isActive = true,
                isDefault = false,
                sortOrder = 1
            ),
            FinanceAccount(
                id = "acc-credit",
                name = if (isRu) "Кредитная карта" else "Credit Card",
                type = AccountType.CREDIT,
                initialBalanceMinor = -2_500_000L,
                creditLimitMinor = 10_000_000L,
                isActive = true,
                isDefault = false,
                sortOrder = 2,
                creditPaymentDueDay = 25,
                creditGraceEndDate = "2027-01-25",
                creditMinPaymentMinor = 250_000L
            )
        )
    }

    fun categories(locale: AppLocale): List<FinanceCategory> {
        val isRu = locale == AppLocale.RU
        return listOf(
            FinanceCategory("cat-groc", if (isRu) "Продукты" else "Groceries", "expense", false, 4_000_000L),
            FinanceCategory("cat-cafe", if (isRu) "Кафе" else "Dining", "expense", false, 1_500_000L),
            FinanceCategory("cat-trans", if (isRu) "Транспорт" else "Transport", "expense", false, 1_000_000L),
            FinanceCategory("cat-salary", if (isRu) "Зарплата" else "Salary", "income", false, null)
        )
    }

    fun transactions(locale: AppLocale): List<FinanceTransaction> {
        val isRu = locale == AppLocale.RU
        return listOf(
            FinanceTransaction(
                id = "tx-inc-curr",
                occurredAt = "2026-12-05T10:00:00Z",
                type = TransactionType.INCOME,
                amountMinor = 20_000_000L,
                categoryId = "cat-salary",
                accountToId = "acc-debit",
                comment = if (isRu) "Зарплата" else "Salary",
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-groc-curr",
                occurredAt = "2026-12-10T18:30:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 3_000_000L,
                categoryId = "cat-groc",
                accountFromId = "acc-debit",
                comment = if (isRu) "ВкусВилл" else "Groceries market",
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-cafe-curr",
                occurredAt = "2026-12-12T13:15:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 850_000L,
                categoryId = "cat-cafe",
                accountFromId = "acc-credit",
                comment = if (isRu) "Кофейня" else "Coffee roasters",
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-draft",
                occurredAt = "2026-12-14T20:00:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 120_000L,
                categoryId = "cat-trans",
                accountFromId = "acc-debit",
                comment = if (isRu) "Такси" else "Taxi ride",
                status = TransactionStatus.DRAFT
            ),
            FinanceTransaction(
                id = "tx-inc-prev",
                occurredAt = "2026-11-05T10:00:00Z",
                type = TransactionType.INCOME,
                amountMinor = 10_000_000L,
                categoryId = "cat-salary",
                accountToId = "acc-debit",
                comment = if (isRu) "Зарплата" else "Salary",
                status = TransactionStatus.CONFIRMED
            ),
            FinanceTransaction(
                id = "tx-groc-prev",
                occurredAt = "2026-11-11T17:00:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 4_000_000L,
                categoryId = "cat-groc",
                accountFromId = "acc-debit",
                comment = if (isRu) "Продукты" else "Groceries",
                status = TransactionStatus.CONFIRMED
            )
        )
    }

    fun overviewSnapshot(locale: AppLocale): OverviewSnapshot {
        val accs = accounts(locale)
        val cats = categories(locale)
        val txs = transactions(locale)
        val balances = BalancesEngine.computeAllAccountBalances(accs, txs)
        val creditSummary = BalancesEngine.computeCreditCardSummary(accs, balances, AS_OF_DATE)
        val netWorth = BalancesEngine.computeNetWorth(accs, balances, 0L)
        val safeToSpend = BalancesEngine.computeSafeToSpend(accs, balances, 500_000L)
        val periodSummary = BalancesEngine.computePeriodSummary(txs, YEAR, MONTH)
        val comparison =
            PeriodComparisonEngine.computePeriodComparison(cats, txs, YEAR, MONTH, ComparisonMode.MOM)
        val monthly = BalancesEngine.computeMonthlySeries(accs, txs, emptyList(), YEAR)
        val breakdown =
            BalancesEngine.computeCategoryBreakdown(cats, txs, YEAR, MONTH)
                .filter { it.netSpentMinor > 0L }
                .sortedByDescending { it.netSpentMinor }

        return OverviewSnapshot(
            userId = USER_ID,
            displayName = if (locale == AppLocale.RU) "Алексей" else "Alex",
            email = "alex@strata.local",
            baseCurrency = "RUB",
            netWorthMinor = netWorth,
            safeToSpendMinor = safeToSpend,
            creditDebtMinor = creditSummary.totalDebtMinor,
            creditSummary = creditSummary,
            accounts = accs,
            balances = balances,
            convertedBalances = balances,
            categories = cats,
            periodState = OverviewPeriodState(OverviewPeriodMode.MONTH, YEAR, MONTH, ComparisonMode.MOM),
            periodSummary = periodSummary,
            periodComparison = comparison,
            monthlySeries = monthly,
            categoryBreakdown = breakdown,
            recentTransactions = txs.take(4),
            accountsCount = accs.size,
            categoriesCount = cats.size,
            transactionsCount = txs.size
        )
    }

    fun operationsState(locale: AppLocale): OperationsUiState {
        val accs = accounts(locale)
        val cats = categories(locale)
        val txs = transactions(locale)
        val balances = BalancesEngine.computeAllAccountBalances(accs, txs)
        return OperationsUiState(
            filterState = OperationsFilterState(OperationsPeriodMode.MONTH, YEAR, MONTH),
            accounts = accs,
            accountBalances = balances,
            accountCurrencies = accs.associate { it.id to "RUB" },
            categories = cats,
            transactions = txs
        )
    }

    fun capitalState(locale: AppLocale): CapitalUiState {
        val accs = accounts(locale)
        val cats = categories(locale)
        val txs = transactions(locale)
        val balances = BalancesEngine.computeAllAccountBalances(accs, txs)
        val entities =
            accs.map { a ->
                AccountEntity(
                    id = a.id,
                    userId = USER_ID,
                    name = a.name,
                    type = a.type.wireName,
                    currency = "RUB",
                    initialBalanceMinor = a.initialBalanceMinor,
                    creditLimitMinor = a.creditLimitMinor,
                    bankName = null,
                    last4Digits = "4242",
                    isActive = a.isActive,
                    isDefault = a.isDefault,
                    creditPaymentDueDay = a.creditPaymentDueDay,
                    creditGraceEndDate = a.creditGraceEndDate,
                    creditMinPaymentMinor = a.creditMinPaymentMinor,
                    sortOrder = a.sortOrder,
                    createdAt = STAMP,
                    updatedAt = STAMP,
                    deletedAt = null
                )
            }
        val catEntities =
            cats.mapIndexed { idx, c ->
                CategoryEntity(
                    id = c.id,
                    userId = USER_ID,
                    name = c.name,
                    kind = c.kind,
                    isPassive = c.isPassive,
                    monthlyLimitMinor = c.monthlyLimitMinor,
                    icon = null,
                    color = null,
                    hint = null,
                    sortOrder = idx,
                    createdAt = STAMP,
                    updatedAt = STAMP,
                    deletedAt = null
                )
            }
        val breakdown =
            BalancesEngine.computeCategoryBreakdown(cats, txs, YEAR, MONTH).associateBy { it.categoryId }
        return CapitalUiState(
            userId = USER_ID,
            baseCurrency = "RUB",
            selectedTab = CapitalTab.ACCOUNTS,
            asOfDate = AS_OF_DATE,
            accountEntities = entities,
            accounts = accs,
            accountBalances = balances,
            accountCurrencies = accs.associate { it.id to "RUB" },
            portfolioSummary =
            CapitalPortfolioSummary(
                liquidMinor = 28_000_000L,
                savingsMinor = 25_000_000L,
                creditDebtMinor = 2_500_000L,
                creditAvailableMinor = 7_500_000L,
                netAccountsMinor = 50_500_000L,
                liquidShare = 50,
                savingsShare = 45,
                debtShare = 5,
                hasCreditCards = true,
                activeCount = accs.size
            ),
            categoryEntities = catEntities,
            categories = cats,
            categoryBreakdownById = breakdown,
            monthlyBudgetSpentMinor = 3_850_000L,
            monthlyBudgetLimitMinor = 6_500_000L
        )
    }

    fun plansState(locale: AppLocale): PlansUiState {
        val isRu = locale == AppLocale.RU
        val accs = accounts(locale)
        val cats = categories(locale)
        val txs = transactions(locale)
        val balances = BalancesEngine.computeAllAccountBalances(accs, txs)
        val recurring =
            listOf(
                FinanceRecurringPayment(
                    id = "rec-1",
                    name = if (isRu) "Аренда" else "Rent",
                    amountMinor = 4_500_000L,
                    cadence = RecurringCadence.MONTHLY,
                    dayOfMonth = 20,
                    categoryId = null,
                    accountId = "acc-debit",
                    isActive = true
                )
            )
        val goals =
            listOf(
                FinanceGoal(
                    id = "goal-1",
                    name = if (isRu) "Отпуск" else "Vacation",
                    priority = GoalPriority.HIGH,
                    targetAmountMinor = 15_000_000L,
                    initialAmountMinor = 6_000_000L,
                    monthlyPlanMinor = 1_500_000L,
                    storageAccountId = "acc-savings"
                )
            )
        val debts = emptyList<FinanceDebt>()
        return PlansUiState(
            userId = USER_ID,
            baseCurrency = "RUB",
            selectedTab = PlansTab.GOALS,
            recurringYear = YEAR,
            recurringMonth = MONTH,
            asOfDate = AS_OF_DATE,
            accounts = accs,
            accountCurrencies = accs.associate { it.id to "RUB" },
            balances = balances,
            categories = cats,
            recurringPayments = recurring,
            transactions = txs,
            recurringSummary =
            RecurringEngine.evaluateRecurringPayments(
                payments = recurring,
                marks = emptyList(),
                transactions = txs,
                year = YEAR,
                month = MONTH,
                asOfDate = AS_OF_DATE
            ),
            goalsSummary =
            GoalsEngine.computeGoalsPortfolioSummary(
                goals = goals,
                accounts = accs,
                savingsRules = emptyList(),
                balances = balances,
                transactions = txs,
                goalTransfers = emptyList(),
                asOfDate = AS_OF_DATE
            ),
            debtsSummary = DebtsEngine.computeDebtsLedger(debts, txs, AS_OF_DATE)
        )
    }

    fun wrappedReport(locale: AppLocale): YearlyWrappedReport {
        val accs = accounts(locale)
        val cats = categories(locale)
        val txs = transactions(locale)
        return WrappedEngine.computeYearlyWrapped(
            year = YEAR,
            accounts = accs,
            categories = cats,
            transactions = txs,
            debts = emptyList(),
            currentNetWorthMinor = 52_000_000L
        )
    }

    fun userPreferences(isDark: Boolean, privacyBlur: Boolean = false): UserPreferences = UserPreferences(
        themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT,
        accentPalette = AccentPalette.EMERALD,
        privacyBlur = privacyBlur
    )

    fun appLockSettings(): AppLockSettings = AppLockSettings()

    fun wrappedSettings(): WrappedSettingsDto = WrappedSettingsDto()
}
