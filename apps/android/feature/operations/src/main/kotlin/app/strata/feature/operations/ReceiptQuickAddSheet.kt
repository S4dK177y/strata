package app.strata.feature.operations

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.strata.core.data.TransactionDraftInput
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataHapticType
import app.strata.core.designsystem.StrataHaptics
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.designsystem.rememberStrataHaptics
import app.strata.core.finance.AccountSelection
import app.strata.core.finance.AmountCalculator
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class QuickAddDialogKind {
    ACCOUNT_FROM,
    ACCOUNT_TO,
    GOAL,
    DEBT,
    DATE,
    TIME,
    DEBT_DUE_DATE,
    DELETE_CONFIRM
}

private data class QuickAddFormState(
    val txType: TransactionType,
    val showExtendedTypes: Boolean,
    val showCalc: Boolean,
    val amountInput: String,
    val accountFromId: String?,
    val accountToId: String?,
    val categoryId: String?,
    val goalId: String?,
    val debtId: String?,
    val recurringPaymentId: String?,
    val addToDebts: Boolean,
    val debtCounterparty: String,
    val debtDueDate: LocalDate?,
    val selectedDate: LocalDate,
    val selectedTime: LocalTime,
    val comment: String,
    val isDraft: Boolean,
    val validationError: QuickAddValidationError?,
    val splitEnabled: Boolean = false,
    val splitRows: List<SplitDraftRow> = emptyList(),
    val hadExistingSplits: Boolean = false,
    val splitError: Boolean = false
)

private fun TransactionType.isDebtType(): Boolean = this == TransactionType.DEBT_GIVEN ||
    this == TransactionType.DEBT_RECEIVED_BACK ||
    this == TransactionType.DEBT_BORROWED ||
    this == TransactionType.DEBT_PAID_BACK

private fun TransactionType.expectedDebtDirection(): DebtDirection? = when (this) {
    TransactionType.DEBT_GIVEN, TransactionType.DEBT_RECEIVED_BACK -> DebtDirection.LENT
    TransactionType.DEBT_BORROWED, TransactionType.DEBT_PAID_BACK -> DebtDirection.BORROWED
    else -> null
}

private fun initialFormState(
    editingTx: FinanceTransaction?,
    preset: QuickAddPreset?,
    selectableAccounts: List<FinanceAccount>
): QuickAddFormState {
    val defaultAccountId = AccountSelection.pickDefaultAccount(selectableAccounts)?.id
    val initialType =
        when {
            editingTx != null -> editingTx.type
            preset?.typeWireName != null -> TransactionType.fromWireName(preset.typeWireName)
            else -> TransactionType.EXPENSE
        }
    val initialFrom =
        when {
            editingTx != null -> editingTx.accountFromId
            preset?.accountFromId != null -> preset.accountFromId
            else -> defaultAccountId
        }
    val initialTo =
        when {
            editingTx != null -> editingTx.accountToId
            preset?.accountToId != null -> preset.accountToId
            initialType == TransactionType.TRANSFER -> selectableAccounts.firstOrNull { it.id != initialFrom }?.id
            else -> null
        }
    val initialDt =
        editingTx?.occurredAt?.let { raw ->
            runCatching { Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDateTime() }.getOrNull()
        } ?: LocalDateTime.now()
    val initialAmountInput =
        when {
            editingTx != null -> QuickAddFormLogic.minorToEditableInput(editingTx.amountMinor)
            preset?.amountMinor != null && preset.amountMinor!! > 0L ->
                QuickAddFormLogic.minorToEditableInput(preset.amountMinor!!)
            else -> ""
        }
    return QuickAddFormState(
        txType = initialType,
        showExtendedTypes = !transactionTypeMeta(initialType).isPrimary,
        showCalc = false,
        amountInput = initialAmountInput,
        accountFromId = initialFrom,
        accountToId = initialTo,
        categoryId = editingTx?.categoryId ?: preset?.categoryId,
        goalId = editingTx?.goalId ?: preset?.goalId,
        debtId = editingTx?.debtId ?: preset?.debtId,
        recurringPaymentId = editingTx?.recurringPaymentId ?: preset?.recurringPaymentId,
        addToDebts = editingTx == null && preset?.debtId == null && preset?.comment == null,
        debtCounterparty = "",
        debtDueDate = null,
        selectedDate = initialDt.toLocalDate(),
        selectedTime = initialDt.toLocalTime(),
        comment = editingTx?.comment ?: preset?.comment.orEmpty(),
        isDraft =
        editingTx?.status == TransactionStatus.DRAFT ||
            (editingTx == null && (preset?.isDraft == true || selectableAccounts.isEmpty())),
        validationError = null,
        splitEnabled = editingTx?.splits?.count { it.deletedAt == null }?.let { it >= 2 } ?: false,
        splitRows =
        editingTx?.splits
            ?.filter { it.deletedAt == null }
            ?.takeIf { it.size >= 2 }
            ?.map { sp ->
                SplitDraftRow(
                    categoryId = sp.categoryId,
                    amountInput = QuickAddFormLogic.minorToEditableInput(sp.amountMinor),
                    comment = sp.comment
                )
            }
            .orEmpty(),
        hadExistingSplits = (editingTx?.splits?.count { it.deletedAt == null } ?: 0) >= 2
    )
}

@Composable
private fun ReceiptCategoryOrSplitSection(
    form: QuickAddFormState,
    categories: List<FinanceCategory>,
    categoryIcons: Map<String, String?>,
    activeCurrency: String,
    locale: AppLocale,
    onFormChange: (QuickAddFormState) -> Unit
) {
    val colors = StrataTheme.colors
    if (form.splitEnabled) {
        ReceiptSplitEditorSection(
            rows = form.splitRows,
            categories = categories,
            totalMinor = AmountCalculator.evaluateAmountExpression(form.amountInput),
            currency = activeCurrency,
            locale = locale,
            onRowsChange = { nextRows -> onFormChange(form.copy(splitRows = nextRows, splitError = false)) },
            onDisableSplit = { onFormChange(form.copy(splitEnabled = false, splitError = false)) }
        )
        if (form.splitError) {
            Text(
                text = stringResource(R.string.ops_split_validation_error),
                style = MaterialTheme.typography.labelSmall,
                color = colors.moneyExpense,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
            )
        }
    } else {
        ReceiptCategoriesSection(
            categories = categories,
            categoryIcons = categoryIcons,
            selectedId = form.categoryId,
            onSelect = { onFormChange(form.copy(categoryId = it)) }
        )
        ReceiptSplitToggleChip(
            onClick = {
                val seeded = seedSplitRows(form.splitRows, form.amountInput, form.categoryId)
                onFormChange(form.copy(splitEnabled = true, splitRows = seeded, splitError = false))
            },
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
        )
    }
}

private fun applyTypeChange(
    current: QuickAddFormState,
    next: TransactionType,
    selectableAccounts: List<FinanceAccount>,
    categories: List<FinanceCategory>,
    debts: List<FinanceDebt>
): QuickAddFormState {
    val nextMeta = transactionTypeMeta(next)
    val nextTo =
        if (nextMeta.accountDirection == AccountDirection.TRANSFER) {
            current.accountToId?.takeIf { it != current.accountFromId }
                ?: selectableAccounts.firstOrNull { it.id != current.accountFromId }?.id
        } else {
            null
        }
    val nextCategory =
        when (nextMeta.categoryFilter) {
            CategoryFilterMode.NONE -> null
            else -> {
                val allowed = QuickAddFormLogic.filterCategoriesForType(categories, next).map { it.id }.toSet()
                current.categoryId?.takeIf { it in allowed }
            }
        }
    val expectedDir = next.expectedDebtDirection()
    val nextDebt =
        if (expectedDir == null) {
            null
        } else {
            current.debtId?.takeIf { id -> debts.firstOrNull { it.id == id }?.direction == expectedDir }
        }
    val nextSplitEnabled = current.splitEnabled && nextMeta.categoryFilter != CategoryFilterMode.NONE
    val allowedCatIds =
        if (nextMeta.categoryFilter == CategoryFilterMode.NONE) {
            emptySet()
        } else {
            QuickAddFormLogic.filterCategoriesForType(categories, next).map { it.id }.toSet()
        }
    return current.copy(
        txType = next,
        showExtendedTypes = current.showExtendedTypes || !nextMeta.isPrimary,
        accountToId = nextTo,
        categoryId = nextCategory,
        debtId = nextDebt,
        validationError = null,
        splitEnabled = nextSplitEnabled,
        splitRows =
        if (nextSplitEnabled) {
            current.splitRows.map { row ->
                row.copy(categoryId = row.categoryId?.takeIf { it in allowedCatIds })
            }
        } else {
            current.splitRows
        },
        splitError = false
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptQuickAddSheet(
    accounts: List<FinanceAccount>,
    accountBalances: Map<String, Long>,
    accountCurrencies: Map<String, String>,
    categories: List<FinanceCategory>,
    categoryIcons: Map<String, String?>,
    goals: List<FinanceGoal>,
    debts: List<FinanceDebt>,
    baseCurrency: String,
    locale: AppLocale,
    editingTx: FinanceTransaction? = null,
    preset: QuickAddPreset? = null,
    onDismiss: () -> Unit,
    onSubmit: (editingId: String?, input: TransactionDraftInput) -> Unit,
    onDelete: (FinanceTransaction) -> Unit,
    onRequestCreateAccount: () -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = editingTx != null
    val selectableAccounts =
        remember(accounts) { AccountSelection.sortAccountsForSelector(accounts.filter { it.isActive }) }
    val activeGoals = remember(goals) { goals.filter { it.deletedAt == null && !it.isArchived } }

    var form by remember(editingTx, preset) {
        mutableStateOf(initialFormState(editingTx, preset, selectableAccounts))
    }
    var swapRotationTarget by remember { mutableFloatStateOf(0f) }
    var activeDialog by remember { mutableStateOf<QuickAddDialogKind?>(null) }
    val haptics = rememberStrataHaptics()

    val meta = transactionTypeMeta(form.txType)
    val activeCurrency = form.accountFromId?.let { accountCurrencies[it] } ?: baseCurrency
    val filteredCategories =
        remember(categories, form.txType) { QuickAddFormLogic.filterCategoriesForType(categories, form.txType) }
    val filteredDebts =
        remember(debts, form.txType, editingTx?.debtId) {
            QuickAddFormLogic.filterDebtsForType(debts, form.txType, editingTx?.debtId)
        }
    val canAutoCreateDebt =
        !isEditing &&
            (form.txType == TransactionType.DEBT_GIVEN || form.txType == TransactionType.DEBT_BORROWED) &&
            form.debtId.isNullOrBlank()

    fun submitWithStatus(statusOverride: TransactionStatus? = null) {
        val targetStatus = statusOverride ?: if (form.isDraft) TransactionStatus.DRAFT else TransactionStatus.CONFIRMED
        val validation =
            QuickAddFormLogic.validate(
                QuickAddValidationInput(
                    amountInput = form.amountInput,
                    type = form.txType,
                    isDraft = targetStatus == TransactionStatus.DRAFT,
                    isEditing = isEditing,
                    accountFromId = form.accountFromId,
                    accountToId = form.accountToId,
                    debtId = form.debtId,
                    addToDebts = form.addToDebts,
                    debtCounterparty = form.debtCounterparty,
                    comment = form.comment
                )
            )
        when (validation) {
            is QuickAddValidationResult.Invalid -> {
                haptics.perform(StrataHapticType.REJECT)
                form = form.copy(validationError = validation.error)
            }
            is QuickAddValidationResult.Valid -> {
                val occurredIso =
                    LocalDateTime.of(form.selectedDate, form.selectedTime)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toString()
                val shouldCreateDebt = canAutoCreateDebt && form.addToDebts
                val counterparty =
                    if (shouldCreateDebt) form.debtCounterparty.trim().ifBlank { form.comment.trim() } else null
                val isSplitActive = meta.categoryFilter != CategoryFilterMode.NONE && form.splitEnabled
                val splitsForSubmit =
                    when {
                        isSplitActive -> {
                            val summary = computeSplitRowsSummary(form.splitRows, validation.amountMinor)
                            if (!summary.matched) {
                                haptics.perform(StrataHapticType.REJECT)
                                form = form.copy(splitError = true)
                                return
                            }
                            summary.toDraftInputs(form.splitRows)
                        }
                        isEditing && form.hadExistingSplits -> emptyList()
                        else -> null
                    }
                haptics.perform(StrataHapticType.CONFIRM)
                onSubmit(
                    editingTx?.id,
                    TransactionDraftInput(
                        occurredAt = occurredIso,
                        type = form.txType,
                        amountMinor = validation.amountMinor,
                        categoryId =
                        if (meta.categoryFilter != CategoryFilterMode.NONE && !isSplitActive) {
                            form.categoryId
                        } else {
                            null
                        },
                        accountFromId = form.accountFromId,
                        accountToId = if (form.txType == TransactionType.TRANSFER) form.accountToId else null,
                        goalId = form.goalId,
                        debtId = if (form.txType.isDebtType()) form.debtId else null,
                        recurringPaymentId = form.recurringPaymentId,
                        comment = form.comment.trim(),
                        status = targetStatus,
                        createDebtCounterparty = counterparty,
                        createDebtDueDate = if (shouldCreateDebt) form.debtDueDate?.toString() else null,
                        splits = splitsForSubmit
                    )
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
        dragHandle = null
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            ReceiptHeroSection(
                form = form,
                isEditing = isEditing,
                activeCurrency = activeCurrency,
                locale = locale,
                onTypeSelect = { next ->
                    form = applyTypeChangeWithHaptic(haptics, form, next, selectableAccounts, categories, debts)
                },
                onToggleExtended = { form = form.copy(showExtendedTypes = !form.showExtendedTypes) },
                onAmountChange = { raw ->
                    val clean = QuickAddFormLogic.sanitizeAmountInput(raw)
                    val cleared =
                        if (form.validationError == QuickAddValidationError.INVALID_AMOUNT &&
                            AmountCalculator.evaluateAmountExpression(clean) != null
                        ) {
                            null
                        } else {
                            form.validationError
                        }
                    form =
                        form.copy(
                            amountInput = clean,
                            showCalc = form.showCalc || QuickAddFormLogic.hasMathOperator(clean),
                            validationError = cleared
                        )
                },
                onToggleCalc = { form = form.copy(showCalc = !form.showCalc) },
                onAppendOperator = { op ->
                    haptics.perform(StrataHapticType.KEYPAD_TAP)
                    form = form.copy(amountInput = QuickAddFormLogic.appendOperator(form.amountInput, op))
                },
                onEvaluate = { form = evaluateAmountWithHaptic(haptics, form) },
                onDeleteClick = { activeDialog = QuickAddDialogKind.DELETE_CONFIRM }
            )

            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        ReceiptAccountSection(
                            form = form,
                            accounts = selectableAccounts,
                            swapRotationTarget = swapRotationTarget,
                            onPickFrom = { activeDialog = QuickAddDialogKind.ACCOUNT_FROM },
                            onPickTo = { activeDialog = QuickAddDialogKind.ACCOUNT_TO },
                            onSwap = {
                                haptics.perform(StrataHapticType.SWAP)
                                form =
                                    form.copy(
                                        accountFromId = form.accountToId,
                                        accountToId = form.accountFromId,
                                        validationError = null
                                    )
                                swapRotationTarget += 180f
                            },
                            onRequestCreateAccount = onRequestCreateAccount
                        )
                        if (meta.categoryFilter != CategoryFilterMode.NONE) {
                            HorizontalDivider(color = colors.borderSubtle)
                            ReceiptCategoryOrSplitSection(
                                form = form,
                                categories = filteredCategories,
                                categoryIcons = categoryIcons,
                                activeCurrency = activeCurrency,
                                locale = locale,
                                onFormChange = { form = it }
                            )
                        }
                        HorizontalDivider(color = colors.borderSubtle)
                        ReceiptDateAndCommentSection(
                            form = form,
                            onDateSelect = { form = form.copy(selectedDate = it) },
                            onOpenDatePicker = { activeDialog = QuickAddDialogKind.DATE },
                            onOpenTimePicker = { activeDialog = QuickAddDialogKind.TIME },
                            onCommentChange = { if (it.length <= 1000) form = form.copy(comment = it) }
                        )
                        ReceiptExtrasSection(
                            form = form,
                            activeGoals = activeGoals,
                            filteredDebts = filteredDebts,
                            canAutoCreateDebt = canAutoCreateDebt,
                            onOpenGoalPicker = { activeDialog = QuickAddDialogKind.GOAL },
                            onOpenDebtPicker = { activeDialog = QuickAddDialogKind.DEBT },
                            onToggleAddToDebts = { form = form.copy(addToDebts = it) },
                            onCounterpartyChange = { form = form.copy(debtCounterparty = it) },
                            onOpenDebtDuePicker = { activeDialog = QuickAddDialogKind.DEBT_DUE_DATE },
                            onClearDebtDue = { form = form.copy(debtDueDate = null) },
                            onToggleDraft = { form = form.copy(isDraft = it) }
                        )
                    }
                }

                ReceiptFooterButtons(
                    isEditing = isEditing,
                    editingWasDraft = editingTx?.status == TransactionStatus.DRAFT,
                    isDraft = form.isDraft,
                    onSubmitDefault = { submitWithStatus() },
                    onSubmitConfirm = { submitWithStatus(TransactionStatus.CONFIRMED) },
                    onSubmitDraft = { submitWithStatus(TransactionStatus.DRAFT) }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    ReceiptDialogHost(
        activeDialog = activeDialog,
        form = form,
        accounts = selectableAccounts,
        accountBalances = accountBalances,
        accountCurrencies = accountCurrencies,
        goals = activeGoals,
        debts = filteredDebts,
        baseCurrency = baseCurrency,
        locale = locale,
        editingTx = editingTx,
        onDismiss = { activeDialog = null },
        onSelectFrom = {
            form = form.copy(accountFromId = it, validationError = null)
            activeDialog = null
        },
        onSelectTo = {
            form = form.copy(accountToId = it, validationError = null)
            activeDialog = null
        },
        onSelectGoal = {
            form = form.copy(goalId = it)
            activeDialog = null
        },
        onSelectDebt = {
            form = form.copy(debtId = it)
            activeDialog = null
        },
        onSelectDate = { form = form.copy(selectedDate = it) },
        onSelectTime = { form = form.copy(selectedTime = it) },
        onSelectDebtDue = { form = form.copy(debtDueDate = it) },
        onConfirmDelete = {
            activeDialog = null
            editingTx?.let(onDelete)
        }
    )
}

private fun applyTypeChangeWithHaptic(
    haptics: StrataHaptics,
    form: QuickAddFormState,
    next: TransactionType,
    accounts: List<FinanceAccount>,
    categories: List<FinanceCategory>,
    debts: List<FinanceDebt>
): QuickAddFormState {
    if (next != form.txType) haptics.perform(StrataHapticType.TAB_SWITCH)
    return applyTypeChange(form, next, accounts, categories, debts)
}

private fun evaluateAmountWithHaptic(haptics: StrataHaptics, form: QuickAddFormState): QuickAddFormState {
    val evaluated = AmountCalculator.evaluateAmountExpression(form.amountInput)
    return if (evaluated != null) {
        haptics.perform(StrataHapticType.CONFIRM)
        form.copy(
            amountInput = QuickAddFormLogic.minorToEditableInput(evaluated),
            validationError = null
        )
    } else {
        haptics.perform(StrataHapticType.REJECT)
        form.copy(validationError = QuickAddValidationError.INVALID_AMOUNT)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceiptHeroSection(
    form: QuickAddFormState,
    isEditing: Boolean,
    activeCurrency: String,
    locale: AppLocale,
    onTypeSelect: (TransactionType) -> Unit,
    onToggleExtended: () -> Unit,
    onAmountChange: (String) -> Unit,
    onToggleCalc: () -> Unit,
    onAppendOperator: (String) -> Unit,
    onEvaluate: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colors = StrataTheme.colors
    val meta = transactionTypeMeta(form.txType)
    val typeColor = colorForTransactionType(form.txType, colors)
    val parsedMinor = remember(form.amountInput) { AmountCalculator.evaluateAmountExpression(form.amountInput) }
    val hasMathOp = remember(form.amountInput) { QuickAddFormLogic.hasMathOperator(form.amountInput) }

    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(colors = listOf(typeColor.copy(alpha = 0.14f), Color.Transparent)))
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier =
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 40.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.borderStrong)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(if (isEditing) R.string.qa_title_edit else R.string.qa_title_new),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            if (isEditing) {
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.ops_delete_confirm),
                        tint = colors.moneyExpense
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (t in PRIMARY_TYPES) {
                StrataSegmentedPill(
                    label = stringResource(transactionTypeMeta(t).labelRes),
                    selected = form.txType == t,
                    onClick = { onTypeSelect(t) },
                    modifier = Modifier.weight(1f)
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (form.showExtendedTypes) colors.bgElevated else colors.bgSurface,
                border = BorderStroke(1.dp, if (form.showExtendedTypes) typeColor else colors.borderSubtle),
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggleExtended)
            ) {
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(R.string.qa_more_types),
                        tint = if (form.showExtendedTypes) typeColor else colors.textSecondary,
                        modifier = Modifier.size(18.dp).rotate(if (form.showExtendedTypes) 180f else 0f)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = form.showExtendedTypes,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (t in EXTENDED_TYPES) {
                    val selected = form.txType == t
                    val chipColor = colorForTransactionType(t, colors)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) chipColor.copy(alpha = 0.16f) else colors.bgElevated,
                        border = BorderStroke(1.dp, if (selected) chipColor else colors.borderSubtle),
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onTypeSelect(t) }
                    ) {
                        Text(
                            text = stringResource(transactionTypeMeta(t).labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) chipColor else colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (form.txType == TransactionType.TRANSFER) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = typeColor,
                        modifier = Modifier.size(28.dp).padding(end = 4.dp)
                    )
                } else if (meta.sign.isNotEmpty()) {
                    Text(
                        text = meta.sign,
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = typeColor,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                val amountTextStyle =
                    MaterialTheme.typography.displaySmall.copy(
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (form.amountInput.isNotBlank()) typeColor else colors.textPrimary,
                        textAlign = TextAlign.Center,
                        fontFeatureSettings = "tnum"
                    )
                val textMeasurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val measuredWidthDp =
                    remember(form.amountInput, amountTextStyle, density) {
                        val widthPx =
                            textMeasurer.measure(
                                text = form.amountInput.ifEmpty { "0" },
                                style = amountTextStyle,
                                maxLines = 1
                            ).size.width
                        with(density) { (widthPx.toDp() + 20.dp).coerceIn(52.dp, 260.dp) }
                    }
                BasicTextField(
                    value = form.amountInput,
                    onValueChange = onAmountChange,
                    singleLine = true,
                    textStyle = amountTextStyle,
                    cursorBrush = SolidColor(colors.accentBrand),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (form.amountInput.isEmpty()) {
                                Text(
                                    text = "0",
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = colors.textMuted.copy(alpha = 0.55f)
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.width(measuredWidthDp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = activeCurrency,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMuted
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (form.showCalc) colors.bgElevated else colors.bgSurface,
                border = BorderStroke(1.dp, if (form.showCalc) colors.accentBrand else colors.borderSubtle),
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onToggleCalc)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = null,
                        tint = if (form.showCalc) colors.accentBrand else colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    if (parsedMinor != null && hasMathOp) {
                        Text(text = "=", style = MaterialTheme.typography.labelMedium, color = typeColor)
                        AmountText(
                            text = MoneyFormatter.formatMinor(parsedMinor, activeCurrency, locale),
                            color = typeColor,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.qa_calc_toggle),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = form.showCalc,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                CalculatorOperatorBar(onAppendOperator = onAppendOperator, onEvaluate = onEvaluate)
            }

            form.validationError?.let { err ->
                val errRes =
                    when (err) {
                        QuickAddValidationError.INVALID_AMOUNT -> R.string.qa_err_amount
                        QuickAddValidationError.ACCOUNT_REQUIRED -> R.string.qa_err_account
                        QuickAddValidationError.TRANSFER_ACCOUNTS_REQUIRED -> R.string.qa_err_transfer_accounts
                        QuickAddValidationError.SAME_TRANSFER_ACCOUNTS -> R.string.qa_err_same_transfer
                        QuickAddValidationError.DEBT_COUNTERPARTY_REQUIRED -> R.string.qa_err_counterparty
                    }
                Text(
                    text = stringResource(errRes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.moneyExpense,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CalculatorOperatorBar(onAppendOperator: (String) -> Unit, onEvaluate: () -> Unit) {
    val colors = StrataTheme.colors
    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (op in QuickAddFormLogic.CALC_OPERATORS) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.bgElevated,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier =
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                    .clickable { onAppendOperator(op) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = QuickAddFormLogic.operatorDisplayLabel(op),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.accentBrand.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, colors.accentBrand),
            modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onEvaluate)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "=",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.accentBrand
                )
            }
        }
    }
}

@Composable
private fun ReceiptAccountSection(
    form: QuickAddFormState,
    accounts: List<FinanceAccount>,
    swapRotationTarget: Float,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onSwap: () -> Unit,
    onRequestCreateAccount: () -> Unit
) {
    val colors = StrataTheme.colors
    val swapRotation by animateFloatAsState(
        targetValue = swapRotationTarget,
        animationSpec = tween(durationMillis = 280),
        label = "swap_rotation"
    )
    if (accounts.isEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.qa_no_accounts_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRequestCreateAccount) {
                Text(
                    text = stringResource(R.string.qa_create_account),
                    color = colors.accentBrand,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    } else if (form.txType == TransactionType.TRANSFER) {
        val fromAcc = accounts.firstOrNull { it.id == form.accountFromId }
        val toAcc = accounts.firstOrNull { it.id == form.accountToId }
        ReceiptSelectorRow(
            icon = Icons.Rounded.AccountBalanceWallet,
            label = stringResource(R.string.qa_account_from),
            value = fromAcc?.name ?: stringResource(R.string.qa_select_account),
            isDefaultAccount = fromAcc?.isDefault == true,
            onClick = onPickFrom
        )
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            HorizontalDivider(color = colors.borderSubtle)
            Surface(
                shape = CircleShape,
                color = colors.bgSurface,
                border = BorderStroke(1.dp, colors.borderStrong),
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onSwap)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = stringResource(R.string.qa_swap_accounts),
                        tint = colors.accentBrand,
                        modifier = Modifier.size(18.dp).rotate(swapRotation)
                    )
                }
            }
        }
        ReceiptSelectorRow(
            icon = Icons.Rounded.AccountBalanceWallet,
            label = stringResource(R.string.qa_account_to),
            value = toAcc?.name ?: stringResource(R.string.qa_select_account),
            isDefaultAccount = toAcc?.isDefault == true,
            onClick = onPickTo
        )
    } else {
        val acc = accounts.firstOrNull { it.id == form.accountFromId }
        val dir = transactionTypeMeta(form.txType).accountDirection
        ReceiptSelectorRow(
            icon = Icons.Rounded.AccountBalanceWallet,
            label = stringResource(
                if (dir == AccountDirection.IN) R.string.qa_account_target else R.string.qa_account_from
            ),
            value = acc?.name ?: stringResource(R.string.qa_select_account),
            isDefaultAccount = acc?.isDefault == true,
            onClick = onPickFrom
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceiptCategoriesSection(
    categories: List<FinanceCategory>,
    categoryIcons: Map<String, String?>,
    selectedId: String?,
    onSelect: (String?) -> Unit
) {
    val colors = StrataTheme.colors
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Tag, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
            Text(
                text = stringResource(R.string.qa_category),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val noneSel = selectedId.isNullOrBlank()
            val noneBg = if (noneSel) colors.accentBrand.copy(alpha = 0.16f) else colors.bgSurface
            val noneBorder = if (noneSel) colors.accentBrand else colors.borderSubtle
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = noneBg,
                border = BorderStroke(1.dp, noneBorder),
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onSelect(null) }
            ) {
                Text(
                    text = stringResource(R.string.ops_no_category),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (noneSel) colors.accentBrand else colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            for (cat in categories) {
                val selected = cat.id == selectedId
                val bg = if (selected) colors.accentBrand.copy(alpha = 0.16f) else colors.bgSurface
                val border = if (selected) colors.accentBrand else colors.borderSubtle
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = bg,
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onSelect(cat.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = iconForCategory(categoryIcons[cat.id], cat.name),
                            contentDescription = null,
                            tint = if (selected) colors.accentBrand else colors.textMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = cat.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.accentBrand else colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptDateAndCommentSection(
    form: QuickAddFormState,
    onDateSelect: (LocalDate) -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit,
    onCommentChange: (String) -> Unit
) {
    val colors = StrataTheme.colors
    val today = LocalDate.now()
    val yesterday = today.minusDays(1)
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CalendarToday,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.qa_date),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuickDayChip(stringResource(R.string.ops_today), form.selectedDate == today) { onDateSelect(today) }
                QuickDayChip(stringResource(R.string.ops_yesterday), form.selectedDate == yesterday) {
                    onDateSelect(yesterday)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.bgSurface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpenDatePicker)
            ) {
                Text(
                    text = form.selectedDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.bgSurface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpenTimePicker)
            ) {
                Text(
                    text = form.selectedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
        }
    }
    HorizontalDivider(color = colors.borderSubtle)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
        BasicTextField(
            value = form.comment,
            onValueChange = onCommentChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accentBrand),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    if (form.comment.isEmpty()) {
                        val hintRes =
                            if (form.txType.isDebtType()) {
                                R.string.qa_comment_debt_placeholder
                            } else {
                                R.string.qa_comment_placeholder
                            }
                        Text(
                            text = stringResource(hintRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                    inner()
                }
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ReceiptExtrasSection(
    form: QuickAddFormState,
    activeGoals: List<FinanceGoal>,
    filteredDebts: List<FinanceDebt>,
    canAutoCreateDebt: Boolean,
    onOpenGoalPicker: () -> Unit,
    onOpenDebtPicker: () -> Unit,
    onToggleAddToDebts: (Boolean) -> Unit,
    onCounterpartyChange: (String) -> Unit,
    onOpenDebtDuePicker: () -> Unit,
    onClearDebtDue: () -> Unit,
    onToggleDraft: (Boolean) -> Unit
) {
    val colors = StrataTheme.colors
    if (activeGoals.isNotEmpty()) {
        HorizontalDivider(color = colors.borderSubtle)
        ReceiptSelectorRow(
            icon = Icons.Rounded.TrackChanges,
            label = stringResource(R.string.qa_goal),
            value = activeGoals.firstOrNull { it.id == form.goalId }?.name ?: stringResource(R.string.ops_none_option),
            onClick = onOpenGoalPicker
        )
    }
    if (form.txType.isDebtType() && filteredDebts.isNotEmpty()) {
        HorizontalDivider(color = colors.borderSubtle)
        ReceiptSelectorRow(
            icon = Icons.Rounded.Handshake,
            label = stringResource(R.string.qa_debt),
            value = filteredDebts.firstOrNull { it.id == form.debtId }?.counterparty
                ?: stringResource(R.string.ops_none_option),
            onClick = onOpenDebtPicker
        )
    }
    if (canAutoCreateDebt) {
        HorizontalDivider(color = colors.borderSubtle)
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.qa_add_to_debts),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                )
                Switch(
                    checked = form.addToDebts,
                    onCheckedChange = onToggleAddToDebts,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.textOnAccent,
                        checkedTrackColor = colors.accentBrand
                    )
                )
            }
            if (form.addToDebts) {
                StrataTextField(
                    value = form.debtCounterparty,
                    onValueChange = onCounterpartyChange,
                    label = stringResource(R.string.qa_debt_counterparty)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenDebtDuePicker) {
                        Text(
                            text = form.debtDueDate?.toString() ?: stringResource(R.string.qa_debt_due_date),
                            color = colors.accentBrand
                        )
                    }
                    if (form.debtDueDate != null) {
                        TextButton(onClick = onClearDebtDue) {
                            Text(text = stringResource(R.string.qa_clear_date), color = colors.textMuted)
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = colors.borderSubtle)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = if (form.isDraft) colors.radarWarn else colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = stringResource(R.string.qa_save_as_draft),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.qa_save_as_draft_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
        Switch(
            checked = form.isDraft,
            onCheckedChange = onToggleDraft,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.textOnAccent,
                checkedTrackColor = colors.radarWarn
            )
        )
    }
}

@Composable
private fun ReceiptFooterButtons(
    isEditing: Boolean,
    editingWasDraft: Boolean,
    isDraft: Boolean,
    onSubmitDefault: () -> Unit,
    onSubmitConfirm: () -> Unit,
    onSubmitDraft: () -> Unit
) {
    if (isEditing && editingWasDraft && isDraft) {
        StrataPrimaryButton(text = stringResource(R.string.qa_submit_confirm), onClick = onSubmitConfirm)
        StrataSecondaryButton(text = stringResource(R.string.qa_submit_draft), onClick = onSubmitDraft)
    } else {
        val btnLabel =
            when {
                isEditing -> stringResource(R.string.qa_submit_save)
                isDraft -> stringResource(R.string.qa_submit_draft)
                else -> stringResource(R.string.qa_submit_add)
            }
        StrataPrimaryButton(text = btnLabel, onClick = onSubmitDefault)
    }
}

@Composable
private fun ReceiptDialogHost(
    activeDialog: QuickAddDialogKind?,
    form: QuickAddFormState,
    accounts: List<FinanceAccount>,
    accountBalances: Map<String, Long>,
    accountCurrencies: Map<String, String>,
    goals: List<FinanceGoal>,
    debts: List<FinanceDebt>,
    baseCurrency: String,
    locale: AppLocale,
    editingTx: FinanceTransaction?,
    onDismiss: () -> Unit,
    onSelectFrom: (String?) -> Unit,
    onSelectTo: (String?) -> Unit,
    onSelectGoal: (String?) -> Unit,
    onSelectDebt: (String?) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSelectTime: (LocalTime) -> Unit,
    onSelectDebtDue: (LocalDate) -> Unit,
    onConfirmDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    when (activeDialog) {
        QuickAddDialogKind.ACCOUNT_FROM -> AccountPickerDialog(
            title = stringResource(R.string.qa_account_from),
            accounts = accounts,
            balances = accountBalances,
            currencies = accountCurrencies,
            baseCurrency = baseCurrency,
            locale = locale,
            selectedId = form.accountFromId,
            allowNone = form.isDraft,
            onSelect = onSelectFrom,
            onDismiss = onDismiss
        )
        QuickAddDialogKind.ACCOUNT_TO -> AccountPickerDialog(
            title = stringResource(R.string.qa_account_to),
            accounts = accounts,
            balances = accountBalances,
            currencies = accountCurrencies,
            baseCurrency = baseCurrency,
            locale = locale,
            selectedId = form.accountToId,
            allowNone = form.isDraft,
            onSelect = onSelectTo,
            onDismiss = onDismiss
        )
        QuickAddDialogKind.GOAL -> GoalPickerDialog(goals, form.goalId, onSelectGoal, onDismiss)
        QuickAddDialogKind.DEBT -> DebtPickerDialog(debts, baseCurrency, locale, form.debtId, onSelectDebt, onDismiss)
        QuickAddDialogKind.DATE -> StrataDatePickerModal(form.selectedDate, onSelectDate, onDismiss)
        QuickAddDialogKind.TIME -> StrataTimePickerModal(form.selectedTime, onSelectTime, onDismiss)
        QuickAddDialogKind.DEBT_DUE_DATE ->
            StrataDatePickerModal(form.debtDueDate ?: LocalDate.now().plusDays(14), onSelectDebtDue, onDismiss)
        QuickAddDialogKind.DELETE_CONFIRM -> if (editingTx != null) {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = colors.bgSurface,
                title = { Text(stringResource(R.string.ops_delete_title), color = colors.textPrimary) },
                text = { Text(stringResource(R.string.ops_delete_body), color = colors.textSecondary) },
                confirmButton = {
                    TextButton(onClick = onConfirmDelete) {
                        Text(stringResource(R.string.ops_delete_confirm), color = colors.moneyExpense)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.ops_cancel), color = colors.textSecondary)
                    }
                }
            )
        }
        null -> Unit
    }
}

@Composable
private fun QuickDayChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = StrataTheme.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) colors.bgSurface else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) colors.borderStrong else colors.borderSubtle),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
