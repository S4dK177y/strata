package app.strata.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.LocalPrivacyBlur
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataTheme
import app.strata.core.designsystem.iconForCategory
import app.strata.core.finance.AccountType
import app.strata.core.finance.CreditCardSummary
import app.strata.core.finance.CreditCoverageStatus
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.OverviewAnalyticsMath
import app.strata.core.finance.PromoRadarInfo
import app.strata.core.finance.PromoRadarStatus
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import app.strata.core.model.AppLocale
import app.strata.design.tokens.StrataTokens
import app.strata.feature.capital.CapitalLogic
import app.strata.feature.operations.colorForTransactionType
import app.strata.feature.operations.iconForTransactionType
import app.strata.feature.operations.transactionTypeMeta

@Composable
internal fun HeroCreditCoverageStrip(
    creditSummary: CreditCardSummary,
    baseCurrency: String,
    locale: AppLocale,
    onClick: () -> Unit
) {
    val colors = StrataTheme.colors
    val privacyBlur = LocalPrivacyBlur.current
    val coveragePct = OverviewAnalyticsMath.computeCreditCoveragePercent(creditSummary)
    val pctText = if (privacyBlur) "••%" else "$coveragePct%"
    val darkTokens = StrataTokens.palette(darkTheme = true)
    val lightLift = if (colors.isDark) 0f else 0.28f
    val onHeroIncome = lerp(Color(darkTokens.moneyIncome), Color.White, lightLift)
    val onHeroWarn = lerp(Color(darkTokens.radarWarn), Color.White, lightLift)
    val onHeroExpense = lerp(Color(darkTokens.moneyExpense), Color.White, lightLift)
    val barColor =
        when (creditSummary.coverageStatus) {
            CreditCoverageStatus.NO_DEBT,
            CreditCoverageStatus.COVERED_LIQUID -> onHeroIncome
            CreditCoverageStatus.COVERED_WITH_SAVINGS -> onHeroWarn
            CreditCoverageStatus.SHORTFALL -> onHeroExpense
        }
    val statusText =
        when (creditSummary.coverageStatus) {
            CreditCoverageStatus.NO_DEBT -> stringResource(R.string.hero_credit_no_debt)
            CreditCoverageStatus.COVERED_LIQUID -> stringResource(R.string.hero_credit_covered, pctText)
            CreditCoverageStatus.COVERED_WITH_SAVINGS ->
                stringResource(R.string.hero_credit_covered_savings, pctText)
            CreditCoverageStatus.SHORTFALL -> stringResource(R.string.hero_credit_shortfall, pctText)
        }
    val isRu = locale == AppLocale.RU

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = if (colors.isDark) 0.24f else 0.36f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.hero_credit_available),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                    AmountText(
                        text = MoneyFormatter.formatMinor(creditSummary.totalAvailableMinor, baseCurrency, locale),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val rightLabel =
                        if (creditSummary.totalDebtMinor > 0L) {
                            R.string.hero_credit_debt_short
                        } else {
                            R.string.hero_credit_limit_short
                        }
                    val rightAmount =
                        if (creditSummary.totalDebtMinor > 0L) {
                            creditSummary.totalDebtMinor
                        } else {
                            creditSummary.totalLimitMinor
                        }
                    Text(
                        text = stringResource(rightLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                    AmountText(
                        text = MoneyFormatter.formatMinor(rightAmount, baseCurrency, locale),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (creditSummary.totalDebtMinor > 0L) onHeroExpense else Color.White
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = (coveragePct / 100f).coerceIn(0.03f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barColor)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = barColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                creditSummary.nextDueDate?.let { dueIso ->
                    val shortDue = OverviewAnalyticsMath.formatShortDueDate(dueIso, isRussian = isRu)
                    Text(
                        text = stringResource(R.string.hero_credit_due, shortDue),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun AccountPreviewRow(
    account: FinanceAccount,
    balanceMinor: Long,
    currency: String,
    baseCurrency: String = "RUB",
    exchangeRates: ExchangeRatesConfig? = null,
    radar: PromoRadarInfo? = null,
    locale: AppLocale,
    onClick: () -> Unit = {}
) {
    val colors = StrataTheme.colors
    val icon =
        when (account.type) {
            AccountType.CREDIT -> Icons.Rounded.CreditCard
            AccountType.SAVINGS -> Icons.Rounded.Savings
            AccountType.DEPOSIT -> Icons.Rounded.AccountBalance
            AccountType.CASH -> Icons.Rounded.Payments
            AccountType.DEBIT -> Icons.Rounded.AccountBalanceWallet
        }
    FrostedGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.bgElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentBrand,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (account.isDefault) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = stringResource(R.string.overview_primary_card),
                            tint = colors.radarWarn,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    radar?.let { info ->
                        val (bg, fg) =
                            when (info.status) {
                                PromoRadarStatus.ACTIVE -> colors.moneyIncome.copy(alpha = 0.16f) to colors.moneyIncome
                                PromoRadarStatus.EXPIRING_SOON ->
                                    colors.radarWarn.copy(alpha = 0.16f) to colors.radarWarn
                                PromoRadarStatus.EXPIRED ->
                                    colors.moneyExpense.copy(alpha = 0.16f) to colors.moneyExpense
                                PromoRadarStatus.BASE -> colors.bgElevated to colors.textSecondary
                            }
                        StrataBadge(
                            text = CapitalLogic.formatRatePercentBadge(info.effectiveRate, locale),
                            containerColor = bg,
                            contentColor = fg
                        )
                    }
                }
                Text(
                    text = overviewAccountTypeLabel(account.type.wireName),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                AmountText(
                    text = MoneyFormatter.formatMinor(balanceMinor, currency, locale),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (balanceMinor < 0L) colors.moneyExpense else colors.textPrimary
                )
                if (!currency.equals(baseCurrency, ignoreCase = true)) {
                    val conv =
                        CurrencyConverter.convertMinorAmount(balanceMinor, currency, baseCurrency, exchangeRates)
                    if (conv.missingRate) {
                        Text(
                            text = stringResource(R.string.currency_no_rate),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.radarWarn
                        )
                    } else {
                        AmountText(
                            text = "≈ ${MoneyFormatter.formatMinor(conv.amountMinor, baseCurrency, locale)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecentTransactionRow(
    tx: FinanceTransaction,
    currency: String,
    baseCurrency: String = "RUB",
    exchangeRates: ExchangeRatesConfig? = null,
    categoryName: String? = null,
    categoryIconKey: String? = null,
    accountFromName: String? = null,
    accountToName: String? = null,
    locale: AppLocale,
    onClick: () -> Unit
) {
    val colors = StrataTheme.colors
    val meta = transactionTypeMeta(tx.type)
    val typeColor = colorForTransactionType(tx.type, colors)
    val activeSplits = tx.splits.filter { it.deletedAt == null }
    val isSplit = activeSplits.size >= 2
    val icon =
        if (!categoryName.isNullOrBlank()) {
            iconForCategory(categoryIconKey, categoryName)
        } else {
            iconForTransactionType(tx.type)
        }
    val titleText = categoryName ?: stringResource(meta.labelRes)
    val accountText =
        if (tx.type == TransactionType.TRANSFER && !accountFromName.isNullOrBlank() && !accountToName.isNullOrBlank()) {
            "$accountFromName → $accountToName"
        } else {
            accountFromName
        }
    val subtitleParts =
        buildList {
            if (!accountText.isNullOrBlank()) add(accountText)
            if (tx.comment.isNotBlank()) add(tx.comment)
            add(tx.occurredAt.take(10))
        }
    val signed =
        when (meta.sign) {
            "+" -> tx.amountMinor
            "−" -> -tx.amountMinor
            else -> tx.amountMinor
        }

    FrostedGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(40.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.bgElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(typeColor)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSplit) {
                        StrataBadge(
                            text = stringResource(R.string.overview_split_badge, activeSplits.size),
                            containerColor = colors.bgElevated,
                            contentColor = colors.textSecondary
                        )
                    }
                    if (tx.status == TransactionStatus.DRAFT) {
                        StrataBadge(
                            text = stringResource(R.string.overview_draft_badge),
                            containerColor = colors.radarWarn.copy(alpha = 0.16f),
                            contentColor = colors.radarWarn
                        )
                    }
                }
                Text(
                    text = subtitleParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                AmountText(
                    text = MoneyFormatter.formatMinor(signed, currency, locale, showSign = meta.sign == "+"),
                    color = typeColor,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                )
                if (!currency.equals(baseCurrency, ignoreCase = true)) {
                    val conv = CurrencyConverter.convertMinorAmount(signed, currency, baseCurrency, exchangeRates)
                    if (conv.missingRate) {
                        Text(
                            text = stringResource(R.string.currency_no_rate),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.radarWarn
                        )
                    } else {
                        AmountText(
                            text = "≈ ${MoneyFormatter.formatMinor(
                                conv.amountMinor,
                                baseCurrency,
                                locale,
                                showSign = meta.sign == "+"
                            )}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun overviewAccountTypeLabel(wireName: String): String = when (wireName) {
    "debit" -> stringResource(R.string.acc_type_debit)
    "credit" -> stringResource(R.string.acc_type_credit)
    "cash" -> stringResource(R.string.acc_type_cash)
    "savings" -> stringResource(R.string.acc_type_savings)
    "deposit" -> stringResource(R.string.acc_type_deposit)
    else -> wireName
}
