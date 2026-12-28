package app.strata.feature.plans

import app.strata.core.finance.AccountType
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.DebtLedgerRow
import app.strata.core.finance.EvaluatedRecurringPayment
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.GoalPortfolioItem
import app.strata.core.finance.TransactionType
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import java.math.RoundingMode
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

enum class PlansFormError {
    NAME_REQUIRED,
    COUNTERPARTY_REQUIRED,
    INVALID_AMOUNT,
    INVALID_DAY,
    SAME_GOAL,
    MANUAL_EXCEEDS_AMOUNT
}

object PlansLogic {
    fun parsePositiveMinor(raw: String): Long? {
        val minor = parseNonNegativeMinor(raw) ?: return null
        return if (minor > 0L) minor else null
    }

    fun parseNonNegativeMinor(raw: String): Long? {
        val normalized = raw.trim().replace('−', '-').replace(" ", "").replace(',', '.')
        if (normalized.isEmpty()) return 0L
        val parsed = normalized.toBigDecimalOrNull() ?: return null
        val minor = runCatching {
            parsed.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
        }.getOrNull()
        return if (minor != null && minor >= 0L) minor else null
    }

    fun minorToInput(amountMinor: Long): String {
        val absMinor = abs(amountMinor)
        val whole = absMinor / 100L
        val frac = absMinor % 100L
        if (frac == 0L) return whole.toString()
        return "$whole.${frac.toString().padStart(2, '0').trimEnd('0')}"
    }

    fun formatYearMonth(yearMonthStr: String, locale: AppLocale): String {
        val ym = runCatching { YearMonth.parse(yearMonthStr.take(7)) }.getOrNull() ?: return yearMonthStr
        val javaLocale = if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US
        val monthName = ym.month.getDisplayName(TextStyle.SHORT_STANDALONE, javaLocale)
        return "$monthName ${ym.year}"
    }

    fun formatPeriodTitle(year: Int, month: Int, locale: AppLocale): String {
        val ym = YearMonth.of(year, month)
        val javaLocale = if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US
        val name = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, javaLocale)
            .replaceFirstChar { it.titlecase(javaLocale) }
        return "$name $year"
    }

    fun buildRecurringPayPreset(evaluated: EvaluatedRecurringPayment): QuickAddPreset {
        val p = evaluated.payment
        return QuickAddPreset(
            typeWireName = TransactionType.EXPENSE.wireName,
            amountMinor = evaluated.remainingAmountMinor.takeIf { it > 0L } ?: p.amountMinor,
            accountFromId = p.accountId,
            categoryId = p.categoryId,
            recurringPaymentId = p.id,
            comment = p.name
        )
    }

    fun buildGoalContributePreset(item: GoalPortfolioItem, accounts: List<FinanceAccount>): QuickAddPreset {
        val active = accounts.filter { it.deletedAt == null && it.isActive }
        val storageAcc = item.storageAccount?.takeIf { it.isActive }
        val savingsTarget =
            if (storageAcc != null &&
                (storageAcc.type == AccountType.SAVINGS || storageAcc.type == AccountType.DEPOSIT)
            ) {
                storageAcc
            } else {
                active.firstOrNull { it.type == AccountType.SAVINGS || it.type == AccountType.DEPOSIT }
            }
        val nonSavingsSource =
            active.firstOrNull {
                it.id != savingsTarget?.id && it.type != AccountType.SAVINGS && it.type != AccountType.DEPOSIT
            }
        val remaining = item.envelope.remainingMinor
        val plan = item.goal.monthlyPlanMinor
        val suggested =
            when {
                plan > 0L && remaining > 0L -> min(plan, remaining)
                remaining > 0L -> remaining
                plan > 0L -> plan
                else -> null
            }

        return if (savingsTarget != null && nonSavingsSource != null) {
            QuickAddPreset(
                typeWireName = TransactionType.TRANSFER.wireName,
                amountMinor = suggested,
                accountFromId = nonSavingsSource.id,
                accountToId = savingsTarget.id,
                goalId = item.goal.id,
                comment = item.goal.name
            )
        } else {
            QuickAddPreset(
                typeWireName = TransactionType.INCOME.wireName,
                amountMinor = suggested,
                accountFromId = storageAcc?.id ?: active.firstOrNull()?.id,
                goalId = item.goal.id,
                comment = item.goal.name
            )
        }
    }

    fun buildDebtRepaymentPreset(row: DebtLedgerRow): QuickAddPreset {
        val type =
            if (row.direction == DebtDirection.LENT) {
                TransactionType.DEBT_RECEIVED_BACK
            } else {
                TransactionType.DEBT_PAID_BACK
            }
        return QuickAddPreset(
            typeWireName = type.wireName,
            amountMinor = row.remainingMinor.takeIf { it > 0L },
            debtId = if (row.isFromTransaction) null else row.debtId,
            comment = row.counterparty
        )
    }

    fun validateRecurringInput(name: String, amountRaw: String, dayRaw: String): PlansFormError? {
        if (name.trim().isEmpty()) return PlansFormError.NAME_REQUIRED
        if (parsePositiveMinor(amountRaw) == null) return PlansFormError.INVALID_AMOUNT
        val day = dayRaw.trim().toIntOrNull()
        if (day == null || day !in 1..31) return PlansFormError.INVALID_DAY
        return null
    }

    fun validateGoalInput(name: String, targetRaw: String, initialRaw: String, monthlyRaw: String): PlansFormError? {
        if (name.trim().isEmpty()) return PlansFormError.NAME_REQUIRED
        if (parsePositiveMinor(targetRaw) == null) return PlansFormError.INVALID_AMOUNT
        if (initialRaw.trim().isNotEmpty() && parseNonNegativeMinor(initialRaw) == null) {
            return PlansFormError.INVALID_AMOUNT
        }
        if (monthlyRaw.trim().isNotEmpty() && parseNonNegativeMinor(monthlyRaw) == null) {
            return PlansFormError.INVALID_AMOUNT
        }
        return null
    }

    fun validateGoalTransferInput(fromGoalId: String?, toGoalId: String?, amountRaw: String): PlansFormError? {
        if (fromGoalId.isNullOrBlank() || toGoalId.isNullOrBlank() || fromGoalId == toGoalId) {
            return PlansFormError.SAME_GOAL
        }
        if (parsePositiveMinor(amountRaw) == null) return PlansFormError.INVALID_AMOUNT
        return null
    }

    fun validateDebtInput(counterparty: String, amountRaw: String, manualRepaidRaw: String): PlansFormError? {
        if (counterparty.trim().isEmpty()) return PlansFormError.COUNTERPARTY_REQUIRED
        val amount = parsePositiveMinor(amountRaw) ?: return PlansFormError.INVALID_AMOUNT
        if (manualRepaidRaw.trim().isNotEmpty()) {
            val manual = parseNonNegativeMinor(manualRepaidRaw) ?: return PlansFormError.INVALID_AMOUNT
            if (manual > amount) return PlansFormError.MANUAL_EXCEEDS_AMOUNT
        }
        return null
    }
}
