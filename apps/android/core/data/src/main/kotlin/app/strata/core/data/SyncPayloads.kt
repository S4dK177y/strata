package app.strata.core.data

import app.strata.core.database.AccountEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.database.DebtEntity
import app.strata.core.database.GoalEntity
import app.strata.core.database.GoalTransferEntity
import app.strata.core.database.PendingMutationEntity
import app.strata.core.database.RecurringPaymentEntity
import app.strata.core.database.RecurringPaymentMarkEntity
import app.strata.core.database.SavingsRuleEntity
import app.strata.core.database.StrataDatabase
import app.strata.core.database.TransactionEntity
import app.strata.core.database.TransactionSplitEntity
import app.strata.core.finance.AccountType
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.GoalPriority
import app.strata.core.finance.RecurringCadence
import app.strata.core.finance.SavingsAccrualType
import app.strata.core.finance.SavingsAutoAccrualMode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val syncPayloadJson =
    Json {
        encodeDefaults = true
        explicitNulls = true
    }

@Serializable
internal data class SyncAccountPayload(
    val name: String,
    val type: String,
    val currency: String,
    @SerialName("initial_balance_minor") val initialBalanceMinor: Long,
    @SerialName("credit_limit_minor") val creditLimitMinor: Long,
    @SerialName("bank_name") val bankName: String?,
    @SerialName("last4_digits") val last4Digits: String?,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("is_default") val isDefault: Boolean,
    @SerialName("credit_payment_due_day") val creditPaymentDueDay: Int?,
    @SerialName("credit_grace_end_date") val creditGraceEndDate: String?,
    @SerialName("credit_min_payment_minor") val creditMinPaymentMinor: Long?,
    @SerialName("sort_order") val sortOrder: Int,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncSavingsRulePayload(
    @SerialName("account_id") val accountId: String,
    @SerialName("accrual_type") val accrualType: String,
    @SerialName("base_rate") val baseRate: Double,
    @SerialName("promo_rate") val promoRate: Double,
    @SerialName("promo_end_date") val promoEndDate: String?,
    val capitalization: Boolean,
    @SerialName("min_balance_override_minor") val minBalanceOverrideMinor: Long?,
    @SerialName("auto_accrual") val autoAccrual: Boolean,
    @SerialName("payout_day") val payoutDay: Int,
    @SerialName("auto_accrual_mode") val autoAccrualMode: String,
    @SerialName("payout_account_id") val payoutAccountId: String?,
    @SerialName("last_accrued_period") val lastAccruedPeriod: String?,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncCategoryPayload(
    val name: String,
    val kind: String,
    @SerialName("is_passive") val isPassive: Boolean,
    @SerialName("monthly_limit_minor") val monthlyLimitMinor: Long?,
    val icon: String?,
    val color: String?,
    val hint: String?,
    @SerialName("sort_order") val sortOrder: Int,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncGoalPayload(
    val name: String,
    val priority: String,
    @SerialName("target_amount_minor") val targetAmountMinor: Long,
    @SerialName("initial_amount_minor") val initialAmountMinor: Long,
    @SerialName("monthly_plan_minor") val monthlyPlanMinor: Long,
    @SerialName("storage_account_id") val storageAccountId: String?,
    @SerialName("is_archived") val isArchived: Boolean,
    @SerialName("sort_order") val sortOrder: Int,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncGoalTransferPayload(
    @SerialName("from_goal_id") val fromGoalId: String,
    @SerialName("to_goal_id") val toGoalId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("occurred_at") val occurredAt: String,
    val comment: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncRecurringPaymentPayload(
    val name: String,
    @SerialName("category_id") val categoryId: String?,
    @SerialName("account_id") val accountId: String?,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("day_of_month") val dayOfMonth: Int,
    val cadence: String,
    @SerialName("match_keyword") val matchKeyword: String?,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncRecurringPaymentMarkPayload(
    @SerialName("recurring_payment_id") val recurringPaymentId: String,
    @SerialName("period_key") val periodKey: String,
    @SerialName("marked_at") val markedAt: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncDebtPayload(
    val direction: String,
    val counterparty: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("manual_repaid_minor") val manualRepaidMinor: Long,
    @SerialName("opened_at") val openedAt: String,
    @SerialName("due_date") val dueDate: String?,
    val comment: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncTransactionPayload(
    @SerialName("occurred_at") val occurredAt: String,
    val type: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("category_id") val categoryId: String?,
    @SerialName("account_from_id") val accountFromId: String?,
    @SerialName("account_to_id") val accountToId: String?,
    @SerialName("goal_id") val goalId: String?,
    @SerialName("debt_id") val debtId: String?,
    @SerialName("recurring_payment_id") val recurringPaymentId: String?,
    val comment: String,
    val status: String,
    val source: String,
    @SerialName("external_hash") val externalHash: String?,
    @SerialName("created_at") val createdAt: String
)

@Serializable
private data class SyncTransactionSplitPayload(
    @SerialName("transaction_id") val transactionId: String,
    @SerialName("category_id") val categoryId: String?,
    @SerialName("amount_minor") val amountMinor: Long,
    val comment: String,
    @SerialName("created_at") val createdAt: String
)

internal fun encodeTransactionSplitPayload(entity: TransactionSplitEntity): String = syncPayloadJson.encodeToString(
    SyncTransactionSplitPayload(
        transactionId = entity.transactionId,
        categoryId = entity.categoryId?.takeIf { it.isNotBlank() },
        amountMinor = entity.amountMinor,
        comment = entity.comment,
        createdAt = entity.createdAt
    )
)

internal fun encodeAccountPayload(entity: AccountEntity): String = syncPayloadJson.encodeToString(
    SyncAccountPayload(
        name = entity.name,
        type = entity.type,
        currency = entity.currency,
        initialBalanceMinor = entity.initialBalanceMinor,
        creditLimitMinor = entity.creditLimitMinor,
        bankName = entity.bankName?.takeIf { it.isNotBlank() },
        last4Digits = entity.last4Digits?.takeIf { it.isNotBlank() },
        isActive = entity.isActive,
        isDefault = entity.isDefault,
        creditPaymentDueDay = entity.creditPaymentDueDay,
        creditGraceEndDate = entity.creditGraceEndDate?.takeIf { it.isNotBlank() },
        creditMinPaymentMinor = entity.creditMinPaymentMinor,
        sortOrder = entity.sortOrder,
        createdAt = entity.createdAt
    )
)

internal fun encodeSavingsRulePayload(entity: SavingsRuleEntity): String = syncPayloadJson.encodeToString(
    SyncSavingsRulePayload(
        accountId = entity.accountId,
        accrualType = entity.accrualType,
        baseRate = entity.baseRate,
        promoRate = entity.promoRate,
        promoEndDate = entity.promoEndDate?.takeIf { it.isNotBlank() },
        capitalization = entity.capitalization,
        minBalanceOverrideMinor = entity.minBalanceOverrideMinor,
        autoAccrual = entity.autoAccrual,
        payoutDay = entity.payoutDay,
        autoAccrualMode = entity.autoAccrualMode,
        payoutAccountId = entity.payoutAccountId?.takeIf { it.isNotBlank() },
        lastAccruedPeriod = entity.lastAccruedPeriod?.takeIf { it.isNotBlank() },
        createdAt = entity.createdAt
    )
)

internal fun encodeCategoryPayload(entity: CategoryEntity): String = syncPayloadJson.encodeToString(
    SyncCategoryPayload(
        name = entity.name,
        kind = entity.kind,
        isPassive = entity.isPassive,
        monthlyLimitMinor = entity.monthlyLimitMinor,
        icon = entity.icon?.takeIf { it.isNotBlank() },
        color = entity.color?.takeIf { it.isNotBlank() },
        hint = entity.hint?.takeIf { it.isNotBlank() },
        sortOrder = entity.sortOrder,
        createdAt = entity.createdAt
    )
)

internal fun encodeGoalPayload(entity: GoalEntity): String = syncPayloadJson.encodeToString(
    SyncGoalPayload(
        name = entity.name,
        priority = entity.priority,
        targetAmountMinor = entity.targetAmountMinor,
        initialAmountMinor = entity.initialAmountMinor,
        monthlyPlanMinor = entity.monthlyPlanMinor,
        storageAccountId = entity.storageAccountId?.takeIf { it.isNotBlank() },
        isArchived = entity.isArchived,
        sortOrder = entity.sortOrder,
        createdAt = entity.createdAt
    )
)

internal fun encodeGoalTransferPayload(entity: GoalTransferEntity): String = syncPayloadJson.encodeToString(
    SyncGoalTransferPayload(
        fromGoalId = entity.fromGoalId,
        toGoalId = entity.toGoalId,
        amountMinor = entity.amountMinor,
        occurredAt = entity.occurredAt,
        comment = entity.comment,
        createdAt = entity.createdAt
    )
)

internal fun encodeRecurringPaymentPayload(entity: RecurringPaymentEntity): String = syncPayloadJson.encodeToString(
    SyncRecurringPaymentPayload(
        name = entity.name,
        categoryId = entity.categoryId?.takeIf { it.isNotBlank() },
        accountId = entity.accountId?.takeIf { it.isNotBlank() },
        amountMinor = entity.amountMinor,
        dayOfMonth = entity.dayOfMonth,
        cadence = entity.cadence,
        matchKeyword = entity.matchKeyword?.takeIf { it.isNotBlank() },
        isActive = entity.isActive,
        createdAt = entity.createdAt
    )
)

internal fun encodeRecurringPaymentMarkPayload(entity: RecurringPaymentMarkEntity): String =
    syncPayloadJson.encodeToString(
        SyncRecurringPaymentMarkPayload(
            recurringPaymentId = entity.recurringPaymentId,
            periodKey = entity.periodKey,
            markedAt = entity.markedAt,
            createdAt = entity.createdAt
        )
    )

internal fun encodeDebtPayload(entity: DebtEntity): String = syncPayloadJson.encodeToString(
    SyncDebtPayload(
        direction = entity.direction,
        counterparty = entity.counterparty,
        amountMinor = entity.amountMinor,
        manualRepaidMinor = entity.manualRepaidMinor,
        openedAt = entity.openedAt,
        dueDate = entity.dueDate?.takeIf { it.isNotBlank() },
        comment = entity.comment,
        createdAt = entity.createdAt
    )
)

internal fun encodeTransactionPayload(entity: TransactionEntity): String = syncPayloadJson.encodeToString(
    SyncTransactionPayload(
        occurredAt = entity.occurredAt,
        type = entity.type,
        amountMinor = entity.amountMinor,
        categoryId = entity.categoryId?.takeIf { it.isNotBlank() },
        accountFromId = entity.accountFromId?.takeIf { it.isNotBlank() },
        accountToId = entity.accountToId?.takeIf { it.isNotBlank() },
        goalId = entity.goalId?.takeIf { it.isNotBlank() },
        debtId = entity.debtId?.takeIf { it.isNotBlank() },
        recurringPaymentId = entity.recurringPaymentId?.takeIf { it.isNotBlank() },
        comment = entity.comment,
        status = entity.status,
        source = entity.source,
        externalHash = entity.externalHash?.takeIf { it.isNotBlank() },
        createdAt = entity.createdAt
    )
)

data class AccountDraftInput(
    val name: String,
    val type: AccountType,
    val currency: String = "RUB",
    val initialBalanceMinor: Long = 0L,
    val creditLimitMinor: Long = 0L,
    val bankName: String? = null,
    val last4Digits: String? = null,
    val isActive: Boolean = true,
    val isDefault: Boolean = false,
    val creditPaymentDueDay: Int? = null,
    val creditGraceEndDate: String? = null,
    val creditMinPaymentMinor: Long? = null
)

data class CategoryDraftInput(
    val name: String,
    val kind: String,
    val isPassive: Boolean = false,
    val monthlyLimitMinor: Long? = null,
    val icon: String? = null,
    val color: String? = null,
    val hint: String? = null
)

data class SavingsRuleDraftInput(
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
    val payoutAccountId: String? = null
)

data class RecurringPaymentDraftInput(
    val name: String,
    val categoryId: String? = null,
    val accountId: String? = null,
    val amountMinor: Long,
    val dayOfMonth: Int,
    val cadence: RecurringCadence = RecurringCadence.MONTHLY,
    val matchKeyword: String? = null,
    val isActive: Boolean = true
)

data class GoalDraftInput(
    val name: String,
    val priority: GoalPriority = GoalPriority.MEDIUM,
    val targetAmountMinor: Long,
    val initialAmountMinor: Long = 0L,
    val monthlyPlanMinor: Long = 0L,
    val storageAccountId: String? = null,
    val isArchived: Boolean = false
)

data class DebtDraftInput(
    val direction: DebtDirection,
    val counterparty: String,
    val amountMinor: Long,
    val manualRepaidMinor: Long = 0L,
    val openedAt: String,
    val dueDate: String? = null,
    val comment: String = ""
)

internal suspend fun StrataDatabase.enqueueUpsertMutation(
    entity: String,
    entityId: String,
    payloadJson: String,
    updatedAt: String,
    createdAtMs: Long
) {
    pendingMutationDao().upsert(
        PendingMutationEntity(
            id = "$entity:$entityId",
            entity = entity,
            entityId = entityId,
            operation = "upsert",
            payloadJson = payloadJson,
            updatedAt = updatedAt,
            createdAtMs = createdAtMs
        )
    )
}

internal suspend fun StrataDatabase.enqueueDeleteMutation(
    entity: String,
    entityId: String,
    updatedAt: String,
    createdAtMs: Long
) {
    pendingMutationDao().upsert(
        PendingMutationEntity(
            id = "$entity:$entityId",
            entity = entity,
            entityId = entityId,
            operation = "delete",
            payloadJson = null,
            updatedAt = updatedAt,
            createdAtMs = createdAtMs
        )
    )
}
