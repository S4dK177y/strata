package app.strata.core.finance

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AccountType(val wireName: String) {
    @SerialName("debit")
    DEBIT("debit"),

    @SerialName("credit")
    CREDIT("credit"),

    @SerialName("cash")
    CASH("cash"),

    @SerialName("savings")
    SAVINGS("savings"),

    @SerialName("deposit")
    DEPOSIT("deposit");

    companion object {
        fun fromWireName(value: String?): AccountType = entries.firstOrNull { it.wireName == value } ?: DEBIT
    }
}

@Serializable
enum class TransactionType(val wireName: String) {
    @SerialName("expense")
    EXPENSE("expense"),

    @SerialName("income")
    INCOME("income"),

    @SerialName("passive_income")
    PASSIVE_INCOME("passive_income"),

    @SerialName("transfer")
    TRANSFER("transfer"),

    @SerialName("compensation")
    COMPENSATION("compensation"),

    @SerialName("transit_in")
    TRANSIT_IN("transit_in"),

    @SerialName("transit_out")
    TRANSIT_OUT("transit_out"),

    @SerialName("debt_given")
    DEBT_GIVEN("debt_given"),

    @SerialName("debt_received_back")
    DEBT_RECEIVED_BACK("debt_received_back"),

    @SerialName("debt_borrowed")
    DEBT_BORROWED("debt_borrowed"),

    @SerialName("debt_paid_back")
    DEBT_PAID_BACK("debt_paid_back");

    companion object {
        fun fromWireName(value: String?): TransactionType = entries.firstOrNull { it.wireName == value } ?: EXPENSE
    }
}

@Serializable
enum class DebtDirection(val wireName: String) {
    @SerialName("lent")
    LENT("lent"),

    @SerialName("borrowed")
    BORROWED("borrowed");

    companion object {
        fun fromWireName(value: String?): DebtDirection = entries.firstOrNull { it.wireName == value } ?: LENT
    }
}

@Serializable
enum class SavingsAccrualType(val wireName: String) {
    @SerialName("daily_balance")
    DAILY_BALANCE("daily_balance"),

    @SerialName("min_balance")
    MIN_BALANCE("min_balance");

    companion object {
        fun fromWireName(value: String?): SavingsAccrualType =
            entries.firstOrNull { it.wireName == value } ?: DAILY_BALANCE
    }
}

@Serializable
enum class SavingsAutoAccrualMode(val wireName: String) {
    @SerialName("draft")
    DRAFT("draft"),

    @SerialName("confirmed")
    CONFIRMED("confirmed");

    companion object {
        fun fromWireName(value: String?): SavingsAutoAccrualMode = entries.firstOrNull { it.wireName == value } ?: DRAFT
    }
}

@Serializable
enum class SafeToSpendCreditMode(val wireName: String) {
    @SerialName("exclude_credit")
    EXCLUDE_CREDIT("exclude_credit"),

    @SerialName("deduct_min_payment")
    DEDUCT_MIN_PAYMENT("deduct_min_payment"),

    @SerialName("deduct_full_debt")
    DEDUCT_FULL_DEBT("deduct_full_debt");

    companion object {
        fun fromWireName(value: String?): SafeToSpendCreditMode =
            entries.firstOrNull { it.wireName == value } ?: EXCLUDE_CREDIT
    }
}

@Serializable
enum class GoalPriority(val wireName: String) {
    @SerialName("high")
    HIGH("high"),

    @SerialName("medium")
    MEDIUM("medium"),

    @SerialName("low")
    LOW("low");

    companion object {
        fun fromWireName(value: String?): GoalPriority = entries.firstOrNull { it.wireName == value } ?: MEDIUM
    }
}

@Serializable
enum class RecurringCadence(val wireName: String) {
    @SerialName("weekly")
    WEEKLY("weekly"),

    @SerialName("monthly")
    MONTHLY("monthly"),

    @SerialName("quarterly")
    QUARTERLY("quarterly"),

    @SerialName("yearly")
    YEARLY("yearly");

    companion object {
        fun fromWireName(value: String?): RecurringCadence = entries.firstOrNull { it.wireName == value } ?: MONTHLY
    }
}

@Serializable
enum class TransactionStatus(val wireName: String) {
    @SerialName("confirmed")
    CONFIRMED("confirmed"),

    @SerialName("draft")
    DRAFT("draft");

    companion object {
        fun fromWireName(value: String?): TransactionStatus = entries.firstOrNull { it.wireName == value } ?: CONFIRMED
    }
}

@Serializable
data class FinanceAccount(
    val id: String,
    val name: String,
    val type: AccountType,
    val initialBalanceMinor: Long,
    val creditLimitMinor: Long,
    val isActive: Boolean,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val creditPaymentDueDay: Int? = null,
    val creditGraceEndDate: String? = null,
    val creditMinPaymentMinor: Long? = null,
    val createdAt: String? = null,
    val deletedAt: String? = null,
    val currency: String = "RUB"
)

@Serializable
data class FinanceCategory(
    val id: String,
    val name: String,
    val kind: String,
    val isPassive: Boolean,
    val monthlyLimitMinor: Long? = null,
    val deletedAt: String? = null
)

@Serializable
data class FinanceTransactionSplit(
    val id: String,
    val transactionId: String,
    val categoryId: String? = null,
    val amountMinor: Long,
    val comment: String = "",
    val deletedAt: String? = null
)

@Serializable
data class FinanceTransaction(
    val id: String,
    val occurredAt: String,
    val type: TransactionType,
    val amountMinor: Long,
    val categoryId: String? = null,
    val accountFromId: String? = null,
    val accountToId: String? = null,
    val goalId: String? = null,
    val debtId: String? = null,
    val recurringPaymentId: String? = null,
    val comment: String = "",
    val status: TransactionStatus = TransactionStatus.CONFIRMED,
    val externalHash: String? = null,
    val deletedAt: String? = null,
    val splits: List<FinanceTransactionSplit> = emptyList()
)

@Serializable
data class FinanceSavingsRule(
    val id: String,
    val accountId: String,
    val accrualType: SavingsAccrualType = SavingsAccrualType.DAILY_BALANCE,
    val baseRate: Double = 0.0,
    val promoRate: Double = 0.0,
    val promoEndDate: String? = null,
    val capitalization: Boolean = true,
    val minBalanceOverrideMinor: Long? = null,
    val autoAccrual: Boolean = false,
    val payoutDay: Int = 1,
    val autoAccrualMode: SavingsAutoAccrualMode = SavingsAutoAccrualMode.DRAFT,
    val payoutAccountId: String? = null,
    val lastAccruedPeriod: String? = null,
    val deletedAt: String? = null
)

@Serializable
data class FinanceGoal(
    val id: String,
    val name: String,
    val priority: GoalPriority = GoalPriority.MEDIUM,
    val targetAmountMinor: Long,
    val initialAmountMinor: Long = 0L,
    val monthlyPlanMinor: Long = 0L,
    val storageAccountId: String? = null,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val deletedAt: String? = null
)

@Serializable
data class FinanceGoalTransfer(
    val id: String,
    val fromGoalId: String,
    val toGoalId: String,
    val amountMinor: Long,
    val occurredAt: String,
    val deletedAt: String? = null
)

@Serializable
data class FinanceDebt(
    val id: String,
    val direction: DebtDirection,
    val counterparty: String,
    val amountMinor: Long,
    val manualRepaidMinor: Long = 0L,
    val openedAt: String,
    val dueDate: String? = null,
    val comment: String = "",
    val deletedAt: String? = null
)

@Serializable
data class FinanceRecurringPayment(
    val id: String,
    val name: String,
    val categoryId: String? = null,
    val accountId: String? = null,
    val amountMinor: Long,
    val dayOfMonth: Int,
    val cadence: RecurringCadence = RecurringCadence.MONTHLY,
    val matchKeyword: String? = null,
    val isActive: Boolean = true,
    val deletedAt: String? = null
)

@Serializable
data class FinanceRecurringPaymentMark(
    val id: String,
    val recurringPaymentId: String,
    val periodKey: String,
    val markedAt: String,
    val deletedAt: String? = null
)

@Serializable
data class FinanceWrappedSettings(
    val coffeePriceMinor: Long = 30000L,
    val shawarmaPriceMinor: Long = 35000L,
    val subscriptionAvgMinor: Long = 39900L,
    val workHoursPerMonth: Int = 168,
    val promoWarningDays: Int = 14,
    val safeToSpendCreditMode: SafeToSpendCreditMode = SafeToSpendCreditMode.EXCLUDE_CREDIT
)
