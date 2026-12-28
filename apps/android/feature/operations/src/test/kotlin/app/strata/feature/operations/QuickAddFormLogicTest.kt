package app.strata.feature.operations

import app.strata.core.finance.DebtDirection
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAddFormLogicTest {
    @Test
    fun sanitizeAndOperatorDetectionWorkAsExpected() {
        assertEquals("320+185*2 ", QuickAddFormLogic.sanitizeAmountInput("320+185×2 abc"))
        assertEquals("1000/4", QuickAddFormLogic.sanitizeAmountInput("1000÷4"))
        assertTrue(QuickAddFormLogic.hasMathOperator("320+185*2"))
        assertFalse(QuickAddFormLogic.hasMathOperator("1250.50"))
        assertFalse(QuickAddFormLogic.hasMathOperator("-50"))
    }

    @Test
    fun minorToEditableInputFormatsCleanDecimals() {
        assertEquals("150", QuickAddFormLogic.minorToEditableInput(15_000L))
        assertEquals("150.5", QuickAddFormLogic.minorToEditableInput(15_050L))
        assertEquals("150.05", QuickAddFormLogic.minorToEditableInput(15_005L))
    }

    @Test
    fun filterCategoriesAndDebtsRespectTransactionType() {
        val cats =
            listOf(
                FinanceCategory("c1", "Food", "expense", false),
                FinanceCategory("c2", "Salary", "income", false),
                FinanceCategory("c3", "Interest", "income", true)
            )
        assertEquals(
            listOf("c1"),
            QuickAddFormLogic.filterCategoriesForType(cats, TransactionType.EXPENSE).map { it.id }
        )
        assertEquals(
            listOf("c1"),
            QuickAddFormLogic.filterCategoriesForType(cats, TransactionType.COMPENSATION).map { it.id }
        )
        assertEquals(
            listOf("c3", "c2"),
            QuickAddFormLogic.filterCategoriesForType(cats, TransactionType.PASSIVE_INCOME).map { it.id }
        )
        assertEquals(
            emptyList<String>(),
            QuickAddFormLogic.filterCategoriesForType(cats, TransactionType.TRANSFER).map { it.id }
        )

        val debts =
            listOf(
                FinanceDebt("d1", DebtDirection.LENT, "Alice", 50_000L, 0L, "2026-12-01"),
                FinanceDebt("d2", DebtDirection.BORROWED, "Bob", 30_000L, 0L, "2026-12-02")
            )
        assertEquals(
            listOf("d1"),
            QuickAddFormLogic.filterDebtsForType(debts, TransactionType.DEBT_GIVEN).map { it.id }
        )
        assertEquals(
            listOf("d2"),
            QuickAddFormLogic.filterDebtsForType(debts, TransactionType.DEBT_PAID_BACK).map { it.id }
        )
    }

    @Test
    fun validationEnforcesAmountTransferAccountsAndDebtCounterparty() {
        assertEquals(
            QuickAddValidationResult.Invalid(QuickAddValidationError.INVALID_AMOUNT),
            QuickAddFormLogic.validate(
                QuickAddValidationInput(
                    amountInput = "abc",
                    type = TransactionType.EXPENSE,
                    isDraft = false,
                    isEditing = false,
                    accountFromId = "a1",
                    accountToId = null,
                    debtId = null,
                    addToDebts = false,
                    debtCounterparty = "",
                    comment = ""
                )
            )
        )
        assertEquals(
            QuickAddValidationResult.Invalid(QuickAddValidationError.SAME_TRANSFER_ACCOUNTS),
            QuickAddFormLogic.validate(
                QuickAddValidationInput(
                    amountInput = "100",
                    type = TransactionType.TRANSFER,
                    isDraft = false,
                    isEditing = false,
                    accountFromId = "a1",
                    accountToId = "a1",
                    debtId = null,
                    addToDebts = false,
                    debtCounterparty = "",
                    comment = ""
                )
            )
        )
        assertEquals(
            QuickAddValidationResult.Invalid(QuickAddValidationError.DEBT_COUNTERPARTY_REQUIRED),
            QuickAddFormLogic.validate(
                QuickAddValidationInput(
                    amountInput = "500",
                    type = TransactionType.DEBT_GIVEN,
                    isDraft = false,
                    isEditing = false,
                    accountFromId = "a1",
                    accountToId = null,
                    debtId = null,
                    addToDebts = true,
                    debtCounterparty = "",
                    comment = ""
                )
            )
        )
        assertEquals(
            QuickAddValidationResult.Valid(69_000L),
            QuickAddFormLogic.validate(
                QuickAddValidationInput(
                    amountInput = "320+185*2",
                    type = TransactionType.EXPENSE,
                    isDraft = true,
                    isEditing = false,
                    accountFromId = null,
                    accountToId = null,
                    debtId = null,
                    addToDebts = false,
                    debtCounterparty = "",
                    comment = "Lunch"
                )
            )
        )
    }

    @Test
    fun debtRepaymentPresetWithLinkedDebtDoesNotRequireNewCounterparty() {
        assertEquals(
            QuickAddValidationResult.Valid(250_000L),
            QuickAddFormLogic.validate(
                QuickAddValidationInput(
                    amountInput = QuickAddFormLogic.minorToEditableInput(250_000L),
                    type = TransactionType.DEBT_RECEIVED_BACK,
                    isDraft = false,
                    isEditing = false,
                    accountFromId = "a1",
                    accountToId = null,
                    debtId = "d1",
                    addToDebts = false,
                    debtCounterparty = "",
                    comment = "Alex"
                )
            )
        )
        assertEquals(
            QuickAddValidationResult.Valid(400_000L),
            QuickAddFormLogic.validate(
                QuickAddValidationInput(
                    amountInput = QuickAddFormLogic.minorToEditableInput(400_000L),
                    type = TransactionType.DEBT_GIVEN,
                    isDraft = false,
                    isEditing = false,
                    accountFromId = "a1",
                    accountToId = null,
                    debtId = null,
                    addToDebts = true,
                    debtCounterparty = "",
                    comment = "Bob"
                )
            )
        )
    }
}
