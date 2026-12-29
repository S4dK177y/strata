package app.strata.core.data

import app.strata.core.database.AccountEntity
import app.strata.core.database.CachedFeatureFlagEntity
import app.strata.core.database.CachedProfileEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.database.DebtEntity
import app.strata.core.database.GoalEntity
import app.strata.core.database.GoalTransferEntity
import app.strata.core.database.RecurringPaymentEntity
import app.strata.core.database.RecurringPaymentMarkEntity
import app.strata.core.database.SavingsRuleEntity
import app.strata.core.database.TransactionEntity
import app.strata.core.finance.AccountType
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceGoalTransfer
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceRecurringPaymentMark
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.FinanceTransactionSplit
import app.strata.core.finance.FinanceWrappedSettings
import app.strata.core.finance.GoalPriority
import app.strata.core.finance.RecurringCadence
import app.strata.core.finance.SafeToSpendCreditMode
import app.strata.core.finance.SavingsAccrualType
import app.strata.core.finance.SavingsAutoAccrualMode
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import app.strata.core.network.AccountDto
import app.strata.core.network.CategoryDto
import app.strata.core.network.DebtDto
import app.strata.core.network.FeatureFlagDto
import app.strata.core.network.GoalDto
import app.strata.core.network.GoalTransferDto
import app.strata.core.network.MeResponseDto
import app.strata.core.network.RecurringPaymentDto
import app.strata.core.network.RecurringPaymentMarkDto
import app.strata.core.network.SavingsRuleDto
import app.strata.core.network.TransactionDto
import app.strata.core.network.WrappedSettingsDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val mapperJson = Json { ignoreUnknownKeys = true }

fun AccountDto.toEntity() = AccountEntity(
    id = id,
    userId = userId,
    name = name,
    type = type,
    currency = currency,
    initialBalanceMinor = initialBalanceMinor,
    creditLimitMinor = creditLimitMinor,
    bankName = bankName,
    last4Digits = last4Digits,
    isActive = isActive,
    isDefault = isDefault,
    creditPaymentDueDay = creditPaymentDueDay,
    creditGraceEndDate = creditGraceEndDate,
    creditMinPaymentMinor = creditMinPaymentMinor,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun SavingsRuleDto.toEntity() = SavingsRuleEntity(
    id = id,
    userId = userId,
    accountId = accountId,
    accrualType = accrualType,
    baseRate = baseRate,
    promoRate = promoRate,
    promoEndDate = promoEndDate,
    capitalization = capitalization,
    minBalanceOverrideMinor = minBalanceOverrideMinor,
    autoAccrual = autoAccrual,
    payoutDay = payoutDay,
    autoAccrualMode = autoAccrualMode,
    payoutAccountId = payoutAccountId,
    lastAccruedPeriod = lastAccruedPeriod,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun CategoryDto.toEntity() = CategoryEntity(
    id = id,
    userId = userId,
    name = name,
    kind = kind,
    isPassive = isPassive,
    monthlyLimitMinor = monthlyLimitMinor,
    icon = icon,
    color = color,
    hint = hint,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun GoalDto.toEntity() = GoalEntity(
    id = id,
    userId = userId,
    name = name,
    priority = priority,
    targetAmountMinor = targetAmountMinor,
    initialAmountMinor = initialAmountMinor,
    monthlyPlanMinor = monthlyPlanMinor,
    storageAccountId = storageAccountId,
    isArchived = isArchived,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun GoalTransferDto.toEntity() = GoalTransferEntity(
    id = id,
    userId = userId,
    fromGoalId = fromGoalId,
    toGoalId = toGoalId,
    amountMinor = amountMinor,
    occurredAt = occurredAt,
    comment = comment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun RecurringPaymentDto.toEntity() = RecurringPaymentEntity(
    id = id,
    userId = userId,
    name = name,
    categoryId = categoryId,
    accountId = accountId,
    amountMinor = amountMinor,
    dayOfMonth = dayOfMonth,
    cadence = cadence,
    matchKeyword = matchKeyword,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun RecurringPaymentMarkDto.toEntity() = RecurringPaymentMarkEntity(
    id = id,
    userId = userId,
    recurringPaymentId = recurringPaymentId,
    periodKey = periodKey,
    markedAt = markedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun DebtDto.toEntity() = DebtEntity(
    id = id,
    userId = userId,
    direction = direction,
    counterparty = counterparty,
    amountMinor = amountMinor,
    manualRepaidMinor = manualRepaidMinor,
    openedAt = openedAt,
    dueDate = dueDate,
    comment = comment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun TransactionDto.toEntity() = TransactionEntity(
    id = id,
    userId = userId,
    occurredAt = occurredAt,
    type = type,
    amountMinor = amountMinor,
    categoryId = categoryId,
    accountFromId = accountFromId,
    accountToId = accountToId,
    goalId = goalId,
    debtId = debtId,
    recurringPaymentId = recurringPaymentId,
    comment = comment,
    status = status,
    source = source,
    externalHash = externalHash,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun MeResponseDto.toCachedEntity() = CachedProfileEntity(
    id = profile.id,
    email = email,
    role = profile.role,
    displayName = profile.displayName,
    locale = profile.locale,
    baseCurrency = profile.baseCurrency,
    theme = profile.theme,
    accent = profile.accent,
    privacyBlurDefault = profile.privacyBlurDefault,
    onboardingCompleted = profile.onboardingCompleted,
    inviteRedeemedAt = profile.inviteRedeemedAt,
    tourCompletedAt = profile.tourCompletedAt,
    dashboardLayoutJson = profile.dashboardLayout?.let { mapperJson.encodeToString(it) },
    wrappedSettingsJson = mapperJson.encodeToString(profile.wrappedSettings),
    inviteRequired = inviteRequired,
    aal = aal,
    mfaEnabled = mfaEnabled,
    mfaRequired = mfaRequired,
    createdAt = profile.createdAt,
    updatedAt = profile.updatedAt
)

fun FeatureFlagDto.toEntity() = CachedFeatureFlagEntity(
    key = key,
    enabled = enabled,
    startsAt = startsAt,
    endsAt = endsAt,
    adminPreview = adminPreview,
    configJson = config.toString(),
    updatedAt = updatedAt
)

fun AccountEntity.toFinance() = FinanceAccount(
    id = id,
    name = name,
    type = AccountType.fromWireName(type),
    currency = currency,
    initialBalanceMinor = initialBalanceMinor,
    creditLimitMinor = creditLimitMinor,
    isActive = isActive,
    isDefault = isDefault,
    sortOrder = sortOrder,
    creditPaymentDueDay = creditPaymentDueDay,
    creditGraceEndDate = creditGraceEndDate,
    creditMinPaymentMinor = creditMinPaymentMinor,
    createdAt = createdAt,
    deletedAt = deletedAt
)

fun SavingsRuleEntity.toFinance() = FinanceSavingsRule(
    id = id,
    accountId = accountId,
    accrualType = SavingsAccrualType.fromWireName(accrualType),
    baseRate = baseRate,
    promoRate = promoRate,
    promoEndDate = promoEndDate,
    capitalization = capitalization,
    minBalanceOverrideMinor = minBalanceOverrideMinor,
    autoAccrual = autoAccrual,
    payoutDay = payoutDay,
    autoAccrualMode = SavingsAutoAccrualMode.fromWireName(autoAccrualMode),
    payoutAccountId = payoutAccountId,
    lastAccruedPeriod = lastAccruedPeriod,
    deletedAt = deletedAt
)

fun CategoryEntity.toFinance() = FinanceCategory(
    id = id,
    name = name,
    kind = kind,
    isPassive = isPassive,
    monthlyLimitMinor = monthlyLimitMinor,
    deletedAt = deletedAt
)

fun GoalEntity.toFinance() = FinanceGoal(
    id = id,
    name = name,
    priority = GoalPriority.fromWireName(priority),
    targetAmountMinor = targetAmountMinor,
    initialAmountMinor = initialAmountMinor,
    monthlyPlanMinor = monthlyPlanMinor,
    storageAccountId = storageAccountId,
    isArchived = isArchived,
    sortOrder = sortOrder,
    deletedAt = deletedAt
)

fun GoalTransferEntity.toFinance() = FinanceGoalTransfer(
    id = id,
    fromGoalId = fromGoalId,
    toGoalId = toGoalId,
    amountMinor = amountMinor,
    occurredAt = occurredAt,
    deletedAt = deletedAt
)

fun RecurringPaymentEntity.toFinance() = FinanceRecurringPayment(
    id = id,
    name = name,
    categoryId = categoryId,
    accountId = accountId,
    amountMinor = amountMinor,
    dayOfMonth = dayOfMonth,
    cadence = RecurringCadence.fromWireName(cadence),
    matchKeyword = matchKeyword,
    isActive = isActive,
    deletedAt = deletedAt
)

fun RecurringPaymentMarkEntity.toFinance() = FinanceRecurringPaymentMark(
    id = id,
    recurringPaymentId = recurringPaymentId,
    periodKey = periodKey,
    markedAt = markedAt,
    deletedAt = deletedAt
)

fun DebtEntity.toFinance() = FinanceDebt(
    id = id,
    direction = DebtDirection.fromWireName(direction),
    counterparty = counterparty,
    amountMinor = amountMinor,
    manualRepaidMinor = manualRepaidMinor,
    openedAt = openedAt,
    dueDate = dueDate,
    comment = comment,
    deletedAt = deletedAt
)

fun TransactionEntity.toFinance(splits: List<FinanceTransactionSplit> = emptyList()) = FinanceTransaction(
    id = id,
    occurredAt = occurredAt,
    type = TransactionType.fromWireName(type),
    amountMinor = amountMinor,
    categoryId = categoryId,
    accountFromId = accountFromId,
    accountToId = accountToId,
    goalId = goalId,
    debtId = debtId,
    recurringPaymentId = recurringPaymentId,
    comment = comment,
    status = TransactionStatus.fromWireName(status),
    externalHash = externalHash,
    deletedAt = deletedAt,
    splits = splits
)

fun WrappedSettingsDto.toExchangeRatesConfig(): ExchangeRatesConfig? {
    val rates = exchangeRates ?: return null
    return ExchangeRatesConfig(
        baseCurrency = rates.baseCurrency,
        ratesMicro = rates.ratesMicro,
        manualOverridesMicro = rates.manualOverridesMicro,
        updatedAt = rates.updatedAt,
        source = rates.source
    )
}

fun CachedProfileEntity.toExchangeRatesConfig(): ExchangeRatesConfig? {
    val dto = runCatching { mapperJson.decodeFromString<WrappedSettingsDto>(wrappedSettingsJson) }.getOrNull()
    return dto?.toExchangeRatesConfig()
}

fun CachedProfileEntity.toWrappedSettings(): FinanceWrappedSettings {
    val dto = runCatching { mapperJson.decodeFromString<WrappedSettingsDto>(wrappedSettingsJson) }.getOrNull()
    return FinanceWrappedSettings(
        coffeePriceMinor = dto?.coffeePriceMinor ?: 30_000L,
        shawarmaPriceMinor = dto?.shawarmaPriceMinor ?: 35_000L,
        subscriptionAvgMinor = dto?.subscriptionAvgMinor ?: 39_900L,
        workHoursPerMonth = dto?.workHoursPerMonth ?: 168,
        promoWarningDays = dto?.promoWarningDays ?: 14,
        safeToSpendCreditMode = SafeToSpendCreditMode.fromWireName(dto?.safeToSpendCreditMode)
    )
}
