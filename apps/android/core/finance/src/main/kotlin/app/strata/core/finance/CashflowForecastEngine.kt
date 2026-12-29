package app.strata.core.finance

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.min

enum class CashflowForecastEventKind(val wireName: String, val sortOrder: Int) {
    SAVINGS_INTEREST("savings_interest", 0),
    RECURRING("recurring", 1),
    CREDIT_PAYMENT("credit_payment", 2)
}

data class CashflowForecastEvent(
    val id: String,
    val date: String,
    val kind: CashflowForecastEventKind,
    val title: String,
    val amountMinor: Long,
    val accountId: String?,
    val sourceId: String,
    val isPartial: Boolean = false
)

data class CashflowForecastPoint(
    val dayOffset: Int,
    val date: String,
    val deltaMinor: Long,
    val balanceMinor: Long,
    val events: List<CashflowForecastEvent>
)

data class CashflowForecastResult(
    val horizonDays: Int,
    val asOfDate: String,
    val endDate: String,
    val baseCurrency: String,
    val startingLiquidMinor: Long,
    val endingLiquidMinor: Long,
    val minBalanceMinor: Long,
    val minBalanceDate: String,
    val totalInflowMinor: Long,
    val totalOutflowMinor: Long,
    val netDeltaMinor: Long,
    val hasCashGap: Boolean,
    val firstCashGapDate: String?,
    val cashGapShortfallMinor: Long,
    val missingCurrencies: List<String>,
    val events: List<CashflowForecastEvent>,
    val points: List<CashflowForecastPoint>
)

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `forecast.ts`.
 */
object CashflowForecastEngine {
    private fun normalizeCurrency(code: String?, fallback: String): String {
        val cleaned = code.orEmpty().trim().uppercase()
        return cleaned.ifEmpty { fallback }
    }

    private fun clampDayDate(ym: YearMonth, dayOfMonth: Int): String {
        val clamped = min(max(1, dayOfMonth), ym.lengthOfMonth())
        return ym.atDay(clamped).toString()
    }

    private fun computeStartingLiquid(
        activeAccounts: List<FinanceAccount>,
        nativeBalances: Map<String, Long>,
        baseCurrency: String,
        exchangeRates: ExchangeRatesConfig?,
        missingCurrencies: MutableSet<String>
    ): Long {
        val converted =
            exchangeRates?.let {
                CurrencyConverter.convertAccountBalancesToBase(
                    accounts = activeAccounts,
                    nativeBalances = nativeBalances,
                    baseCurrency = baseCurrency,
                    config = it
                )
            }
        if (converted != null) {
            missingCurrencies.addAll(converted.missingCurrencies)
        }
        var total = 0L
        for (acc in activeAccounts) {
            if (acc.type == AccountType.CREDIT) continue
            val accCur = normalizeCurrency(acc.currency, baseCurrency)
            if (converted != null) {
                if (acc.id in converted.missingAccountIds) continue
                total += converted.convertedBalances[acc.id] ?: 0L
            } else if (accCur != baseCurrency) {
                missingCurrencies.add(accCur)
            } else {
                total += nativeBalances[acc.id] ?: 0L
            }
        }
        return total
    }

    @Suppress("LongParameterList")
    fun computeCashflowForecast(
        horizonDays: Int,
        asOfDate: String,
        accounts: List<FinanceAccount>,
        transactions: List<FinanceTransaction>,
        recurringPayments: List<FinanceRecurringPayment>,
        recurringMarks: List<FinanceRecurringPaymentMark>,
        savingsRules: List<FinanceSavingsRule>,
        baseCurrency: String = "RUB",
        exchangeRates: ExchangeRatesConfig? = null,
        precomputedBalances: Map<String, Long>? = null
    ): CashflowForecastResult {
        val startDate = LocalDate.parse(asOfDate.take(10))
        val endDate = startDate.plusDays(horizonDays.toLong())
        val asOfStr = startDate.toString()
        val endStr = endDate.toString()
        val normBase = normalizeCurrency(baseCurrency, "RUB")
        val startYm = YearMonth.from(startDate)
        val currentPeriodKey = RecurringEngine.getPeriodKey(startYm.year, startYm.monthValue)

        val activeAccounts = accounts.filter { it.deletedAt == null && it.isActive }
        val accountById = activeAccounts.associateBy { it.id }
        val nativeBalances = precomputedBalances ?: BalancesEngine.computeAllAccountBalances(accounts, transactions)
        val missingCurrencies = sortedSetOf<String>()

        val startingLiquidMinor =
            computeStartingLiquid(activeAccounts, nativeBalances, normBase, exchangeRates, missingCurrencies)

        fun convertToBase(amountMinor: Long, accountId: String?): Long? {
            if (accountId == null) return amountMinor
            val acc = accountById[accountId] ?: return amountMinor
            val accCur = normalizeCurrency(acc.currency, normBase)
            if (accCur == normBase) return amountMinor
            val conv = CurrencyConverter.convertMinorAmount(amountMinor, accCur, normBase, exchangeRates)
            if (conv.missingRate) {
                missingCurrencies.add(accCur)
                return null
            }
            return conv.amountMinor
        }

        val events = mutableListOf<CashflowForecastEvent>()
        appendRecurringEvents(
            events = events,
            recurringPayments = recurringPayments,
            recurringMarks = recurringMarks,
            transactions = transactions,
            startYm = startYm,
            asOfStr = asOfStr,
            endStr = endStr,
            currentPeriodKey = currentPeriodKey,
            convertToBase = ::convertToBase
        )
        appendCreditEvents(
            events = events,
            activeAccounts = activeAccounts,
            nativeBalances = nativeBalances,
            startYm = startYm,
            asOfStr = asOfStr,
            endStr = endStr,
            convertToBase = ::convertToBase
        )
        appendSavingsEvents(
            events = events,
            savingsRules = savingsRules,
            accountById = accountById,
            nativeBalances = nativeBalances,
            startYm = startYm,
            asOfStr = asOfStr,
            endStr = endStr,
            convertToBase = ::convertToBase
        )

        events.sortWith(
            compareBy<CashflowForecastEvent> { it.date }
                .thenBy { it.kind.sortOrder }
                .thenBy { it.id }
        )

        return buildForecastResult(
            horizonDays = horizonDays,
            startDate = startDate,
            asOfStr = asOfStr,
            endStr = endStr,
            baseCurrency = normBase,
            startingLiquidMinor = startingLiquidMinor,
            events = events,
            missingCurrencies = missingCurrencies.toList()
        )
    }

    @Suppress("LongParameterList")
    private fun appendRecurringEvents(
        events: MutableList<CashflowForecastEvent>,
        recurringPayments: List<FinanceRecurringPayment>,
        recurringMarks: List<FinanceRecurringPaymentMark>,
        transactions: List<FinanceTransaction>,
        startYm: YearMonth,
        asOfStr: String,
        endStr: String,
        currentPeriodKey: String,
        convertToBase: (Long, String?) -> Long?
    ) {
        val currentSummary =
            RecurringEngine.evaluateRecurringPayments(
                payments = recurringPayments,
                marks = recurringMarks,
                transactions = transactions,
                year = startYm.year,
                month = startYm.monthValue,
                asOfDate = asOfStr
            )
        val evalByPaymentId = currentSummary.items.associateBy { it.payment.id }

        for (payment in recurringPayments) {
            if (payment.deletedAt != null || !payment.isActive || payment.amountMinor <= 0L) continue
            val currentEval = evalByPaymentId[payment.id]
            val push = { date: String, amountMinor: Long, isPartial: Boolean, seq: Int ->
                if (amountMinor > 0L) {
                    val converted = convertToBase(amountMinor, payment.accountId)
                    if (converted != null && converted > 0L) {
                        events.add(
                            CashflowForecastEvent(
                                id = "rec:${payment.id}:$date:$seq",
                                date = date,
                                kind = CashflowForecastEventKind.RECURRING,
                                title = payment.name,
                                amountMinor = -converted,
                                accountId = payment.accountId,
                                sourceId = payment.id,
                                isPartial = isPartial
                            )
                        )
                    }
                }
            }

            if (payment.cadence == RecurringCadence.WEEKLY) {
                appendWeeklyRecurring(payment, currentEval, startYm, asOfStr, endStr, currentPeriodKey, push)
            } else {
                appendPeriodicRecurring(payment, currentEval, startYm, asOfStr, endStr, push)
            }
        }
    }

    @Suppress("LongParameterList")
    private fun appendWeeklyRecurring(
        payment: FinanceRecurringPayment,
        currentEval: EvaluatedRecurringPayment?,
        startYm: YearMonth,
        asOfStr: String,
        endStr: String,
        currentPeriodKey: String,
        push: (String, Long, Boolean, Int) -> Unit
    ) {
        var cursor = LocalDate.parse(clampDayDate(startYm, payment.dayOfMonth))
        val asOfDate = LocalDate.parse(asOfStr)
        val endDate = LocalDate.parse(endStr)
        while (cursor.isBefore(asOfDate)) cursor = cursor.plusDays(7)
        var firstInCurrentUsed = false
        var seq = 0
        while (!cursor.isAfter(endDate)) {
            val cursorStr = cursor.toString()
            val periodKey = cursorStr.take(7)
            if (periodKey == currentPeriodKey && currentEval?.isPaid == true) {
                cursor = cursor.plusDays(7)
                continue
            }
            val usePartial =
                periodKey == currentPeriodKey && !firstInCurrentUsed && currentEval?.isPartial == true
            if (periodKey == currentPeriodKey) firstInCurrentUsed = true
            val amt =
                if (usePartial) {
                    currentEval?.remainingAmountMinor ?: payment.amountMinor
                } else {
                    payment.amountMinor
                }
            push(cursorStr, amt, usePartial, seq++)
            cursor = cursor.plusDays(7)
        }
    }

    @Suppress("LongParameterList")
    private fun appendPeriodicRecurring(
        payment: FinanceRecurringPayment,
        currentEval: EvaluatedRecurringPayment?,
        startYm: YearMonth,
        asOfStr: String,
        endStr: String,
        push: (String, Long, Boolean, Int) -> Unit
    ) {
        val monthStep =
            when (payment.cadence) {
                RecurringCadence.QUARTERLY -> 3
                RecurringCadence.YEARLY -> 12
                else -> 1
            }
        val maxOffset = if (payment.cadence == RecurringCadence.YEARLY) 0 else 4
        var m = 0
        while (m <= maxOffset) {
            val ym = startYm.plusMonths(m.toLong())
            val date = clampDayDate(ym, payment.dayOfMonth)
            if (date in asOfStr..endStr && !(m == 0 && currentEval?.isPaid == true)) {
                val usePartial = m == 0 && currentEval?.isPartial == true
                val amt =
                    if (usePartial) {
                        currentEval?.remainingAmountMinor ?: payment.amountMinor
                    } else {
                        payment.amountMinor
                    }
                push(date, amt, usePartial, m)
            }
            m += monthStep
        }
    }

    @Suppress("LongParameterList")
    private fun appendCreditEvents(
        events: MutableList<CashflowForecastEvent>,
        activeAccounts: List<FinanceAccount>,
        nativeBalances: Map<String, Long>,
        startYm: YearMonth,
        asOfStr: String,
        endStr: String,
        convertToBase: (Long, String?) -> Long?
    ) {
        for (acc in activeAccounts) {
            if (acc.type != AccountType.CREDIT) continue
            val nativeBal = nativeBalances[acc.id] ?: 0L
            if (nativeBal >= 0L) continue
            var remainingDebt = -nativeBal

            val push = { date: String, rawAmount: Long, tag: String ->
                if (rawAmount > 0L) {
                    val converted = convertToBase(rawAmount, acc.id)
                    if (converted != null && converted > 0L) {
                        events.add(
                            CashflowForecastEvent(
                                id = "cc:${acc.id}:$date:$tag",
                                date = date,
                                kind = CashflowForecastEventKind.CREDIT_PAYMENT,
                                title = acc.name,
                                amountMinor = -converted,
                                accountId = acc.id,
                                sourceId = acc.id
                            )
                        )
                    }
                }
            }

            val graceDate = acc.creditGraceEndDate?.take(10)
            if (graceDate != null && graceDate in asOfStr..endStr) {
                push(graceDate, remainingDebt, "grace")
                remainingDebt = 0L
            }

            val dueDay = acc.creditPaymentDueDay
            if (remainingDebt > 0L && dueDay != null && dueDay in 1..31) {
                val minPay =
                    if (acc.creditMinPaymentMinor != null && acc.creditMinPaymentMinor > 0L) {
                        acc.creditMinPaymentMinor
                    } else {
                        remainingDebt
                    }
                for (m in 0..4) {
                    if (remainingDebt <= 0L) break
                    val date = clampDayDate(startYm.plusMonths(m.toLong()), dueDay)
                    if (date !in asOfStr..endStr) continue
                    val payAmt = min(minPay, remainingDebt)
                    push(date, payAmt, "due-$m")
                    remainingDebt -= payAmt
                }
            }
        }
    }

    @Suppress("LongParameterList")
    private fun appendSavingsEvents(
        events: MutableList<CashflowForecastEvent>,
        savingsRules: List<FinanceSavingsRule>,
        accountById: Map<String, FinanceAccount>,
        nativeBalances: Map<String, Long>,
        startYm: YearMonth,
        asOfStr: String,
        endStr: String,
        convertToBase: (Long, String?) -> Long?
    ) {
        for (rule in savingsRules) {
            if (rule.deletedAt != null) continue
            val acc = accountById[rule.accountId] ?: continue
            val nativeBal = nativeBalances[acc.id] ?: 0L
            if (nativeBal <= 0L) continue

            val payoutDay = rule.payoutDay ?: 1
            val targetAccId =
                if (rule.payoutAccountId != null && rule.payoutAccountId in accountById) {
                    rule.payoutAccountId
                } else {
                    acc.id
                }

            for (m in 0..4) {
                val ym = startYm.plusMonths(m.toLong())
                val periodKey = RecurringEngine.getPeriodKey(ym.year, ym.monthValue)
                val date = clampDayDate(ym, payoutDay)
                if (date !in asOfStr..endStr) continue
                if (m == 0 && rule.lastAccruedPeriod == periodKey) continue

                val interestMinor = SavingsEngine.computeSavingsForecast(rule, nativeBal, date).monthlyInterestMinor
                if (interestMinor <= 0L) continue
                val converted = convertToBase(interestMinor, acc.id)
                if (converted == null || converted <= 0L) continue
                events.add(
                    CashflowForecastEvent(
                        id = "sav:${rule.id}:$date",
                        date = date,
                        kind = CashflowForecastEventKind.SAVINGS_INTEREST,
                        title = acc.name,
                        amountMinor = converted,
                        accountId = targetAccId,
                        sourceId = rule.id
                    )
                )
            }
        }
    }

    @Suppress("LongParameterList")
    private fun buildForecastResult(
        horizonDays: Int,
        startDate: LocalDate,
        asOfStr: String,
        endStr: String,
        baseCurrency: String,
        startingLiquidMinor: Long,
        events: List<CashflowForecastEvent>,
        missingCurrencies: List<String>
    ): CashflowForecastResult {
        val eventsByDate = events.groupBy { it.date }
        var totalInflow = 0L
        var totalOutflow = 0L
        for (ev in events) {
            if (ev.amountMinor >= 0L) {
                totalInflow += ev.amountMinor
            } else {
                totalOutflow += -ev.amountMinor
            }
        }

        val points = mutableListOf<CashflowForecastPoint>()
        var runningBalance = startingLiquidMinor
        var minBalance = startingLiquidMinor
        var minDate = asOfStr
        var firstGapDate: String? = null

        for (offset in 0..horizonDays) {
            val date = startDate.plusDays(offset.toLong()).toString()
            val dayEvents = eventsByDate[date].orEmpty()
            var delta = 0L
            for (ev in dayEvents) delta += ev.amountMinor
            runningBalance += delta
            if (runningBalance < minBalance) {
                minBalance = runningBalance
                minDate = date
            }
            if (firstGapDate == null && runningBalance < 0L) {
                firstGapDate = date
            }
            points.add(CashflowForecastPoint(offset, date, delta, runningBalance, dayEvents))
        }

        val hasCashGap = minBalance < 0L
        return CashflowForecastResult(
            horizonDays = horizonDays,
            asOfDate = asOfStr,
            endDate = endStr,
            baseCurrency = baseCurrency,
            startingLiquidMinor = startingLiquidMinor,
            endingLiquidMinor = runningBalance,
            minBalanceMinor = minBalance,
            minBalanceDate = minDate,
            totalInflowMinor = totalInflow,
            totalOutflowMinor = totalOutflow,
            netDeltaMinor = totalInflow - totalOutflow,
            hasCashGap = hasCashGap,
            firstCashGapDate = firstGapDate,
            cashGapShortfallMinor = if (hasCashGap) -minBalance else 0L,
            missingCurrencies = missingCurrencies,
            events = events,
            points = points
        )
    }
}
