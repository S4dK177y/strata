package app.strata.core.data

import app.strata.core.finance.AccountType
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceRecurringPaymentMark
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.RecurringCadence
import app.strata.core.finance.SavingsAccrualType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartRemindersPlannerTest {
    @Test
    fun quietHoursHandlesOvernightDaytimeAndDisabled() {
        val overnight = SmartReminderSettings(quietHoursEnabled = true, quietStartHour = 22, quietEndHour = 9)
        assertTrue(SmartRemindersPlanner.isInQuietHours(22, overnight))
        assertTrue(SmartRemindersPlanner.isInQuietHours(3, overnight))
        assertTrue(SmartRemindersPlanner.isInQuietHours(8, overnight))
        assertFalse(SmartRemindersPlanner.isInQuietHours(9, overnight))
        assertFalse(SmartRemindersPlanner.isInQuietHours(21, overnight))

        val daytime = SmartReminderSettings(quietHoursEnabled = true, quietStartHour = 13, quietEndHour = 15)
        assertTrue(SmartRemindersPlanner.isInQuietHours(14, daytime))
        assertFalse(SmartRemindersPlanner.isInQuietHours(15, daytime))

        val disabled = overnight.copy(quietHoursEnabled = false)
        assertFalse(SmartRemindersPlanner.isInQuietHours(23, disabled))
    }

    @Test
    fun nextDayOfMonthClampsShortMonths() {
        assertEquals(
            LocalDate.of(2026, 2, 28),
            SmartRemindersPlanner.nextDayOfMonthOccurrence(LocalDate.of(2026, 2, 26), 31)
        )
        assertEquals(
            LocalDate.of(2026, 3, 15),
            SmartRemindersPlanner.nextDayOfMonthOccurrence(LocalDate.of(2026, 2, 20), 15)
        )
    }

    @Test
    fun plansRecurringCreditAndPromoAcrossMonthBoundaryWithDedupAndMasking() {
        val today = LocalDate.of(2026, 12, 30)
        val debit =
            FinanceAccount(
                id = "acc-debit",
                name = "Debit",
                type = AccountType.DEBIT,
                currency = "RUB",
                initialBalanceMinor = 500_000L,
                creditLimitMinor = 0L,
                isActive = true
            )
        val creditWithDebt =
            FinanceAccount(
                id = "acc-cc",
                name = "Visa Credit",
                type = AccountType.CREDIT,
                currency = "RUB",
                initialBalanceMinor = -200_000L,
                creditLimitMinor = 1_000_000L,
                isActive = true,
                creditPaymentDueDay = 1,
                creditGraceEndDate = "2027-01-01",
                creditMinPaymentMinor = 50_000L
            )
        val creditZero =
            FinanceAccount(
                id = "acc-cc-zero",
                name = "Zero Credit",
                type = AccountType.CREDIT,
                currency = "RUB",
                initialBalanceMinor = 0L,
                creditLimitMinor = 500_000L,
                isActive = true,
                creditPaymentDueDay = 1,
                creditGraceEndDate = "2027-01-01"
            )
        val savings =
            FinanceAccount(
                id = "acc-sav",
                name = "Promo Savings",
                type = AccountType.SAVINGS,
                currency = "RUB",
                initialBalanceMinor = 1_000_000L,
                creditLimitMinor = 0L,
                isActive = true
            )
        val recDue =
            FinanceRecurringPayment(
                id = "rec-1",
                name = "Internet",
                amountMinor = 75_000L,
                dayOfMonth = 1,
                cadence = RecurringCadence.MONTHLY,
                accountId = "acc-debit",
                isActive = true
            )
        val recPaid =
            FinanceRecurringPayment(
                id = "rec-2",
                name = "Phone",
                amountMinor = 50_000L,
                dayOfMonth = 31,
                cadence = RecurringCadence.MONTHLY,
                accountId = "acc-debit",
                isActive = true
            )
        val paidMark =
            FinanceRecurringPaymentMark(
                id = "mark-1",
                recurringPaymentId = "rec-2",
                periodKey = "2026-12",
                markedAt = "2026-12-25T10:00:00Z"
            )
        val promoRule =
            FinanceSavingsRule(
                id = "rule-1",
                accountId = "acc-sav",
                accrualType = SavingsAccrualType.DAILY_BALANCE,
                baseRate = 0.10,
                promoRate = 0.18,
                promoEndDate = "2027-01-01"
            )
        val flatRule =
            FinanceSavingsRule(
                id = "rule-2",
                accountId = "acc-debit",
                accrualType = SavingsAccrualType.DAILY_BALANCE,
                baseRate = 0.10,
                promoRate = 0.10,
                promoEndDate = "2027-01-01"
            )

        val input =
            SmartRemindersInput(
                today = today,
                accounts = listOf(debit, creditWithDebt, creditZero, savings),
                balances = mapOf("acc-cc" to -200_000L, "acc-cc-zero" to 0L),
                recurringPayments = listOf(recDue, recPaid),
                recurringMarks = listOf(paidMark),
                transactions = emptyList(),
                savingsRules = listOf(promoRule, flatRule),
                settings = SmartReminderSettings(leadDays = 3)
            )
        val planned = SmartRemindersPlanner.planReminders(input)
        assertEquals(4, planned.size)
        assertTrue(planned.any { it.kind == SmartReminderKind.RECURRING_DUE && it.targetName == "Internet" })
        assertTrue(planned.any { it.kind == SmartReminderKind.CREDIT_PAYMENT_DUE && it.amountMinor == 50_000L })
        assertTrue(planned.any { it.kind == SmartReminderKind.CREDIT_GRACE_END && it.amountMinor == 200_000L })
        assertTrue(planned.any { it.kind == SmartReminderKind.PROMO_RATE_EXPIRING && it.ratePercent == 18.0 })

        // Dedup filters out already sent keys
        val sent = planned.map { it.dedupKey }.take(2).toSet()
        val afterDedup = SmartRemindersPlanner.planReminders(input.copy(alreadySentKeys = sent))
        assertEquals(2, afterDedup.size)

        // Master switch disables all
        assertTrue(
            SmartRemindersPlanner.planReminders(
                input.copy(settings = input.settings.copy(enabled = false))
            ).isEmpty()
        )

        // Privacy blur masking
        assertEquals("••••", SmartRemindersPlanner.formatAmountOrMask(75_000L, "RUB", privacyBlur = true))
        assertEquals("750 ₽", SmartRemindersPlanner.formatAmountOrMask(75_000L, "RUB", privacyBlur = false))
    }
}
