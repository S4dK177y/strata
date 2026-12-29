package app.strata.core.data

import app.strata.core.finance.AccountType
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceRecurringPaymentMark
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.RecurringEngine
import app.strata.core.finance.SavingsEngine
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class SmartReminderKind {
    RECURRING_DUE,
    CREDIT_PAYMENT_DUE,
    CREDIT_GRACE_END,
    PROMO_RATE_EXPIRING
}

data class SmartReminderSettings(
    val enabled: Boolean = true,
    val recurringEnabled: Boolean = true,
    val creditEnabled: Boolean = true,
    val promoRadarEnabled: Boolean = true,
    val leadDays: Int = 3,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 9
)

data class PlannedReminder(
    val dedupKey: String,
    val kind: SmartReminderKind,
    val entityId: String,
    val targetName: String,
    val dueDate: String,
    val daysLeft: Int,
    val amountMinor: Long? = null,
    val currency: String? = null,
    val ratePercent: Double? = null
)

data class SmartRemindersInput(
    val today: LocalDate,
    val accounts: List<FinanceAccount>,
    val balances: Map<String, Long>,
    val recurringPayments: List<FinanceRecurringPayment>,
    val recurringMarks: List<FinanceRecurringPaymentMark>,
    val transactions: List<FinanceTransaction>,
    val savingsRules: List<FinanceSavingsRule>,
    val settings: SmartReminderSettings,
    val alreadySentKeys: Set<String> = emptySet()
)

object SmartRemindersPlanner {
    val ALLOWED_LEAD_DAYS: List<Int> = listOf(1, 2, 3)
    val QUIET_PRESETS: List<Pair<Int, Int>> = listOf(22 to 9, 23 to 8, 21 to 8)
    const val PERIODIC_INTERVAL_HOURS: Long = 4L
    const val MAX_SENT_KEYS: Int = 200

    fun normalizeLeadDays(days: Int): Int = if (days in ALLOWED_LEAD_DAYS) days else 3

    fun isInQuietHours(hourOfDay: Int, settings: SmartReminderSettings): Boolean {
        if (!settings.quietHoursEnabled) return false
        val start = settings.quietStartHour.coerceIn(0, 23)
        val end = settings.quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start > end) {
            hourOfDay >= start || hourOfDay < end
        } else {
            hourOfDay in start until end
        }
    }

    fun nextDayOfMonthOccurrence(today: LocalDate, dayOfMonth: Int): LocalDate {
        val safeDay = dayOfMonth.coerceIn(1, 31)
        val currentYm = YearMonth.of(today.year, today.monthValue)
        val candidate = currentYm.atDay(min(safeDay, currentYm.lengthOfMonth()))
        return if (!candidate.isBefore(today)) {
            candidate
        } else {
            val nextYm = currentYm.plusMonths(1)
            nextYm.atDay(min(safeDay, nextYm.lengthOfMonth()))
        }
    }

    fun pruneSentKeys(existing: Set<String>, maxSize: Int = MAX_SENT_KEYS): Set<String> =
        if (existing.size <= maxSize) existing else existing.toList().takeLast(maxSize).toSet()

    fun planReminders(input: SmartRemindersInput): List<PlannedReminder> {
        val settings = input.settings
        if (!settings.enabled) return emptyList()
        val leadDays = normalizeLeadDays(settings.leadDays)
        val today = input.today
        val todayIso = today.toString()
        val out = mutableListOf<PlannedReminder>()

        if (settings.recurringEnabled) {
            collectRecurringReminders(input, leadDays, todayIso, out)
        }
        if (settings.creditEnabled) {
            collectCreditReminders(input, leadDays, todayIso, out)
        }
        if (settings.promoRadarEnabled) {
            collectPromoReminders(input, leadDays, todayIso, out)
        }

        return out
            .filter { it.dedupKey !in input.alreadySentKeys }
            .distinctBy { it.dedupKey }
            .sortedWith(compareBy<PlannedReminder>({ it.daysLeft }, { it.kind.ordinal }, { it.targetName }))
    }

    private fun collectRecurringReminders(
        input: SmartRemindersInput,
        leadDays: Int,
        todayIso: String,
        out: MutableList<PlannedReminder>
    ) {
        val months = mutableListOf(YearMonth.from(input.today))
        val endMonth = YearMonth.from(input.today.plusDays(leadDays.toLong()))
        if (endMonth != months.first()) {
            months.add(endMonth)
        }
        for (ym in months) {
            val summary =
                RecurringEngine.evaluateRecurringPayments(
                    payments = input.recurringPayments,
                    marks = input.recurringMarks,
                    transactions = input.transactions,
                    year = ym.year,
                    month = ym.monthValue,
                    asOfDate = todayIso
                )
            for (item in summary.items) {
                if (!item.payment.isActive || item.isPaid || item.daysUntilDue !in 0..leadDays) continue
                val accountCurrency =
                    item.payment.accountId?.let { accId ->
                        input.accounts.firstOrNull { it.id == accId }?.currency
                    } ?: "RUB"
                out.add(
                    PlannedReminder(
                        dedupKey = "recurring:${item.payment.id}:${item.dueDate}",
                        kind = SmartReminderKind.RECURRING_DUE,
                        entityId = item.payment.id,
                        targetName = item.payment.name,
                        dueDate = item.dueDate,
                        daysLeft = item.daysUntilDue,
                        amountMinor = item.remainingAmountMinor,
                        currency = accountCurrency
                    )
                )
            }
        }
    }

    private fun collectCreditReminders(
        input: SmartRemindersInput,
        leadDays: Int,
        todayIso: String,
        out: MutableList<PlannedReminder>
    ) {
        val today = input.today
        for (acc in input.accounts) {
            if (acc.deletedAt != null || !acc.isActive || acc.type != AccountType.CREDIT) continue
            val bal = input.balances[acc.id] ?: acc.initialBalanceMinor
            val debtMinor = max(0L, -bal)
            if (debtMinor <= 0L) continue

            acc.creditPaymentDueDay?.let { dueDay ->
                val due = nextDayOfMonthOccurrence(today, dueDay)
                val daysLeft = ChronoUnit.DAYS.between(today, due).toInt()
                if (daysLeft in 0..leadDays) {
                    val amount = acc.creditMinPaymentMinor?.let { min(debtMinor, it) } ?: debtMinor
                    out.add(
                        PlannedReminder(
                            dedupKey = "credit_due:${acc.id}:$due",
                            kind = SmartReminderKind.CREDIT_PAYMENT_DUE,
                            entityId = acc.id,
                            targetName = acc.name,
                            dueDate = due.toString(),
                            daysLeft = daysLeft,
                            amountMinor = amount,
                            currency = acc.currency
                        )
                    )
                }
            }

            acc.creditGraceEndDate?.takeIf { it.isNotBlank() }?.let { grace ->
                val daysLeft = SavingsEngine.diffCalendarDays(grace, todayIso)
                if (daysLeft in 0..leadDays) {
                    out.add(
                        PlannedReminder(
                            dedupKey = "credit_grace:${acc.id}:$grace",
                            kind = SmartReminderKind.CREDIT_GRACE_END,
                            entityId = acc.id,
                            targetName = acc.name,
                            dueDate = grace,
                            daysLeft = daysLeft,
                            amountMinor = debtMinor,
                            currency = acc.currency
                        )
                    )
                }
            }
        }
    }

    private fun collectPromoReminders(
        input: SmartRemindersInput,
        leadDays: Int,
        todayIso: String,
        out: MutableList<PlannedReminder>
    ) {
        val accountNames = input.accounts.associate { it.id to it.name }
        for (rule in input.savingsRules) {
            val endDate = rule.promoEndDate
            if (rule.deletedAt != null || endDate.isNullOrBlank() || rule.promoRate <= rule.baseRate) continue
            val info = SavingsEngine.getPromoRadarStatus(rule, todayIso, leadDays)
            val daysLeft = info.daysLeft
            if (daysLeft != null && daysLeft in 0..leadDays) {
                out.add(
                    PlannedReminder(
                        dedupKey = "promo:${rule.id}:$endDate",
                        kind = SmartReminderKind.PROMO_RATE_EXPIRING,
                        entityId = rule.accountId,
                        targetName = accountNames[rule.accountId] ?: "Savings",
                        dueDate = endDate,
                        daysLeft = daysLeft,
                        ratePercent = rule.promoRate * 100.0
                    )
                )
            }
        }
    }

    fun formatAmountOrMask(amountMinor: Long, currency: String, privacyBlur: Boolean): String {
        if (privacyBlur) return "••••"
        val sign = if (amountMinor < 0L) "−" else ""
        val absMinor = abs(amountMinor)
        val major = absMinor / 100L
        val cents = absMinor % 100L
        val symbol =
            when (currency.uppercase(Locale.US)) {
                "RUB" -> "₽"
                "USD" -> "$"
                "EUR" -> "€"
                "GBP" -> "£"
                "KZT" -> "₸"
                "TRY" -> "₺"
                else -> currency.uppercase(Locale.US)
            }
        val grouped = String.format(Locale.US, "%,d", major).replace(',', ' ')
        return if (cents == 0L) {
            "$sign$grouped $symbol"
        } else {
            "$sign$grouped.${cents.toString().padStart(2, '0')} $symbol"
        }
    }
}
