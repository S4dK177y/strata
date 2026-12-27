package app.strata.feature.operations

import app.strata.core.finance.AmountCalculator
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.TransactionType

enum class QuickAddValidationError {
    INVALID_AMOUNT,
    ACCOUNT_REQUIRED,
    TRANSFER_ACCOUNTS_REQUIRED,
    SAME_TRANSFER_ACCOUNTS,
    DEBT_COUNTERPARTY_REQUIRED
}

sealed interface QuickAddValidationResult {
    data class Valid(val amountMinor: Long) : QuickAddValidationResult

    data class Invalid(val error: QuickAddValidationError) : QuickAddValidationResult
}

data class QuickAddValidationInput(
    val amountInput: String,
    val type: TransactionType,
    val isDraft: Boolean,
    val isEditing: Boolean,
    val accountFromId: String?,
    val accountToId: String?,
    val debtId: String?,
    val addToDebts: Boolean,
    val debtCounterparty: String,
    val comment: String
)

object QuickAddFormLogic {
    val CALC_OPERATORS: List<String> = listOf("+", "-", "*", "/", "(", ")")

    fun operatorDisplayLabel(op: String): String = when (op) {
        "-" -> "−"
        "*" -> "×"
        "/" -> "÷"
        else -> op
    }

    fun sanitizeAmountInput(raw: String): String = raw
        .replace('×', '*')
        .replace('÷', '/')
        .replace('−', '-')
        .replace('–', '-')
        .replace('—', '-')
        .filter { ch ->
            ch in '0'..'9' ||
                ch == '.' ||
                ch == ',' ||
                ch == '+' ||
                ch == '-' ||
                ch == '*' ||
                ch == '/' ||
                ch == '(' ||
                ch == ')' ||
                ch == '=' ||
                ch.isWhitespace()
        }

    fun hasMathOperator(raw: String): Boolean {
        val withoutLeadingSign = raw.trimStart().removePrefix("-")
        return withoutLeadingSign.any { ch ->
            ch == '+' || ch == '-' || ch == '*' || ch == '/' || ch == '(' || ch == ')'
        }
    }

    fun minorToEditableInput(amountMinor: Long): String {
        val whole = amountMinor / 100L
        val frac = kotlin.math.abs(amountMinor % 100L)
        if (frac == 0L) return whole.toString()
        val fracStr = frac.toString().padStart(2, '0').trimEnd('0')
        return "$whole.$fracStr"
    }

    fun appendOperator(current: String, op: String): String {
        val trimmed = current.trimEnd()
        if (trimmed.isEmpty()) {
            return if (op == "(" || op == "-") op else ""
        }
        return "$trimmed$op"
    }

    fun filterCategoriesForType(categories: List<FinanceCategory>, type: TransactionType): List<FinanceCategory> {
        val active = categories.filter { it.deletedAt == null }
        return when (transactionTypeMeta(type).categoryFilter) {
            CategoryFilterMode.NONE -> emptyList()
            CategoryFilterMode.EXPENSE -> active.filter { it.kind == "expense" }
            CategoryFilterMode.INCOME_PASSIVE ->
                active.filter { it.kind == "income" }.sortedByDescending { if (it.isPassive) 1 else 0 }
            CategoryFilterMode.INCOME_ACTIVE ->
                active.filter { it.kind == "income" }.sortedBy { if (it.isPassive) 1 else 0 }
        }
    }

    fun filterDebtsForType(
        debts: List<FinanceDebt>,
        type: TransactionType,
        preservedDebtId: String? = null
    ): List<FinanceDebt> {
        val expected =
            when (type) {
                TransactionType.DEBT_GIVEN,
                TransactionType.DEBT_RECEIVED_BACK -> DebtDirection.LENT
                TransactionType.DEBT_BORROWED,
                TransactionType.DEBT_PAID_BACK -> DebtDirection.BORROWED
                else -> return emptyList()
            }
        return debts.filter { it.deletedAt == null && (it.direction == expected || it.id == preservedDebtId) }
    }

    fun validate(input: QuickAddValidationInput): QuickAddValidationResult {
        val minor =
            AmountCalculator.evaluateAmountExpression(input.amountInput)
                ?: return QuickAddValidationResult.Invalid(QuickAddValidationError.INVALID_AMOUNT)

        if (!input.isDraft) {
            if (input.type == TransactionType.TRANSFER) {
                if (input.accountFromId.isNullOrBlank() || input.accountToId.isNullOrBlank()) {
                    return QuickAddValidationResult.Invalid(QuickAddValidationError.TRANSFER_ACCOUNTS_REQUIRED)
                }
                if (input.accountFromId == input.accountToId) {
                    return QuickAddValidationResult.Invalid(QuickAddValidationError.SAME_TRANSFER_ACCOUNTS)
                }
            } else if (input.accountFromId.isNullOrBlank()) {
                return QuickAddValidationResult.Invalid(QuickAddValidationError.ACCOUNT_REQUIRED)
            }
        }

        val shouldAutoCreateDebt =
            !input.isEditing &&
                (input.type == TransactionType.DEBT_GIVEN || input.type == TransactionType.DEBT_BORROWED) &&
                input.debtId.isNullOrBlank() &&
                input.addToDebts
        if (shouldAutoCreateDebt && input.debtCounterparty.trim().isEmpty() && input.comment.trim().isEmpty()) {
            return QuickAddValidationResult.Invalid(QuickAddValidationError.DEBT_COUNTERPARTY_REQUIRED)
        }

        return QuickAddValidationResult.Valid(minor)
    }
}
