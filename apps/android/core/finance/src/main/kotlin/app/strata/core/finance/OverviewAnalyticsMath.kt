package app.strata.core.finance

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

data class DonutSlice(
    val categoryId: String?,
    val label: String,
    val amountMinor: Long,
    val share: Double,
    val sweepDegrees: Float,
    val isOther: Boolean = false
)

object OverviewAnalyticsMath {
    private const val MINOR_PER_MAJOR = 100.0
    private const val THOUSAND = 1_000.0
    private const val MILLION = 1_000_000.0
    private const val BILLION = 1_000_000_000.0
    private const val FULL_CIRCLE = 360f
    private const val MIN_CEILING_MINOR = 100L

    fun formatCompactAxisAmount(minor: Long, isRu: Boolean): String {
        if (minor == 0L) return "0"
        val sign = if (minor < 0L) "−" else ""
        val absMajor = abs(minor.toDouble()) / MINOR_PER_MAJOR
        val decSep = if (isRu) ',' else '.'

        fun formatOneDec(value: Double): String {
            val roundedTenths = (value * 10.0).roundToInt()
            val whole = roundedTenths / 10
            val frac = roundedTenths % 10
            return if (frac == 0) "$whole" else "$whole$decSep$frac"
        }

        val body =
            when {
                absMajor >= BILLION -> {
                    val unit = if (isRu) " млрд" else "B"
                    "${formatOneDec(absMajor / BILLION)}$unit"
                }
                absMajor >= MILLION -> {
                    val unit = if (isRu) " млн" else "M"
                    "${formatOneDec(absMajor / MILLION)}$unit"
                }
                absMajor >= THOUSAND -> {
                    val unit = if (isRu) " тыс" else "k"
                    "${formatOneDec(absMajor / THOUSAND)}$unit"
                }
                else -> absMajor.roundToInt().toString()
            }
        return "$sign$body"
    }

    fun computeCashflowCeilingMinor(series: List<MonthlySeriesPoint>): Long {
        val rawMax =
            series.maxOfOrNull { pt ->
                maxOf(pt.incomeMinor, pt.netExpenseMinor, abs(pt.netBalanceMinor))
            } ?: 0L
        if (rawMax <= MIN_CEILING_MINOR) return MIN_CEILING_MINOR
        val major = rawMax.toDouble() / MINOR_PER_MAJOR
        val magnitude = 10.0.pow(kotlin.math.floor(log10(major.coerceAtLeast(1.0))))
        val normalized = major / magnitude
        val nice =
            when {
                normalized <= 1.0 -> 1.0
                normalized <= 2.0 -> 2.0
                normalized <= 2.5 -> 2.5
                normalized <= 5.0 -> 5.0
                else -> ceil(normalized)
            }
        return max(MIN_CEILING_MINOR, (nice * magnitude * MINOR_PER_MAJOR).toLong())
    }

    fun computeNetWorthBounds(series: List<MonthlySeriesPoint>): Pair<Long, Long>? {
        val values = series.mapNotNull { it.netWorthMinor }
        if (values.isEmpty()) return null
        val rawMin = values.min()
        val rawMax = values.max()
        if (rawMin == rawMax) {
            val pad = max(100L, (abs(rawMax.toDouble()) * 0.1).toLong())
            return (rawMin - pad) to (rawMax + pad)
        }
        val span = rawMax - rawMin
        val pad = max(100L, (span.toDouble() * 0.12).toLong())
        return (rawMin - pad) to (rawMax + pad)
    }

    fun buildDonutSlices(
        breakdown: List<CategoryBreakdownItem>,
        otherLabel: String,
        maxNamedSlices: Int = 5
    ): List<DonutSlice> {
        val positive = breakdown.filter { it.netSpentMinor > 0L }.sortedByDescending { it.netSpentMinor }
        if (positive.isEmpty()) return emptyList()
        val totalMinor = positive.sumOf { it.netSpentMinor }.toDouble()
        if (totalMinor <= 0.0) return emptyList()

        val head = positive.take(maxNamedSlices)
        val tail = positive.drop(maxNamedSlices)
        val merged =
            buildList {
                head.forEach { item ->
                    val share = item.netSpentMinor.toDouble() / totalMinor
                    add(
                        DonutSlice(
                            categoryId = item.categoryId,
                            label = item.categoryName,
                            amountMinor = item.netSpentMinor,
                            share = share,
                            sweepDegrees = (share * FULL_CIRCLE).toFloat(),
                            isOther = false
                        )
                    )
                }
                if (tail.isNotEmpty()) {
                    val otherMinor = tail.sumOf { it.netSpentMinor }
                    val share = otherMinor.toDouble() / totalMinor
                    add(
                        DonutSlice(
                            categoryId = null,
                            label = otherLabel,
                            amountMinor = otherMinor,
                            share = share,
                            sweepDegrees = (share * FULL_CIRCLE).toFloat(),
                            isOther = true
                        )
                    )
                }
            }

        val usedDegrees = merged.dropLast(1).sumOf { it.sweepDegrees.toDouble() }.toFloat()
        val last = merged.last()
        return merged.dropLast(1) + last.copy(sweepDegrees = (FULL_CIRCLE - usedDegrees).coerceAtLeast(0f))
    }

    fun formatSavingsRatePercent(savingsRate: Double): String {
        if (!savingsRate.isFinite()) return "0%"
        val pct = (savingsRate * 100.0).roundToInt().coerceIn(-999, 999)
        return when {
            pct > 0 -> "+$pct%"
            pct < 0 -> "−${abs(pct)}%"
            else -> "0%"
        }
    }

    fun computeCreditCoveragePercent(summary: CreditCardSummary): Int {
        if (summary.totalDebtMinor <= 0L) return 100
        val buffer = summary.totalOwnBufferMinor.coerceAtLeast(0L)
        return ((buffer * 100L) / summary.totalDebtMinor).coerceIn(0L, 100L).toInt()
    }

    private val EN_SHORT_MONTHS =
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val RU_SHORT_MONTHS =
        listOf("янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")

    fun formatShortDueDate(isoDate: String, isRussian: Boolean): String {
        val parts = isoDate.take(10).split("-")
        if (parts.size != 3) return isoDate
        val month = parts[1].toIntOrNull() ?: return isoDate
        val day = parts[2].toIntOrNull() ?: return isoDate
        if (month !in 1..12 || day !in 1..31) return isoDate
        val shortMonth = if (isRussian) RU_SHORT_MONTHS[month - 1] else EN_SHORT_MONTHS[month - 1]
        return "$day $shortMonth"
    }
}
