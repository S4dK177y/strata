package app.strata.feature.plans

import app.strata.core.finance.AccountType
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.DebtLedgerRow
import app.strata.core.finance.EvaluatedRecurringPayment
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.GoalEnvelopeResult
import app.strata.core.finance.GoalPortfolioItem
import app.strata.core.finance.RecurringCadence
import app.strata.core.finance.RecurringItemStatus
import app.strata.core.finance.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlansLogicTest {
    @Test
    fun recurringPayPresetUsesRemainingAmountForPartialBills() {
        val payment =
            FinanceRecurringPayment(
                id = "r1",
                name = "Rent",
                categoryId = "cat1",
                accountId = "acc1",
                amountMinor = 1_000_000L,
                dayOfMonth = 5,
                cadence = RecurringCadence.MONTHLY
            )
        val evaluated =
            EvaluatedRecurringPayment(
                payment = payment,
                periodKey = "2026-12",
                dueDate = "2026-12-05",
                daysUntilDue = 3,
                isPaid = false,
                isPartial = true,
                paidVia = null,
                markId = null,
                matchedTransactionId = null,
                matchedTransactionIds = emptyList(),
                paidAmountMinor = 400_000L,
                targetAmountMinor = 1_000_000L,
                remainingAmountMinor = 600_000L,
                monthlyEquivalentMinor = 1_000_000L,
                periodReserveMinor = 600_000L,
                status = RecurringItemStatus.DUE_SOON
            )
        val preset = PlansLogic.buildRecurringPayPreset(evaluated)
        assertEquals(TransactionType.EXPENSE.wireName, preset.typeWireName)
        assertEquals(600_000L, preset.amountMinor)
        assertEquals("r1", preset.recurringPaymentId)
        assertEquals("acc1", preset.accountFromId)
        assertEquals("cat1", preset.categoryId)
        assertEquals("Rent", preset.comment)
    }

    @Test
    fun goalContributePresetPrefersTransferIntoSavingsAccount() {
        val debit = FinanceAccount("d1", "Main", AccountType.DEBIT, 0L, 0L, isActive = true)
        val savings = FinanceAccount("s1", "Reserve", AccountType.SAVINGS, 0L, 0L, isActive = true)
        val goal =
            FinanceGoal(
                id = "g1",
                name = "Vacation",
                targetAmountMinor = 5_000_000L,
                monthlyPlanMinor = 500_000L,
                storageAccountId = "s1"
            )
        val env =
            GoalEnvelopeResult(
                goalId = "g1",
                name = "Vacation",
                fromTransactionsMinor = 0L,
                fromGoalTransfersMinor = 0L,
                currentMinor = 4_700_000L,
                remainingMinor = 300_000L,
                progress = 0.94,
                isAchieved = false,
                effectiveRate = 0.14,
                monthsToGoal = 1,
                estimatedYearMonth = "2027-01"
            )
        val preset = PlansLogic.buildGoalContributePreset(GoalPortfolioItem(goal, env, savings), listOf(debit, savings))
        assertEquals(TransactionType.TRANSFER.wireName, preset.typeWireName)
        assertEquals("d1", preset.accountFromId)
        assertEquals("s1", preset.accountToId)
        assertEquals("g1", preset.goalId)
        assertEquals(300_000L, preset.amountMinor)

        val fallback = PlansLogic.buildGoalContributePreset(GoalPortfolioItem(goal, env, savings), listOf(savings))
        assertEquals(TransactionType.INCOME.wireName, fallback.typeWireName)
        assertEquals("s1", fallback.accountFromId)
    }

    @Test
    fun debtRepaymentPresetHandlesExplicitAndImplicitDebts() {
        val explicit =
            DebtLedgerRow(
                debtId = "d1",
                direction = DebtDirection.LENT,
                counterparty = "Alex",
                amountMinor = 500_000L,
                manualRepaidMinor = 0L,
                repaidFromTransactionsMinor = 200_000L,
                repaidTotalMinor = 200_000L,
                remainingMinor = 300_000L,
                progress = 0.4,
                status = "open",
                openedAt = "2026-12-01",
                dueDate = null,
                comment = "Loan",
                daysUntilDue = null,
                isOverdue = false,
                repaymentTransactionIds = emptyList(),
                isFromTransaction = false,
                sourceTransactionId = null
            )
        val p1 = PlansLogic.buildDebtRepaymentPreset(explicit)
        assertEquals(TransactionType.DEBT_RECEIVED_BACK.wireName, p1.typeWireName)
        assertEquals("d1", p1.debtId)
        assertEquals(300_000L, p1.amountMinor)

        val implicit = explicit.copy(debtId = "tx:123", direction = DebtDirection.BORROWED, isFromTransaction = true)
        val p2 = PlansLogic.buildDebtRepaymentPreset(implicit)
        assertEquals(TransactionType.DEBT_PAID_BACK.wireName, p2.typeWireName)
        assertNull(p2.debtId)
    }

    @Test
    fun validatorsCatchInvalidValuesAndManualOverflow() {
        assertEquals(PlansFormError.INVALID_DAY, PlansLogic.validateRecurringInput("Sub", "100", "0"))
        assertEquals(PlansFormError.SAME_GOAL, PlansLogic.validateGoalTransferInput("g1", "g1", "100"))
        assertEquals(PlansFormError.MANUAL_EXCEEDS_AMOUNT, PlansLogic.validateDebtInput("Bob", "100", "150"))
        assertNull(PlansLogic.validateDebtInput("Bob", "100", "50"))
    }
}
