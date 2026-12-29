package app.strata.feature.operations

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.data.BulkUpdateSpec
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import app.strata.core.model.AppLocale
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ActiveFilterPicker { TYPE, ACCOUNT, CATEGORY }

@Composable
fun OperationsScreen(
    uiState: OperationsUiState,
    baseCurrency: String,
    locale: AppLocale,
    onPeriodModeChange: (OperationsPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onQuickChipClick: (QuickFilterChip) -> Unit,
    onToggleDraftsBadge: () -> Unit,
    onToggleFiltersExpanded: () -> Unit,
    onTypeFilterChange: (TransactionType?) -> Unit,
    onAccountFilterChange: (String?) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onStatusFilterChange: (TransactionStatus?) -> Unit,
    onResetFilters: () -> Unit,
    onTransactionClick: (FinanceTransaction) -> Unit,
    onConfirmDraft: (FinanceTransaction) -> Unit,
    onSoftDelete: (FinanceTransaction) -> Unit,
    onAddClick: () -> Unit,
    onEnterSelectionMode: (String?) -> Unit = {},
    onToggleSelection: (String) -> Unit = {},
    onToggleSelectAll: (List<String>) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onBulkUpdate: (BulkUpdateSpec) -> Unit = {},
    onBulkDelete: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val typeLabels = ALL_TYPES.associateWith { stringResource(transactionTypeMeta(it).labelRes) }
    val accountNames = remember(uiState.accounts) { uiState.accounts.associate { it.id to it.name } }
    val categoryNames = remember(uiState.categories) { uiState.categories.associate { it.id to it.name } }
    val goalNames = remember(uiState.goals) { uiState.goals.associate { it.id to it.name } }
    val debtNames = remember(uiState.debts) { uiState.debts.associate { it.id to it.counterparty } }

    val projection =
        remember(
            uiState.transactions,
            uiState.filterState,
            uiState.accounts,
            uiState.exchangeRates,
            baseCurrency,
            categoryNames,
            accountNames,
            typeLabels
        ) {
            OperationsFilterEngine.project(
                transactions = uiState.transactions,
                state = uiState.filterState,
                categoryNames = categoryNames,
                accountNames = accountNames,
                typeLabels = typeLabels,
                accounts = uiState.accounts,
                baseCurrency = baseCurrency,
                exchangeRates = uiState.exchangeRates
            )
        }

    var activePicker by remember { mutableStateOf<ActiveFilterPicker?>(null) }
    val visibleIds = remember(projection.filteredTransactions) { projection.filteredTransactions.map { it.id } }
    val hasDraftSelected =
        remember(projection.filteredTransactions, uiState.selectedIds) {
            projection.filteredTransactions.any { it.id in uiState.selectedIds && it.status == TransactionStatus.DRAFT }
        }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
            PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = if (uiState.selectedIds.isNotEmpty()) 248.dp else 108.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "ops_header") {
                OperationsHeaderRow(
                    shownCount = projection.filteredTransactions.size,
                    totalCount = projection.totalInPeriodCount,
                    draftsCount = projection.draftsCount,
                    draftsActive = uiState.filterState.statusFilter == TransactionStatus.DRAFT,
                    selectionMode = uiState.selectionMode,
                    allVisibleSelected = visibleIds.isNotEmpty() && uiState.selectedIds.containsAll(visibleIds),
                    hasTransactions = projection.filteredTransactions.isNotEmpty(),
                    onDraftsClick = onToggleDraftsBadge,
                    onEnterSelect = { onEnterSelectionMode(null) },
                    onToggleSelectAll = { onToggleSelectAll(visibleIds) },
                    onCancelSelect = onClearSelection
                )
            }

            item(key = "ops_kpi_card") {
                OperationsPeriodKpiCard(
                    filterState = uiState.filterState,
                    projection = projection,
                    baseCurrency = baseCurrency,
                    locale = locale,
                    onPeriodModeChange = onPeriodModeChange,
                    onShiftPeriod = onShiftPeriod
                )
                if (projection.missingCurrencies.isNotEmpty()) {
                    StrataBadge(
                        text = stringResource(
                            R.string.ops_missing_rates_banner,
                            projection.missingCurrencies.joinToString(", ")
                        ),
                        containerColor = StrataTheme.colors.radarWarn.copy(alpha = 0.16f),
                        contentColor = StrataTheme.colors.radarWarn,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            item(key = "ops_search_filters") {
                OperationsSearchAndFilterBlock(
                    filterState = uiState.filterState,
                    projection = projection,
                    accountNames = accountNames,
                    categoryNames = categoryNames,
                    typeLabels = typeLabels,
                    onSearchQueryChange = onSearchQueryChange,
                    onQuickChipClick = onQuickChipClick,
                    onToggleFiltersExpanded = onToggleFiltersExpanded,
                    onOpenPicker = { activePicker = it },
                    onStatusFilterChange = onStatusFilterChange,
                    onResetFilters = onResetFilters
                )
            }

            if (uiState.transactions.isEmpty()) {
                item(key = "ops_empty_all") {
                    OperationsEmptyCard(
                        title = stringResource(R.string.ops_empty_title),
                        description = stringResource(R.string.ops_empty_desc),
                        actionLabel = stringResource(R.string.ops_empty_cta),
                        isPrimary = true,
                        onAction = onAddClick
                    )
                }
            } else if (projection.filteredTransactions.isEmpty()) {
                item(key = "ops_empty_filtered") {
                    OperationsEmptyCard(
                        title = stringResource(R.string.ops_empty_filtered_title),
                        description = stringResource(R.string.ops_empty_filtered_desc),
                        actionLabel = stringResource(R.string.ops_filters_reset),
                        isPrimary = false,
                        onAction = onResetFilters
                    )
                }
            } else {
                for (group in projection.dayGroups) {
                    item(key = "day_header_${group.dateKey}") {
                        DayGroupHeader(
                            dateKey = group.dateKey,
                            dayNetMinor = group.dayNetMinor,
                            baseCurrency = baseCurrency,
                            locale = locale
                        )
                    }
                    items(group.items, key = { it.id }) { tx ->
                        val txCurrency =
                            tx.accountFromId?.let { uiState.accountCurrencies[it] } ?: baseCurrency
                        val activeSplits = tx.splits.filter { it.deletedAt == null }
                        val primarySplitCatId = activeSplits.takeIf { it.size >= 2 }?.firstOrNull()?.categoryId
                        SwipeableTransactionRow(
                            tx = tx,
                            currency = txCurrency,
                            baseCurrency = baseCurrency,
                            exchangeRates = uiState.exchangeRates,
                            locale = locale,
                            typeLabel = typeLabels[tx.type] ?: tx.type.wireName,
                            categoryName = (primarySplitCatId ?: tx.categoryId)?.let { categoryNames[it] },
                            categoryIconKey = (primarySplitCatId ?: tx.categoryId)?.let { uiState.categoryIcons[it] },
                            categoryNames = categoryNames,
                            accountFromName = tx.accountFromId?.let { accountNames[it] },
                            accountToName = tx.accountToId?.let { accountNames[it] },
                            goalName = tx.goalId?.let { goalNames[it] },
                            debtName = tx.debtId?.let { debtNames[it] },
                            selectionMode = uiState.selectionMode,
                            selected = tx.id in uiState.selectedIds,
                            onClick = {
                                if (uiState.selectionMode) {
                                    onToggleSelection(tx.id)
                                } else {
                                    onTransactionClick(tx)
                                }
                            },
                            onLongClick = { onEnterSelectionMode(tx.id) },
                            onConfirmDraft = { onConfirmDraft(tx) },
                            onDelete = { onSoftDelete(tx) }
                        )
                    }
                }
            }
        }

        if (uiState.selectionMode && uiState.selectedIds.isNotEmpty()) {
            OperationsBulkActionBar(
                selectedCount = uiState.selectedIds.size,
                hasDraftSelected = hasDraftSelected,
                categories = uiState.categories,
                accounts = uiState.accounts,
                onApplyCategory = { catId ->
                    onBulkUpdate(BulkUpdateSpec(updateCategory = true, categoryId = catId))
                },
                onApplyAccount = { accId ->
                    onBulkUpdate(BulkUpdateSpec(accountFromId = accId))
                },
                onConfirmDrafts = {
                    onBulkUpdate(BulkUpdateSpec(status = TransactionStatus.CONFIRMED))
                },
                onDeleteSelected = onBulkDelete,
                onClearSelection = onClearSelection,
                modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 98.dp)
            )
        }
    }

    when (activePicker) {
        ActiveFilterPicker.TYPE -> {
            FilterOptionDialog(
                title = stringResource(R.string.ops_filters_type),
                options =
                listOf(null to stringResource(R.string.ops_filters_all)) +
                    ALL_TYPES.map { it to (typeLabels[it] ?: it.wireName) },
                selected = uiState.filterState.typeFilter,
                onSelect = {
                    onTypeFilterChange(it)
                    activePicker = null
                },
                onDismiss = { activePicker = null }
            )
        }
        ActiveFilterPicker.ACCOUNT -> {
            FilterOptionDialog(
                title = stringResource(R.string.ops_filters_account),
                options =
                listOf(null to stringResource(R.string.ops_filters_all)) +
                    uiState.accounts.map { it.id to it.name },
                selected = uiState.filterState.accountIdFilter,
                onSelect = {
                    onAccountFilterChange(it)
                    activePicker = null
                },
                onDismiss = { activePicker = null }
            )
        }
        ActiveFilterPicker.CATEGORY -> {
            FilterOptionDialog(
                title = stringResource(R.string.ops_filters_category),
                options =
                listOf(null to stringResource(R.string.ops_filters_all)) +
                    uiState.categories.map { it.id to it.name },
                selected = uiState.filterState.categoryIdFilter,
                onSelect = {
                    onCategoryFilterChange(it)
                    activePicker = null
                },
                onDismiss = { activePicker = null }
            )
        }
        null -> Unit
    }
}

@Composable
private fun OperationsHeaderRow(
    shownCount: Int,
    totalCount: Int,
    draftsCount: Int,
    draftsActive: Boolean,
    selectionMode: Boolean = false,
    allVisibleSelected: Boolean = false,
    hasTransactions: Boolean = false,
    onDraftsClick: () -> Unit,
    onEnterSelect: () -> Unit = {},
    onToggleSelectAll: () -> Unit = {},
    onCancelSelect: () -> Unit = {}
) {
    val colors = StrataTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.ops_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.ops_showing_count, shownCount, totalCount),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!selectionMode && draftsCount > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (draftsActive) colors.radarWarn.copy(alpha = 0.2f) else colors.bgSurface,
                    border =
                    BorderStroke(
                        1.dp,
                        if (draftsActive) colors.radarWarn else colors.borderSubtle
                    ),
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onDraftsClick)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = colors.radarWarn,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = pluralStringResource(R.plurals.ops_drafts_badge, draftsCount, draftsCount),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.radarWarn
                        )
                    }
                }
            }
            if (hasTransactions) {
                if (selectionMode) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(
                            text =
                            stringResource(
                                if (allVisibleSelected) R.string.ops_bulk_clear else R.string.ops_bulk_select_all
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    TextButton(onClick = onCancelSelect) {
                        Text(
                            text = stringResource(R.string.ops_bulk_cancel),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.bgSurface,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onEnterSelect)
                    ) {
                        Text(
                            text = stringResource(R.string.ops_bulk_select),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationsPeriodKpiCard(
    filterState: OperationsFilterState,
    projection: OperationsLedgerProjection,
    baseCurrency: String,
    locale: AppLocale,
    onPeriodModeChange: (OperationsPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit
) {
    val colors = StrataTheme.colors
    val summary = projection.periodSummary
    val javaLocale = if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US
    val periodTitle =
        when (filterState.periodMode) {
            OperationsPeriodMode.ALL_TIME -> stringResource(R.string.ops_period_all_time)
            OperationsPeriodMode.YEAR -> filterState.periodYear.toString()
            OperationsPeriodMode.MONTH -> {
                val ym = YearMonth.of(filterState.periodYear, filterState.periodMonth)
                ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", javaLocale))
                    .replaceFirstChar { it.titlecase(javaLocale) }
            }
        }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StrataSegmentedPill(
                    label = stringResource(R.string.ops_period_month),
                    selected = filterState.periodMode == OperationsPeriodMode.MONTH,
                    onClick = { onPeriodModeChange(OperationsPeriodMode.MONTH) },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.ops_period_year),
                    selected = filterState.periodMode == OperationsPeriodMode.YEAR,
                    onClick = { onPeriodModeChange(OperationsPeriodMode.YEAR) },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.ops_period_all_time),
                    selected = filterState.periodMode == OperationsPeriodMode.ALL_TIME,
                    onClick = { onPeriodModeChange(OperationsPeriodMode.ALL_TIME) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (filterState.periodMode != OperationsPeriodMode.ALL_TIME) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.bgElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.size(38.dp).clip(CircleShape).clickable { onShiftPeriod(-1) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = stringResource(R.string.ops_prev_period),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = periodTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = CircleShape,
                        color = colors.bgElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.size(38.dp).clip(CircleShape).clickable { onShiftPeriod(1) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = stringResource(R.string.ops_next_period),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Full-width Period Saldo (zero truncation on 360dp / 412dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.bgElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ops_kpi_saldo),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textMuted
                    )
                    AmountText(
                        text = MoneyFormatter.formatMinor(
                            summary.netBalanceMinor,
                            baseCurrency,
                            locale,
                            showSign = true
                        ),
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }

            // Two spacious Income / Expense tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.bgElevated,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.ops_kpi_income),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        AmountText(
                            text = MoneyFormatter.formatMinor(
                                summary.totalIncomeMinor,
                                baseCurrency,
                                locale,
                                showSign = true
                            ),
                            color = colors.moneyIncome,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.bgElevated,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.ops_kpi_expense),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val signedExpense = if (summary.netExpenseMinor > 0L) -summary.netExpenseMinor else 0L
                        AmountText(
                            text = MoneyFormatter.formatMinor(signedExpense, baseCurrency, locale),
                            color = colors.moneyExpense,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // Cashflow ratio bar
            if (projection.hasCashflowData) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                            .background(colors.bgElevated)
                    ) {
                        if (projection.incomePct > 0) {
                            Box(
                                modifier = Modifier.weight(projection.incomePct.toFloat()).height(8.dp)
                                    .background(colors.moneyIncome)
                            )
                        }
                        if (projection.expensePct > 0) {
                            Box(
                                modifier = Modifier.weight(projection.expensePct.toFloat()).height(8.dp)
                                    .background(colors.moneyExpense)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.ops_cashflow_income_pct, projection.incomePct),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.moneyIncome
                        )
                        Text(
                            text = stringResource(R.string.ops_cashflow_expense_pct, projection.expensePct),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.moneyExpense
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationsSearchAndFilterBlock(
    filterState: OperationsFilterState,
    projection: OperationsLedgerProjection,
    accountNames: Map<String, String>,
    categoryNames: Map<String, String>,
    typeLabels: Map<TransactionType, String>,
    onSearchQueryChange: (String) -> Unit,
    onQuickChipClick: (QuickFilterChip) -> Unit,
    onToggleFiltersExpanded: () -> Unit,
    onOpenPicker: (ActiveFilterPicker) -> Unit,
    onStatusFilterChange: (TransactionStatus?) -> Unit,
    onResetFilters: () -> Unit
) {
    val colors = StrataTheme.colors
    val activeChip = OperationsFilterEngine.activeQuickChip(filterState)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = filterState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.ops_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = colors.textMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon =
                if (filterState.searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.ops_clear_search),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentBrand,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedContainerColor = colors.bgSurface,
                    unfocusedContainerColor = colors.bgSurface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accentBrand
                ),
                modifier = Modifier.weight(1f)
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (filterState.filtersExpanded) colors.accentBrand.copy(alpha = 0.14f) else colors.bgSurface,
                border =
                BorderStroke(
                    1.dp,
                    if (filterState.filtersExpanded || projection.activeAdvancedCount > 0) {
                        colors.accentBrand
                    } else {
                        colors.borderSubtle
                    }
                ),
                modifier =
                Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onToggleFiltersExpanded)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.ops_filters_toggle),
                        tint = if (projection.activeAdvancedCount > 0 || filterState.filtersExpanded) {
                            colors.accentBrand
                        } else {
                            colors.textSecondary
                        }
                    )
                    if (projection.activeAdvancedCount > 0) {
                        Box(
                            modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(colors.accentBrand),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = projection.activeAdvancedCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textOnAccent
                            )
                        }
                    }
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val chips =
                listOf(
                    QuickFilterChip.ALL to R.string.ops_chip_all,
                    QuickFilterChip.EXPENSE to R.string.ops_chip_expenses,
                    QuickFilterChip.INCOME to R.string.ops_chip_income,
                    QuickFilterChip.TRANSFER to R.string.ops_chip_transfers,
                    QuickFilterChip.DRAFT to R.string.ops_chip_drafts
                )
            items(chips, key = { it.first.name }) { (chip, labelRes) ->
                val selected = activeChip == chip
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) colors.accentBrand else colors.bgSurface,
                    border = BorderStroke(1.dp, if (selected) colors.accentBrand else colors.borderSubtle),
                    modifier =
                    Modifier.clip(RoundedCornerShape(999.dp)).clickable { onQuickChipClick(chip) }
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.textOnAccent else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = filterState.filtersExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterSelectorRow(
                        label = stringResource(R.string.ops_filters_type),
                        value =
                        filterState.typeFilter?.let { typeLabels[it] }
                            ?: stringResource(R.string.ops_filters_all),
                        onClick = { onOpenPicker(ActiveFilterPicker.TYPE) }
                    )
                    HorizontalDivider(color = colors.borderSubtle)
                    FilterSelectorRow(
                        label = stringResource(R.string.ops_filters_account),
                        value = filterState.accountIdFilter?.let { accountNames[it] }
                            ?: stringResource(R.string.ops_filters_all),
                        onClick = { onOpenPicker(ActiveFilterPicker.ACCOUNT) }
                    )
                    HorizontalDivider(color = colors.borderSubtle)
                    FilterSelectorRow(
                        label = stringResource(R.string.ops_filters_category),
                        value = filterState.categoryIdFilter?.let { categoryNames[it] }
                            ?: stringResource(R.string.ops_filters_all),
                        onClick = { onOpenPicker(ActiveFilterPicker.CATEGORY) }
                    )
                    HorizontalDivider(color = colors.borderSubtle)
                    Text(
                        text = stringResource(R.string.ops_filters_status),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StrataSegmentedPill(
                            label = stringResource(R.string.ops_status_all),
                            selected = filterState.statusFilter == null,
                            onClick = { onStatusFilterChange(null) },
                            modifier = Modifier.weight(1f)
                        )
                        StrataSegmentedPill(
                            label = stringResource(R.string.ops_status_confirmed),
                            selected = filterState.statusFilter == TransactionStatus.CONFIRMED,
                            onClick = { onStatusFilterChange(TransactionStatus.CONFIRMED) },
                            modifier = Modifier.weight(1f)
                        )
                        StrataSegmentedPill(
                            label = stringResource(R.string.ops_status_draft),
                            selected = filterState.statusFilter == TransactionStatus.DRAFT,
                            onClick = { onStatusFilterChange(TransactionStatus.DRAFT) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (projection.hasActiveFilters) {
                        StrataSecondaryButton(
                            text = stringResource(R.string.ops_filters_reset),
                            onClick = onResetFilters
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSelectorRow(label: String, value: String, onClick: () -> Unit) {
    val colors = StrataTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun DayGroupHeader(dateKey: String, dayNetMinor: Long, baseCurrency: String, locale: AppLocale) {
    val colors = StrataTheme.colors
    val todayKey = LocalDate.now().toString()
    val yesterdayKey = LocalDate.now().minusDays(1).toString()
    val label =
        when (dateKey) {
            todayKey -> stringResource(R.string.ops_today)
            yesterdayKey -> stringResource(R.string.ops_yesterday)
            else -> {
                val parsed = runCatching { LocalDate.parse(dateKey) }.getOrNull()
                val javaLocale = if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US
                parsed?.format(DateTimeFormatter.ofPattern("EEE, d MMMM", javaLocale))
                    ?.replaceFirstChar { it.titlecase(javaLocale) } ?: dateKey
            }
        }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textMuted
        )
        if (dayNetMinor != 0L) {
            AmountText(
                text = MoneyFormatter.formatMinor(dayNetMinor, baseCurrency, locale, showSign = true),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (dayNetMinor > 0L) colors.moneyIncome else colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun resolveTransactionRowTitle(
    isSplit: Boolean,
    activeSplits: List<app.strata.core.finance.FinanceTransactionSplit>,
    categoryNames: Map<String, String>,
    categoryName: String?,
    typeLabel: String
): String {
    if (!isSplit) return categoryName ?: typeLabel
    return activeSplits.mapNotNull { sp -> sp.categoryId?.let { categoryNames[it] } }
        .distinct()
        .take(2)
        .joinToString(", ")
        .ifBlank { typeLabel }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransactionSplitChipsRow(
    splits: List<app.strata.core.finance.FinanceTransactionSplit>,
    categoryNames: Map<String, String>,
    currency: String,
    locale: AppLocale
) {
    val colors = StrataTheme.colors
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StrataBadge(
            text = stringResource(R.string.ops_split_badge, splits.size),
            containerColor = colors.bgElevated,
            contentColor = colors.textSecondary
        )
        splits.forEach { sp ->
            val spCat = sp.categoryId?.let { categoryNames[it] } ?: stringResource(R.string.ops_no_category)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.bgElevated,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = spCat,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AmountText(
                        text = MoneyFormatter.formatMinor(sp.amountMinor, currency, locale),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SwipeableTransactionRow(
    tx: FinanceTransaction,
    currency: String,
    baseCurrency: String = "RUB",
    exchangeRates: ExchangeRatesConfig? = null,
    locale: AppLocale,
    typeLabel: String,
    categoryName: String?,
    categoryIconKey: String?,
    categoryNames: Map<String, String> = emptyMap(),
    accountFromName: String?,
    accountToName: String?,
    goalName: String?,
    debtName: String?,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onConfirmDraft: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(tx.id) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = !selectionMode,
        onDismiss = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
            }
        },
        backgroundContent = {
            Box(
                modifier =
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.moneyExpense.copy(alpha = 0.88f))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.ops_delete_confirm),
                    tint = colors.textOnAccent
                )
            }
        }
    ) {
        val meta = transactionTypeMeta(tx.type)
        val amountColor = colorForTransactionType(tx.type, colors)
        val icon =
            if (!categoryName.isNullOrBlank()) {
                iconForCategory(categoryIconKey, categoryName)
            } else {
                iconForTransactionType(tx.type)
            }
        val activeSplits = tx.splits.filter { it.deletedAt == null }
        val isSplit = activeSplits.size >= 2
        val titleText =
            resolveTransactionRowTitle(isSplit, activeSplits, categoryNames, categoryName, typeLabel)
        val accountText =
            if (tx.type == TransactionType.TRANSFER) {
                "${accountFromName ?: stringResource(R.string.ops_no_account)} → " +
                    (accountToName ?: stringResource(R.string.ops_no_account))
            } else {
                accountFromName ?: stringResource(R.string.ops_no_account)
            }
        val subtitleText =
            if (tx.comment.isNotBlank()) "$accountText · ${tx.comment}" else accountText
        val timeText = OperationsFilterEngine.localTimeHm(tx.occurredAt)
        val signedMinor =
            when (meta.sign) {
                "+" -> tx.amountMinor
                "−" -> -tx.amountMinor
                else -> tx.amountMinor
            }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (selected) colors.bgElevated else colors.bgSurface,
            border =
            BorderStroke(
                1.dp,
                when {
                    selected -> colors.accentBrand
                    tx.status == TransactionStatus.DRAFT -> colors.radarWarn.copy(alpha = 0.45f)
                    else -> colors.borderSubtle
                }
            ),
            modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectionMode) {
                        Icon(
                            imageVector =
                            if (selected) {
                                Icons.Rounded.CheckBox
                            } else {
                                Icons.Rounded.CheckBoxOutlineBlank
                            },
                            contentDescription = null,
                            tint = if (selected) colors.accentBrand else colors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Box(
                        modifier =
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.bgElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AmountText(
                            text = MoneyFormatter.formatMinor(
                                signedMinor,
                                currency,
                                locale,
                                showSign = meta.sign == "+"
                            ),
                            color = amountColor,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        if (!currency.equals(baseCurrency, ignoreCase = true)) {
                            val conv =
                                CurrencyConverter.convertMinorAmount(
                                    amountMinor = signedMinor,
                                    fromCurrency = currency,
                                    toCurrency = baseCurrency,
                                    config = exchangeRates
                                )
                            if (conv.missingRate) {
                                Text(
                                    text = stringResource(R.string.ops_no_rate),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.radarWarn
                                )
                            } else {
                                AmountText(
                                    text =
                                    "≈ ${
                                        MoneyFormatter.formatMinor(
                                            conv.amountMinor,
                                            baseCurrency,
                                            locale,
                                            showSign = meta.sign == "+"
                                        )
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                        if (timeText.isNotEmpty()) {
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                if (isSplit) {
                    TransactionSplitChipsRow(
                        splits = activeSplits,
                        categoryNames = categoryNames,
                        currency = currency,
                        locale = locale
                    )
                }

                val hasTags =
                    tx.status == TransactionStatus.DRAFT || !goalName.isNullOrBlank() || !debtName.isNullOrBlank()
                if (hasTags) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (tx.status == TransactionStatus.DRAFT) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.radarWarn.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.ops_status_draft),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.radarWarn,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (!goalName.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.goalEnvelope.copy(alpha = 0.14f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.TrackChanges,
                                            contentDescription = null,
                                            tint = colors.goalEnvelope,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = goalName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.goalEnvelope,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (!debtName.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.bgElevated
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Handshake,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = debtName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (tx.status == TransactionStatus.DRAFT) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.accentBrand.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, colors.accentBrand.copy(alpha = 0.5f)),
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onConfirmDraft)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.accentBrand,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.ops_confirm_draft),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.accentBrand
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationsEmptyCard(
    title: String,
    description: String,
    actionLabel: String,
    isPrimary: Boolean,
    onAction: () -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            if (isPrimary) {
                StrataPrimaryButton(
                    text = actionLabel,
                    onClick = onAction
                )
            } else {
                StrataSecondaryButton(
                    text = actionLabel,
                    onClick = onAction
                )
            }
        }
    }
}

@Composable
private fun <T> FilterOptionDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(text = title, color = colors.textPrimary) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(options) { (value, label) ->
                    val isSelected = value == selected
                    Row(
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) colors.accentBrand.copy(alpha = 0.14f) else colors.bgElevated)
                            .clickable { onSelect(value) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) colors.accentBrand else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accentBrand,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ops_cancel), color = colors.textSecondary)
            }
        }
    )
}
