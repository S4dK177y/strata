package app.strata.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class ApiErrorDto(val error: String = "API_ERROR", val message: String = "Request failed")

class StrataApiException(val statusCode: Int, val errorCode: String, override val message: String) : Exception(message)

@Serializable
data class ExchangeRatesSettingsDto(
    val baseCurrency: String = "RUB",
    val ratesMicro: Map<String, Long> = emptyMap(),
    val manualOverridesMicro: Map<String, Long> = emptyMap(),
    val updatedAt: String? = null,
    val source: String? = null
)

@Serializable
data class ExchangeRatesResponseDto(
    @SerialName("base_currency") val baseCurrency: String = "RUB",
    @SerialName("rates_micro") val ratesMicro: Map<String, Long> = emptyMap(),
    @SerialName("updated_at") val updatedAt: String = "",
    val source: String = "open_er_api"
)

@Serializable
data class WrappedSettingsDto(
    val coffeePriceMinor: Long? = null,
    val shawarmaPriceMinor: Long? = null,
    val subscriptionAvgMinor: Long? = null,
    val workHoursPerMonth: Int? = null,
    val promoWarningDays: Int? = null,
    val safeToSpendCreditMode: String? = null,
    val exchangeRates: ExchangeRatesSettingsDto? = null
)

@Serializable
data class ProfileDto(
    val id: String,
    val role: String = "user",
    @SerialName("display_name") val displayName: String = "",
    val locale: String = "ru",
    @SerialName("base_currency") val baseCurrency: String = "RUB",
    val theme: String = "system",
    val accent: String = "emerald",
    @SerialName("privacy_blur_default") val privacyBlurDefault: Boolean = false,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean = false,
    @SerialName("invite_redeemed_at") val inviteRedeemedAt: String? = null,
    @SerialName("tour_completed_at") val tourCompletedAt: String? = null,
    @SerialName("dashboard_layout") val dashboardLayout: List<String>? = null,
    @SerialName("wrapped_settings") val wrappedSettings: WrappedSettingsDto = WrappedSettingsDto(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class MeResponseDto(
    val profile: ProfileDto,
    val email: String? = null,
    @SerialName("invite_required") val inviteRequired: Boolean = false,
    val aal: String = "aal1",
    @SerialName("mfa_enabled") val mfaEnabled: Boolean = false,
    @SerialName("mfa_required") val mfaRequired: Boolean = false
)

@Serializable
data class ProfilePatchRequestDto(
    @SerialName("display_name") val displayName: String? = null,
    val locale: String? = null,
    @SerialName("base_currency") val baseCurrency: String? = null,
    val theme: String? = null,
    val accent: String? = null,
    @SerialName("privacy_blur_default") val privacyBlurDefault: Boolean? = null,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean? = null,
    @SerialName("tour_completed_at") val tourCompletedAt: String? = null,
    @SerialName("dashboard_layout") val dashboardLayout: List<String>? = null,
    @SerialName("wrapped_settings") val wrappedSettings: WrappedSettingsDto? = null
)

@Serializable
data class FeatureFlagDto(
    val key: String,
    val enabled: Boolean,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("admin_preview") val adminPreview: Boolean = false,
    val config: JsonObject = JsonObject(emptyMap()),
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class FeatureFlagsResponseDto(
    val flags: List<FeatureFlagDto> = emptyList(),
    @SerialName("server_time") val serverTime: String = ""
)

@Serializable
data class RedeemInviteRequestDto(val code: String)

@Serializable
data class RedeemInviteResponseDto(
    @SerialName("invite_redeemed_at") val inviteRedeemedAt: String,
    @SerialName("invite_required") val inviteRequired: Boolean
)

@Serializable
data class OnboardingAccountInputDto(
    val name: String,
    val type: String,
    val currency: String = "RUB",
    @SerialName("initial_balance_minor") val initialBalanceMinor: Long = 0L,
    @SerialName("credit_limit_minor") val creditLimitMinor: Long = 0L,
    @SerialName("bank_name") val bankName: String? = null,
    @SerialName("last4_digits") val last4Digits: String? = null
)

@Serializable
data class OnboardingCategoryInputDto(
    val name: String,
    val kind: String,
    @SerialName("is_passive") val isPassive: Boolean = false,
    @SerialName("monthly_limit_minor") val monthlyLimitMinor: Long? = null,
    val icon: String? = null,
    val color: String? = null
)

@Serializable
data class OnboardingCompleteRequestDto(
    @SerialName("display_name") val displayName: String? = null,
    val locale: String,
    @SerialName("base_currency") val baseCurrency: String,
    val theme: String,
    val accent: String = "emerald",
    @SerialName("privacy_blur_default") val privacyBlurDefault: Boolean = false,
    val accounts: List<OnboardingAccountInputDto> = emptyList(),
    val categories: List<OnboardingCategoryInputDto> = emptyList()
)

@Serializable
data class OnboardingCompleteResponseDto(
    val profile: ProfileDto,
    @SerialName("created_accounts_count") val createdAccountsCount: Int = 0,
    @SerialName("created_categories_count") val createdCategoriesCount: Int = 0
)

@Serializable
data class AccountDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val type: String,
    val currency: String,
    @SerialName("initial_balance_minor") val initialBalanceMinor: Long = 0L,
    @SerialName("credit_limit_minor") val creditLimitMinor: Long = 0L,
    @SerialName("bank_name") val bankName: String? = null,
    @SerialName("last4_digits") val last4Digits: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("credit_payment_due_day") val creditPaymentDueDay: Int? = null,
    @SerialName("credit_grace_end_date") val creditGraceEndDate: String? = null,
    @SerialName("credit_min_payment_minor") val creditMinPaymentMinor: Long? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class SavingsRuleDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("accrual_type") val accrualType: String = "daily_balance",
    @SerialName("base_rate") val baseRate: Double = 0.0,
    @SerialName("promo_rate") val promoRate: Double = 0.0,
    @SerialName("promo_end_date") val promoEndDate: String? = null,
    val capitalization: Boolean = true,
    @SerialName("min_balance_override_minor") val minBalanceOverrideMinor: Long? = null,
    @SerialName("auto_accrual") val autoAccrual: Boolean = false,
    @SerialName("payout_day") val payoutDay: Int = 1,
    @SerialName("auto_accrual_mode") val autoAccrualMode: String = "draft",
    @SerialName("payout_account_id") val payoutAccountId: String? = null,
    @SerialName("last_accrued_period") val lastAccruedPeriod: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class CategoryDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val kind: String,
    @SerialName("is_passive") val isPassive: Boolean = false,
    @SerialName("monthly_limit_minor") val monthlyLimitMinor: Long? = null,
    val icon: String? = null,
    val color: String? = null,
    val hint: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class GoalDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val priority: String = "medium",
    @SerialName("target_amount_minor") val targetAmountMinor: Long,
    @SerialName("initial_amount_minor") val initialAmountMinor: Long = 0L,
    @SerialName("monthly_plan_minor") val monthlyPlanMinor: Long = 0L,
    @SerialName("storage_account_id") val storageAccountId: String? = null,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class GoalTransferDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("from_goal_id") val fromGoalId: String,
    @SerialName("to_goal_id") val toGoalId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("occurred_at") val occurredAt: String,
    val comment: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class RecurringPaymentDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("day_of_month") val dayOfMonth: Int,
    val cadence: String = "monthly",
    @SerialName("match_keyword") val matchKeyword: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class RecurringPaymentMarkDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("recurring_payment_id") val recurringPaymentId: String,
    @SerialName("period_key") val periodKey: String,
    @SerialName("marked_at") val markedAt: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class DebtDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val direction: String,
    val counterparty: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("manual_repaid_minor") val manualRepaidMinor: Long = 0L,
    @SerialName("opened_at") val openedAt: String,
    @SerialName("due_date") val dueDate: String? = null,
    val comment: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class TransactionSplitDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("transaction_id") val transactionId: String,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("amount_minor") val amountMinor: Long,
    val comment: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class TransactionDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("occurred_at") val occurredAt: String,
    val type: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("account_from_id") val accountFromId: String? = null,
    @SerialName("account_to_id") val accountToId: String? = null,
    @SerialName("goal_id") val goalId: String? = null,
    @SerialName("debt_id") val debtId: String? = null,
    @SerialName("recurring_payment_id") val recurringPaymentId: String? = null,
    val comment: String = "",
    val status: String = "confirmed",
    val source: String = "android",
    @SerialName("external_hash") val externalHash: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    val splits: List<TransactionSplitDto> = emptyList()
)

@Serializable
data class SyncChangesBundleDto(
    val accounts: List<AccountDto> = emptyList(),
    @SerialName("savings_rules") val savingsRules: List<SavingsRuleDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val goals: List<GoalDto> = emptyList(),
    @SerialName("goal_transfers") val goalTransfers: List<GoalTransferDto> = emptyList(),
    @SerialName("recurring_payments") val recurringPayments: List<RecurringPaymentDto> = emptyList(),
    @SerialName("recurring_payment_marks") val recurringPaymentMarks: List<RecurringPaymentMarkDto> = emptyList(),
    val debts: List<DebtDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
    @SerialName("transaction_splits") val transactionSplits: List<TransactionSplitDto> = emptyList()
)

@Serializable
data class SyncPullResponseDto(
    @SerialName("server_time") val serverTime: String,
    val since: String? = null,
    @SerialName("next_since") val nextSince: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
    val changes: SyncChangesBundleDto = SyncChangesBundleDto()
)

@Serializable
data class SyncMutationDto(
    val entity: String,
    val operation: String,
    val id: String,
    @SerialName("updated_at") val updatedAt: String,
    val payload: JsonElement? = null
)

@Serializable
data class SyncPushRequestDto(val mutations: List<SyncMutationDto>)

@Serializable
data class SyncPushResultItemDto(
    val entity: String,
    val id: String,
    val status: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
    val reason: String? = null
)

@Serializable
data class SyncPushResponseDto(
    @SerialName("server_time") val serverTime: String,
    val results: List<SyncPushResultItemDto> = emptyList()
)

@Serializable
data class SavingsAccrualRunRequestDto(
    @SerialName("rule_id") val ruleId: String? = null,
    @SerialName("period_key") val periodKey: String? = null
)

@Serializable
data class SavingsAccrualRunResponseDto(
    val created: List<TransactionDto> = emptyList(),
    @SerialName("skipped_count") val skippedCount: Int = 0,
    @SerialName("evaluated_count") val evaluatedCount: Int = 0
)

@Serializable
data class TransactionWithDebtDebtInputDto(
    val counterparty: String,
    @SerialName("opened_at") val openedAt: String? = null,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("manual_repaid_minor") val manualRepaidMinor: Long,
    val comment: String? = null
)

@Serializable
data class TransactionWithDebtCreateRequestDto(
    @SerialName("transaction_id") val transactionId: String? = null,
    @SerialName("debt_id") val debtId: String? = null,
    @SerialName("occurred_at") val occurredAt: String,
    val type: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("account_from_id") val accountFromId: String? = null,
    @SerialName("goal_id") val goalId: String? = null,
    @SerialName("recurring_payment_id") val recurringPaymentId: String? = null,
    val comment: String,
    val status: String,
    val source: String,
    @SerialName("external_hash") val externalHash: String? = null,
    val debt: TransactionWithDebtDebtInputDto
)

@Serializable
data class TransactionWithDebtResponseDto(
    val debt: DebtDto,
    val transaction: TransactionDto,
    @SerialName("idempotent_replay") val idempotentReplay: Boolean = false
)

@Serializable
data class HealthResponseDto(val status: String, val app: String = "strata", val version: String = "")
