package app.strata.finance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.LocalPrivacyBlur
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataHapticType
import app.strata.core.designsystem.StrataProgressBar
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTheme
import app.strata.core.designsystem.iconForCategory
import app.strata.core.designsystem.rememberStrataHaptics
import app.strata.core.finance.CategoryBreakdownItem
import app.strata.core.finance.ComparisonMode
import app.strata.core.finance.DeltaSentiment
import app.strata.core.finance.DonutSlice
import app.strata.core.finance.MetricDelta
import app.strata.core.finance.MonthlySeriesPoint
import app.strata.core.finance.OverviewAnalyticsMath
import app.strata.core.finance.PeriodComparisonEngine
import app.strata.core.model.AppLocale
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private enum class TrendChartMode { CASHFLOW, NET_WORTH }

private val MONTH_LETTERS_RU = listOf("Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д")
private val MONTH_LETTERS_EN = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")

@Composable
internal fun OverviewPeriodKpiCard(
    snapshot: OverviewSnapshot,
    locale: AppLocale,
    onPeriodModeChange: (OverviewPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onComparisonModeChange: (ComparisonMode) -> Unit = {}
) {
    val colors = StrataTheme.colors
    val haptics = rememberStrataHaptics()
    val privacyBlur = LocalPrivacyBlur.current
    val isRu = locale == AppLocale.RU
    val summary = snapshot.periodSummary
    val comparison = snapshot.periodComparison?.takeIf { it.hasBaselineData }
    val newLabel = stringResource(R.string.analytics_delta_new)
    val ppUnit = stringResource(R.string.analytics_pp_unit)
    val period = snapshot.periodState
    val periodLabel = formatOverviewPeriodLabel(period, locale)
    val saldoColor =
        when {
            summary.netBalanceMinor > 0L -> colors.moneyIncome
            summary.netBalanceMinor < 0L -> colors.moneyExpense
            else -> colors.textPrimary
        }
    val savingsLabel =
        if (privacyBlur) {
            "•••%"
        } else {
            OverviewAnalyticsMath.formatSavingsRatePercent(summary.savingsRate)
        }
    val savingsDeltaPp = comparison?.savingsRateDeltaPp
    val savingsDeltaText =
        savingsDeltaPp?.let { pp ->
            if (privacyBlur) "•• $ppUnit" else PeriodComparisonEngine.formatDeltaPp(pp, ppUnit, isRu)
        }
    val savingsDeltaSentiment =
        when {
            savingsDeltaPp == null || savingsDeltaPp == 0.0 -> DeltaSentiment.NEUTRAL
            savingsDeltaPp > 0.0 -> DeltaSentiment.POSITIVE
            else -> DeltaSentiment.NEGATIVE
        }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onShiftPeriod(-1) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.analytics_prev_period),
                        tint = colors.textSecondary
                    )
                }
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { onShiftPeriod(1) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.analytics_next_period),
                        tint = colors.textSecondary
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.analytics_mode_month),
                    selected = period.mode == OverviewPeriodMode.MONTH,
                    onClick = { onPeriodModeChange(OverviewPeriodMode.MONTH) },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.analytics_mode_year),
                    selected = period.mode == OverviewPeriodMode.YEAR,
                    onClick = { onPeriodModeChange(OverviewPeriodMode.YEAR) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (period.mode == OverviewPeriodMode.MONTH) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StrataSegmentedPill(
                        label = stringResource(R.string.analytics_compare_mom),
                        selected = period.comparisonMode == ComparisonMode.MOM,
                        onClick = {
                            if (period.comparisonMode != ComparisonMode.MOM) {
                                haptics.perform(StrataHapticType.TAB_SWITCH)
                                onComparisonModeChange(ComparisonMode.MOM)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    StrataSegmentedPill(
                        label = stringResource(R.string.analytics_compare_yoy),
                        selected = period.comparisonMode == ComparisonMode.YOY,
                        onClick = {
                            if (period.comparisonMode != ComparisonMode.YOY) {
                                haptics.perform(StrataHapticType.TAB_SWITCH)
                                onComparisonModeChange(ComparisonMode.YOY)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                StrataBadge(
                    text = stringResource(R.string.analytics_vs_year, period.year - 1),
                    containerColor = colors.bgElevated,
                    contentColor = colors.textSecondary
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiMetricTile(
                    label = stringResource(R.string.analytics_kpi_income),
                    value = MoneyFormatter.formatMinor(summary.totalIncomeMinor, snapshot.baseCurrency, locale),
                    valueColor = colors.moneyIncome,
                    delta = comparison?.income,
                    deltaNewLabel = newLabel,
                    isRu = isRu,
                    privacyBlur = privacyBlur,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricTile(
                    label = stringResource(R.string.analytics_kpi_expense),
                    value = MoneyFormatter.formatMinor(summary.netExpenseMinor, snapshot.baseCurrency, locale),
                    valueColor = colors.moneyExpense,
                    delta = comparison?.netExpense,
                    deltaNewLabel = newLabel,
                    isRu = isRu,
                    privacyBlur = privacyBlur,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiMetricTile(
                    label = stringResource(R.string.analytics_kpi_saldo),
                    value = MoneyFormatter.formatMinor(summary.netBalanceMinor, snapshot.baseCurrency, locale),
                    valueColor = saldoColor,
                    delta = comparison?.netBalance,
                    deltaNewLabel = newLabel,
                    isRu = isRu,
                    privacyBlur = privacyBlur,
                    modifier = Modifier.weight(1f)
                )
                KpiPercentTile(
                    label = stringResource(R.string.analytics_kpi_savings_rate),
                    value = savingsLabel,
                    valueColor = if (summary.savingsRate < 0.0) colors.moneyExpense else colors.accentBrand,
                    deltaText = savingsDeltaText,
                    deltaSentiment = savingsDeltaSentiment,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PeriodDeltaPill(text: String, sentiment: DeltaSentiment) {
    val colors = StrataTheme.colors
    val (bg, fg) =
        when (sentiment) {
            DeltaSentiment.POSITIVE -> colors.moneyIncome.copy(alpha = 0.14f) to colors.moneyIncome
            DeltaSentiment.NEGATIVE -> colors.moneyExpense.copy(alpha = 0.14f) to colors.moneyExpense
            DeltaSentiment.NEUTRAL -> colors.bgSurface to colors.textMuted
        }
    StrataBadge(text = text, containerColor = bg, contentColor = fg)
}

@Composable
private fun KpiMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    delta: MetricDelta? = null,
    deltaNewLabel: String = "",
    isRu: Boolean = false,
    privacyBlur: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.bgElevated
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AmountText(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = valueColor
            )
            delta?.let { d ->
                val text =
                    if (privacyBlur) {
                        "••%"
                    } else {
                        PeriodComparisonEngine.formatDeltaPercent(d, deltaNewLabel, isRu)
                    }
                PeriodDeltaPill(text = text, sentiment = d.sentiment)
            }
        }
    }
}

@Composable
private fun KpiPercentTile(
    label: String,
    value: String,
    valueColor: Color,
    deltaText: String? = null,
    deltaSentiment: DeltaSentiment = DeltaSentiment.NEUTRAL,
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.bgElevated
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style =
                MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            deltaText?.let { text ->
                PeriodDeltaPill(text = text, sentiment = deltaSentiment)
            }
        }
    }
}

@Composable
internal fun OverviewTrendChartCard(snapshot: OverviewSnapshot, locale: AppLocale) {
    val colors = StrataTheme.colors
    val isRu = locale == AppLocale.RU
    val privacyBlur = LocalPrivacyBlur.current
    val series = snapshot.monthlySeries
    var mode by remember { mutableStateOf(TrendChartMode.CASHFLOW) }
    var selectedMonth by remember(snapshot.periodState.year, snapshot.periodState.month) {
        mutableIntStateOf(snapshot.periodState.month.coerceIn(1, 12))
    }

    val hasAnyCashflow = series.any { it.incomeMinor > 0L || it.netExpenseMinor > 0L }
    val nwBounds = remember(series) { OverviewAnalyticsMath.computeNetWorthBounds(series) }
    val selectedPoint = series.firstOrNull { it.month == selectedMonth }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.analytics_trend_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.analytics_trend_cashflow),
                    selected = mode == TrendChartMode.CASHFLOW,
                    onClick = { mode = TrendChartMode.CASHFLOW },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.analytics_trend_net_worth),
                    selected = mode == TrendChartMode.NET_WORTH,
                    onClick = { mode = TrendChartMode.NET_WORTH },
                    modifier = Modifier.weight(1f)
                )
            }

            if (mode == TrendChartMode.CASHFLOW && !hasAnyCashflow) {
                Text(
                    text = stringResource(R.string.analytics_trend_empty, snapshot.periodState.year),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else if (mode == TrendChartMode.NET_WORTH && nwBounds == null) {
                Text(
                    text = stringResource(R.string.analytics_net_worth_empty, snapshot.periodState.year),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                if (selectedPoint != null) {
                    SelectedMonthStrip(
                        point = selectedPoint,
                        mode = mode,
                        year = snapshot.periodState.year,
                        currency = snapshot.baseCurrency,
                        locale = locale
                    )
                }

                val axisLabels =
                    if (mode == TrendChartMode.CASHFLOW) {
                        val ceiling = OverviewAnalyticsMath.computeCashflowCeilingMinor(series)
                        listOf(ceiling, ceiling / 2L, 0L)
                    } else {
                        val bounds = nwBounds!!
                        listOf(bounds.second, (bounds.first + bounds.second) / 2L, bounds.first)
                    }

                Row(
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.width(48.dp).fillMaxHeight().padding(bottom = 18.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        axisLabels.forEach { tick ->
                            Text(
                                text =
                                if (privacyBlur) {
                                    "•••"
                                } else {
                                    OverviewAnalyticsMath.formatCompactAxisAmount(tick, isRu)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Box(
                            modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .pointerInput(series) {
                                    detectTapGestures { offset ->
                                        if (size.width > 0) {
                                            val slot = (offset.x / size.width.toFloat() * 12f).toInt()
                                            selectedMonth = (slot + 1).coerceIn(1, 12)
                                        }
                                    }
                                }
                        ) {
                            if (mode == TrendChartMode.CASHFLOW) {
                                CashflowCanvas(
                                    series = series,
                                    selectedMonth = selectedMonth,
                                    ceilingMinor = axisLabels.first()
                                )
                            } else {
                                val bounds = nwBounds!!
                                NetWorthCanvas(
                                    series = series,
                                    selectedMonth = selectedMonth,
                                    minMinor = bounds.first,
                                    maxMinor = bounds.second
                                )
                            }
                        }
                        val letters = if (isRu) MONTH_LETTERS_RU else MONTH_LETTERS_EN
                        Row(modifier = Modifier.fillMaxWidth().height(18.dp)) {
                            letters.forEachIndexed { idx, letter ->
                                val isSelected = idx + 1 == selectedMonth
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) colors.accentBrand else colors.textMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedMonthStrip(
    point: MonthlySeriesPoint,
    mode: TrendChartMode,
    year: Int,
    currency: String,
    locale: AppLocale
) {
    val colors = StrataTheme.colors
    val monthLabel = localizedShortMonth(point.month, locale)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.bgElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$monthLabel $year",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            if (mode == TrendChartMode.CASHFLOW) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmountText(
                        text = MoneyFormatter.formatMinor(point.incomeMinor, currency, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.moneyIncome
                    )
                    AmountText(
                        text = MoneyFormatter.formatMinor(point.netExpenseMinor, currency, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.moneyExpense
                    )
                }
            } else {
                val nw = point.netWorthMinor
                if (nw != null) {
                    AmountText(
                        text = MoneyFormatter.formatMinor(nw, currency, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentBrand
                    )
                } else {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun CashflowCanvas(series: List<MonthlySeriesPoint>, selectedMonth: Int, ceilingMinor: Long) {
    val colors = StrataTheme.colors
    val safeCeiling = ceilingMinor.coerceAtLeast(100L).toFloat()
    val gridColor = colors.borderSubtle
    val incomeColor = colors.moneyIncome
    val expenseColor = colors.moneyExpense
    val saldoColor = colors.accentBrand
    val highlightColor = colors.accentBrand.copy(alpha = 0.12f)

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val slotW = w / 12f
        val barW = (slotW * 0.28f).coerceAtLeast(3f)

        listOf(0f, h * 0.5f, h).forEach { y ->
            drawLine(color = gridColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1f)
        }

        val linePath = Path()
        var pathStarted = false

        series.forEach { pt ->
            val idx = (pt.month - 1).coerceIn(0, 11)
            val left = idx * slotW
            val centerX = left + slotW / 2f

            if (pt.month == selectedMonth) {
                drawRoundRect(
                    color = highlightColor,
                    topLeft = Offset(left + 1f, 0f),
                    size = Size((slotW - 2f).coerceAtLeast(2f), h),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }

            val incRatio = (pt.incomeMinor.toFloat() / safeCeiling).coerceIn(0f, 1f)
            val expRatio = (pt.netExpenseMinor.toFloat() / safeCeiling).coerceIn(0f, 1f)
            val incH = incRatio * (h - 6f)
            val expH = expRatio * (h - 6f)

            if (incH > 1f) {
                drawRoundRect(
                    color = incomeColor,
                    topLeft = Offset(centerX - barW - 1.5f, h - incH),
                    size = Size(barW, incH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
            if (expH > 1f) {
                drawRoundRect(
                    color = expenseColor,
                    topLeft = Offset(centerX + 1.5f, h - expH),
                    size = Size(barW, expH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            if (pt.incomeMinor > 0L || pt.netExpenseMinor > 0L) {
                val saldoRatio = (pt.netBalanceMinor.toFloat() / safeCeiling).coerceIn(0f, 1f)
                val saldoY = h - saldoRatio * (h - 6f)
                if (!pathStarted) {
                    linePath.moveTo(centerX, saldoY)
                    pathStarted = true
                } else {
                    linePath.lineTo(centerX, saldoY)
                }
            }
        }

        if (pathStarted) {
            drawPath(path = linePath, color = saldoColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun NetWorthCanvas(series: List<MonthlySeriesPoint>, selectedMonth: Int, minMinor: Long, maxMinor: Long) {
    val colors = StrataTheme.colors
    val gridColor = colors.borderSubtle
    val strokeColor = colors.accentBrand
    val fillStart = colors.accentBrand.copy(alpha = 0.28f)
    val fillEnd = colors.accentBrand.copy(alpha = 0.02f)
    val span = (maxMinor - minMinor).coerceAtLeast(1L).toFloat()

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val slotW = w / 12f
        val padY = 8f
        val chartH = (h - padY * 2f).coerceAtLeast(1f)

        listOf(padY, h * 0.5f, h - padY).forEach { y ->
            drawLine(color = gridColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1f)
        }

        val points =
            series.mapNotNull { pt ->
                val nw = pt.netWorthMinor ?: return@mapNotNull null
                val x = (pt.month - 1) * slotW + slotW / 2f
                val ratio = ((nw - minMinor).toFloat() / span).coerceIn(0f, 1f)
                val y = (h - padY) - ratio * chartH
                Triple(pt.month, x, y)
            }
        if (points.isEmpty()) return@Canvas

        if (points.size >= 2) {
            val linePath = Path()
            val areaPath = Path()
            points.forEachIndexed { i, (_, x, y) ->
                if (i == 0) {
                    linePath.moveTo(x, y)
                    areaPath.moveTo(x, h - padY)
                    areaPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    areaPath.lineTo(x, y)
                }
            }
            areaPath.lineTo(points.last().second, h - padY)
            areaPath.close()

            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(listOf(fillStart, fillEnd))
            )
            drawPath(
                path = linePath,
                color = strokeColor,
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )
        }

        points.forEach { (month, x, y) ->
            val radius = if (month == selectedMonth) 7f else 4f
            drawCircle(color = strokeColor, radius = radius, center = Offset(x, y))
        }
    }
}

@Composable
internal fun OverviewCategoryBreakdownCard(
    snapshot: OverviewSnapshot,
    locale: AppLocale,
    onCategoryClick: (String) -> Unit
) {
    val colors = StrataTheme.colors
    val privacyBlur = LocalPrivacyBlur.current
    val otherLabel = stringResource(R.string.analytics_categories_other)
    val palette =
        listOf(
            colors.accentBrand,
            colors.accentSecondary,
            colors.goalEnvelope,
            colors.debtLent,
            colors.radarWarn,
            colors.moneyCompensation
        )
    val slices =
        remember(snapshot.categoryBreakdown, otherLabel) {
            OverviewAnalyticsMath.buildDonutSlices(snapshot.categoryBreakdown, otherLabel)
        }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.analytics_categories_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (snapshot.categoryBreakdown.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.analytics_tap_to_filter),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            if (snapshot.categoryBreakdown.isEmpty()) {
                Text(
                    text = stringResource(R.string.analytics_categories_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            } else {
                if (slices.isNotEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryDonutCanvas(slices = slices, palette = palette)
                        Column(
                            modifier = Modifier.widthIn(max = 108.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.analytics_kpi_expense),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            AmountText(
                                text =
                                MoneyFormatter.formatMinor(
                                    snapshot.periodSummary.netExpenseMinor,
                                    snapshot.baseCurrency,
                                    locale
                                ),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                val activeCatDeltas = snapshot.periodComparison?.takeIf { it.hasBaselineData }?.categoryDeltas
                val deltaNewLabel = stringResource(R.string.analytics_delta_new)
                snapshot.categoryBreakdown.forEachIndexed { idx, item ->
                    val dotColor = palette[idx % palette.size]
                    CategoryBreakdownRow(
                        item = item,
                        iconKey = snapshot.categoryIcons[item.categoryId],
                        dotColor = dotColor,
                        currency = snapshot.baseCurrency,
                        locale = locale,
                        privacyBlur = privacyBlur,
                        delta = activeCatDeltas?.get(item.categoryId),
                        deltaNewLabel = deltaNewLabel,
                        onClick = { onCategoryClick(item.categoryId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryDonutCanvas(slices: List<DonutSlice>, palette: List<Color>) {
    val trackColor = StrataTheme.colors.bgElevated
    Canvas(modifier = Modifier.size(164.dp)) {
        val strokeWidth = 22.dp.toPx()
        val diameter = (minOf(size.width, size.height) - strokeWidth).coerceAtLeast(1f)
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth)
        )
        val gap = if (slices.size > 1) 2.5f else 0f
        var startAngle = -90f
        slices.forEachIndexed { idx, slice ->
            val sweep = (slice.sweepDegrees - gap).coerceAtLeast(1f)
            drawArc(
                color = palette[idx % palette.size],
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )
            startAngle += slice.sweepDegrees
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    item: CategoryBreakdownItem,
    iconKey: String?,
    dotColor: Color,
    currency: String,
    locale: AppLocale,
    privacyBlur: Boolean,
    delta: MetricDelta? = null,
    deltaNewLabel: String = "",
    onClick: () -> Unit
) {
    val colors = StrataTheme.colors
    val isRu = locale == AppLocale.RU
    val shareText = if (privacyBlur) "••%" else "${(item.share * 100.0).roundToInt()}%"

    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.bgElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Icon(
                imageVector = iconForCategory(iconKey, item.categoryName),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = item.categoryName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            delta?.let { d ->
                val text =
                    if (privacyBlur) {
                        "••%"
                    } else {
                        PeriodComparisonEngine.formatDeltaPercent(d, deltaNewLabel, isRu)
                    }
                PeriodDeltaPill(text = text, sentiment = d.sentiment)
            }
            Text(
                text = shareText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            AmountText(
                text = MoneyFormatter.formatMinor(item.netSpentMinor, currency, locale),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (item.isOverLimit) colors.moneyExpense else colors.textPrimary
            )
        }

        val limit = item.periodLimitMinor
        if (limit != null && limit > 0L) {
            val ratio = (item.netSpentMinor.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
            StrataProgressBar(
                progress = ratio,
                color = if (item.isOverLimit) colors.moneyExpense else dotColor,
                trackColor = colors.bgSurface,
                height = 5.dp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.isOverLimit) {
                    StrataBadge(
                        text = stringResource(R.string.analytics_budget_over),
                        containerColor = colors.moneyExpense.copy(alpha = 0.16f),
                        contentColor = colors.moneyExpense
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                AmountText(
                    text =
                    "${MoneyFormatter.formatMinor(item.netSpentMinor, currency, locale)} / " +
                        MoneyFormatter.formatMinor(limit, currency, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}

private fun formatOverviewPeriodLabel(period: OverviewPeriodState, locale: AppLocale): String {
    if (period.mode == OverviewPeriodMode.YEAR) {
        return if (locale == AppLocale.RU) "${period.year} г." else "${period.year}"
    }
    val javaLocale = if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US
    val monthName =
        Month.of(period.month.coerceIn(1, 12))
            .getDisplayName(TextStyle.FULL_STANDALONE, javaLocale)
            .replaceFirstChar { it.titlecase(javaLocale) }
    return if (locale == AppLocale.RU) "$monthName ${period.year} г." else "$monthName ${period.year}"
}

private fun localizedShortMonth(month: Int, locale: AppLocale): String {
    val javaLocale = if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US
    return Month.of(month.coerceIn(1, 12))
        .getDisplayName(TextStyle.SHORT_STANDALONE, javaLocale)
        .replaceFirstChar { it.titlecase(javaLocale) }
}
