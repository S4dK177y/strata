package app.strata.core.finance

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptSplitsGoldenTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun loadExpected() = json.parseToJsonElement(
        File("../../../../packages/finance-core/test-vectors/golden-scenarios.json").readText()
    ).jsonObject["expected"]!!.jsonObject

    @Test
    fun matchesSplitBalancesCategoryBreakdownAndWrappedTopPurchase() {
        val sp = loadExpected()["transactionSplits"]!!.jsonObject
        val accounts =
            listOf(
                FinanceAccount(
                    "acc-sp",
                    "Main",
                    AccountType.DEBIT,
                    sp["accountInitialMinor"]!!.jsonPrimitive.long,
                    0L,
                    true,
                    currency = "RUB"
                )
            )
        val categories =
            listOf(
                FinanceCategory("cat-a", "Groceries", "expense", false, null),
                FinanceCategory("cat-b", "Household", "expense", false, null)
            )
        val expTx = sp["expenseTx"]!!.jsonObject
        val compTx = sp["compensationTx"]!!.jsonObject
        val txs =
            listOf(
                FinanceTransaction(
                    id = "tx-exp-split",
                    occurredAt = "2026-12-05T12:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = expTx["amountMinor"]!!.jsonPrimitive.long,
                    accountFromId = "acc-sp",
                    splits =
                    listOf(
                        FinanceTransactionSplit("s1", "tx-exp-split", "cat-a", expTx["splitA"]!!.jsonPrimitive.long),
                        FinanceTransactionSplit("s2", "tx-exp-split", "cat-b", expTx["splitB"]!!.jsonPrimitive.long),
                        FinanceTransactionSplit(
                            "s-del",
                            "tx-exp-split",
                            "cat-a",
                            9_999L,
                            deletedAt = "2026-12-05T12:01:00Z"
                        )
                    )
                ),
                FinanceTransaction(
                    id = "tx-comp-split",
                    occurredAt = "2026-12-06T12:00:00Z",
                    type = TransactionType.COMPENSATION,
                    amountMinor = compTx["amountMinor"]!!.jsonPrimitive.long,
                    accountFromId = "acc-sp",
                    splits =
                    listOf(
                        FinanceTransactionSplit("s3", "tx-comp-split", "cat-a", compTx["splitA"]!!.jsonPrimitive.long),
                        FinanceTransactionSplit("s4", "tx-comp-split", "cat-b", compTx["splitB"]!!.jsonPrimitive.long)
                    )
                ),
                FinanceTransaction(
                    id = "tx-all-deleted-splits",
                    occurredAt = "2026-12-07T12:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = 1_000L,
                    categoryId = "cat-a",
                    accountFromId = "acc-sp",
                    splits =
                    listOf(
                        FinanceTransactionSplit(
                            "s-gone",
                            "tx-all-deleted-splits",
                            "cat-b",
                            1_000L,
                            deletedAt = "2026-12-07T12:01:00Z"
                        )
                    )
                )
            )

        val balances = BalancesEngine.computeAllAccountBalances(accounts, txs)
        assertEquals(sp["expectedAccountBalanceMinor"]!!.jsonPrimitive.long - 1_000L, balances["acc-sp"])

        val breakdown = BalancesEngine.computeCategoryBreakdown(categories, txs, 2026, 12)
        assertEquals(
            sp["expectedNetCatAMinor"]!!.jsonPrimitive.long + 1_000L,
            breakdown.first { it.categoryId == "cat-a" }.netSpentMinor
        )
        assertEquals(
            sp["expectedNetCatBMinor"]!!.jsonPrimitive.long,
            breakdown.first { it.categoryId == "cat-b" }.netSpentMinor
        )

        val wrapped =
            WrappedEngine.computeYearlyWrapped(
                year = 2026,
                accounts = accounts,
                categories = categories,
                transactions = txs,
                debts = emptyList(),
                currentNetWorthMinor = balances["acc-sp"] ?: 0L
            )
        assertEquals("Groceries", wrapped.topPurchase?.categoryName)
    }

    @Test
    fun reconcilesFxRoundingResidualAndValidatesSplitRules() {
        val sp = loadExpected()["transactionSplits"]!!.jsonObject
        val cfg =
            ExchangeRatesConfig(
                baseCurrency = "RUB",
                ratesMicro = mapOf("USD" to 92_500_000L, "EUR" to 100_000_000L, "KZT" to 185_000L),
                manualOverridesMicro = mapOf("USD" to 90_000_000L)
            )
        val accounts = listOf(FinanceAccount("acc-eur", "EUR", AccountType.DEBIT, 50_000L, 0L, true, currency = "EUR"))
        val fxNeg = sp["fxResidualNegative"]!!.jsonObject
        val fxPos = sp["fxResidualPositive"]!!.jsonObject
        val fxRes =
            CurrencyConverter.convertTransactionsToBase(
                transactions =
                listOf(
                    FinanceTransaction(
                        id = "tx-fx-neg",
                        occurredAt = "2026-12-01T10:00:00Z",
                        type = TransactionType.EXPENSE,
                        amountMinor = fxNeg["txAmountMinor"]!!.jsonPrimitive.long,
                        accountFromId = "acc-eur",
                        splits =
                        fxNeg["splits"]!!.jsonArray.mapIndexed { i, el ->
                            FinanceTransactionSplit(
                                "fn-$i",
                                "tx-fx-neg",
                                if (i ==
                                    0
                                ) {
                                    "cat-a"
                                } else {
                                    "cat-b"
                                },
                                el.jsonPrimitive.long
                            )
                        }
                    ),
                    FinanceTransaction(
                        id = "tx-fx-pos",
                        occurredAt = "2026-12-02T10:00:00Z",
                        type = TransactionType.EXPENSE,
                        amountMinor = fxPos["txAmountMinor"]!!.jsonPrimitive.long,
                        accountFromId = "acc-eur",
                        splits =
                        fxPos["splits"]!!.jsonArray.mapIndexed { i, el ->
                            FinanceTransactionSplit(
                                "fp-$i",
                                "tx-fx-pos",
                                if (i ==
                                    0
                                ) {
                                    "cat-a"
                                } else {
                                    "cat-b"
                                },
                                el.jsonPrimitive.long
                            )
                        }
                    )
                ),
                accounts = accounts,
                baseCurrency = "USD",
                config = cfg
            )
        assertEquals(fxNeg["expectedTxMinor"]!!.jsonPrimitive.long, fxRes.convertedTransactions[0].amountMinor)
        assertEquals(
            fxNeg["expectedSplits"]!!.jsonArray.map { it.jsonPrimitive.long },
            fxRes.convertedTransactions[0].splits.map { it.amountMinor }
        )
        assertEquals(fxPos["expectedTxMinor"]!!.jsonPrimitive.long, fxRes.convertedTransactions[1].amountMinor)
        assertEquals(
            fxPos["expectedSplits"]!!.jsonArray.map { it.jsonPrimitive.long },
            fxRes.convertedTransactions[1].splits.map { it.amountMinor }
        )

        assertTrue(BalancesEngine.validateTransactionSplits(TransactionType.EXPENSE, 50_000L, emptyList()).valid)
        assertEquals(
            "unsupported_type",
            BalancesEngine.validateTransactionSplits(
                TransactionType.TRANSFER,
                50_000L,
                listOf(
                    FinanceTransactionSplit("a", "t", null, 30_000L),
                    FinanceTransactionSplit("b", "t", null, 20_000L)
                )
            ).reason
        )
        assertEquals(
            "too_few_splits",
            BalancesEngine.validateTransactionSplits(
                TransactionType.EXPENSE,
                50_000L,
                listOf(FinanceTransactionSplit("a", "t", null, 50_000L))
            ).reason
        )
        assertEquals(
            "non_positive_amount",
            BalancesEngine.validateTransactionSplits(
                TransactionType.EXPENSE,
                50_000L,
                listOf(FinanceTransactionSplit("a", "t", null, 50_000L), FinanceTransactionSplit("b", "t", null, 0L))
            ).reason
        )
        assertEquals(
            "sum_mismatch",
            BalancesEngine.validateTransactionSplits(
                TransactionType.EXPENSE,
                50_000L,
                listOf(
                    FinanceTransactionSplit("a", "t", null, 30_000L),
                    FinanceTransactionSplit("b", "t", null, 10_000L)
                )
            ).reason
        )
    }
}
