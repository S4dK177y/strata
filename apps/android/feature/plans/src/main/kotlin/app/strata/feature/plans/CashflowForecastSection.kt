package app.strata.feature.plans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.CashflowForecastEngine
import app.strata.core.finance.CashflowForecastEvent
import app.strata.core.finance.CashflowForecastEventKind
import app.strata.core.finance.CashflowForecastPoint
import app.strata.core.finance.CashflowForecastResult
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.model.AppLocale
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private const val HORIZON_30 = 30
private const val HORIZON_90 = 90

@Composable
internal fun CashflowForecastSection(uiState: PlansUiState, locale: AppLocale, exchangeRates: ExchangeRatesConfig?) {
    val colors = StrataTheme.colors
    var horizonDays by rememberSaveable { mutableIntStateOf(HORIZON_30) }
    val forecast =
        remember(
            horizonDays,
            uiState.asOfDate,
            uiState.accounts,
            uiState.transactions,
            uiState.recurringPayments,
            uiState.recurringMarks,
            uiState.savingsRules,
            uiState.baseCurrency,
            exchangeRates,
            uiState.balances
        ) {
            CashflowForecastEngine.computeCashflowForecast(
                horizonDays = horizonDays,
                asOfDate = uiState.asOfDate,
                accounts = uiState.accounts,
                transactions = uiState.transactions,
                recurringPayments = uiState.recurringPayments,
                recurringMarks = uiState.recurringMarks,
                savingsRules = uiState.savingsRules,
                baseCurrency = uiState.baseCurrency,
                exchangeRates = exchangeRates,
                precomputedBalances = uiState.balances
            )
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            ForecastHeaderCard(
                horizonDays = horizonDays,
                onSelectHorizon = { horizonDays = it }
            )
        }

        if (forecast.hasCashGap && forecast.firstCashGapDate != null) {
            item(key = "gap-alert") {
                ForecastGapAlertBanner(forecast = forecast, locale = locale)
            }
        }

        if (forecast.missingCurrencies.isNotEmpty()) {
            item(key = "missing-fx") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = colors.radarWarn,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text =
                            stringResource(
                                R.string.forecast_missing_fx,
                                forecast.missingCurrencies.joinToString(", ")
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        item(key = "kpis") {
            ForecastKpiGrid(forecast = forecast, locale = locale)
        }

        item(key = "chart") {
            ForecastChartCard(forecast = forecast, locale = locale)
        }

        item(key = "events-header") {
            Text(
                text = stringResource(R.string.forecast_events_title, forecast.events.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }

        if (forecast.events.isEmpty()) {
            item(key = "empty") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.forecast_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(items = forecast.events, key = { it.id }) { event ->
                ForecastEventRow(
                    event = event,
                    baseCurrency = forecast.baseCurrency,
                    locale = locale
                )
            }
        }
    }
}

@Composable
private fun ForecastHeaderCard(horizonDays: Int, onSelectHorizon: (Int) -> Unit) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = colors.accentBrand,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.forecast_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    modifier =
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.bgElevated)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(HORIZON_30, HORIZON_90).forEach { h ->
                        val active = horizonDays == h
                        Surface(
                            modifier =
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onSelectHorizon(h) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) colors.accentBrand else Color.Transparent
                        ) {
                            Text(
                                text = stringResource(R.string.forecast_days_chip, h),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) colors.textOnAccent else colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.forecast_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun ForecastGapAlertBanner(forecast: CashflowForecastResult, locale: AppLocale) {
    val colors = StrataTheme.colors
    val gapDate = formatShortDate(forecast.firstCashGapDate.orEmpty(), locale)
    val minDate = formatShortDate(forecast.minBalanceDate, locale)
    val shortfall =
        MoneyFormatter.formatMinor(-forecast.cashGapShortfallMinor, forecast.baseCurrency, locale)
    val displayShortfall = if (StrataTheme.privacyBlur) "••••" else shortfall

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.moneyExpense.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.moneyExpense.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = colors.moneyExpense,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.forecast_gap_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.moneyExpense
                )
                Text(
                    text = stringResource(R.string.forecast_gap_body, gapDate, minDate, displayShortfall),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun ForecastKpiGrid(forecast: CashflowForecastResult, locale: AppLocale) {
    val colors = StrataTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ForecastKpiTile(
                label = stringResource(R.string.forecast_kpi_start),
                value = MoneyFormatter.formatMinor(forecast.startingLiquidMinor, forecast.baseCurrency, locale),
                valueColor = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            ForecastKpiTile(
                label = stringResource(R.string.forecast_kpi_end),
                value = MoneyFormatter.formatMinor(forecast.endingLiquidMinor, forecast.baseCurrency, locale),
                valueColor = if (forecast.endingLiquidMinor < 0L) colors.moneyExpense else colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ForecastKpiTile(
                label = stringResource(R.string.forecast_kpi_inflow),
                value =
                "+" +
                    MoneyFormatter.formatMinor(forecast.totalInflowMinor, forecast.baseCurrency, locale),
                valueColor = colors.moneyIncome,
                modifier = Modifier.weight(1f)
            )
            val outflowAmt = if (forecast.totalOutflowMinor > 0L) -forecast.totalOutflowMinor else 0L
            ForecastKpiTile(
                label = stringResource(R.string.forecast_kpi_outflow),
                value = MoneyFormatter.formatMinor(outflowAmt, forecast.baseCurrency, locale),
                valueColor = colors.moneyExpense,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ForecastKpiTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AmountText(
                text = value,
                color = valueColor,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun ForecastChartCard(forecast: CashflowForecastResult, locale: AppLocale) {
    val colors = StrataTheme.colors
    val blur = StrataTheme.privacyBlur
    val lineColor = if (forecast.hasCashGap) colors.moneyExpense else colors.accentBrand
    val minStr =
        if (blur) {
            "••••"
        } else {
            MoneyFormatter.formatMinor(forecast.minBalanceMinor, forecast.baseCurrency, locale)
        }
    val minDateStr = formatShortDate(forecast.minBalanceDate, locale)

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.forecast_chart_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.forecast_min_line, minDateStr, minStr),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val statusColor = if (forecast.hasCashGap) colors.moneyExpense else colors.radarOk
                StrataBadge(
                    text =
                    stringResource(
                        if (forecast.hasCashGap) {
                            R.string.forecast_status_gap
                        } else {
                            R.string.forecast_status_safe
                        }
                    ),
                    containerColor = statusColor.copy(alpha = 0.14f),
                    contentColor = statusColor
                )
            }

            ForecastLineChartCanvas(
                points = forecast.points,
                lineColor = lineColor,
                zeroColor = colors.moneyExpense,
                gridColor = colors.borderSubtle,
                modifier = Modifier.fillMaxWidth().height(168.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatShortDate(forecast.asOfDate, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                Text(
                    text = formatShortDate(forecast.endDate, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun ForecastLineChartCanvas(
    points: List<CashflowForecastPoint>,
    lineColor: Color,
    zeroColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    Canvas(modifier = modifier) {
        if (points.isEmpty()) return@Canvas
        val minRaw = points.minOf { it.balanceMinor }
        val maxRaw = points.maxOf { it.balanceMinor }
        val minVal = min(0L, minRaw).toFloat()
        val maxVal = max(0L, maxRaw).toFloat()
        val span = max(1f, maxVal - minVal)
        val topPad = 12f
        val botPad = 12f
        val drawH = max(1f, size.height - topPad - botPad)
        val stepX = if (points.size > 1) size.width / (points.size - 1).toFloat() else size.width

        fun yFor(value: Float): Float = topPad + (1f - (value - minVal) / span) * drawH

        drawLine(
            color = gridColor.copy(alpha = 0.5f),
            start = Offset(0f, topPad),
            end = Offset(size.width, topPad),
            strokeWidth = 1f
        )
        drawLine(
            color = gridColor.copy(alpha = 0.5f),
            start = Offset(0f, topPad + drawH),
            end = Offset(size.width, topPad + drawH),
            strokeWidth = 1f
        )

        val zeroY = yFor(0f)
        drawLine(
            color = zeroColor.copy(alpha = 0.55f),
            start = Offset(0f, zeroY),
            end = Offset(size.width, zeroY),
            strokeWidth = 2f,
            pathEffect = dashEffect
        )

        val linePath = Path()
        val fillPath = Path()
        points.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val y = yFor(pt.balanceMinor.toFloat())
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, zeroY)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        val lastX = (points.size - 1) * stepX
        fillPath.lineTo(lastX, zeroY)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush =
            Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.03f)),
                startY = topPad,
                endY = topPad + drawH
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun ForecastEventRow(event: CashflowForecastEvent, baseCurrency: String, locale: AppLocale) {
    val colors = StrataTheme.colors
    val (icon, tint, kindTextRes) =
        when (event.kind) {
            CashflowForecastEventKind.SAVINGS_INTEREST ->
                Triple(Icons.Rounded.AutoAwesome, colors.moneyIncome, R.string.forecast_kind_savings)
            CashflowForecastEventKind.CREDIT_PAYMENT ->
                Triple(Icons.Rounded.CreditCard, colors.radarWarn, R.string.forecast_kind_credit)
            CashflowForecastEventKind.RECURRING ->
                Triple(Icons.Rounded.Repeat, colors.accentBrand, R.string.forecast_kind_recurring)
        }
    val signedFormatted =
        if (event.amountMinor >= 0L) {
            "+" + MoneyFormatter.formatMinor(event.amountMinor, baseCurrency, locale)
        } else {
            MoneyFormatter.formatMinor(event.amountMinor, baseCurrency, locale)
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.bgSurface,
        border = BorderStroke(1.dp, colors.borderSubtle)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier =
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StrataBadge(
                            text = stringResource(kindTextRes),
                            containerColor = tint.copy(alpha = 0.14f),
                            contentColor = tint
                        )
                        if (event.isPartial) {
                            StrataBadge(
                                text = stringResource(R.string.forecast_partial_badge),
                                containerColor = colors.radarWarn.copy(alpha = 0.16f),
                                contentColor = colors.radarWarn
                            )
                        }
                    }
                    Text(
                        text = formatShortDate(event.date, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                AmountText(
                    text = signedFormatted,
                    color = if (event.amountMinor >= 0L) colors.moneyIncome else colors.moneyExpense,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            HorizontalDivider(color = colors.borderSubtle.copy(alpha = 0.4f))
        }
    }
}

private fun formatShortDate(isoDate: String, locale: AppLocale): String {
    if (isoDate.length < 10) return isoDate
    val parsed = runCatching { LocalDate.parse(isoDate.take(10)) }.getOrNull() ?: return isoDate
    val javaLocale = if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US
    return parsed.format(DateTimeFormatter.ofPattern("d MMM", javaLocale))
}
