package app.strata.core.finance

import java.math.BigInteger
import java.util.Locale
import kotlinx.serialization.Serializable

const val EXCHANGE_RATE_SCALE: Long = 1_000_000L
private val SCALE_BIG = BigInteger.valueOf(EXCHANGE_RATE_SCALE)
private val TWO = BigInteger.valueOf(2L)
private val RATE_DECIMAL_REGEX = Regex("^\\d+(\\.\\d+)?$")
private val WHITESPACE_REGEX = Regex("[\\s\\u00A0\\u202F]+")

@Serializable
data class ExchangeRatesConfig(
    val baseCurrency: String = "RUB",
    val ratesMicro: Map<String, Long> = emptyMap(),
    val manualOverridesMicro: Map<String, Long> = emptyMap(),
    val updatedAt: String? = null,
    val source: String? = null
)

data class ConvertedAmountResult(val amountMinor: Long, val missingRate: Boolean, val rateMicro: Long?)

data class ConvertedBalancesResult(
    val convertedBalances: Map<String, Long>,
    val convertedAccounts: List<FinanceAccount>,
    val missingAccountIds: List<String>,
    val missingCurrencies: List<String>
)

data class ConvertedTransactionsResult(
    val convertedTransactions: List<FinanceTransaction>,
    val missingTransactionIds: List<String>,
    val missingCurrencies: List<String>
)

data class CurrencyConversionOptions(val baseCurrency: String, val exchangeRates: ExchangeRatesConfig? = null)

object CurrencyConverter {
    private fun normalizeCurrency(code: String?, fallback: String = "RUB"): String {
        val cleaned = code.orEmpty().trim().uppercase(Locale.US)
        return cleaned.ifEmpty { fallback }
    }

    /**
     * Exact floor((2*n + d) / (2*d)) integer rounding for d > 0.
     * Matches JavaScript Math.round(x) = Math.floor(x + 0.5) for all positive & negative integers:
     * +2.5 -> +3, -2.5 -> -2, -0.5 -> 0, -0.6 -> -1.
     */
    fun roundDivJs(numerator: BigInteger, denominator: BigInteger): BigInteger {
        require(denominator > BigInteger.ZERO) { "denominator must be strictly positive" }
        val num2 = numerator.multiply(TWO).add(denominator)
        val den2 = denominator.multiply(TWO)
        val divRem = num2.divideAndRemainder(den2)
        val q = divRem[0]
        val r = divRem[1]
        return if (r < BigInteger.ZERO) q.subtract(BigInteger.ONE) else q
    }

    private fun getRawRateInConfigBase(currency: String, config: ExchangeRatesConfig): Long? {
        val cur = normalizeCurrency(currency)
        val cfgBase = normalizeCurrency(config.baseCurrency)
        if (cur == cfgBase) return EXCHANGE_RATE_SCALE

        val manual = config.manualOverridesMicro[cur]
        if (manual != null && manual > 0L) return manual

        val auto = config.ratesMicro[cur]
        if (auto != null && auto > 0L) return auto

        return null
    }

    fun resolveEffectiveRateMicro(fromCurrency: String, toCurrency: String, config: ExchangeRatesConfig?): Long? {
        val from = normalizeCurrency(fromCurrency)
        val to = normalizeCurrency(toCurrency)
        if (from == to) return EXCHANGE_RATE_SCALE
        if (config == null) return null

        val fromRate = getRawRateInConfigBase(from, config) ?: return null
        val toRate = getRawRateInConfigBase(to, config) ?: return null

        return roundDivJs(
            BigInteger.valueOf(fromRate).multiply(SCALE_BIG),
            BigInteger.valueOf(toRate)
        ).toLong()
    }

    fun convertMinorAmount(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        config: ExchangeRatesConfig?
    ): ConvertedAmountResult {
        val from = normalizeCurrency(fromCurrency)
        val to = normalizeCurrency(toCurrency)
        if (from == to) {
            return ConvertedAmountResult(
                amountMinor = amountMinor,
                missingRate = false,
                rateMicro = EXCHANGE_RATE_SCALE
            )
        }
        if (config == null) {
            return ConvertedAmountResult(amountMinor = 0L, missingRate = true, rateMicro = null)
        }

        val fromRate = getRawRateInConfigBase(from, config)
        val toRate = getRawRateInConfigBase(to, config)
        if (fromRate == null || toRate == null) {
            return ConvertedAmountResult(amountMinor = 0L, missingRate = true, rateMicro = null)
        }

        val converted =
            roundDivJs(
                BigInteger.valueOf(amountMinor).multiply(BigInteger.valueOf(fromRate)),
                BigInteger.valueOf(toRate)
            ).toLong()
        val rateMicro =
            roundDivJs(
                BigInteger.valueOf(fromRate).multiply(SCALE_BIG),
                BigInteger.valueOf(toRate)
            ).toLong()

        return ConvertedAmountResult(amountMinor = converted, missingRate = false, rateMicro = rateMicro)
    }

    fun convertAccountBalancesToBase(
        accounts: List<FinanceAccount>,
        nativeBalances: Map<String, Long>,
        baseCurrency: String,
        config: ExchangeRatesConfig?
    ): ConvertedBalancesResult {
        val base = normalizeCurrency(baseCurrency)
        val convertedBalances = linkedMapOf<String, Long>()
        val missingAccountIds = mutableListOf<String>()
        val missingCurrencies = sortedSetOf<String>()

        val convertedAccounts =
            accounts.map { acc ->
                val accCurrency = normalizeCurrency(acc.currency, base)
                if (acc.deletedAt != null) {
                    acc
                } else {
                    val nativeBal = nativeBalances[acc.id] ?: acc.initialBalanceMinor
                    val convBal = convertMinorAmount(nativeBal, accCurrency, base, config)
                    convertedBalances[acc.id] = convBal.amountMinor

                    if (convBal.missingRate) {
                        if (acc.isActive) {
                            missingAccountIds.add(acc.id)
                            missingCurrencies.add(accCurrency)
                        }
                        acc.copy(
                            currency = base,
                            initialBalanceMinor = 0L,
                            creditLimitMinor = 0L,
                            creditMinPaymentMinor = acc.creditMinPaymentMinor?.let { 0L }
                        )
                    } else {
                        val convInit = convertMinorAmount(acc.initialBalanceMinor, accCurrency, base, config)
                        val convLimit = convertMinorAmount(acc.creditLimitMinor, accCurrency, base, config)
                        val convMin =
                            acc.creditMinPaymentMinor?.let {
                                convertMinorAmount(it, accCurrency, base, config).amountMinor
                            }
                        acc.copy(
                            currency = base,
                            initialBalanceMinor = convInit.amountMinor,
                            creditLimitMinor = convLimit.amountMinor,
                            creditMinPaymentMinor = convMin
                        )
                    }
                }
            }

        return ConvertedBalancesResult(
            convertedBalances = convertedBalances,
            convertedAccounts = convertedAccounts,
            missingAccountIds = missingAccountIds,
            missingCurrencies = missingCurrencies.toList()
        )
    }

    fun convertTransactionsToBase(
        transactions: List<FinanceTransaction>,
        accounts: List<FinanceAccount>,
        baseCurrency: String,
        config: ExchangeRatesConfig?
    ): ConvertedTransactionsResult {
        val base = normalizeCurrency(baseCurrency)
        val accountCurrencyById = accounts.associate { it.id to normalizeCurrency(it.currency, base) }
        val missingTransactionIds = mutableListOf<String>()
        val missingCurrencies = sortedSetOf<String>()

        val convertedTransactions =
            transactions.map { tx ->
                val srcCurrency = tx.accountFromId?.let { accountCurrencyById[it] } ?: base
                if (srcCurrency == base) {
                    tx
                } else {
                    val conv = convertMinorAmount(tx.amountMinor, srcCurrency, base, config)
                    if (conv.missingRate) {
                        if (tx.deletedAt == null) {
                            missingTransactionIds.add(tx.id)
                            missingCurrencies.add(srcCurrency)
                        }
                        tx.copy(
                            amountMinor = 0L,
                            splits = tx.splits.map { it.copy(amountMinor = 0L) }
                        )
                    } else if (tx.splits.isEmpty()) {
                        tx.copy(amountMinor = conv.amountMinor)
                    } else {
                        val convertedSplits =
                            tx.splits.map { s ->
                                if (s.deletedAt != null) {
                                    s
                                } else {
                                    s.copy(
                                        amountMinor = convertMinorAmount(
                                            s.amountMinor,
                                            srcCurrency,
                                            base,
                                            config
                                        ).amountMinor
                                    )
                                }
                            }.toMutableList()
                        var activeSum = 0L
                        var largestIdx = -1
                        var largestVal = -1L
                        convertedSplits.forEachIndexed { idx, s ->
                            if (s.deletedAt == null) {
                                activeSum += s.amountMinor
                                if (s.amountMinor >= largestVal) {
                                    largestVal = s.amountMinor
                                    largestIdx = idx
                                }
                            }
                        }
                        val diff = conv.amountMinor - activeSum
                        if (diff != 0L && largestIdx >= 0) {
                            val target = convertedSplits[largestIdx]
                            convertedSplits[largestIdx] =
                                target.copy(amountMinor = maxOf(0L, target.amountMinor + diff))
                        }
                        tx.copy(amountMinor = conv.amountMinor, splits = convertedSplits)
                    }
                }
            }

        return ConvertedTransactionsResult(
            convertedTransactions = convertedTransactions,
            missingTransactionIds = missingTransactionIds,
            missingCurrencies = missingCurrencies.toList()
        )
    }

    fun rebaseExchangeRates(config: ExchangeRatesConfig, newBaseCurrency: String): ExchangeRatesConfig {
        val oldBase = normalizeCurrency(config.baseCurrency)
        val nextBase = normalizeCurrency(newBaseCurrency)
        if (oldBase == nextBase) {
            return config.copy(
                baseCurrency = nextBase,
                ratesMicro = config.ratesMicro.toMap(),
                manualOverridesMicro = config.manualOverridesMicro.toMap()
            )
        }

        val pivotRate = getRawRateInConfigBase(nextBase, config)
        if (pivotRate == null || pivotRate <= 0L) {
            return ExchangeRatesConfig(
                baseCurrency = nextBase,
                ratesMicro = emptyMap(),
                manualOverridesMicro = emptyMap(),
                updatedAt = config.updatedAt,
                source = config.source
            )
        }

        val pivotBig = BigInteger.valueOf(pivotRate)
        val currencies =
            buildSet {
                add(oldBase)
                config.ratesMicro.keys.forEach { add(normalizeCurrency(it)) }
                config.manualOverridesMicro.keys.forEach { add(normalizeCurrency(it)) }
                remove(nextBase)
            }

        val nextRatesMicro = linkedMapOf<String, Long>()
        val nextManualMicro = linkedMapOf<String, Long>()

        for (cur in currencies) {
            val oldAuto = if (cur == oldBase) EXCHANGE_RATE_SCALE else config.ratesMicro[cur]
            if (oldAuto != null && oldAuto > 0L) {
                val rebased = roundDivJs(BigInteger.valueOf(oldAuto).multiply(SCALE_BIG), pivotBig).toLong()
                if (rebased > 0L) nextRatesMicro[cur] = rebased
            }

            val oldManual = config.manualOverridesMicro[cur]
            if (oldManual != null && oldManual > 0L) {
                val rebased = roundDivJs(BigInteger.valueOf(oldManual).multiply(SCALE_BIG), pivotBig).toLong()
                if (rebased > 0L) nextManualMicro[cur] = rebased
            }
        }

        return ExchangeRatesConfig(
            baseCurrency = nextBase,
            ratesMicro = nextRatesMicro,
            manualOverridesMicro = nextManualMicro,
            updatedAt = config.updatedAt,
            source = config.source
        )
    }

    fun parseRateToMicro(raw: String): Long? {
        val cleaned = raw.trim().replace(WHITESPACE_REGEX, "").replace(',', '.')
        if (!RATE_DECIMAL_REGEX.matches(cleaned)) return null
        val parts = cleaned.split('.')
        val intPart = parts.getOrNull(0).orEmpty().ifEmpty { "0" }
        val fracPart = parts.getOrNull(1).orEmpty()
        val paddedFrac = (fracPart + "000000").take(6)
        val seventhDigit = fracPart.getOrNull(6)?.digitToIntOrNull() ?: 0
        var micro = BigInteger(intPart).multiply(SCALE_BIG).add(BigInteger(paddedFrac))
        if (seventhDigit >= 5) {
            micro = micro.add(BigInteger.ONE)
        }
        if (micro <= BigInteger.ZERO || micro > BigInteger.valueOf(Long.MAX_VALUE)) return null
        return micro.toLong()
    }

    fun formatRateFromMicro(rateMicro: Long): String {
        if (rateMicro <= 0L) return "0"
        val whole = rateMicro / EXCHANGE_RATE_SCALE
        val frac = (rateMicro % EXCHANGE_RATE_SCALE).toString().padStart(6, '0').trimEnd('0')
        return if (frac.isEmpty()) whole.toString() else "$whole.$frac"
    }
}
