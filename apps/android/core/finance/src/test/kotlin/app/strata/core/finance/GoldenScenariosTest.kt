package app.strata.core.finance

import java.io.File
import java.math.BigInteger
import kotlin.math.floor
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@Serializable
private data class GoldenBundle(
    val asOfDate: String,
    val year: Int,
    val month: Int,
    val unpaidActiveRecurringMinor: Long,
    val accounts: List<FinanceAccount>,
    val categories: List<FinanceCategory>,
    val savingsRules: List<FinanceSavingsRule>,
    val goals: List<FinanceGoal>,
    val goalTransfers: List<FinanceGoalTransfer>,
    val recurringPayments: List<FinanceRecurringPayment>,
    val recurringPaymentMarks: List<FinanceRecurringPaymentMark>,
    val debts: List<FinanceDebt>,
    val transactions: List<FinanceTransaction>
)

class GoldenScenariosTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun loadGolden(): Pair<GoldenBundle, kotlinx.serialization.json.JsonObject> {
        val candidates =
            listOf(
                File("../../../../packages/finance-core/test-vectors/golden-scenarios.json"),
                File("packages/finance-core/test-vectors/golden-scenarios.json")
            )
        val file = candidates.firstOrNull { it.exists() } ?: error("golden-scenarios.json not found")
        val raw = file.readText(Charsets.UTF_8)
        val bundle = json.decodeFromString<GoldenBundle>(raw)
        val expected = json.parseToJsonElement(raw).jsonObject["expected"]!!.jsonObject
        return bundle to expected
    }

    @Test
    fun computesExactAccountBalancesAcrossAll11TypesAndIgnoresDrafts() {
        val (g, expected) = loadGolden()
        val balances = BalancesEngine.computeAllAccountBalances(g.accounts, g.transactions)
        val expectedBalances = expected["accountBalances"]!!.jsonObject
        for ((accId, expVal) in expectedBalances) {
            assertEquals("Balance mismatch for $accId", expVal.jsonPrimitive.long, balances[accId])
        }
        val creditAcc = g.accounts.first { it.id == "acc-alfa-cred" }
        assertEquals(
            expected["creditCardDebtMinor"]!!.jsonPrimitive.long,
            BalancesEngine.computeCreditCardDebt(g.accounts, balances)
        )
        assertEquals(
            expected["creditCardAvailableMinor"]!!.jsonPrimitive.long,
            BalancesEngine.computeCreditCardAvailable(creditAcc, balances["acc-alfa-cred"] ?: 0L)
        )
    }

    @Test
    fun computesNetWorthSafeToSpendAndFifoDebtLedger() {
        val (g, expected) = loadGolden()
        val balances = BalancesEngine.computeAllAccountBalances(g.accounts, g.transactions)
        val debtsLedger = DebtsEngine.computeDebtsLedger(g.debts, g.transactions)
        val expDebts = expected["debts"]!!.jsonObject

        assertEquals(expDebts["totalLentRemainingMinor"]!!.jsonPrimitive.long, debtsLedger.totalLentRemainingMinor)
        assertEquals(
            expDebts["totalBorrowedRemainingMinor"]!!.jsonPrimitive.long,
            debtsLedger.totalBorrowedRemainingMinor
        )
        assertEquals(expDebts["netDebtBalanceMinor"]!!.jsonPrimitive.long, debtsLedger.netDebtBalanceMinor)
        assertEquals(expDebts["openCount"]!!.jsonPrimitive.int, debtsLedger.openCount)
        assertEquals(expDebts["closedCount"]!!.jsonPrimitive.int, debtsLedger.closedCount)

        val byIdExpected = expDebts["byIdRemaining"]!!.jsonObject
        for (row in debtsLedger.rows) {
            assertEquals(byIdExpected[row.debtId]!!.jsonPrimitive.long, row.remainingMinor)
        }

        val netWorth = BalancesEngine.computeNetWorth(g.accounts, balances, debtsLedger.totalBorrowedRemainingMinor)
        val safeToSpend = BalancesEngine.computeSafeToSpend(g.accounts, balances, g.unpaidActiveRecurringMinor)
        val safeToSpendFull =
            BalancesEngine.computeSafeToSpend(
                g.accounts,
                balances,
                g.unpaidActiveRecurringMinor,
                SafeToSpendCreditMode.DEDUCT_FULL_DEBT
            )
        assertEquals(expected["netWorthMinor"]!!.jsonPrimitive.long, netWorth)
        assertEquals(expected["safeToSpendMinor"]!!.jsonPrimitive.long, safeToSpend)
        assertEquals(expected["safeToSpendFullDebtMinor"]!!.jsonPrimitive.long, safeToSpendFull)
    }

    @Test
    fun computesNetPeriodSummaryAndCategoryBreakdown() {
        val (g, expected) = loadGolden()
        val summary = BalancesEngine.computePeriodSummary(g.transactions, g.year, g.month)
        val expPeriod = expected["period"]!!.jsonObject

        assertEquals(expPeriod["activeIncomeMinor"]!!.jsonPrimitive.long, summary.activeIncomeMinor)
        assertEquals(expPeriod["passiveIncomeMinor"]!!.jsonPrimitive.long, summary.passiveIncomeMinor)
        assertEquals(expPeriod["totalIncomeMinor"]!!.jsonPrimitive.long, summary.totalIncomeMinor)
        assertEquals(expPeriod["grossExpenseMinor"]!!.jsonPrimitive.long, summary.grossExpenseMinor)
        assertEquals(expPeriod["compensationMinor"]!!.jsonPrimitive.long, summary.compensationMinor)
        assertEquals(expPeriod["netExpenseMinor"]!!.jsonPrimitive.long, summary.netExpenseMinor)
        assertEquals(expPeriod["netBalanceMinor"]!!.jsonPrimitive.long, summary.netBalanceMinor)
        assertEquals(expPeriod["transactionCount"]!!.jsonPrimitive.int, summary.transactionCount)

        val breakdown = BalancesEngine.computeCategoryBreakdown(g.categories, g.transactions, g.year, g.month)
        val cafe = breakdown.first { it.categoryId == "cat-cafe" }
        assertEquals(120_000L, cafe.netSpentMinor)
        assertFalse(cafe.isOverLimit)
    }

    @Test
    fun computesPromoRadarAndSavingsForecast() {
        val (g, expected) = loadGolden()
        val balances = BalancesEngine.computeAllAccountBalances(g.accounts, g.transactions)
        val rule = g.savingsRules.first()
        val forecast = SavingsEngine.computeSavingsForecast(rule, balances[rule.accountId] ?: 0L, g.asOfDate, 14)
        val expRadar = expected["promoRadar"]!!.jsonObject

        assertEquals(expRadar["status"]!!.jsonPrimitive.content, forecast.radar.status.wireName)
        assertEquals(expRadar["daysLeft"]!!.jsonPrimitive.int, forecast.radar.daysLeft)
        assertEquals(expRadar["effectiveRate"]!!.jsonPrimitive.content.toDouble(), forecast.effectiveRate, 1e-9)
        assertTrue(forecast.monthlyInterestMinor > 0L)
        assertTrue(forecast.annualInterestMinor > forecast.monthlyInterestMinor)

        val portfolio =
            SavingsEngine.computeSavingsPortfolioSummary(g.accounts, g.savingsRules, balances, g.asOfDate, 14)
        assertEquals(1, portfolio.items.size)
        assertEquals(balances["acc-sav-1"], portfolio.totalTrackedBalanceMinor)
        assertEquals(0.16, portfolio.weightedEffectiveRate, 1e-9)
        assertEquals(1, portfolio.expiringSoonCount)
        assertEquals(1, portfolio.alertCount)
    }

    @Test
    fun evaluatesRecurringPaymentsMarksKeywordsAndPartialPayments() {
        val (g, _) = loadGolden()
        val summary =
            RecurringEngine.evaluateRecurringPayments(
                payments = g.recurringPayments,
                marks = g.recurringPaymentMarks,
                transactions = g.transactions,
                year = g.year,
                month = g.month,
                asOfDate = g.asOfDate
            )
        assertEquals("2026-11", summary.periodKey)
        assertEquals(3, summary.activeCount)
        assertEquals(2, summary.paidCount)
        assertEquals(1, summary.unpaidCount)
        assertEquals(g.unpaidActiveRecurringMinor, summary.unpaidActiveRecurringMinor)

        val byId = summary.items.associateBy { it.payment.id }
        assertEquals(RecurringItemStatus.DUE_SOON, byId["rec-internet"]?.status)
        assertNull(byId["rec-internet"]?.paidVia)
        assertEquals(RecurringItemStatus.PAID, byId["rec-dinner-auto"]?.status)
        assertEquals(RecurringPaidVia.KEYWORD, byId["rec-dinner-auto"]?.paidVia)
        assertEquals("tx-3", byId["rec-dinner-auto"]?.matchedTransactionId)
        assertEquals(RecurringItemStatus.PAID, byId["rec-cloud-mark"]?.status)
        assertEquals(RecurringPaidVia.MARK, byId["rec-cloud-mark"]?.paidVia)
        assertEquals(RecurringItemStatus.PAUSED, byId["rec-paused"]?.status)
        assertEquals(0L, byId["rec-paused"]?.periodReserveMinor)

        assertEquals(28, RecurringEngine.getDaysInMonth(2026, 2))
        assertEquals(29, RecurringEngine.getDaysInMonth(2024, 2))
        assertEquals(10_000L, RecurringEngine.getMonthlyEquivalentMinor(120_000L, RecurringCadence.YEARLY))
        assertEquals(100_000L, RecurringEngine.getMonthlyEquivalentMinor(300_000L, RecurringCadence.QUARTERLY))
        assertEquals(43_333L, RecurringEngine.getMonthlyEquivalentMinor(10_000L, RecurringCadence.WEEKLY))

        val bill =
            FinanceRecurringPayment(
                id = "rec-test-1000",
                name = "Тестовый платёж",
                categoryId = "cat-cafe",
                accountId = "acc-sber",
                amountMinor = 100_000L,
                dayOfMonth = 28,
                cadence = RecurringCadence.MONTHLY,
                matchKeyword = "Тест",
                isActive = true
            )
        val half1 =
            FinanceTransaction(
                id = "tx-half-1",
                occurredAt = "2026-11-10T10:00:00Z",
                type = TransactionType.EXPENSE,
                amountMinor = 50_000L,
                categoryId = "cat-cafe",
                accountFromId = "acc-sber",
                comment = "Тест часть 1"
            )
        val partial =
            RecurringEngine.evaluateRecurringPayments(listOf(bill), emptyList(), listOf(half1), 2026, 11, "2026-11-26")
        assertEquals(0, partial.paidCount)
        assertEquals(1, partial.unpaidCount)
        assertEquals(50_000L, partial.unpaidActiveRecurringMinor)
        assertTrue(partial.items.first().isPartial)

        val completed =
            RecurringEngine.evaluateRecurringPayments(
                listOf(bill),
                emptyList(),
                listOf(half1, half1.copy(id = "tx-half-2", comment = "Тест часть 2")),
                2026,
                11,
                "2026-11-26"
            )
        assertEquals(1, completed.paidCount)
        assertEquals(0L, completed.unpaidActiveRecurringMinor)
        assertEquals(listOf("tx-half-1", "tx-half-2"), completed.items.first().matchedTransactionIds)
    }

    @Test
    fun computesVirtualGoalEnvelopesAndNper() {
        val (g, expected) = loadGolden()
        val expGoals = expected["goals"]!!.jsonObject
        for (goal in g.goals) {
            val env =
                GoalsEngine.computeGoalEnvelope(
                    goal,
                    g.accounts,
                    g.savingsRules,
                    g.transactions,
                    g.goalTransfers,
                    g.asOfDate
                )
            val exp = expGoals[goal.id]!!.jsonObject
            assertEquals(exp["currentMinor"]!!.jsonPrimitive.long, env.currentMinor)
            assertEquals(exp["remainingMinor"]!!.jsonPrimitive.long, env.remainingMinor)
            assertEquals(exp["monthsToGoal"]!!.jsonPrimitive.int, env.monthsToGoal)
            assertEquals(0.16, env.effectiveRate, 1e-9)
        }

        val transfers =
            listOf(FinanceGoalTransfer("gt-1", "goal-pixel", "goal-tax", 3_200L, "2026-11-26T12:00:00Z"))
        val archived =
            FinanceGoal(
                "goal-archived",
                "Архивная цель",
                GoalPriority.LOW,
                500_000L,
                100_000L,
                50_000L,
                "acc-sav-1",
                true
            )
        val balances = BalancesEngine.computeAllAccountBalances(g.accounts, g.transactions)
        val portfolio =
            GoalsEngine.computeGoalsPortfolioSummary(
                g.goals + archived,
                g.accounts,
                g.savingsRules,
                balances,
                g.transactions,
                transfers,
                g.asOfDate
            )
        assertEquals(2, portfolio.activeCount)
        assertEquals(1, portfolio.archivedCount)
        assertEquals(1, portfolio.achievedCount)
        assertEquals(2_446_800L, portfolio.totalSavedMinor)
        assertEquals(11_450_000L, portfolio.totalTargetMinor)
        assertEquals(9_003_200L, portfolio.totalRemainingMinor)
        assertEquals(1_500_000L, portfolio.totalMonthlyPlanMinor)
        assertEquals(2_446_800L, portfolio.storageAllocation["acc-sav-1"]?.allocatedMinor)
        assertEquals(
            (balances["acc-sav-1"] ?: 0L) - 2_446_800L,
            portfolio.storageAllocation["acc-sav-1"]?.freeMinor
        )
    }

    @Test
    fun computesDeterministicFifoDebtsAndUnlinkedTransactions() {
        val extraDebts =
            listOf(
                FinanceDebt(
                    "debt-overdue",
                    DebtDirection.LENT,
                    "Макс",
                    300_000L,
                    0L,
                    "2026-11-10",
                    "2026-11-20",
                    "Билеты"
                ),
                FinanceDebt("debt-soon", DebtDirection.LENT, "Макс", 200_000L, 0L, "2026-11-15", "2026-11-30", "Такси"),
                FinanceDebt(
                    "debt-borrowed",
                    DebtDirection.BORROWED,
                    "Мама",
                    1_000_000L,
                    1_500_000L,
                    "2026-11-20",
                    "2026-11-25"
                )
            )
        val txs =
            listOf(
                FinanceTransaction(
                    "tx-repay-1",
                    "2026-11-18T10:00:00Z",
                    TransactionType.DEBT_RECEIVED_BACK,
                    100_000L,
                    accountFromId = "acc-sber",
                    comment = "Макс часть 1"
                ),
                FinanceTransaction(
                    "tx-repay-2",
                    "2026-11-22T10:00:00Z",
                    TransactionType.DEBT_RECEIVED_BACK,
                    250_000L,
                    accountFromId = "acc-sber",
                    comment = "Макс часть 2"
                )
            )
        val asc = DebtsEngine.computeDebtsLedger(extraDebts, txs, "2026-11-26")
        val desc = DebtsEngine.computeDebtsLedger(extraDebts, txs.reversed(), "2026-11-26")
        assertEquals(asc, desc)
        assertEquals(1, asc.openCount)
        assertEquals(2, asc.closedCount)
        assertEquals(0, asc.overdueCount)
        assertEquals(1, asc.dueSoonCount)

        val overdueOnly = DebtsEngine.computeDebtsLedger(listOf(extraDebts.first()), emptyList(), "2026-11-26")
        assertEquals(1, overdueOnly.overdueCount)
        assertEquals(-6, overdueOnly.rows.first().daysUntilDue)

        val unlinked =
            listOf(
                FinanceTransaction(
                    "tx-lent-1",
                    "2026-12-01T12:00:00Z",
                    TransactionType.DEBT_GIVEN,
                    500_000L,
                    accountFromId = "acc-sber",
                    comment = "Игорь за билеты"
                ),
                FinanceTransaction(
                    "tx-lent-repay",
                    "2026-12-05T12:00:00Z",
                    TransactionType.DEBT_RECEIVED_BACK,
                    200_000L,
                    accountFromId = "acc-sber",
                    comment = "Игорь за билеты часть"
                ),
                FinanceTransaction(
                    "tx-lent-empty",
                    "2026-12-06T12:00:00Z",
                    TransactionType.DEBT_GIVEN,
                    100_000L,
                    accountFromId = "acc-sber",
                    comment = ""
                )
            )
        val ledger = DebtsEngine.computeDebtsLedger(emptyList(), unlinked, "2026-12-10")
        assertEquals(2, ledger.rows.size)
        assertEquals(400_000L, ledger.totalLentRemainingMinor)
        assertEquals(300_000L, ledger.rows.first { it.sourceTransactionId == "tx-lent-1" }.remainingMinor)
        assertEquals(100_000L, ledger.rows.first { it.sourceTransactionId == "tx-lent-empty" }.remainingMinor)
    }

    @Test
    fun computesMonthlySeriesWrappedAndCreditAndAccrualVectors() {
        val (g, expected) = loadGolden()
        val balances = BalancesEngine.computeAllAccountBalances(g.accounts, g.transactions)
        val debtsLedger = DebtsEngine.computeDebtsLedger(g.debts, g.transactions)
        val netWorth = BalancesEngine.computeNetWorth(g.accounts, balances, debtsLedger.totalBorrowedRemainingMinor)

        val series = BalancesEngine.computeMonthlySeries(g.accounts, g.transactions, g.debts, g.year)
        assertEquals(netWorth, series.first { it.month == 11 }.netWorthMinor)
        assertNull(series.first { it.month == 1 }.netWorthMinor)

        val wrapped =
            WrappedEngine.computeYearlyWrapped(
                year = g.year,
                accounts = g.accounts,
                categories = g.categories,
                transactions = g.transactions,
                debts = g.debts,
                currentNetWorthMinor = netWorth
            )
        val expWrapped = expected["wrapped"]!!.jsonObject
        assertEquals(expWrapped["titleKey"]!!.jsonPrimitive.content, wrapped.titleKey.wireName)
        assertEquals(expWrapped["disciplineRankKey"]!!.jsonPrimitive.content, wrapped.disciplineRankKey.wireName)
        assertEquals(expWrapped["freeCoffeesCount"]!!.jsonPrimitive.long, wrapped.freeCoffeesCount)
        assertEquals(expWrapped["freeShawarmasCount"]!!.jsonPrimitive.long, wrapped.freeShawarmasCount)
        assertEquals(expWrapped["antiFakeFilteredMinor"]!!.jsonPrimitive.long, wrapped.antiFakeFilteredMinor)
        assertEquals(
            expWrapped["lentFrequent"]!!.jsonPrimitive.content,
            wrapped.lentHallOfFame.mostFrequentBorrower?.counterparty
        )
        assertEquals(
            expWrapped["borrowedMainSavior"]!!.jsonPrimitive.content,
            wrapped.borrowedHallOfFame.mainSavior?.counterparty
        )

        val testAccounts =
            listOf(
                FinanceAccount("deb", "Debit", AccountType.DEBIT, 500_000L, 0L, true),
                FinanceAccount("sav", "Savings", AccountType.SAVINGS, 1_000_000L, 0L, true),
                FinanceAccount(
                    id = "cred",
                    name = "Credit",
                    type = AccountType.CREDIT,
                    initialBalanceMinor = -800_000L,
                    creditLimitMinor = 2_000_000L,
                    isActive = true,
                    creditPaymentDueDay = 31,
                    creditMinPaymentMinor = 120_000L
                )
            )
        val testBal = BalancesEngine.computeAllAccountBalances(testAccounts, emptyList())
        assertEquals(
            400_000L,
            BalancesEngine.computeSafeToSpend(testAccounts, testBal, 100_000L, SafeToSpendCreditMode.EXCLUDE_CREDIT)
        )
        assertEquals(
            280_000L,
            BalancesEngine.computeSafeToSpend(testAccounts, testBal, 100_000L, SafeToSpendCreditMode.DEDUCT_MIN_PAYMENT)
        )
        assertEquals(
            -400_000L,
            BalancesEngine.computeSafeToSpend(testAccounts, testBal, 100_000L, SafeToSpendCreditMode.DEDUCT_FULL_DEBT)
        )
        val creditSummary = BalancesEngine.computeCreditCardSummary(testAccounts, testBal, "2026-02-20")
        assertEquals(CreditCoverageStatus.COVERED_WITH_SAVINGS, creditSummary.coverageStatus)
        assertEquals("2026-02-28", creditSummary.nextDueDate)
        assertEquals(8, creditSummary.daysUntilDue)

        val savAcc = FinanceAccount("acc-hist", "Savings", AccountType.SAVINGS, 10_000_000L, 0L, true)
        val dailyRule =
            FinanceSavingsRule(
                id = "rule-hist",
                accountId = "acc-hist",
                accrualType = SavingsAccrualType.DAILY_BALANCE,
                baseRate = 0.12,
                promoRate = 0.18,
                promoEndDate = "2026-04-15",
                capitalization = true,
                autoAccrual = true,
                payoutDay = 31
            )
        val histTxs =
            listOf(
                FinanceTransaction(
                    "tx-dep-1",
                    "2026-04-16T10:00:00Z",
                    TransactionType.TRANSFER,
                    5_000_000L,
                    accountFromId = "acc-other",
                    accountToId = "acc-hist"
                ),
                FinanceTransaction(
                    "tx-existing",
                    "2026-04-30T09:00:00Z",
                    TransactionType.PASSIVE_INCOME,
                    9_999_999L,
                    accountFromId = "acc-hist",
                    externalHash = SavingsEngine.buildSavingsAccrualExternalHash("rule-hist", "2026-04")
                )
            )
        val dailyRes = SavingsEngine.computeAccruedInterestForPeriod(savAcc, dailyRule, histTxs, "2026-04")
        val expectedDaily = floor((15 * 10_000_000 * 0.18) / 365.0 + (15 * 15_000_000 * 0.12) / 365.0 + 0.5).toLong()
        assertEquals(expectedDaily, dailyRes.interestMinor)
        assertEquals(30, dailyRes.daysCount)

        val leapRes =
            SavingsEngine.computeAccruedInterestForPeriod(
                savAcc,
                dailyRule.copy(promoRate = 0.0, promoEndDate = null),
                emptyList(),
                "2024-02"
            )
        assertEquals(29, leapRes.daysCount)
        assertEquals(floor((29 * 10_000_000 * 0.12) / 366.0 + 0.5).toLong(), leapRes.interestMinor)
        assertEquals("2025-12", SavingsEngine.getPreviousPeriodKey(2026, 1))
        assertNull(SavingsEngine.getDueSavingsAccrualPeriod(dailyRule, "2026-02-27"))
        assertEquals("2026-01", SavingsEngine.getDueSavingsAccrualPeriod(dailyRule, "2026-02-28"))
        assertNull(
            SavingsEngine.getDueSavingsAccrualPeriod(dailyRule.copy(lastAccruedPeriod = "2026-01"), "2026-02-28")
        )
    }

    @Test
    fun matchesGoldenMultiCurrencyVectors() {
        val (_, expected) = loadGolden()
        val mc = expected["multiCurrency"]!!.jsonObject
        val cfg = json.decodeFromString<ExchangeRatesConfig>(mc["config"]!!.toString())

        mc["conversions"]!!.jsonArray.forEach { el ->
            val obj = el.jsonObject
            val res =
                CurrencyConverter.convertMinorAmount(
                    amountMinor = obj["amountMinor"]!!.jsonPrimitive.long,
                    fromCurrency = obj["from"]!!.jsonPrimitive.content,
                    toCurrency = obj["to"]!!.jsonPrimitive.content,
                    config = cfg
                )
            assertEquals(obj["expectedMinor"]!!.jsonPrimitive.long, res.amountMinor)
            assertEquals(obj["missingRate"]!!.jsonPrimitive.boolean, res.missingRate)
        }

        mc["roundDivJsCases"]!!.jsonArray.forEach { el ->
            val obj = el.jsonObject
            val actual =
                CurrencyConverter.roundDivJs(
                    BigInteger(obj["numerator"]!!.jsonPrimitive.content),
                    BigInteger(obj["denominator"]!!.jsonPrimitive.content)
                )
            assertEquals(obj["expected"]!!.jsonPrimitive.content, actual.toString())
        }

        assertEquals(90_000_000L, CurrencyConverter.resolveEffectiveRateMicro("USD", "RUB", cfg))
        assertNull(CurrencyConverter.resolveEffectiveRateMicro("GBP", "RUB", cfg))

        val rebased = CurrencyConverter.rebaseExchangeRates(cfg, "USD")
        val expRebase = mc["rebaseToUsd"]!!.jsonObject
        assertEquals("USD", rebased.baseCurrency)
        assertEquals(expRebase["expectedRubRateMicro"]!!.jsonPrimitive.long, rebased.ratesMicro["RUB"])
        assertEquals(expRebase["expectedEurRateMicro"]!!.jsonPrimitive.long, rebased.ratesMicro["EUR"])

        assertEquals(92_500_000L, CurrencyConverter.parseRateToMicro("92,50"))
        assertEquals(185_000L, CurrencyConverter.parseRateToMicro("0.185"))
        assertNull(CurrencyConverter.parseRateToMicro("abc"))
        assertEquals("92.5", CurrencyConverter.formatRateFromMicro(92_500_000L))
        assertEquals("0.185", CurrencyConverter.formatRateFromMicro(185_000L))

        val multiAccounts =
            listOf(
                FinanceAccount("a-rub", "RUB", AccountType.DEBIT, 1_000_000L, 0L, true, currency = "RUB"),
                FinanceAccount("a-usd", "USD", AccountType.DEBIT, 10_000L, 0L, true, currency = "USD"),
                FinanceAccount("a-gbp", "GBP", AccountType.DEBIT, 5_000L, 0L, true, currency = "GBP")
            )
        val native = BalancesEngine.computeAllAccountBalances(multiAccounts, emptyList())
        val conv = CurrencyConverter.convertAccountBalancesToBase(multiAccounts, native, "RUB", cfg)
        assertEquals(1_000_000L, conv.convertedBalances["a-rub"])
        assertEquals(900_000L, conv.convertedBalances["a-usd"])
        assertEquals(0L, conv.convertedBalances["a-gbp"])
        assertEquals(listOf("GBP"), conv.missingCurrencies)
        assertEquals(1_900_000L, BalancesEngine.computeNetWorth(conv.convertedAccounts, conv.convertedBalances, 0L))
    }
}
