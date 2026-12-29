package app.strata.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "app_meta")
data class AppMetaEntity(@PrimaryKey val key: String, val value: String, val updatedAtMs: Long)

@Entity(
    tableName = "accounts",
    indices = [Index(value = ["user_id", "updated_at"])]
)
data class AccountEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val name: String,
    val type: String,
    val currency: String,
    @ColumnInfo(name = "initial_balance_minor") val initialBalanceMinor: Long,
    @ColumnInfo(name = "credit_limit_minor") val creditLimitMinor: Long,
    @ColumnInfo(name = "bank_name") val bankName: String?,
    @ColumnInfo(name = "last4_digits") val last4Digits: String?,
    @ColumnInfo(name = "is_active") val isActive: Boolean,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "credit_payment_due_day") val creditPaymentDueDay: Int?,
    @ColumnInfo(name = "credit_grace_end_date") val creditGraceEndDate: String?,
    @ColumnInfo(name = "credit_min_payment_minor") val creditMinPaymentMinor: Long?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "savings_rules",
    indices = [Index(value = ["account_id"]), Index(value = ["user_id", "updated_at"])]
)
data class SavingsRuleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    @ColumnInfo(name = "accrual_type") val accrualType: String,
    @ColumnInfo(name = "base_rate") val baseRate: Double,
    @ColumnInfo(name = "promo_rate") val promoRate: Double,
    @ColumnInfo(name = "promo_end_date") val promoEndDate: String?,
    val capitalization: Boolean,
    @ColumnInfo(name = "min_balance_override_minor") val minBalanceOverrideMinor: Long?,
    @ColumnInfo(name = "auto_accrual") val autoAccrual: Boolean,
    @ColumnInfo(name = "payout_day") val payoutDay: Int,
    @ColumnInfo(name = "auto_accrual_mode") val autoAccrualMode: String,
    @ColumnInfo(name = "payout_account_id") val payoutAccountId: String?,
    @ColumnInfo(name = "last_accrued_period") val lastAccruedPeriod: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["user_id", "updated_at"])]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val name: String,
    val kind: String,
    @ColumnInfo(name = "is_passive") val isPassive: Boolean,
    @ColumnInfo(name = "monthly_limit_minor") val monthlyLimitMinor: Long?,
    val icon: String?,
    val color: String?,
    val hint: String?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "goals",
    indices = [Index(value = ["user_id", "updated_at"])]
)
data class GoalEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val name: String,
    val priority: String,
    @ColumnInfo(name = "target_amount_minor") val targetAmountMinor: Long,
    @ColumnInfo(name = "initial_amount_minor") val initialAmountMinor: Long,
    @ColumnInfo(name = "monthly_plan_minor") val monthlyPlanMinor: Long,
    @ColumnInfo(name = "storage_account_id") val storageAccountId: String?,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "goal_transfers",
    indices = [Index(value = ["user_id", "updated_at"])]
)
data class GoalTransferEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "from_goal_id") val fromGoalId: String,
    @ColumnInfo(name = "to_goal_id") val toGoalId: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "occurred_at") val occurredAt: String,
    val comment: String,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "recurring_payments",
    indices = [Index(value = ["user_id", "updated_at"])]
)
data class RecurringPaymentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val name: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "account_id") val accountId: String?,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "day_of_month") val dayOfMonth: Int,
    val cadence: String,
    @ColumnInfo(name = "match_keyword") val matchKeyword: String?,
    @ColumnInfo(name = "is_active") val isActive: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "recurring_payment_marks",
    indices = [Index(value = ["recurring_payment_id"]), Index(value = ["user_id", "updated_at"])]
)
data class RecurringPaymentMarkEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "recurring_payment_id") val recurringPaymentId: String,
    @ColumnInfo(name = "period_key") val periodKey: String,
    @ColumnInfo(name = "marked_at") val markedAt: String,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "debts",
    indices = [Index(value = ["user_id", "updated_at"])]
)
data class DebtEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val direction: String,
    val counterparty: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "manual_repaid_minor") val manualRepaidMinor: Long,
    @ColumnInfo(name = "opened_at") val openedAt: String,
    @ColumnInfo(name = "due_date") val dueDate: String?,
    val comment: String,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "transactions",
    indices = [Index(value = ["user_id", "occurred_at"]), Index(value = ["user_id", "updated_at"])]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "occurred_at") val occurredAt: String,
    val type: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "account_from_id") val accountFromId: String?,
    @ColumnInfo(name = "account_to_id") val accountToId: String?,
    @ColumnInfo(name = "goal_id") val goalId: String?,
    @ColumnInfo(name = "debt_id") val debtId: String?,
    @ColumnInfo(name = "recurring_payment_id") val recurringPaymentId: String?,
    val comment: String,
    val status: String,
    val source: String,
    @ColumnInfo(name = "external_hash") val externalHash: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "transaction_splits",
    indices = [
        Index(value = ["transaction_id"]),
        Index(value = ["user_id", "updated_at"]),
        Index(value = ["category_id"])
    ]
)
data class TransactionSplitEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "transaction_id") val transactionId: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    val comment: String,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?
)

@Entity(
    tableName = "pending_mutations",
    indices = [Index(value = ["entity", "entity_id"], unique = true)]
)
data class PendingMutationEntity(
    @PrimaryKey val id: String,
    val entity: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val operation: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null
)

@Entity(tableName = "cached_profile")
data class CachedProfileEntity(
    @PrimaryKey val id: String,
    val email: String?,
    val role: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val locale: String,
    @ColumnInfo(name = "base_currency") val baseCurrency: String,
    val theme: String,
    val accent: String,
    @ColumnInfo(name = "privacy_blur_default") val privacyBlurDefault: Boolean,
    @ColumnInfo(name = "onboarding_completed") val onboardingCompleted: Boolean,
    @ColumnInfo(name = "invite_redeemed_at") val inviteRedeemedAt: String?,
    @ColumnInfo(name = "tour_completed_at") val tourCompletedAt: String?,
    @ColumnInfo(name = "dashboard_layout_json") val dashboardLayoutJson: String?,
    @ColumnInfo(name = "wrapped_settings_json") val wrappedSettingsJson: String,
    @ColumnInfo(name = "invite_required") val inviteRequired: Boolean,
    val aal: String,
    @ColumnInfo(name = "mfa_enabled") val mfaEnabled: Boolean,
    @ColumnInfo(name = "mfa_required") val mfaRequired: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String
)

@Entity(tableName = "cached_feature_flags")
data class CachedFeatureFlagEntity(
    @PrimaryKey val key: String,
    val enabled: Boolean,
    @ColumnInfo(name = "starts_at") val startsAt: String?,
    @ColumnInfo(name = "ends_at") val endsAt: String?,
    @ColumnInfo(name = "admin_preview") val adminPreview: Boolean,
    @ColumnInfo(name = "config_json") val configJson: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String
)
