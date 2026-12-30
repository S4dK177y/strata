package app.strata.core.finance

import kotlin.math.abs
import kotlin.math.roundToLong

enum class ComparisonMode {
    MOM,
    YOY
}

enum class DeltaSentiment {
    POSITIVE,
    NEGATIVE,
    NEUTRAL
}

data class ComparisonBaseline(val year: Int, val month: Int?, val effectiveMode: ComparisonMode)

data class MetricDelta(
    val currentMinor: Long,
    val previousMinor: Long,
    val deltaMinor: Long,
    val percentChange: Double?,
    val isNew: Boolean,
    val sentiment: DeltaSentiment
)

data class PeriodComparisonResult(
    val requestedMode: ComparisonMode,
    val effectiveMode: ComparisonMode,
    val baselineYear: Int,
    val baselineMonth: Int?,
    val hasBaselineData: Boolean,
    val income: MetricDelta,
    val netExpense: MetricDelta,
    val netBalance: MetricDelta,
    val savingsRateDeltaPp: Double?,
    val categoryDeltas: Map<String, MetricDelta>
)

object PeriodComparisonEngine {
    const val UNCATEGORIZED_KEY = "__uncategorized__"

    fun resolveComparisonPeriod(year: Int, month: Int?, mode: ComparisonMode): ComparisonBaseline {
        if (month == null || month == 0) {
            return ComparisonBaseline(year = year - 1, month = null, effectiveMode = ComparisonMode.YOY)
        }
        if (mode == ComparisonMode.YOY) {
            return ComparisonBaseline(year = year - 1, month = month, effectiveMode = ComparisonMode.YOY)
        }
        return if (month == 1) {
            ComparisonBaseline(year = year - 1, month = 12, effectiveMode = ComparisonMode.MOM)
        } else {
            ComparisonBaseline(year = year, month = month - 1, effectiveMode = ComparisonMode.MOM)
        }
    }

    fun computeMetricDelta(currentMinor: Long, previousMinor: Long, invertPolarity: Boolean = false): MetricDelta {
        val deltaMinor = currentMinor - previousMinor
        val isNew = previousMinor == 0L && currentMinor != 0L
        val percentChange: Double? =
            when {
                previousMinor == 0L && currentMinor == 0L -> 0.0
                previousMinor == 0L -> null
                else -> ((deltaMinor * 1000.0) / abs(previousMinor).toDouble()).roundToLong() / 10.0
            }
        val sentiment =
            if (deltaMinor == 0L) {
                DeltaSentiment.NEUTRAL
            } else {
                val isGood = if (invertPolarity) deltaMinor < 0L else deltaMinor > 0L
                if (isGood) DeltaSentiment.POSITIVE else DeltaSentiment.NEGATIVE
            }
        return MetricDelta(
            currentMinor = currentMinor,
            previousMinor = previousMinor,
            deltaMinor = deltaMinor,
            percentChange = percentChange,
            isNew = isNew,
            sentiment = sentiment
        )
    }

    fun computePeriodComparison(
        categories: List<FinanceCategory>,
        transactions: List<FinanceTransaction>,
        year: Int,
        month: Int?,
        mode: ComparisonMode
    ): PeriodComparisonResult {
        val baseline = resolveComparisonPeriod(year, month, mode)
        val currSummary = BalancesEngine.computePeriodSummary(transactions, year, month)
        val prevSummary = BalancesEngine.computePeriodSummary(transactions, baseline.year, baseline.month)
        val currBreakdown = BalancesEngine.computeCategoryBreakdown(categories, transactions, year, month)
        val prevBreakdown =
            BalancesEngine.computeCategoryBreakdown(categories, transactions, baseline.year, baseline.month)

        val hasBaselineData = prevSummary.totalIncomeMinor > 0L || prevSummary.netExpenseMinor > 0L

        val prevCatMap =
            prevBreakdown.associate { (it.categoryId ?: UNCATEGORIZED_KEY) to it.netSpentMinor }
        val categoryDeltas =
            currBreakdown.associate { item ->
                val key = item.categoryId ?: UNCATEGORIZED_KEY
                val prevMinor = prevCatMap[key] ?: 0L
                key to computeMetricDelta(item.netSpentMinor, prevMinor, invertPolarity = true)
            }

        val savingsRateDeltaPp =
            if (hasBaselineData) {
                ((currSummary.savingsRate - prevSummary.savingsRate) * 1000.0).roundToLong() / 10.0
            } else {
                null
            }

        return PeriodComparisonResult(
            requestedMode = mode,
            effectiveMode = baseline.effectiveMode,
            baselineYear = baseline.year,
            baselineMonth = baseline.month,
            hasBaselineData = hasBaselineData,
            income = computeMetricDelta(currSummary.totalIncomeMinor, prevSummary.totalIncomeMinor, false),
            netExpense = computeMetricDelta(currSummary.netExpenseMinor, prevSummary.netExpenseMinor, true),
            netBalance = computeMetricDelta(currSummary.netBalanceMinor, prevSummary.netBalanceMinor, false),
            savingsRateDeltaPp = savingsRateDeltaPp,
            categoryDeltas = categoryDeltas
        )
    }

    fun formatDeltaPercent(delta: MetricDelta, newLabel: String, isRussian: Boolean = false): String {
        val pct = delta.percentChange
        if (delta.isNew || pct == null) return newLabel
        return formatSignedDecimal(pct, suffix = "%", isRussian = isRussian)
    }

    fun formatDeltaPp(deltaPp: Double, unitLabel: String, isRussian: Boolean = false): String =
        formatSignedDecimal(deltaPp, suffix = " $unitLabel", isRussian = isRussian)

    private fun formatSignedDecimal(value: Double, suffix: String, isRussian: Boolean): String {
        val tenths = (abs(value) * 10.0).roundToLong()
        val whole = tenths / 10L
        val frac = tenths % 10L
        val decSep = if (isRussian) ',' else '.'
        val body = if (frac == 0L) "$whole" else "$whole$decSep$frac"
        return when {
            value > 0.0 -> "+$body$suffix"
            value < 0.0 -> "−$body$suffix"
            else -> "0$suffix"
        }
    }
}
