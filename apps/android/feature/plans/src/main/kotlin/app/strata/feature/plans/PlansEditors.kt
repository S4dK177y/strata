package app.strata.feature.plans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.strata.core.data.DebtDraftInput
import app.strata.core.data.GoalDraftInput
import app.strata.core.data.RecurringPaymentDraftInput
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataDatePickerDialog
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.AccountSelection
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.GoalPortfolioItem
import app.strata.core.finance.GoalPriority
import app.strata.core.finance.GoalsEngine
import app.strata.core.finance.RecurringCadence
import app.strata.core.finance.SavingsEngine
import app.strata.core.model.AppLocale
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RecurringEditorSheet(
    editing: FinanceRecurringPayment?,
    accounts: List<FinanceAccount>,
    categories: List<FinanceCategory>,
    onDismiss: () -> Unit,
    onSave: (RecurringPaymentDraftInput) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeAccounts =
        remember(accounts) { AccountSelection.sortAccountsForSelector(accounts.filter { it.isActive }) }
    val expenseCats = remember(categories) { categories.filter { it.deletedAt == null && it.kind == "expense" } }

    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var amountInput by remember(editing) {
        mutableStateOf(editing?.let { PlansLogic.minorToInput(it.amountMinor) }.orEmpty())
    }
    var dayInput by remember(editing) { mutableStateOf((editing?.dayOfMonth ?: 1).toString()) }
    var cadence by remember(editing) { mutableStateOf(editing?.cadence ?: RecurringCadence.MONTHLY) }
    var accountId by remember(editing) { mutableStateOf(editing?.accountId) }
    var categoryId by remember(editing) { mutableStateOf(editing?.categoryId) }
    var keyword by remember(editing) { mutableStateOf(editing?.matchKeyword.orEmpty()) }
    var isActive by remember(editing) { mutableStateOf(editing?.isActive ?: true) }
    var error by remember { mutableStateOf<PlansFormError?>(null) }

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
                text = stringResource(if (editing == null) R.string.rec_add else R.string.rec_edit),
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
                label = stringResource(R.string.rec_field_name)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        error = null
                    },
                    label = stringResource(R.string.rec_field_amount),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1.3f)
                )
                StrataTextField(
                    value = dayInput,
                    onValueChange = {
                        dayInput = it.filter { ch -> ch.isDigit() }.take(2)
                        error = null
                    },
                    label = stringResource(R.string.rec_field_day),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = stringResource(R.string.rec_field_cadence),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecurringCadence.entries.forEach { c ->
                    StrataSegmentedPill(
                        label = stringResource(cadenceLabelRes(c)),
                        selected = cadence == c,
                        onClick = { cadence = c }
                    )
                }
            }
            Text(
                text = stringResource(R.string.rec_field_account),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StrataSegmentedPill(
                    label = stringResource(R.string.rec_none),
                    selected = accountId == null,
                    onClick = { accountId = null }
                )
                activeAccounts.forEach { acc ->
                    StrataSegmentedPill(
                        label = acc.name,
                        selected = accountId == acc.id,
                        onClick = { accountId = acc.id }
                    )
                }
            }
            if (expenseCats.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.rec_field_category),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StrataSegmentedPill(
                        label = stringResource(R.string.rec_none),
                        selected = categoryId == null,
                        onClick = { categoryId = null }
                    )
                    expenseCats.forEach { cat ->
                        StrataSegmentedPill(
                            label = cat.name,
                            selected = categoryId == cat.id,
                            onClick = { categoryId = cat.id }
                        )
                    }
                }
            }
            StrataTextField(
                value = keyword,
                onValueChange = { keyword = it },
                label = stringResource(R.string.rec_field_keyword)
            )
            PlansSwitchRow(
                label = stringResource(R.string.rec_field_active),
                checked = isActive,
                onCheckedChange = { isActive = it }
            )
            error?.let {
                Text(
                    text = stringResource(plansErrorStringRes(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyExpense
                )
            }
            StrataPrimaryButton(
                text = stringResource(R.string.plans_save),
                onClick = {
                    val err = PlansLogic.validateRecurringInput(name, amountInput, dayInput)
                    if (err != null) {
                        error = err
                        return@StrataPrimaryButton
                    }
                    onSave(
                        RecurringPaymentDraftInput(
                            name = name.trim(),
                            categoryId = categoryId,
                            accountId = accountId,
                            amountMinor = PlansLogic.parsePositiveMinor(amountInput) ?: return@StrataPrimaryButton,
                            dayOfMonth = dayInput.toIntOrNull()?.coerceIn(1, 31) ?: 1,
                            cadence = cadence,
                            matchKeyword = keyword.trim().takeIf { it.isNotBlank() },
                            isActive = isActive
                        )
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun GoalEditorSheet(
    editing: FinanceGoal?,
    accounts: List<FinanceAccount>,
    savingsRules: List<FinanceSavingsRule>,
    baseCurrency: String,
    locale: AppLocale,
    asOfDate: String,
    onDismiss: () -> Unit,
    onSave: (GoalDraftInput) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeAccounts =
        remember(accounts) { AccountSelection.sortAccountsForSelector(accounts.filter { it.isActive }) }
    val ruleMap = remember(savingsRules) { savingsRules.filter { it.deletedAt == null }.associateBy { it.accountId } }

    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var priority by remember(editing) { mutableStateOf(editing?.priority ?: GoalPriority.MEDIUM) }
    var targetInput by remember(editing) {
        mutableStateOf(editing?.let { PlansLogic.minorToInput(it.targetAmountMinor) }.orEmpty())
    }
    var initialInput by remember(editing) {
        mutableStateOf(editing?.initialAmountMinor?.takeIf { it > 0L }?.let { PlansLogic.minorToInput(it) } ?: "0")
    }
    var monthlyInput by remember(editing) {
        mutableStateOf(editing?.monthlyPlanMinor?.takeIf { it > 0L }?.let { PlansLogic.minorToInput(it) }.orEmpty())
    }
    var storageAccountId by remember(editing) { mutableStateOf(editing?.storageAccountId) }
    var error by remember { mutableStateOf<PlansFormError?>(null) }

    val parsedTarget = PlansLogic.parsePositiveMinor(targetInput) ?: 0L
    val parsedInitial = PlansLogic.parseNonNegativeMinor(initialInput) ?: 0L
    val parsedMonthly = PlansLogic.parseNonNegativeMinor(monthlyInput) ?: 0L
    val effRate = storageAccountId?.let { ruleMap[it] }?.let { SavingsEngine.getEffectiveRate(it, asOfDate) } ?: 0.0
    val previewMonths =
        if (parsedTarget > 0L) {
            GoalsEngine.computeNperMonths(effRate, parsedMonthly, parsedInitial, parsedTarget)
        } else {
            null
        }
    val previewYm =
        previewMonths?.let { m ->
            val ym = YearMonth.parse(asOfDate.take(7)).plusMonths(m.toLong())
            "${ym.year}-${ym.monthValue.toString().padStart(2, '0')}"
        }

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
                text = stringResource(if (editing == null) R.string.goal_add else R.string.goal_edit),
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
                label = stringResource(R.string.goal_field_name)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoalPriority.entries.forEach { p ->
                    StrataSegmentedPill(
                        label = stringResource(goalPriorityLabelRes(p)),
                        selected = priority == p,
                        onClick = { priority = p },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = targetInput,
                    onValueChange = {
                        targetInput = it
                        error = null
                    },
                    label = stringResource(R.string.goal_field_target),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                StrataTextField(
                    value = initialInput,
                    onValueChange = {
                        initialInput = it
                        error = null
                    },
                    label = stringResource(R.string.goal_field_initial),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            StrataTextField(
                value = monthlyInput,
                onValueChange = {
                    monthlyInput = it
                    error = null
                },
                label = stringResource(R.string.goal_field_monthly),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            Text(
                text = stringResource(R.string.goal_field_storage),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StrataSegmentedPill(
                    label = stringResource(R.string.rec_none),
                    selected = storageAccountId == null,
                    onClick = { storageAccountId = null }
                )
                activeAccounts.forEach { acc ->
                    StrataSegmentedPill(
                        label = acc.name,
                        selected = storageAccountId == acc.id,
                        onClick = { storageAccountId = acc.id }
                    )
                }
            }
            if (parsedTarget > 0L) {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    val text =
                        when {
                            previewMonths == 0 -> stringResource(R.string.goal_achieved)
                            previewMonths != null && previewYm != null -> {
                                val mStr = pluralStringResource(R.plurals.goal_months, previewMonths, previewMonths)
                                stringResource(
                                    R.string.goal_nper_preview,
                                    "$mStr · ${PlansLogic.formatYearMonth(previewYm, locale)}"
                                )
                            }
                            else -> stringResource(R.string.goal_nper_no_plan)
                        }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.goalEnvelope
                    )
                    if (parsedTarget > parsedInitial) {
                        Text(
                            text =
                            stringResource(
                                R.string.goal_remaining,
                                MoneyFormatter.formatMinor(parsedTarget - parsedInitial, baseCurrency, locale)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
            error?.let {
                Text(
                    text = stringResource(plansErrorStringRes(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyExpense
                )
            }
            StrataPrimaryButton(
                text = stringResource(R.string.plans_save),
                onClick = {
                    val err = PlansLogic.validateGoalInput(name, targetInput, initialInput, monthlyInput)
                    if (err != null) {
                        error = err
                        return@StrataPrimaryButton
                    }
                    onSave(
                        GoalDraftInput(
                            name = name.trim(),
                            priority = priority,
                            targetAmountMinor = parsedTarget,
                            initialAmountMinor = parsedInitial,
                            monthlyPlanMinor = parsedMonthly,
                            storageAccountId = storageAccountId,
                            isArchived = editing?.isArchived ?: false
                        )
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun GoalTransferSheet(
    goals: List<GoalPortfolioItem>,
    presetFromGoalId: String?,
    baseCurrency: String,
    locale: AppLocale,
    onDismiss: () -> Unit,
    onTransfer: (String, String, Long, String) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fromId by remember(goals, presetFromGoalId) {
        mutableStateOf(presetFromGoalId ?: goals.firstOrNull()?.goal?.id.orEmpty())
    }
    var toId by remember(goals, fromId) {
        mutableStateOf(goals.firstOrNull { it.goal.id != fromId }?.goal?.id.orEmpty())
    }
    var amountInput by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<PlansFormError?>(null) }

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
                text = stringResource(R.string.goal_transfer_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            if (goals.size < 2) {
                Text(
                    text = stringResource(R.string.goal_need_two),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            } else {
                Text(
                    text = stringResource(R.string.goal_field_from),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    goals.forEach { item ->
                        StrataSegmentedPill(
                            label =
                            "${item.goal.name} (${MoneyFormatter.formatMinor(
                                item.envelope.currentMinor,
                                baseCurrency,
                                locale
                            )})",
                            selected = fromId == item.goal.id,
                            onClick = { fromId = item.goal.id }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.goal_field_to),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    goals.filter { it.goal.id != fromId }.forEach { item ->
                        StrataSegmentedPill(
                            label = item.goal.name,
                            selected = toId == item.goal.id,
                            onClick = { toId = item.goal.id }
                        )
                    }
                }
                StrataTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        error = null
                    },
                    label = stringResource(R.string.goal_field_amount),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                StrataTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = stringResource(R.string.goal_field_comment)
                )
                error?.let {
                    Text(
                        text = stringResource(plansErrorStringRes(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.moneyExpense
                    )
                }
                StrataPrimaryButton(
                    text = stringResource(R.string.goal_transfer),
                    onClick = {
                        val err = PlansLogic.validateGoalTransferInput(fromId, toId, amountInput)
                        if (err != null) {
                            error = err
                            return@StrataPrimaryButton
                        }
                        val minor = PlansLogic.parsePositiveMinor(amountInput) ?: return@StrataPrimaryButton
                        onTransfer(fromId, toId, minor, comment.trim())
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DebtEditorSheet(
    editing: FinanceDebt?,
    accounts: List<FinanceAccount>,
    asOfDate: String,
    onDismiss: () -> Unit,
    onSave: (DebtDraftInput, String?) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeAccounts =
        remember(accounts) { AccountSelection.sortAccountsForSelector(accounts.filter { it.isActive }) }

    var direction by remember(editing) { mutableStateOf(editing?.direction ?: DebtDirection.LENT) }
    var counterparty by remember(editing) { mutableStateOf(editing?.counterparty.orEmpty()) }
    var amountInput by remember(editing) {
        mutableStateOf(editing?.let { PlansLogic.minorToInput(it.amountMinor) }.orEmpty())
    }
    var manualRepaidInput by remember(editing) {
        mutableStateOf(editing?.manualRepaidMinor?.takeIf { it > 0L }?.let { PlansLogic.minorToInput(it) } ?: "0")
    }
    var openedAt by remember(editing) { mutableStateOf(editing?.openedAt ?: asOfDate) }
    var dueDate by remember(editing) { mutableStateOf(editing?.dueDate.orEmpty()) }
    var comment by remember(editing) { mutableStateOf(editing?.comment.orEmpty()) }
    var createLinkedTx by remember(editing) { mutableStateOf(false) }
    var linkedAccountId by remember(activeAccounts) {
        mutableStateOf(AccountSelection.pickDefaultAccount(activeAccounts)?.id)
    }
    var showOpenedPicker by remember { mutableStateOf(false) }
    var showDuePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<PlansFormError?>(null) }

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
                text = stringResource(if (editing == null) R.string.debt_add else R.string.debt_edit),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.debt_filter_lent),
                    selected = direction == DebtDirection.LENT,
                    onClick = { direction = DebtDirection.LENT },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.debt_filter_borrowed),
                    selected = direction == DebtDirection.BORROWED,
                    onClick = { direction = DebtDirection.BORROWED },
                    modifier = Modifier.weight(1f)
                )
            }
            StrataTextField(
                value = counterparty,
                onValueChange = {
                    counterparty = it
                    error = null
                },
                label = stringResource(R.string.debt_field_counterparty)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        error = null
                    },
                    label = stringResource(R.string.debt_field_amount),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                if (editing != null) {
                    StrataTextField(
                        value = manualRepaidInput,
                        onValueChange = {
                            manualRepaidInput = it
                            error = null
                        },
                        label = stringResource(R.string.debt_field_manual_repaid),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            PlansDateRow(
                label = stringResource(R.string.debt_field_opened),
                value = openedAt,
                onClick = { showOpenedPicker = true }
            )
            PlansDateRow(
                label = stringResource(R.string.debt_field_due),
                value = dueDate.ifBlank { "—" },
                onClick = { showDuePicker = true }
            )
            StrataTextField(
                value = comment,
                onValueChange = { comment = it },
                label = stringResource(R.string.debt_field_comment)
            )
            if (editing == null && activeAccounts.isNotEmpty()) {
                PlansSwitchRow(
                    label = stringResource(R.string.debt_field_create_tx),
                    checked = createLinkedTx,
                    onCheckedChange = { createLinkedTx = it }
                )
                if (createLinkedTx) {
                    Text(
                        text = stringResource(R.string.debt_field_account),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeAccounts.forEach { acc ->
                            StrataSegmentedPill(
                                label = acc.name,
                                selected = linkedAccountId == acc.id,
                                onClick = { linkedAccountId = acc.id }
                            )
                        }
                    }
                }
            }
            error?.let {
                Text(
                    text = stringResource(plansErrorStringRes(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.moneyExpense
                )
            }
            StrataPrimaryButton(
                text = stringResource(R.string.plans_save),
                onClick = {
                    val err =
                        PlansLogic.validateDebtInput(
                            counterparty = counterparty,
                            amountRaw = amountInput,
                            manualRepaidRaw = if (editing != null) manualRepaidInput else ""
                        )
                    if (err != null) {
                        error = err
                        return@StrataPrimaryButton
                    }
                    onSave(
                        DebtDraftInput(
                            direction = direction,
                            counterparty = counterparty.trim(),
                            amountMinor = PlansLogic.parsePositiveMinor(amountInput) ?: return@StrataPrimaryButton,
                            manualRepaidMinor =
                            if (editing != null) {
                                PlansLogic.parseNonNegativeMinor(manualRepaidInput) ?: 0L
                            } else {
                                0L
                            },
                            openedAt = openedAt,
                            dueDate = dueDate.takeIf { it.isNotBlank() },
                            comment = comment.trim()
                        ),
                        if (editing == null && createLinkedTx) linkedAccountId else null
                    )
                }
            )
        }
    }

    if (showOpenedPicker) {
        StrataDatePickerDialog(
            initialDate = runCatching { LocalDate.parse(openedAt) }.getOrNull(),
            confirmLabel = stringResource(R.string.plans_confirm),
            dismissLabel = stringResource(R.string.plans_cancel),
            onSelect = { openedAt = it.toString() },
            onDismiss = { showOpenedPicker = false }
        )
    }
    if (showDuePicker) {
        StrataDatePickerDialog(
            initialDate = dueDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            confirmLabel = stringResource(R.string.plans_confirm),
            dismissLabel = stringResource(R.string.plans_cancel),
            clearLabel = stringResource(R.string.plans_clear),
            onClear = { dueDate = "" },
            onSelect = { dueDate = it.toString() },
            onDismiss = { showDuePicker = false }
        )
    }
}

@Composable
private fun PlansSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = StrataTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(
            checked = checked,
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
private fun PlansDateRow(label: String, value: String, onClick: () -> Unit) {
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

private fun plansErrorStringRes(error: PlansFormError): Int = when (error) {
    PlansFormError.NAME_REQUIRED -> R.string.plans_err_name
    PlansFormError.COUNTERPARTY_REQUIRED -> R.string.plans_err_counterparty
    PlansFormError.INVALID_AMOUNT -> R.string.plans_err_amount
    PlansFormError.INVALID_DAY -> R.string.plans_err_day
    PlansFormError.SAME_GOAL -> R.string.plans_err_same_goal
    PlansFormError.MANUAL_EXCEEDS_AMOUNT -> R.string.plans_err_manual_exceeds
}
