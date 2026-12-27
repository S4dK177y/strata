package app.strata.core.finance

import java.time.YearMonth
import kotlin.math.max

enum class RecurringPaidVia(val wireName: String) {
    MARK("mark"),
    TRANSACTION("transaction"),
    KEYWORD("keyword")
}

enum class RecurringItemStatus(val wireName: String, val priority: Int) {
    OVERDUE("overdue", 0),
    DUE_SOON("due_soon", 1),
    UPCOMING("upcoming", 2),
    PAID("paid", 3),
    PAUSED("paused", 4)
}

data class EvaluatedRecurringPayment(
    val payment: FinanceRecurringPayment,
    val periodKey: String,
    val dueDate: String,
    val daysUntilDue: Int,
    val isPaid: Boolean,
    val isPartial: Boolean,
    val paidVia: RecurringPaidVia?,
    val markId: String?,
    val matchedTransactionId: String?,
    val matchedTransactionIds: List<String>,
    val paidAmountMinor: Long?,
    val targetAmountMinor: Long,
    val remainingAmountMinor: Long,
    val monthlyEquivalentMinor: Long,
    val periodReserveMinor: Long,
    val status: RecurringItemStatus
)

data class RecurringMonthSummary(
    val periodKey: String,
    val items: List<EvaluatedRecurringPayment>,
    val activeCount: Int,
    val paidCount: Int,
    val unpaidCount: Int,
    val overdueCount: Int,
    val dueSoonCount: Int,
    val totalMonthlyEquivalentMinor: Long,
    val paidMonthlyEquivalentMinor: Long,
    val unpaidActiveRecurringMinor: Long
)

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `recurring.ts`.
 */
object RecurringEngine {
    fun getPeriodKey(year: Int, month: Int): String = "$year-${month.toString().padStart(2, '0')}"

    fun getDaysInMonth(year: Int, month: Int): Int = YearMonth.of(year, month).lengthOfMonth()

    fun getMonthlyEquivalentMinor(amountMinor: Long, cadence: RecurringCadence): Long {
        val safeAmount = max(0L, amountMinor)
        return when (cadence) {
            RecurringCadence.WEEKLY -> jsRound((safeAmount.toDouble() * 52.0) / 12.0)
            RecurringCadence.MONTHLY -> safeAmount
            RecurringCadence.QUARTERLY -> jsRound(safeAmount.toDouble() / 3.0)
            RecurringCadence.YEARLY -> jsRound(safeAmount.toDouble() / 12.0)
        }
    }

    fun evaluateRecurringPayments(
        payments: List<FinanceRecurringPayment>,
        marks: List<FinanceRecurringPaymentMark>,
        transactions: List<FinanceTransaction>,
        year: Int,
        month: Int,
        asOfDate: String
    ): RecurringMonthSummary {
        val periodKey = getPeriodKey(year, month)
        val daysInMonth = getDaysInMonth(year, month)

        val activeMarksByPaymentId = mutableMapOf<String, FinanceRecurringPaymentMark>()
        for (mark in marks) {
            if (mark.deletedAt != null || mark.periodKey != periodKey) continue
            activeMarksByPaymentId.putIfAbsent(mark.recurringPaymentId, mark)
        }

        val periodConfirmedTxs =
            transactions.filter { tx ->
                BalancesEngine.isConfirmedActiveTx(tx) && tx.occurredAt.take(7) == periodKey
            }

        val items = mutableListOf<EvaluatedRecurringPayment>()
        var activeCount = 0
        var paidCount = 0
        var unpaidCount = 0
        var overdueCount = 0
        var dueSoonCount = 0
        var totalMonthlyEquivalentMinor = 0L
        var paidMonthlyEquivalentMinor = 0L
        var unpaidActiveRecurringMinor = 0L

        for (payment in payments) {
            if (payment.deletedAt != null) continue
            val evaluated =
                evaluateSingle(
                    payment = payment,
                    periodKey = periodKey,
                    daysInMonth = daysInMonth,
                    asOfDate = asOfDate,
                    directMark = activeMarksByPaymentId[payment.id],
                    periodConfirmedTxs = periodConfirmedTxs
                )

            if (payment.isActive) {
                activeCount++
                totalMonthlyEquivalentMinor += evaluated.monthlyEquivalentMinor
                if (evaluated.isPaid) {
                    paidCount++
                    paidMonthlyEquivalentMinor += evaluated.monthlyEquivalentMinor
                } else {
                    unpaidCount++
                    unpaidActiveRecurringMinor += evaluated.periodReserveMinor
                    if (evaluated.status == RecurringItemStatus.OVERDUE) {
                        overdueCount++
                    } else if (evaluated.status == RecurringItemStatus.DUE_SOON) {
                        dueSoonCount++
                    }
                }
            }
            items.add(evaluated)
        }

        items.sortWith(
            compareBy<EvaluatedRecurringPayment>(
                { it.status.priority },
                { it.payment.dayOfMonth },
                { it.payment.name }
            )
        )

        return RecurringMonthSummary(
            periodKey = periodKey,
            items = items,
            activeCount = activeCount,
            paidCount = paidCount,
            unpaidCount = unpaidCount,
            overdueCount = overdueCount,
            dueSoonCount = dueSoonCount,
            totalMonthlyEquivalentMinor = totalMonthlyEquivalentMinor,
            paidMonthlyEquivalentMinor = paidMonthlyEquivalentMinor,
            unpaidActiveRecurringMinor = unpaidActiveRecurringMinor
        )
    }

    private fun evaluateSingle(
        payment: FinanceRecurringPayment,
        periodKey: String,
        daysInMonth: Int,
        asOfDate: String,
        directMark: FinanceRecurringPaymentMark?,
        periodConfirmedTxs: List<FinanceTransaction>
    ): EvaluatedRecurringPayment {
        val clampedDay = payment.dayOfMonth.coerceIn(1, daysInMonth)
        val dueDate = "$periodKey-${clampedDay.toString().padStart(2, '0')}"
        val daysUntilDue = SavingsEngine.diffCalendarDays(dueDate, asOfDate)
        val monthlyEquivalentMinor = getMonthlyEquivalentMinor(payment.amountMinor, payment.cadence)
        val targetAmountMinor = payment.amountMinor

        val keywordNeedle = payment.matchKeyword?.trim()?.lowercase().orEmpty()
        val matchedTxs =
            periodConfirmedTxs.filter { tx ->
                tx.recurringPaymentId == payment.id ||
                    (
                        keywordNeedle.isNotEmpty() &&
                            tx.type == TransactionType.EXPENSE &&
                            tx.comment.lowercase().contains(keywordNeedle)
                        )
            }
        val matchedTotalMinor = matchedTxs.sumOf { it.amountMinor }
        val matchedTransactionIds = matchedTxs.map { it.id }

        var isPaid = false
        var isPartial = false
        var paidVia: RecurringPaidVia? = null
        var markId: String? = null
        var matchedTransactionId: String? = matchedTransactionIds.firstOrNull()
        var paidAmountMinor: Long? = if (matchedTotalMinor > 0L) matchedTotalMinor else null
        var remainingAmountMinor = targetAmountMinor
        var periodReserveMinor = if (payment.isActive) monthlyEquivalentMinor else 0L

        if (directMark != null) {
            isPaid = true
            isPartial = false
            paidVia = RecurringPaidVia.MARK
            markId = directMark.id
            remainingAmountMinor = 0L
            periodReserveMinor = 0L
        } else if (matchedTxs.isNotEmpty()) {
            val hasDirectLink = matchedTxs.any { it.recurringPaymentId == payment.id }
            paidVia = if (hasDirectLink) RecurringPaidVia.TRANSACTION else RecurringPaidVia.KEYWORD
            matchedTransactionId = matchedTxs.first().id
            paidAmountMinor = matchedTotalMinor
            isPaid = matchedTotalMinor >= targetAmountMinor
            isPartial = !isPaid && matchedTotalMinor > 0L
            remainingAmountMinor = max(0L, targetAmountMinor - matchedTotalMinor)
            periodReserveMinor =
                if (payment.isActive && !isPaid) max(0L, monthlyEquivalentMinor - matchedTotalMinor) else 0L
        }

        val status =
            when {
                !payment.isActive -> RecurringItemStatus.PAUSED
                isPaid -> RecurringItemStatus.PAID
                daysUntilDue < 0 -> RecurringItemStatus.OVERDUE
                daysUntilDue <= 3 -> RecurringItemStatus.DUE_SOON
                else -> RecurringItemStatus.UPCOMING
            }

        return EvaluatedRecurringPayment(
            payment = payment,
            periodKey = periodKey,
            dueDate = dueDate,
            daysUntilDue = daysUntilDue,
            isPaid = isPaid,
            isPartial = isPartial,
            paidVia = paidVia,
            markId = markId,
            matchedTransactionId = matchedTransactionId,
            matchedTransactionIds = matchedTransactionIds,
            paidAmountMinor = paidAmountMinor,
            targetAmountMinor = targetAmountMinor,
            remainingAmountMinor = remainingAmountMinor,
            monthlyEquivalentMinor = monthlyEquivalentMinor,
            periodReserveMinor = periodReserveMinor,
            status = status
        )
    }
}
