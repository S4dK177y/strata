package app.strata.feature.storieswrapped

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.YearlyWrappedReport
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.network.WrappedSettingsDto
import app.strata.design.tokens.StrataAccentKey
import app.strata.design.tokens.StrataTokens
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val WRAPPED_SLIDE_COUNT = 9

@Composable
fun YearlyWrappedOverlay(
    report: YearlyWrappedReport,
    availableYears: List<Int>,
    currency: String,
    accent: AccentPalette,
    locale: AppLocale,
    wrappedSettings: WrappedSettingsDto,
    onSelectYear: (Int) -> Unit,
    onSaveCoefficients: (Long, Long, Long, Int, (Result<Unit>) -> Unit) -> Unit,
    onRenderShare: (YearlyWrappedReport, String, AccentPalette, AppLocale, Boolean, (File) -> Unit) -> Unit,
    onShareFile: (File) -> Unit,
    onClose: () -> Unit
) {
    var currentSlide by remember { mutableIntStateOf(0) }
    var progress by remember(currentSlide) { mutableFloatStateOf(0f) }
    var showSettings by remember { mutableStateOf(false) }
    var yearMenuOpen by remember { mutableStateOf(false) }
    var isRenderingShare by remember { mutableStateOf(false) }

    BackHandler {
        when {
            showSettings -> showSettings = false
            yearMenuOpen -> yearMenuOpen = false
            else -> onClose()
        }
    }

    val isPaused = showSettings || yearMenuOpen || currentSlide == WRAPPED_SLIDE_COUNT - 1
    LaunchedEffect(currentSlide, isPaused) {
        while (!isPaused && progress < 1f) {
            delay(50L)
            progress = (progress + 0.0072f).coerceAtMost(1f)
            if (progress >= 1f && currentSlide < WRAPPED_SLIDE_COUNT - 1) {
                currentSlide += 1
                progress = 0f
            }
        }
    }

    val accentKey =
        StrataAccentKey.entries.firstOrNull { it.wireName == accent.wireName } ?: StrataAccentKey.EMERALD
    val slidePalette =
        listOf(
            Color(StrataTokens.accent(accentKey, true).accentBrand),
            Color(StrataTokens.dark.moneyIncome),
            Color(StrataTokens.dark.moneyExpense),
            Color(StrataTokens.accent(StrataAccentKey.OCEAN, true).accentBrand),
            Color(StrataTokens.accent(StrataAccentKey.AMETHYST, true).accentBrand),
            Color(StrataTokens.dark.goalEnvelope),
            Color(StrataTokens.accent(StrataAccentKey.SUNSET, true).accentBrand),
            Color(StrataTokens.dark.debtLent),
            Color(StrataTokens.accent(accentKey, true).accentSecondary)
        )
    val slideAccent = slidePalette[currentSlide % slidePalette.size]

    Box(
        modifier =
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                var dragSum = 0f
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragSum > 150f && !showSettings && !yearMenuOpen) onClose()
                        dragSum = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount > 0f) dragSum += dragAmount
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(StrataTokens.dark.bgCanvas),
                            slideAccent.copy(alpha = 0.42f),
                            Color(StrataTokens.dark.bgCanvas)
                        )
                    )
                )
        ) {
            // Left 25% / Right 75% tap areas (disabled on Share slide buttons)
            if (currentSlide < WRAPPED_SLIDE_COUNT - 1) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier =
                        Modifier
                            .fillMaxHeight()
                            .weight(0.25f)
                            .clickable {
                                if (currentSlide > 0) {
                                    currentSlide -= 1
                                    progress = 0f
                                }
                            }
                    )
                    Box(
                        modifier =
                        Modifier
                            .fillMaxHeight()
                            .weight(0.75f)
                            .clickable {
                                if (currentSlide < WRAPPED_SLIDE_COUNT - 1) {
                                    currentSlide += 1
                                    progress = 0f
                                }
                            }
                    )
                }
            }

            // Top progress + controls
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp).align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    repeat(WRAPPED_SLIDE_COUNT) { idx ->
                        val p =
                            when {
                                idx < currentSlide -> 1f
                                idx == currentSlide -> if (idx == WRAPPED_SLIDE_COUNT - 1) 1f else progress
                                else -> 0f
                            }
                        Box(
                            modifier =
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.White.copy(alpha = 0.28f))
                        ) {
                            Box(
                                modifier =
                                Modifier
                                    .fillMaxWidth(p)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.White)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.clickable { yearMenuOpen = true }
                        ) {
                            Text(
                                text = "${report.year} ▾",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = yearMenuOpen,
                            onDismissRequest = { yearMenuOpen = false }
                        ) {
                            availableYears.forEach { year ->
                                DropdownMenuItem(
                                    text = { Text(year.toString()) },
                                    onClick = {
                                        yearMenuOpen = false
                                        onSelectYear(year)
                                    }
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.sw_coeffs_title),
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = onClose) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.sw_close),
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Center Slide Content (9 Slides)
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 84.dp).align(Alignment.Center)
            ) {
                WrappedSlideBody(
                    slideIndex = currentSlide,
                    report = report,
                    currency = currency,
                    locale = locale,
                    isRenderingShare = isRenderingShare,
                    onShareNormal = {
                        isRenderingShare = true
                        onRenderShare(report, currency, accent, locale, false) { file ->
                            isRenderingShare = false
                            onShareFile(file)
                        }
                    },
                    onShareBlurred = {
                        isRenderingShare = true
                        onRenderShare(report, currency, accent, locale, true) { file ->
                            isRenderingShare = false
                            onShareFile(file)
                        }
                    }
                )
            }
        }
    }

    if (showSettings) {
        WrappedCoefficientsDialog(
            initial = wrappedSettings,
            onDismiss = { showSettings = false },
            onSave = { coffee, shawarma, sub, hours ->
                // Updates data in-place WITHOUT resetting currentSlide!
                onSaveCoefficients(coffee, shawarma, sub, hours) {
                    showSettings = false
                }
            }
        )
    }
}

@Composable
private fun WrappedSlideBody(
    slideIndex: Int,
    report: YearlyWrappedReport,
    currency: String,
    locale: AppLocale,
    isRenderingShare: Boolean,
    onShareNormal: () -> Unit,
    onShareBlurred: () -> Unit
) {
    val isRu = locale == AppLocale.RU
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        when (slideIndex) {
            0 -> {
                Icon(Icons.Rounded.EmojiEvents, null, tint = Color.White, modifier = Modifier.size(48.dp))
                Text(
                    text = "${report.year}",
                    fontSize = 60.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = WrappedShareCardRenderer.localizeTitle(report.titleKey, locale),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = WrappedShareCardRenderer.localizeRank(report.disciplineRankKey, locale),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            1 -> {
                SlideLabel(stringResource(R.string.sw_slide_cashflow))
                SlideMoneyMetric(stringResource(R.string.sw_income), report.totalIncomeMinor, currency, locale)
                SlideMoneyMetric(stringResource(R.string.sw_expense), report.netExpenseMinor, currency, locale)
                SlideMoneyMetric(stringResource(R.string.sw_net_balance), report.netBalanceMinor, currency, locale)
            }

            2 -> {
                SlideLabel(stringResource(R.string.sw_slide_savings))
                Text(
                    text = "${(report.savingsRate * 100.0).roundToInt()}%",
                    fontSize = 56.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text =
                    if (isRu) {
                        "Плюсовых месяцев: ${report.positiveMonthsCount} из 12"
                    } else {
                        "Positive months: ${report.positiveMonthsCount} of 12"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.88f)
                )
                report.autonomyMonths?.let { months ->
                    Text(
                        text =
                        if (isRu) {
                            "Запас прочности: ${"%.1f".format(months)} мес."
                        } else {
                            "Runway: ${"%.1f".format(months)} months"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
            }

            3 -> {
                SlideLabel(stringResource(R.string.sw_slide_categories))
                if (report.topCategories.isEmpty()) {
                    Text(stringResource(R.string.sw_no_data), color = Color.White.copy(alpha = 0.8f))
                } else {
                    report.topCategories.take(5).forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${item.categoryName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            AmountText(
                                text = MoneyFormatter.formatMinor(item.netSpentMinor, currency, locale),
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            4 -> {
                SlideLabel(stringResource(R.string.sw_slide_passive))
                SlideMoneyMetric(
                    stringResource(R.string.sw_passive_total),
                    report.passiveIncomeMinor,
                    currency,
                    locale
                )
                Text(
                    text =
                    if (isRu) {
                        "☕ ${report.freeCoffeesCount} кофе · 🌯 ${report.freeShawarmasCount} шаурмы"
                    } else {
                        "☕ ${report.freeCoffeesCount} coffees · 🌯 ${report.freeShawarmasCount} shawarmas"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text =
                    if (isRu) {
                        "Оплачено подписок: ${"%.1f".format(report.freeSubscriptionMonths)} мес."
                    } else {
                        "Subscriptions covered: ${"%.1f".format(report.freeSubscriptionMonths)} mo"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            5 -> {
                SlideLabel(stringResource(R.string.sw_slide_top_purchase))
                val top = report.topPurchase
                if (top == null) {
                    Text(stringResource(R.string.sw_no_data), color = Color.White.copy(alpha = 0.8f))
                } else {
                    AmountText(
                        text = MoneyFormatter.formatMinor(top.amountMinor, currency, locale),
                        color = Color.White,
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(top.comment.ifBlank { top.categoryName }, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("${top.accountName} · ${top.dateStr}", color = Color.White.copy(alpha = 0.8f))
                    top.workHoursCost?.let { hours ->
                        Text(
                            text =
                            if (isRu) "≈ ${"%.1f".format(hours)} ч. работы" else "≈ ${"%.1f".format(hours)} work hours",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            6 -> {
                SlideLabel(stringResource(R.string.sw_slide_habits))
                SlideMoneyMetric(stringResource(R.string.sw_avg_check), report.avgExpenseCheckMinor, currency, locale)
                SlideMoneyMetric(stringResource(R.string.sw_cost_per_day), report.costPerDayMinor, currency, locale)
                report.favoriteCard?.let { fav ->
                    Text(
                        text =
                        if (isRu) {
                            "Любимая карта: ${fav.accountName} (${fav.expenseCount} оп.)"
                        } else {
                            "Favorite card: ${fav.accountName} (${fav.expenseCount} ops)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            7 -> {
                SlideLabel(stringResource(R.string.sw_slide_debts))
                SlideMoneyMetric(
                    stringResource(R.string.sw_lent_total),
                    report.lentHallOfFame.totalLentMinor,
                    currency,
                    locale
                )
                SlideMoneyMetric(
                    stringResource(R.string.sw_borrowed_total),
                    report.borrowedHallOfFame.totalBorrowedMinor,
                    currency,
                    locale
                )
                SlideMoneyMetric(
                    stringResource(R.string.sw_anti_fake),
                    report.antiFakeFilteredMinor,
                    currency,
                    locale
                )
            }

            else -> {
                SlideLabel(stringResource(R.string.sw_slide_share))
                Text(
                    text = WrappedShareCardRenderer.localizeTitle(report.titleKey, locale),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.sw_share_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onShareNormal,
                    enabled = !isRenderingShare,
                    shape = RoundedCornerShape(14.dp),
                    colors =
                    ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(StrataTokens.dark.bgCanvas)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Text("  ${stringResource(R.string.sw_share_png)}", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onShareBlurred,
                    enabled = !isRenderingShare,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.VisibilityOff, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = "  ${stringResource(R.string.sw_share_blurred)}",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SlideLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = Color.White.copy(alpha = 0.72f)
    )
}

@Composable
private fun SlideMoneyMetric(label: String, minor: Long, currency: String, locale: AppLocale) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
        AmountText(
            text = MoneyFormatter.formatMinor(minor, currency, locale),
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
        )
    }
}

@Composable
private fun WrappedCoefficientsDialog(
    initial: WrappedSettingsDto,
    onDismiss: () -> Unit,
    onSave: (Long, Long, Long, Int) -> Unit
) {
    val colors = StrataTheme.colors
    var coffee by remember { mutableStateOf(((initial.coffeePriceMinor ?: 25_000L) / 100L).toString()) }
    var shawarma by remember { mutableStateOf(((initial.shawarmaPriceMinor ?: 35_000L) / 100L).toString()) }
    var sub by remember { mutableStateOf(((initial.subscriptionAvgMinor ?: 39_900L) / 100L).toString()) }
    var hours by remember { mutableStateOf((initial.workHoursPerMonth ?: 160).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.sw_coeffs_title), color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = coffee,
                    onValueChange = { coffee = it.filter(Char::isDigit) },
                    label = stringResource(R.string.sw_coeff_coffee),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                StrataTextField(
                    value = shawarma,
                    onValueChange = { shawarma = it.filter(Char::isDigit) },
                    label = stringResource(R.string.sw_coeff_shawarma),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                StrataTextField(
                    value = sub,
                    onValueChange = { sub = it.filter(Char::isDigit) },
                    label = stringResource(R.string.sw_coeff_sub),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                StrataTextField(
                    value = hours,
                    onValueChange = { hours = it.filter(Char::isDigit) },
                    label = stringResource(R.string.sw_coeff_hours),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        (coffee.toLongOrNull() ?: 250L) * 100L,
                        (shawarma.toLongOrNull() ?: 350L) * 100L,
                        (sub.toLongOrNull() ?: 399L) * 100L,
                        hours.toIntOrNull() ?: 160
                    )
                }
            ) {
                Text(stringResource(R.string.sw_save), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.sw_cancel), color = colors.textSecondary)
            }
        }
    )
}
