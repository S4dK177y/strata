package app.strata.core.finance

import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class PromoRadarStatus(val wireName: String, val urgency: Int) {
    EXPIRED("expired", 0),
    EXPIRING_SOON("expiring_soon", 1),
    ACTIVE("active", 2),
    BASE("base", 3)
}

data class PromoRadarInfo(val status: PromoRadarStatus, val effectiveRate: Double, val daysLeft: Int?)

data class SavingsForecast(
    val effectiveRate: Double,
    val radar: PromoRadarInfo,
    val monthlyInterestMinor: Long,
    val annualInterestMinor: Long
)

data class SavingsPortfolioItem(
    val account: FinanceAccount,
    val rule: FinanceSavingsRule,
    val balanceMinor: Long,
    val forecast: SavingsForecast
)

data class SavingsPortfolioSummary(
    val items: List<SavingsPortfolioItem>,
    val totalTrackedBalanceMinor: Long,
    val weightedEffectiveRate: Double,
    val totalMonthlyInterestMinor: Long,
    val totalAnnualInterestMinor: Long,
    val activePromoCount: Int,
    val expiringSoonCount: Int,
    val expiredCount: Int,
    val alertCount: Int
)

data class SavingsPeriodAccrualResult(
    val periodKey: String,
    val interestMinor: Long,
    val averageBalanceMinor: Long,
    val minBalanceMinor: Long,
    val effectiveRateAvg: Double,
    val daysCount: Int
)

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `savings.ts`.
 */
object SavingsEngine {
    fun diffCalendarDays(targetDate: String, asOfDate: String): Int {
        val target = LocalDate.parse(targetDate.take(10))
        val asOf = LocalDate.parse(asOfDate.take(10))
        return ChronoUnit.DAYS.between(asOf, target).toInt()
    }

    fun getEffectiveRate(rule: FinanceSavingsRule, asOfDate: String): Double = if (
        rule.promoEndDate != null &&
        rule.promoRate > 0.0 &&
        diffCalendarDays(rule.promoEndDate, asOfDate) >= 0
    ) {
        rule.promoRate
    } else {
        rule.baseRate
    }

    fun getPromoRadarStatus(
        rule: FinanceSavingsRule,
        asOfDate: String,
        warningThresholdDays: Int = 14
    ): PromoRadarInfo {
        val effectiveRate = getEffectiveRate(rule, asOfDate)
        if (rule.promoEndDate == null || rule.promoRate <= rule.baseRate) {
            return PromoRadarInfo(PromoRadarStatus.BASE, effectiveRate, null)
        }
        val daysLeft = diffCalendarDays(rule.promoEndDate, asOfDate)
        return when {
            daysLeft < 0 -> PromoRadarInfo(PromoRadarStatus.EXPIRED, effectiveRate, 0)
            daysLeft <= warningThresholdDays ->
                PromoRadarInfo(PromoRadarStatus.EXPIRING_SOON, effectiveRate, daysLeft)
            else -> PromoRadarInfo(PromoRadarStatus.ACTIVE, effectiveRate, daysLeft)
        }
    }

    fun computeSavingsForecast(
        rule: FinanceSavingsRule,
        currentBalanceMinor: Long,
        asOfDate: String,
        warningThresholdDays: Int = 14
    ): SavingsForecast {
        val radar = getPromoRadarStatus(rule, asOfDate, warningThresholdDays)
        val effectiveRate = radar.effectiveRate
        val monthlyPrincipalMinor =
            if (rule.accrualType == SavingsAccrualType.MIN_BALANCE && rule.minBalanceOverrideMinor != null) {
                rule.minBalanceOverrideMinor
            } else {
                currentBalanceMinor
            }
        val monthlyInterestMinor = jsRound((max(0L, monthlyPrincipalMinor).toDouble() * effectiveRate) / 12.0)

        if (currentBalanceMinor <= 0L) {
            return SavingsForecast(effectiveRate, radar, 0L, 0L)
        }

        val activePromoDays =
            if (rule.promoEndDate != null && rule.promoRate > 0.0) {
                max(0, diffCalendarDays(rule.promoEndDate, asOfDate))
            } else {
                0
            }
        val promoMonths = if (activePromoDays > 0) min(12.0, activePromoDays.toDouble() / 30.4375) else 0.0
        val baseMonths = 12.0 - promoMonths

        val annualInterestMinor =
            if (rule.capitalization) {
                val promoFactor = (1.0 + rule.promoRate / 12.0).pow(promoMonths)
                val baseFactor = (1.0 + rule.baseRate / 12.0).pow(baseMonths)
                jsRound(currentBalanceMinor.toDouble() * (promoFactor * baseFactor - 1.0))
            } else {
                val simpleRate = (rule.promoRate * promoMonths) / 12.0 + (rule.baseRate * baseMonths) / 12.0
                jsRound(currentBalanceMinor.toDouble() * simpleRate)
            }

        return SavingsForecast(
            effectiveRate = effectiveRate,
            radar = radar,
            monthlyInterestMinor = monthlyInterestMinor,
            annualInterestMinor = annualInterestMinor
        )
    }

    fun computeSavingsPortfolioSummary(
        accounts: List<FinanceAccount>,
        rules: List<FinanceSavingsRule>,
        balances: Map<String, Long>,
        asOfDate: String,
        warningThresholdDays: Int = 14
    ): SavingsPortfolioSummary {
        val accountMap = accounts.filter { it.deletedAt == null && it.isActive }.associateBy { it.id }
        val items = mutableListOf<SavingsPortfolioItem>()
        var totalTrackedBalanceMinor = 0L
        var weightedRateNumerator = 0.0
        var totalMonthlyInterestMinor = 0L
        var totalAnnualInterestMinor = 0L
        var activePromoCount = 0
        var expiringSoonCount = 0
        var expiredCount = 0

        for (rule in rules) {
            if (rule.deletedAt != null) continue
            val account = accountMap[rule.accountId] ?: continue
            val balanceMinor = balances[account.id] ?: account.initialBalanceMinor
            val forecast = computeSavingsForecast(rule, balanceMinor, asOfDate, warningThresholdDays)
            val positiveBalance = max(0L, balanceMinor)

            totalTrackedBalanceMinor += positiveBalance
            weightedRateNumerator += positiveBalance.toDouble() * forecast.effectiveRate
            totalMonthlyInterestMinor += forecast.monthlyInterestMinor
            totalAnnualInterestMinor += forecast.annualInterestMinor

            when (forecast.radar.status) {
                PromoRadarStatus.ACTIVE -> activePromoCount++
                PromoRadarStatus.EXPIRING_SOON -> expiringSoonCount++
                PromoRadarStatus.EXPIRED -> expiredCount++
                PromoRadarStatus.BASE -> Unit
            }

            items.add(SavingsPortfolioItem(account, rule, balanceMinor, forecast))
        }

        items.sortWith(
            compareBy<SavingsPortfolioItem>(
                { it.forecast.radar.status.urgency },
                { it.forecast.radar.daysLeft ?: 99_999 },
                { -it.balanceMinor }
            )
        )

        val weightedRate =
            if (totalTrackedBalanceMinor > 0L) {
                weightedRateNumerator / totalTrackedBalanceMinor.toDouble()
            } else {
                0.0
            }

        return SavingsPortfolioSummary(
            items = items,
            totalTrackedBalanceMinor = totalTrackedBalanceMinor,
            weightedEffectiveRate = weightedRate,
            totalMonthlyInterestMinor = totalMonthlyInterestMinor,
            totalAnnualInterestMinor = totalAnnualInterestMinor,
            activePromoCount = activePromoCount,
            expiringSoonCount = expiringSoonCount,
            expiredCount = expiredCount,
            alertCount = expiringSoonCount + expiredCount
        )
    }

    fun buildSavingsAccrualExternalHash(ruleId: String, periodKey: String): String = "interest:$ruleId:$periodKey"

    fun getPreviousPeriodKey(year: Int, month: Int): String {
        val prev = YearMonth.of(year, month).minusMonths(1)
        return "${prev.year}-${prev.monthValue.toString().padStart(2, '0')}"
    }

    fun computeAccruedInterestForPeriod(
        account: FinanceAccount,
        rule: FinanceSavingsRule,
        transactions: List<FinanceTransaction>,
        periodKey: String
    ): SavingsPeriodAccrualResult {
        val ym = YearMonth.parse(periodKey.take(7))
        val daysCount = ym.lengthOfMonth()
        val daysInYear = if (Year.isLeap(ym.year.toLong())) 366.0 else 365.0
        val periodStart = ym.atDay(1).toString()
        val periodEnd = ym.atEndOfMonth().toString()
        val accrualHash = buildSavingsAccrualExternalHash(rule.id, periodKey)

        var balance = account.initialBalanceMinor
        val deltasByDay = mutableMapOf<String, Long>()

        for (tx in transactions) {
            if (!BalancesEngine.isConfirmedActiveTx(tx) || tx.externalHash == accrualHash) continue
            val delta = BalancesEngine.getAccountDeltaForTx(account.id, tx)
            if (delta == 0L) continue

            val dateKey = tx.occurredAt.take(10)
            if (dateKey < periodStart) {
                balance += delta
            } else if (dateKey <= periodEnd) {
                deltasByDay[dateKey] = (deltasByDay[dateKey] ?: 0L) + delta
            }
        }

        var sumPositiveBalance = 0L
        var minPositiveBalance = Long.MAX_VALUE
        var sumDailyRate = 0.0
        var dailyInterestFloat = 0.0

        for (day in 1..daysCount) {
            val dayKey = ym.atDay(day).toString()
            balance += deltasByDay[dayKey] ?: 0L
            val posBal = max(0L, balance)
            sumPositiveBalance += posBal
            if (posBal < minPositiveBalance) minPositiveBalance = posBal

            val rate = getEffectiveRate(rule, dayKey)
            val dailyRate = rate / daysInYear
            sumDailyRate += dailyRate
            dailyInterestFloat += posBal.toDouble() * dailyRate
        }

        if (minPositiveBalance == Long.MAX_VALUE) minPositiveBalance = 0L

        val interestMinor =
            if (rule.accrualType == SavingsAccrualType.MIN_BALANCE) {
                val principalMinor =
                    rule.minBalanceOverrideMinor?.let { max(0L, it) } ?: max(0L, minPositiveBalance)
                jsRound(principalMinor.toDouble() * sumDailyRate)
            } else {
                jsRound(dailyInterestFloat)
            }

        return SavingsPeriodAccrualResult(
            periodKey = periodKey,
            interestMinor = interestMinor,
            averageBalanceMinor = jsRound(sumPositiveBalance.toDouble() / daysCount.toDouble()),
            minBalanceMinor = minPositiveBalance,
            effectiveRateAvg = sumDailyRate * (daysInYear / daysCount.toDouble()),
            daysCount = daysCount
        )
    }

    fun getDueSavingsAccrualPeriod(rule: FinanceSavingsRule, asOfDate: String): String? {
        if (!rule.autoAccrual || rule.deletedAt != null) return null
        val date = LocalDate.parse(asOfDate.take(10))
        val clampedPayoutDay = rule.payoutDay.coerceIn(1, YearMonth.from(date).lengthOfMonth())
        if (date.dayOfMonth < clampedPayoutDay) return null

        val prevPeriod = getPreviousPeriodKey(date.year, date.monthValue)
        if (rule.lastAccruedPeriod != null && prevPeriod <= rule.lastAccruedPeriod) return null
        return prevPeriod
    }
}
