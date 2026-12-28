package app.strata.feature.capital

import app.strata.core.finance.AccountType
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.model.AppLocale
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class CapitalPortfolioSummary(
    val liquidMinor: Long,
    val savingsMinor: Long,
    val creditDebtMinor: Long,
    val creditAvailableMinor: Long,
    val netAccountsMinor: Long,
    val liquidShare: Int,
    val savingsShare: Int,
    val debtShare: Int,
    val hasCreditCards: Boolean,
    val activeCount: Int
)

enum class CapitalFormError {
    NAME_REQUIRED,
    INVALID_AMOUNT,
    INVALID_DAY,
    INVALID_RATE,
    ACCOUNT_REQUIRED,
    INVALID_LAST4
}

object CapitalLogic {
    private val INTEREST_KEYWORDS = listOf("процент", "вклад", "накоп", "interest", "dividend", "дивиденд")
    private val PASSIVE_KEYWORDS = listOf("кэшбэк", "кешбэк", "cashback", "бонус")

    fun computePortfolioSummary(accounts: List<FinanceAccount>, balances: Map<String, Long>): CapitalPortfolioSummary {
        val active = accounts.filter { it.deletedAt == null && it.isActive }
        var liquidMinor = 0L
        var savingsMinor = 0L
        var creditAvailableMinor = 0L
        var hasCreditCards = false

        for (acc in active) {
            val bal = balances[acc.id] ?: acc.initialBalanceMinor
            when (acc.type) {
                AccountType.DEBIT, AccountType.CASH -> liquidMinor += bal
                AccountType.SAVINGS, AccountType.DEPOSIT -> savingsMinor += bal
                AccountType.CREDIT -> {
                    hasCreditCards = true
                    creditAvailableMinor += BalancesEngine.computeCreditCardAvailable(acc, bal)
                }
            }
        }

        val creditDebtMinor = BalancesEngine.computeCreditCardDebt(active, balances)
        val netAccountsMinor = liquidMinor + savingsMinor - creditDebtMinor
        val liquidPos = max(0L, liquidMinor)
        val savingsPos = max(0L, savingsMinor)
        val allocTotal = liquidPos + savingsPos + creditDebtMinor

        return CapitalPortfolioSummary(
            liquidMinor = liquidMinor,
            savingsMinor = savingsMinor,
            creditDebtMinor = creditDebtMinor,
            creditAvailableMinor = creditAvailableMinor,
            netAccountsMinor = netAccountsMinor,
            liquidShare = if (allocTotal > 0L) ((liquidPos.toDouble() / allocTotal) * 100.0).roundToInt() else 0,
            savingsShare = if (allocTotal > 0L) ((savingsPos.toDouble() / allocTotal) * 100.0).roundToInt() else 0,
            debtShare = if (allocTotal > 0L) ((creditDebtMinor.toDouble() / allocTotal) * 100.0).roundToInt() else 0,
            hasCreditCards = hasCreditCards,
            activeCount = active.size
        )
    }

    fun formatRatePercentInput(decimalRate: Double): String {
        val pct = (decimalRate * 10_000.0).roundToLong() / 100.0
        val whole = pct.toLong()
        return if (pct == whole.toDouble()) whole.toString() else pct.toString()
    }

    fun formatRatePercentBadge(decimalRate: Double, locale: AppLocale): String {
        val pct = (decimalRate * 10_000.0).roundToLong() / 100.0
        val symbols =
            DecimalFormatSymbols(if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US)
        val fmt = DecimalFormat("0.##", symbols)
        return "${fmt.format(pct)}%"
    }

    fun parsePercentRateToDecimal(raw: String): Double? {
        val trimmed = raw.trim().replace(',', '.').replace(" ", "")
        if (trimmed.isEmpty()) return 0.0
        val parsed = trimmed.toDoubleOrNull() ?: return null
        if (!parsed.isFinite() || parsed < 0.0 || parsed > 100.0) return null
        return parsed / 100.0
    }

    fun parseSignedMinor(raw: String): Long? {
        val normalized = raw.trim().replace('−', '-').replace(" ", "").replace(',', '.')
        if (normalized.isEmpty()) return 0L
        val parsed = normalized.toBigDecimalOrNull() ?: return null
        return runCatching { parsed.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact() }
            .getOrNull()
    }

    fun parseNonNegativeMinor(raw: String): Long? {
        val minor = parseSignedMinor(raw) ?: return null
        return if (minor >= 0L) minor else null
    }

    fun minorToInput(amountMinor: Long): String {
        val isNeg = amountMinor < 0L
        val absMinor = kotlin.math.abs(amountMinor)
        val whole = absMinor / 100L
        val frac = absMinor % 100L
        val prefix = if (isNeg) "-" else ""
        if (frac == 0L) return "$prefix$whole"
        return "$prefix$whole.${frac.toString().padStart(2, '0').trimEnd('0')}"
    }

    fun validateAccountInput(
        name: String,
        type: AccountType,
        initialBalanceRaw: String,
        creditLimitRaw: String,
        creditDueDayRaw: String,
        creditMinPayRaw: String,
        last4Raw: String
    ): CapitalFormError? {
        if (name.trim().isEmpty()) return CapitalFormError.NAME_REQUIRED
        if (parseSignedMinor(initialBalanceRaw) == null) return CapitalFormError.INVALID_AMOUNT
        val cleanLast4 = last4Raw.trim()
        if (cleanLast4.isNotEmpty() && (cleanLast4.length != 4 || !cleanLast4.all { it.isDigit() })) {
            return CapitalFormError.INVALID_LAST4
        }
        if (type == AccountType.CREDIT) {
            if (parseNonNegativeMinor(creditLimitRaw) == null) return CapitalFormError.INVALID_AMOUNT
            if (creditMinPayRaw.trim().isNotEmpty() && parseNonNegativeMinor(creditMinPayRaw) == null) {
                return CapitalFormError.INVALID_AMOUNT
            }
            if (creditDueDayRaw.trim().isNotEmpty()) {
                val day = creditDueDayRaw.trim().toIntOrNull()
                if (day == null || day !in 1..31) return CapitalFormError.INVALID_DAY
            }
        }
        return null
    }

    fun validateCategoryInput(name: String, kind: String, monthlyLimitRaw: String): CapitalFormError? {
        if (name.trim().isEmpty()) return CapitalFormError.NAME_REQUIRED
        if (kind == "expense" && monthlyLimitRaw.trim().isNotEmpty()) {
            val limit = parseNonNegativeMinor(monthlyLimitRaw)
            if (limit == null || limit <= 0L) return CapitalFormError.INVALID_AMOUNT
        }
        return null
    }

    fun validateSavingsRuleInput(
        accountId: String?,
        baseRateRaw: String,
        promoRateRaw: String,
        payoutDayRaw: String,
        minBalanceRaw: String
    ): CapitalFormError? {
        if (accountId.isNullOrBlank()) return CapitalFormError.ACCOUNT_REQUIRED
        if (parsePercentRateToDecimal(baseRateRaw) == null) return CapitalFormError.INVALID_RATE
        if (parsePercentRateToDecimal(promoRateRaw) == null) return CapitalFormError.INVALID_RATE
        val day = payoutDayRaw.trim().toIntOrNull()
        if (day == null || day !in 1..31) return CapitalFormError.INVALID_DAY
        if (minBalanceRaw.trim().isNotEmpty() && parseNonNegativeMinor(minBalanceRaw) == null) {
            return CapitalFormError.INVALID_AMOUNT
        }
        return null
    }

    fun resolveDefaultInterestCategoryId(categories: List<FinanceCategory>): String? {
        val incomeCats = categories.filter { it.deletedAt == null && it.kind == "income" }
        incomeCats.firstOrNull { cat ->
            val lower = cat.name.lowercase()
            cat.isPassive && INTEREST_KEYWORDS.any { lower.contains(it) }
        }?.let { return it.id }
        incomeCats.firstOrNull { cat ->
            val lower = cat.name.lowercase()
            INTEREST_KEYWORDS.any { lower.contains(it) }
        }?.let { return it.id }
        incomeCats.firstOrNull { cat ->
            val lower = cat.name.lowercase()
            cat.isPassive && !PASSIVE_KEYWORDS.any { lower.contains(it) }
        }?.let { return it.id }
        return incomeCats.firstOrNull { it.isPassive }?.id
    }
}
