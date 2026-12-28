package app.strata.feature.capital

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.strata.core.data.AccountDraftInput
import app.strata.core.data.CategoryDraftInput
import app.strata.core.data.SavingsRuleDraftInput
import app.strata.core.database.AccountEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.CategoryIconPickerSheet
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataDatePickerDialog
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.designsystem.iconForCategory
import app.strata.core.finance.AccountType
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.SavingsAccrualType
import app.strata.core.finance.SavingsAutoAccrualMode
import app.strata.core.finance.SavingsEngine
import app.strata.core.model.AppLocale
import java.time.LocalDate

private val CURRENCIES = listOf("RUB", "USD", "EUR", "KZT", "TRY", "GBP")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AccountEditorSheet(
    editing: AccountEntity?,
    baseCurrency: String,
    onDismiss: () -> Unit,
    onSave: (AccountDraftInput) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var type by remember(editing) { mutableStateOf(AccountType.fromWireName(editing?.type)) }
    var currency by remember(editing) { mutableStateOf(editing?.currency ?: baseCurrency) }
    var balanceInput by remember(editing) {
        mutableStateOf(editing?.let { CapitalLogic.minorToInput(it.initialBalanceMinor) } ?: "0")
    }
    var creditLimitInput by remember(editing) {
        mutableStateOf(editing?.creditLimitMinor?.takeIf { it > 0L }?.let { CapitalLogic.minorToInput(it) }.orEmpty())
    }
    var creditDueDay by remember(editing) { mutableStateOf(editing?.creditPaymentDueDay?.toString().orEmpty()) }
    var creditGraceDate by remember(editing) { mutableStateOf(editing?.creditGraceEndDate.orEmpty()) }
    var creditMinPay by remember(editing) {
        mutableStateOf(
            editing?.creditMinPaymentMinor?.takeIf {
                it > 0L
            }?.let { CapitalLogic.minorToInput(it) }.orEmpty()
        )
    }
    var bankName by remember(editing) { mutableStateOf(editing?.bankName.orEmpty()) }
    var last4 by remember(editing) { mutableStateOf(editing?.last4Digits.orEmpty()) }
    var isDefault by remember(editing) { mutableStateOf(editing?.isDefault ?: false) }
    var isActive by remember(editing) { mutableStateOf(editing?.isActive ?: true) }
    var error by remember { mutableStateOf<CapitalFormError?>(null) }
    var showGracePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(if (editing == null) R.string.cap_add_account else R.string.cap_edit_account),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            StrataTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = stringResource(R.string.cap_field_name)
            )

            Text(
                text = stringResource(R.string.cap_field_type),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccountType.entries.forEach { accType ->
                    StrataSegmentedPill(
                        label = stringResource(accountTypeLabelRes(accType)),
                        selected = type == accType,
                        onClick = { type = accType }
                    )
                }
            }

            Text(
                text = stringResource(R.string.cap_field_currency),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CURRENCIES.forEach { code ->
                    StrataSegmentedPill(
                        label = code,
                        selected = currency == code,
                        onClick = { currency = code }
                    )
                }
            }

            StrataTextField(
                value = balanceInput,
                onValueChange = {
                    balanceInput = it
                    error = null
                },
                label = stringResource(R.string.cap_field_initial_balance),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )

            if (type == AccountType.CREDIT) {
                StrataTextField(
                    value = creditLimitInput,
                    onValueChange = {
                        creditLimitInput = it
                        error = null
                    },
                    label = stringResource(R.string.cap_field_credit_limit),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StrataTextField(
                        value = creditDueDay,
                        onValueChange = {
                            creditDueDay = it.filter { ch -> ch.isDigit() }.take(2)
                            error = null
                        },
                        label = stringResource(R.string.cap_field_credit_due_day),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    StrataTextField(
                        value = creditMinPay,
                        onValueChange = {
                            creditMinPay = it
                            error = null
                        },
                        label = stringResource(R.string.cap_field_credit_min_payment),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                DateFieldRow(
                    label = stringResource(R.string.cap_field_credit_grace_date),
                    value = creditGraceDate.ifBlank { "—" },
                    onClick = { showGracePicker = true }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = stringResource(R.string.cap_field_bank),
                    modifier = Modifier.weight(1.3f)
                )
                StrataTextField(
                    value = last4,
                    onValueChange = {
                        last4 = it.filter { ch -> ch.isDigit() }.take(4)
                        error = null
                    },
                    label = stringResource(R.string.cap_field_last4),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            SwitchRow(
                label = stringResource(R.string.cap_field_is_default),
                checked = isDefault,
                enabled = isActive,
                onCheckedChange = { isDefault = it }
            )
            SwitchRow(
                label = stringResource(R.string.cap_field_is_active),
                checked = isActive,
                onCheckedChange = {
                    isActive = it
                    if (!it) isDefault = false
                }
            )

            error?.let {
                Text(
                    text = stringResource(capitalErrorStringRes(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyExpense
                )
            }

            StrataPrimaryButton(
                text = stringResource(R.string.cap_save),
                onClick = {
                    val err =
                        CapitalLogic.validateAccountInput(
                            name = name,
                            type = type,
                            initialBalanceRaw = balanceInput,
                            creditLimitRaw = creditLimitInput,
                            creditDueDayRaw = creditDueDay,
                            creditMinPayRaw = creditMinPay,
                            last4Raw = last4
                        )
                    if (err != null) {
                        error = err
                        return@StrataPrimaryButton
                    }
                    onSave(
                        AccountDraftInput(
                            name = name.trim(),
                            type = type,
                            currency = currency,
                            initialBalanceMinor = CapitalLogic.parseSignedMinor(balanceInput) ?: 0L,
                            creditLimitMinor = CapitalLogic.parseNonNegativeMinor(creditLimitInput) ?: 0L,
                            bankName = bankName.trim().takeIf { it.isNotBlank() },
                            last4Digits = last4.trim().takeIf { it.length == 4 },
                            isActive = isActive,
                            isDefault = isDefault && isActive,
                            creditPaymentDueDay = creditDueDay.toIntOrNull(),
                            creditGraceEndDate = creditGraceDate.takeIf { it.isNotBlank() },
                            creditMinPaymentMinor =
                            creditMinPay.takeIf { it.isNotBlank() }?.let { CapitalLogic.parseNonNegativeMinor(it) }
                        )
                    )
                }
            )
        }
    }

    if (showGracePicker) {
        StrataDatePickerDialog(
            initialDate = creditGraceDate.takeIf {
                it.isNotBlank()
            }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            confirmLabel = stringResource(R.string.cap_confirm),
            dismissLabel = stringResource(R.string.cap_cancel),
            clearLabel = stringResource(R.string.cap_clear),
            onClear = { creditGraceDate = "" },
            onSelect = { creditGraceDate = it.toString() },
            onDismiss = { showGracePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryEditorSheet(
    editing: CategoryEntity?,
    defaultKind: String,
    onDismiss: () -> Unit,
    onSave: (CategoryDraftInput) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var kind by remember(editing, defaultKind) { mutableStateOf(editing?.kind ?: defaultKind) }
    var monthlyLimit by remember(editing) {
        mutableStateOf(editing?.monthlyLimitMinor?.takeIf { it > 0L }?.let { CapitalLogic.minorToInput(it) }.orEmpty())
    }
    var isPassive by remember(editing) { mutableStateOf(editing?.isPassive ?: false) }
    var iconKey by remember(editing) { mutableStateOf(editing?.icon) }
    var hint by remember(editing) { mutableStateOf(editing?.hint.orEmpty()) }
    var showIconPicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<CapitalFormError?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(if (editing == null) R.string.cap_add_category else R.string.cap_edit_category),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.cap_cat_expenses),
                    selected = kind == "expense",
                    onClick = { kind = "expense" },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.cap_cat_income),
                    selected = kind == "income",
                    onClick = { kind = "income" },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(52.dp).clip(CircleShape).clickable { showIconPicker = true },
                    shape = CircleShape,
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.accentBrand.copy(alpha = 0.5f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForCategory(iconKey, name),
                            contentDescription = stringResource(R.string.cap_pick_icon),
                            tint = colors.accentBrand,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                StrataTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = stringResource(R.string.cap_field_name),
                    modifier = Modifier.weight(1f)
                )
            }

            if (kind == "expense") {
                StrataTextField(
                    value = monthlyLimit,
                    onValueChange = {
                        monthlyLimit = it
                        error = null
                    },
                    label = stringResource(R.string.cap_field_monthly_limit),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            } else {
                SwitchRow(
                    label = stringResource(R.string.cap_field_is_passive),
                    checked = isPassive,
                    onCheckedChange = { isPassive = it }
                )
            }

            StrataTextField(
                value = hint,
                onValueChange = { hint = it },
                label = stringResource(R.string.cap_field_hint)
            )

            error?.let {
                Text(
                    text = stringResource(capitalErrorStringRes(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyExpense
                )
            }

            StrataPrimaryButton(
                text = stringResource(R.string.cap_save),
                onClick = {
                    val err = CapitalLogic.validateCategoryInput(name, kind, monthlyLimit)
                    if (err != null) {
                        error = err
                        return@StrataPrimaryButton
                    }
                    onSave(
                        CategoryDraftInput(
                            name = name.trim(),
                            kind = kind,
                            isPassive = if (kind == "income") isPassive else false,
                            monthlyLimitMinor =
                            if (kind == "expense" && monthlyLimit.isNotBlank()) {
                                CapitalLogic.parseNonNegativeMinor(monthlyLimit)
                            } else {
                                null
                            },
                            icon = iconKey,
                            hint = hint.trim().takeIf { it.isNotBlank() }
                        )
                    )
                }
            )
        }
    }

    if (showIconPicker) {
        CategoryIconPickerSheet(
            title = stringResource(R.string.cap_pick_icon),
            selectedKey = iconKey,
            fallbackCategoryName = name,
            onSelect = {
                iconKey = it
                showIconPicker = false
            },
            onDismiss = { showIconPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SavingsRuleEditorSheet(
    editing: FinanceSavingsRule?,
    presetAccountId: String?,
    accounts: List<FinanceAccount>,
    accountBalances: Map<String, Long>,
    accountCurrencies: Map<String, String>,
    existingRules: List<FinanceSavingsRule>,
    baseCurrency: String,
    locale: AppLocale,
    promoWarningDays: Int,
    asOfDate: String,
    onDismiss: () -> Unit,
    onSave: (SavingsRuleDraftInput) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val takenIds = remember(existingRules) { existingRules.map { it.accountId }.toSet() }
    val eligibleAccounts =
        remember(accounts, takenIds, editing) {
            accounts.filter { acc ->
                acc.isActive &&
                    acc.type != AccountType.CREDIT &&
                    acc.type != AccountType.CASH &&
                    (if (editing != null) acc.id == editing.accountId else acc.id !in takenIds)
            }
        }
    val activeAccounts = remember(accounts) { accounts.filter { it.isActive } }

    var accountId by remember(editing, presetAccountId, eligibleAccounts) {
        mutableStateOf(
            editing?.accountId
                ?: presetAccountId?.takeIf { id -> eligibleAccounts.any { it.id == id } }
                ?: eligibleAccounts.firstOrNull()?.id.orEmpty()
        )
    }
    var accrualType by remember(editing) { mutableStateOf(editing?.accrualType ?: SavingsAccrualType.DAILY_BALANCE) }
    var baseRateInput by remember(editing) {
        mutableStateOf(editing?.let { CapitalLogic.formatRatePercentInput(it.baseRate) } ?: "10")
    }
    var promoRateInput by remember(editing) {
        mutableStateOf(
            editing?.promoRate?.takeIf { it > 0.0 }?.let { CapitalLogic.formatRatePercentInput(it) }.orEmpty()
        )
    }
    var promoEndDate by remember(editing) { mutableStateOf(editing?.promoEndDate.orEmpty()) }
    var capitalization by remember(editing) { mutableStateOf(editing?.capitalization ?: true) }
    var minOverrideInput by remember(editing) {
        mutableStateOf(editing?.minBalanceOverrideMinor?.let { CapitalLogic.minorToInput(it) }.orEmpty())
    }
    var autoAccrual by remember(editing) { mutableStateOf(editing?.autoAccrual ?: false) }
    var payoutDayInput by remember(editing) { mutableStateOf((editing?.payoutDay ?: 1).toString()) }
    var autoMode by remember(editing) { mutableStateOf(editing?.autoAccrualMode ?: SavingsAutoAccrualMode.DRAFT) }
    var payoutAccountId by remember(editing) { mutableStateOf(editing?.payoutAccountId) }
    var showPromoDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<CapitalFormError?>(null) }

    val selectedBalance =
        accountBalances[accountId] ?: accounts.firstOrNull { it.id == accountId }?.initialBalanceMinor ?: 0L
    val preview =
        computeSavingsRulePreview(
            SavingsRulePreviewParams(
                accountId = accountId,
                selectedBalance = selectedBalance,
                accrualType = accrualType,
                baseRateInput = baseRateInput,
                promoRateInput = promoRateInput,
                promoEndDate = promoEndDate,
                capitalization = capitalization,
                minOverrideInput = minOverrideInput,
                asOfDate = asOfDate,
                promoWarningDays = promoWarningDays
            )
        )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(
                    if (editing ==
                        null
                    ) {
                        R.string.cap_savings_add_rule
                    } else {
                        R.string.cap_savings_edit_rule
                    }
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            SavingsRuleAccountSelector(
                eligibleAccounts = eligibleAccounts,
                selectedAccountId = accountId,
                onSelectAccount = { accountId = it }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.cap_savings_accrual_daily),
                    selected = accrualType == SavingsAccrualType.DAILY_BALANCE,
                    onClick = { accrualType = SavingsAccrualType.DAILY_BALANCE },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.cap_savings_accrual_min),
                    selected = accrualType == SavingsAccrualType.MIN_BALANCE,
                    onClick = { accrualType = SavingsAccrualType.MIN_BALANCE },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = baseRateInput,
                    onValueChange = {
                        baseRateInput = it
                        error = null
                    },
                    label = stringResource(R.string.cap_savings_base_rate),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                StrataTextField(
                    value = promoRateInput,
                    onValueChange = {
                        promoRateInput = it
                        error = null
                    },
                    label = stringResource(R.string.cap_savings_promo_rate),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            DateFieldRow(
                label = stringResource(R.string.cap_savings_promo_end_date),
                value = promoEndDate.ifBlank { "—" },
                onClick = { showPromoDatePicker = true }
            )

            if (accrualType == SavingsAccrualType.MIN_BALANCE) {
                StrataTextField(
                    value = minOverrideInput,
                    onValueChange = {
                        minOverrideInput = it
                        error = null
                    },
                    label = stringResource(R.string.cap_savings_min_override),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }

            SwitchRow(
                label = stringResource(R.string.cap_savings_capitalization),
                checked = capitalization,
                onCheckedChange = { capitalization = it }
            )

            SavingsAutoAccrualSection(
                autoAccrual = autoAccrual,
                onAutoAccrualChange = { autoAccrual = it },
                payoutDayInput = payoutDayInput,
                onPayoutDayChange = {
                    payoutDayInput = it.filter { ch -> ch.isDigit() }.take(2)
                    error = null
                },
                autoMode = autoMode,
                onAutoModeChange = { autoMode = it },
                payoutAccountId = payoutAccountId,
                onPayoutAccountChange = { payoutAccountId = it },
                otherActiveAccounts = activeAccounts.filter { it.id != accountId }
            )

            val selectedCurrency = accountCurrencies[accountId] ?: baseCurrency
            preview?.let { forecast ->
                SavingsForecastPreviewCard(
                    forecast = forecast,
                    currency = selectedCurrency,
                    locale = locale
                )
            }

            error?.let {
                Text(
                    text = stringResource(capitalErrorStringRes(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyExpense
                )
            }

            StrataPrimaryButton(
                text = stringResource(R.string.cap_save),
                enabled = eligibleAccounts.isNotEmpty(),
                onClick = {
                    val err =
                        CapitalLogic.validateSavingsRuleInput(
                            accountId = accountId,
                            baseRateRaw = baseRateInput,
                            promoRateRaw = promoRateInput,
                            payoutDayRaw = payoutDayInput,
                            minBalanceRaw = minOverrideInput
                        )
                    if (err != null) {
                        error = err
                        return@StrataPrimaryButton
                    }
                    onSave(
                        SavingsRuleDraftInput(
                            accountId = accountId,
                            accrualType = accrualType,
                            baseRate = CapitalLogic.parsePercentRateToDecimal(baseRateInput) ?: 0.0,
                            promoRate = CapitalLogic.parsePercentRateToDecimal(promoRateInput) ?: 0.0,
                            promoEndDate = promoEndDate.takeIf { it.isNotBlank() },
                            capitalization = capitalization,
                            minBalanceOverrideMinor =
                            if (accrualType == SavingsAccrualType.MIN_BALANCE && minOverrideInput.isNotBlank()) {
                                CapitalLogic.parseNonNegativeMinor(minOverrideInput)
                            } else {
                                null
                            },
                            autoAccrual = autoAccrual,
                            payoutDay = payoutDayInput.toIntOrNull()?.coerceIn(1, 31) ?: 1,
                            autoAccrualMode = autoMode,
                            payoutAccountId = payoutAccountId
                        )
                    )
                }
            )
        }
    }

    if (showPromoDatePicker) {
        StrataDatePickerDialog(
            initialDate = promoEndDate.takeIf {
                it.isNotBlank()
            }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            confirmLabel = stringResource(R.string.cap_confirm),
            dismissLabel = stringResource(R.string.cap_cancel),
            clearLabel = stringResource(R.string.cap_clear),
            onClear = { promoEndDate = "" },
            onSelect = { promoEndDate = it.toString() },
            onDismiss = { showPromoDatePicker = false }
        )
    }
}

private data class SavingsRulePreviewParams(
    val accountId: String,
    val selectedBalance: Long,
    val accrualType: SavingsAccrualType,
    val baseRateInput: String,
    val promoRateInput: String,
    val promoEndDate: String,
    val capitalization: Boolean,
    val minOverrideInput: String,
    val asOfDate: String,
    val promoWarningDays: Int
)

private fun computeSavingsRulePreview(params: SavingsRulePreviewParams): app.strata.core.finance.SavingsForecast? {
    val parsedBase = CapitalLogic.parsePercentRateToDecimal(params.baseRateInput) ?: return null
    val parsedPromo = CapitalLogic.parsePercentRateToDecimal(params.promoRateInput) ?: return null
    if (params.accountId.isBlank()) return null
    val minOverride =
        if (params.accrualType == SavingsAccrualType.MIN_BALANCE && params.minOverrideInput.isNotBlank()) {
            CapitalLogic.parseNonNegativeMinor(params.minOverrideInput)
        } else {
            null
        }
    return SavingsEngine.computeSavingsForecast(
        rule =
        FinanceSavingsRule(
            id = "preview",
            accountId = params.accountId,
            accrualType = params.accrualType,
            baseRate = parsedBase,
            promoRate = parsedPromo,
            promoEndDate = params.promoEndDate.takeIf { it.isNotBlank() },
            capitalization = params.capitalization,
            minBalanceOverrideMinor = minOverride
        ),
        currentBalanceMinor = params.selectedBalance,
        asOfDate = params.asOfDate,
        warningThresholdDays = params.promoWarningDays
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavingsRuleAccountSelector(
    eligibleAccounts: List<FinanceAccount>,
    selectedAccountId: String,
    onSelectAccount: (String) -> Unit
) {
    if (eligibleAccounts.isEmpty()) {
        Text(
            text = stringResource(R.string.cap_savings_no_eligible),
            style = MaterialTheme.typography.bodyMedium,
            color = StrataTheme.colors.textSecondary
        )
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        eligibleAccounts.forEach { acc ->
            StrataSegmentedPill(
                label = acc.name,
                selected = selectedAccountId == acc.id,
                onClick = { onSelectAccount(acc.id) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavingsAutoAccrualSection(
    autoAccrual: Boolean,
    onAutoAccrualChange: (Boolean) -> Unit,
    payoutDayInput: String,
    onPayoutDayChange: (String) -> Unit,
    autoMode: SavingsAutoAccrualMode,
    onAutoModeChange: (SavingsAutoAccrualMode) -> Unit,
    payoutAccountId: String?,
    onPayoutAccountChange: (String?) -> Unit,
    otherActiveAccounts: List<FinanceAccount>
) {
    val colors = StrataTheme.colors
    Text(
        text = stringResource(R.string.cap_savings_auto_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = colors.textPrimary
    )
    SwitchRow(
        label = stringResource(R.string.cap_savings_auto_enabled),
        checked = autoAccrual,
        onCheckedChange = onAutoAccrualChange
    )
    if (!autoAccrual) return

    StrataTextField(
        value = payoutDayInput,
        onValueChange = onPayoutDayChange,
        label = stringResource(R.string.cap_savings_payout_day),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StrataSegmentedPill(
            label = stringResource(R.string.cap_savings_auto_mode_draft),
            selected = autoMode == SavingsAutoAccrualMode.DRAFT,
            onClick = { onAutoModeChange(SavingsAutoAccrualMode.DRAFT) },
            modifier = Modifier.weight(1f)
        )
        StrataSegmentedPill(
            label = stringResource(R.string.cap_savings_auto_mode_confirmed),
            selected = autoMode == SavingsAutoAccrualMode.CONFIRMED,
            onClick = { onAutoModeChange(SavingsAutoAccrualMode.CONFIRMED) },
            modifier = Modifier.weight(1f)
        )
    }
    Text(
        text = stringResource(R.string.cap_savings_payout_account),
        style = MaterialTheme.typography.labelSmall,
        color = colors.textMuted
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StrataSegmentedPill(
            label = stringResource(R.string.cap_savings_same_account),
            selected = payoutAccountId == null,
            onClick = { onPayoutAccountChange(null) }
        )
        otherActiveAccounts.forEach { acc ->
            StrataSegmentedPill(
                label = acc.name,
                selected = payoutAccountId == acc.id,
                onClick = { onPayoutAccountChange(acc.id) }
            )
        }
    }
}

@Composable
private fun SavingsForecastPreviewCard(
    forecast: app.strata.core.finance.SavingsForecast,
    currency: String,
    locale: AppLocale
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text =
                "${stringResource(R.string.cap_savings_preview_title)} · " +
                    CapitalLogic.formatRatePercentBadge(forecast.effectiveRate, locale),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentBrand
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AmountText(
                    text = MoneyFormatter.formatMinor(forecast.monthlyInterestMinor, currency, locale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.moneyIncome
                )
                AmountText(
                    text = MoneyFormatter.formatMinor(forecast.annualInterestMinor, currency, locale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    val colors = StrataTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) colors.textPrimary else colors.textMuted,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors =
            SwitchDefaults.colors(
                checkedThumbColor = colors.textOnAccent,
                checkedTrackColor = colors.accentBrand,
                uncheckedThumbColor = colors.textMuted,
                uncheckedTrackColor = colors.bgElevated
            )
        )
    }
}

@Composable
private fun DateFieldRow(label: String, value: String, onClick: () -> Unit) {
    val colors = StrataTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = colors.bgElevated,
        border = BorderStroke(1.dp, colors.borderStrong)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                Text(text = value, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            }
            Icon(
                imageVector = Icons.Rounded.CalendarToday,
                contentDescription = null,
                tint = colors.accentBrand,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun capitalErrorStringRes(error: CapitalFormError): Int = when (error) {
    CapitalFormError.NAME_REQUIRED -> R.string.cap_err_name_required
    CapitalFormError.INVALID_AMOUNT -> R.string.cap_err_invalid_amount
    CapitalFormError.INVALID_DAY -> R.string.cap_err_invalid_day
    CapitalFormError.INVALID_RATE -> R.string.cap_err_invalid_rate
    CapitalFormError.ACCOUNT_REQUIRED -> R.string.cap_err_account_required
    CapitalFormError.INVALID_LAST4 -> R.string.cap_err_last4
}
