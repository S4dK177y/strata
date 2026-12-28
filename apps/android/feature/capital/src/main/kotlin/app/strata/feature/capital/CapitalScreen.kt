package app.strata.feature.capital

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataProgressBar
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTheme
import app.strata.core.designsystem.iconForCategory
import app.strata.core.finance.AccountType
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.CategoryBreakdownItem
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.PromoRadarInfo
import app.strata.core.finance.PromoRadarStatus
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import app.strata.core.network.SavingsAccrualRunResponseDto
import kotlin.math.max

private sealed interface CapitalDeleteTarget {
    data class Account(val entity: AccountEntity) : CapitalDeleteTarget

    data class Category(val entity: CategoryEntity) : CapitalDeleteTarget

    data class Rule(val rule: FinanceSavingsRule, val accountName: String) : CapitalDeleteTarget
}

private data class AccountEditorTarget(val entity: AccountEntity? = null)

private data class CategoryEditorTarget(val entity: CategoryEntity? = null, val defaultKind: String = "expense")

internal data class RuleEditorTarget(val rule: FinanceSavingsRule? = null, val presetAccountId: String? = null)

@Composable
fun CapitalScreen(
    uiState: CapitalUiState,
    locale: AppLocale,
    onSelectTab: (CapitalTab) -> Unit,
    onSelectCategoryKind: (String) -> Unit,
    onToggleShowArchived: () -> Unit,
    onSetReorderMode: (Boolean) -> Unit,
    onSaveAccount: (String?, AccountDraftInput) -> Unit,
    onSetDefaultAccount: (String) -> Unit,
    onToggleArchiveAccount: (String) -> Unit,
    onMoveAccountOrder: (List<String>) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onSaveCategory: (String?, CategoryDraftInput) -> Unit,
    onUpdateCategoryIcon: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSaveSavingsRule: (String?, SavingsRuleDraftInput) -> Unit,
    onDeleteSavingsRule: (String) -> Unit,
    onUpdatePromoWarningDays: (Int) -> Unit,
    onRunSavingsAccrual: (String?, (Result<SavingsAccrualRunResponseDto>) -> Unit) -> Unit,
    onOpenQuickAdd: (QuickAddPreset) -> Unit
) {
    val colors = StrataTheme.colors
    var accountEditor by remember { mutableStateOf<AccountEditorTarget?>(null) }
    var categoryEditor by remember { mutableStateOf<CategoryEditorTarget?>(null) }
    var ruleEditor by remember { mutableStateOf<RuleEditorTarget?>(null) }
    var iconPickerCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<CapitalDeleteTarget?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StrataSegmentedPill(
                label = stringResource(R.string.cap_tab_accounts),
                selected = uiState.selectedTab == CapitalTab.ACCOUNTS,
                onClick = { onSelectTab(CapitalTab.ACCOUNTS) },
                modifier = Modifier.weight(1f)
            )
            StrataSegmentedPill(
                label = stringResource(R.string.cap_tab_categories),
                selected = uiState.selectedTab == CapitalTab.CATEGORIES,
                onClick = { onSelectTab(CapitalTab.CATEGORIES) },
                modifier = Modifier.weight(1f)
            )
            StrataSegmentedPill(
                label = stringResource(R.string.cap_tab_yield),
                selected = uiState.selectedTab == CapitalTab.YIELD,
                onClick = { onSelectTab(CapitalTab.YIELD) },
                modifier = Modifier.weight(1f)
            )
        }

        when (uiState.selectedTab) {
            CapitalTab.ACCOUNTS ->
                AccountsTabContent(
                    uiState = uiState,
                    locale = locale,
                    onToggleShowArchived = onToggleShowArchived,
                    onSetReorderMode = onSetReorderMode,
                    onAddAccount = { accountEditor = AccountEditorTarget(null) },
                    onEditAccount = { accountEditor = AccountEditorTarget(it) },
                    onSetDefaultAccount = onSetDefaultAccount,
                    onToggleArchiveAccount = onToggleArchiveAccount,
                    onMoveAccountOrder = onMoveAccountOrder,
                    onOpenRule = { acc ->
                        val existing = uiState.savingsRules.firstOrNull { it.accountId == acc.id }
                        ruleEditor = RuleEditorTarget(rule = existing, presetAccountId = acc.id)
                    },
                    onDeleteAccount = { deleteTarget = CapitalDeleteTarget.Account(it) },
                    onOpenQuickAdd = onOpenQuickAdd
                )

            CapitalTab.CATEGORIES ->
                CategoriesTabContent(
                    uiState = uiState,
                    locale = locale,
                    onSelectCategoryKind = onSelectCategoryKind,
                    onAddCategory = { categoryEditor = CategoryEditorTarget(null, uiState.categoryKind) },
                    onEditCategory = { categoryEditor = CategoryEditorTarget(it, it.kind) },
                    onChangeIcon = { iconPickerCategory = it },
                    onDeleteCategory = { deleteTarget = CapitalDeleteTarget.Category(it) }
                )

            CapitalTab.YIELD ->
                SavingsRadarSection(
                    uiState = uiState,
                    locale = locale,
                    onUpdatePromoWarningDays = onUpdatePromoWarningDays,
                    onRunSavingsAccrual = onRunSavingsAccrual,
                    onSaveSavingsRule = onSaveSavingsRule,
                    onDeleteSavingsRule = onDeleteSavingsRule,
                    onOpenQuickAdd = onOpenQuickAdd
                )
        }
    }

    accountEditor?.let { target ->
        AccountEditorSheet(
            editing = target.entity,
            baseCurrency = uiState.baseCurrency,
            onDismiss = { accountEditor = null },
            onSave = { input ->
                accountEditor = null
                onSaveAccount(target.entity?.id, input)
            }
        )
    }

    categoryEditor?.let { target ->
        CategoryEditorSheet(
            editing = target.entity,
            defaultKind = target.defaultKind,
            onDismiss = { categoryEditor = null },
            onSave = { input ->
                categoryEditor = null
                onSaveCategory(target.entity?.id, input)
            }
        )
    }

    ruleEditor?.let { target ->
        SavingsRuleEditorSheet(
            editing = target.rule,
            presetAccountId = target.presetAccountId,
            accounts = uiState.accounts,
            accountBalances = uiState.accountBalances,
            accountCurrencies = uiState.accountCurrencies,
            existingRules = uiState.savingsRules,
            baseCurrency = uiState.baseCurrency,
            locale = locale,
            promoWarningDays = uiState.promoWarningDays,
            asOfDate = uiState.asOfDate,
            onDismiss = { ruleEditor = null },
            onSave = { input ->
                ruleEditor = null
                onSaveSavingsRule(target.rule?.id, input)
            }
        )
    }

    iconPickerCategory?.let { cat ->
        CategoryIconPickerSheet(
            title = stringResource(R.string.cap_pick_icon),
            selectedKey = cat.icon,
            fallbackCategoryName = cat.name,
            onSelect = { key ->
                iconPickerCategory = null
                onUpdateCategoryIcon(cat.id, key)
            },
            onDismiss = { iconPickerCategory = null }
        )
    }

    deleteTarget?.let { target ->
        val body =
            when (target) {
                is CapitalDeleteTarget.Account -> stringResource(R.string.cap_delete_account_body, target.entity.name)
                is CapitalDeleteTarget.Category -> stringResource(R.string.cap_delete_category_body, target.entity.name)
                is CapitalDeleteTarget.Rule -> stringResource(R.string.cap_delete_rule_body, target.accountName)
            }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = colors.bgSurface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.cap_delete_confirm_title)) },
            text = { Text(body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (target) {
                            is CapitalDeleteTarget.Account -> onDeleteAccount(target.entity.id)
                            is CapitalDeleteTarget.Category -> onDeleteCategory(target.entity.id)
                            is CapitalDeleteTarget.Rule -> onDeleteSavingsRule(target.rule.id)
                        }
                        deleteTarget = null
                    }
                ) {
                    Text(stringResource(R.string.cap_delete), color = colors.moneyExpense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cap_cancel), color = colors.textSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountsTabContent(
    uiState: CapitalUiState,
    locale: AppLocale,
    onToggleShowArchived: () -> Unit,
    onSetReorderMode: (Boolean) -> Unit,
    onAddAccount: () -> Unit,
    onEditAccount: (AccountEntity) -> Unit,
    onSetDefaultAccount: (String) -> Unit,
    onToggleArchiveAccount: (String) -> Unit,
    onMoveAccountOrder: (List<String>) -> Unit,
    onOpenRule: (AccountEntity) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
    onOpenQuickAdd: (QuickAddPreset) -> Unit
) {
    val colors = StrataTheme.colors
    val activeSorted =
        remember(uiState.accountEntities) {
            uiState.accountEntities.filter { it.isActive }.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))
        }
    val archived =
        remember(uiState.accountEntities) {
            uiState.accountEntities.filter { !it.isActive }.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PortfolioAllocationCard(uiState = uiState, locale = locale)
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionPillButton(
                    icon = Icons.Rounded.Add,
                    label = stringResource(R.string.cap_add_account),
                    primary = true,
                    onClick = onAddAccount
                )
                ActionPillButton(
                    icon = Icons.Rounded.SwapVert,
                    label = stringResource(if (uiState.reorderMode) R.string.cap_done else R.string.cap_reorder),
                    primary = false,
                    highlighted = uiState.reorderMode,
                    onClick = { onSetReorderMode(!uiState.reorderMode) }
                )
                if (archived.isNotEmpty() || uiState.showArchivedAccounts) {
                    ActionPillButton(
                        icon = Icons.Rounded.Archive,
                        label = "${stringResource(R.string.cap_show_archived)} (${archived.size})",
                        primary = false,
                        highlighted = uiState.showArchivedAccounts,
                        onClick = onToggleShowArchived
                    )
                }
            }
        }

        if (activeSorted.isEmpty() && (!uiState.showArchivedAccounts || archived.isEmpty())) {
            item {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.cap_accounts_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else if (uiState.reorderMode) {
            itemsIndexed(activeSorted, key = { _, acc -> "reorder_${acc.id}" }) { idx, entity ->
                AccountCardRow(
                    entity = entity,
                    balanceMinor = uiState.accountBalances[entity.id] ?: entity.initialBalanceMinor,
                    baseCurrency = uiState.baseCurrency,
                    exchangeRates = uiState.exchangeRates,
                    radar = uiState.radarByAccountId[entity.id],
                    locale = locale,
                    reorderMode = true,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < activeSorted.lastIndex,
                    onMoveUp = {
                        val ids = activeSorted.map { it.id }.toMutableList()
                        val tmp = ids[idx - 1]
                        ids[idx - 1] = ids[idx]
                        ids[idx] = tmp
                        onMoveAccountOrder(ids)
                    },
                    onMoveDown = {
                        val ids = activeSorted.map { it.id }.toMutableList()
                        val tmp = ids[idx + 1]
                        ids[idx + 1] = ids[idx]
                        ids[idx] = tmp
                        onMoveAccountOrder(ids)
                    },
                    onEdit = { onEditAccount(entity) },
                    onSetDefault = { onSetDefaultAccount(entity.id) },
                    onToggleArchive = { onToggleArchiveAccount(entity.id) },
                    onOpenRule = { onOpenRule(entity) },
                    onDelete = { onDeleteAccount(entity) },
                    onQuickAdd = { onOpenQuickAdd(QuickAddPreset(accountFromId = entity.id)) }
                )
            }
        } else {
            val daily = activeSorted.filter { it.type == "debit" || it.type == "cash" }
            val savings = activeSorted.filter { it.type == "savings" || it.type == "deposit" }
            val credit = activeSorted.filter { it.type == "credit" }

            if (daily.isNotEmpty()) {
                item { GroupHeader(stringResource(R.string.cap_group_daily)) }
                itemsIndexed(daily, key = { _, acc -> acc.id }) { _, entity ->
                    AccountCardRow(
                        entity = entity,
                        balanceMinor = uiState.accountBalances[entity.id] ?: entity.initialBalanceMinor,
                        baseCurrency = uiState.baseCurrency,
                        exchangeRates = uiState.exchangeRates,
                        radar = uiState.radarByAccountId[entity.id],
                        locale = locale,
                        onEdit = { onEditAccount(entity) },
                        onSetDefault = { onSetDefaultAccount(entity.id) },
                        onToggleArchive = { onToggleArchiveAccount(entity.id) },
                        onOpenRule = { onOpenRule(entity) },
                        onDelete = { onDeleteAccount(entity) },
                        onQuickAdd = { onOpenQuickAdd(QuickAddPreset(accountFromId = entity.id)) }
                    )
                }
            }
            if (savings.isNotEmpty()) {
                item { GroupHeader(stringResource(R.string.cap_group_savings)) }
                itemsIndexed(savings, key = { _, acc -> acc.id }) { _, entity ->
                    AccountCardRow(
                        entity = entity,
                        balanceMinor = uiState.accountBalances[entity.id] ?: entity.initialBalanceMinor,
                        baseCurrency = uiState.baseCurrency,
                        exchangeRates = uiState.exchangeRates,
                        radar = uiState.radarByAccountId[entity.id],
                        locale = locale,
                        onEdit = { onEditAccount(entity) },
                        onSetDefault = { onSetDefaultAccount(entity.id) },
                        onToggleArchive = { onToggleArchiveAccount(entity.id) },
                        onOpenRule = { onOpenRule(entity) },
                        onDelete = { onDeleteAccount(entity) },
                        onQuickAdd = { onOpenQuickAdd(QuickAddPreset(accountFromId = entity.id)) }
                    )
                }
            }
            if (credit.isNotEmpty()) {
                item { GroupHeader(stringResource(R.string.cap_group_credit)) }
                itemsIndexed(credit, key = { _, acc -> acc.id }) { _, entity ->
                    AccountCardRow(
                        entity = entity,
                        balanceMinor = uiState.accountBalances[entity.id] ?: entity.initialBalanceMinor,
                        baseCurrency = uiState.baseCurrency,
                        exchangeRates = uiState.exchangeRates,
                        radar = uiState.radarByAccountId[entity.id],
                        locale = locale,
                        onEdit = { onEditAccount(entity) },
                        onSetDefault = { onSetDefaultAccount(entity.id) },
                        onToggleArchive = { onToggleArchiveAccount(entity.id) },
                        onOpenRule = { onOpenRule(entity) },
                        onDelete = { onDeleteAccount(entity) },
                        onQuickAdd = { onOpenQuickAdd(QuickAddPreset(accountFromId = entity.id)) }
                    )
                }
            }
            if (uiState.showArchivedAccounts && archived.isNotEmpty()) {
                item { GroupHeader(stringResource(R.string.cap_group_archived)) }
                itemsIndexed(archived, key = { _, acc -> "arch_${acc.id}" }) { _, entity ->
                    AccountCardRow(
                        entity = entity,
                        balanceMinor = uiState.accountBalances[entity.id] ?: entity.initialBalanceMinor,
                        baseCurrency = uiState.baseCurrency,
                        exchangeRates = uiState.exchangeRates,
                        radar = uiState.radarByAccountId[entity.id],
                        locale = locale,
                        onEdit = { onEditAccount(entity) },
                        onSetDefault = { onSetDefaultAccount(entity.id) },
                        onToggleArchive = { onToggleArchiveAccount(entity.id) },
                        onOpenRule = { onOpenRule(entity) },
                        onDelete = { onDeleteAccount(entity) },
                        onQuickAdd = { onOpenQuickAdd(QuickAddPreset(accountFromId = entity.id)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PortfolioAllocationCard(uiState: CapitalUiState, locale: AppLocale) {
    val colors = StrataTheme.colors
    val p = uiState.portfolioSummary
    val currency = uiState.baseCurrency
    val totalPos = max(1L, max(0L, p.liquidMinor) + max(0L, p.savingsMinor) + p.creditDebtMinor)
    val liquidW = max(0L, p.liquidMinor).toFloat() / totalPos.toFloat()
    val savingsW = max(0L, p.savingsMinor).toFloat() / totalPos.toFloat()
    val debtW = p.creditDebtMinor.toFloat() / totalPos.toFloat()

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cap_portfolio_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = pluralStringResource(R.plurals.cap_accounts_count, p.activeCount, p.activeCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.cap_portfolio_net),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                AmountText(
                    text = MoneyFormatter.formatMinor(p.netAccountsMinor, currency, locale),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                if (uiState.missingRateCurrencies.isNotEmpty()) {
                    StrataBadge(
                        text = stringResource(
                            R.string.cap_missing_rates_banner,
                            uiState.missingRateCurrencies.joinToString(", ")
                        ),
                        containerColor = colors.radarWarn.copy(alpha = 0.16f),
                        contentColor = colors.radarWarn
                    )
                }
            }

            Row(
                modifier =
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.bgElevated),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (liquidW > 0f) {
                    Box(modifier = Modifier.weight(liquidW).height(8.dp).background(colors.accentBrand))
                }
                if (savingsW > 0f) {
                    Box(modifier = Modifier.weight(savingsW).height(8.dp).background(colors.goalEnvelope))
                }
                if (debtW > 0f) {
                    Box(modifier = Modifier.weight(debtW).height(8.dp).background(colors.moneyExpense))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AllocationStatTile(
                    label = stringResource(R.string.cap_portfolio_liquid),
                    amountMinor = p.liquidMinor,
                    sharePct = p.liquidShare,
                    currency = currency,
                    dotColor = colors.accentBrand,
                    locale = locale,
                    modifier = Modifier.weight(1f)
                )
                AllocationStatTile(
                    label = stringResource(R.string.cap_portfolio_savings),
                    amountMinor = p.savingsMinor,
                    sharePct = p.savingsShare,
                    currency = currency,
                    dotColor = colors.goalEnvelope,
                    locale = locale,
                    modifier = Modifier.weight(1f)
                )
                AllocationStatTile(
                    label = stringResource(R.string.cap_portfolio_debt),
                    amountMinor = p.creditDebtMinor,
                    sharePct = p.debtShare,
                    currency = currency,
                    dotColor = colors.moneyExpense,
                    locale = locale,
                    modifier = Modifier.weight(1f)
                )
            }

            if (p.hasCreditCards) {
                Text(
                    text =
                    stringResource(
                        R.string.cap_portfolio_credit_avail,
                        MoneyFormatter.formatMinor(p.creditAvailableMinor, currency, locale)
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun AllocationStatTile(
    label: String,
    amountMinor: Long,
    sharePct: Int,
    currency: String,
    dotColor: Color,
    locale: AppLocale,
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
            Text(
                text = "$label · $sharePct%",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        AmountText(
            text = MoneyFormatter.formatMinor(amountMinor, currency, locale),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun AccountCardRow(
    entity: AccountEntity,
    balanceMinor: Long,
    baseCurrency: String = "RUB",
    exchangeRates: ExchangeRatesConfig? = null,
    radar: PromoRadarInfo?,
    locale: AppLocale,
    reorderMode: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onEdit: () -> Unit,
    onSetDefault: () -> Unit,
    onToggleArchive: () -> Unit,
    onOpenRule: () -> Unit,
    onDelete: () -> Unit,
    onQuickAdd: () -> Unit
) {
    val colors = StrataTheme.colors
    val type = AccountType.fromWireName(entity.type)
    var menuOpen by remember { mutableStateOf(false) }

    val subtitleParts =
        buildList {
            add(stringResource(accountTypeLabelRes(type)))
            entity.bankName?.takeIf { it.isNotBlank() }?.let { add(it) }
            entity.last4Digits?.takeIf { it.length == 4 }?.let { add("••$it") }
        }

    FrostedGlassCard(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(enabled = !reorderMode) {
            onEdit()
        },
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = accountTypeIcon(type),
                            contentDescription = null,
                            tint = if (entity.isActive) colors.accentBrand else colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entity.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (entity.isDefault) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = stringResource(R.string.cap_primary_badge),
                                tint = colors.radarWarn,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        radar?.let { info ->
                            val (bg, fg) = radarToneColors(info.status)
                            StrataBadge(
                                text = CapitalLogic.formatRatePercentBadge(info.effectiveRate, locale),
                                containerColor = bg,
                                contentColor = fg
                            )
                        }
                    }
                    Text(
                        text = subtitleParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (reorderMode) {
                    Row {
                        IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = stringResource(R.string.cap_move_up),
                                tint = if (canMoveUp) colors.textPrimary else colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = stringResource(R.string.cap_move_down),
                                tint = if (canMoveDown) colors.textPrimary else colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.End) {
                        AmountText(
                            text = MoneyFormatter.formatMinor(balanceMinor, entity.currency, locale),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (balanceMinor < 0L) colors.moneyExpense else colors.textPrimary
                        )
                        if (!entity.currency.equals(baseCurrency, ignoreCase = true)) {
                            val conv =
                                CurrencyConverter.convertMinorAmount(
                                    amountMinor = balanceMinor,
                                    fromCurrency = entity.currency,
                                    toCurrency = baseCurrency,
                                    config = exchangeRates
                                )
                            if (conv.missingRate) {
                                Text(
                                    text = stringResource(R.string.cap_no_rate),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.radarWarn
                                )
                            } else {
                                AmountText(
                                    text = "≈ ${MoneyFormatter.formatMinor(conv.amountMinor, baseCurrency, locale)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }
            }

            if (type == AccountType.CREDIT && entity.creditLimitMinor > 0L) {
                val financeAcc =
                    app.strata.core.finance.FinanceAccount(
                        id = entity.id,
                        name = entity.name,
                        type = type,
                        initialBalanceMinor = entity.initialBalanceMinor,
                        creditLimitMinor = entity.creditLimitMinor,
                        isActive = entity.isActive
                    )
                val avail = BalancesEngine.computeCreditCardAvailable(financeAcc, balanceMinor)
                val ratio = (avail.toDouble() / entity.creditLimitMinor.toDouble()).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StrataProgressBar(progress = ratio, color = colors.accentBrand, height = 5.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text =
                            stringResource(
                                R.string.cap_credit_avail_short,
                                MoneyFormatter.formatMinor(avail, entity.currency, locale),
                                MoneyFormatter.formatMinor(entity.creditLimitMinor, entity.currency, locale)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        entity.creditPaymentDueDay?.let { dueDay ->
                            Text(
                                text = stringResource(R.string.cap_credit_due_day, dueDay),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    if (!entity.creditGraceEndDate.isNullOrBlank() || (entity.creditMinPaymentMinor ?: 0L) > 0L) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            entity.creditGraceEndDate?.takeIf { it.isNotBlank() }?.let { grace ->
                                Text(
                                    text = stringResource(R.string.cap_credit_grace_until, grace),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.radarWarn
                                )
                            }
                            entity.creditMinPaymentMinor?.takeIf { it > 0L }?.let { minPay ->
                                Text(
                                    text =
                                    stringResource(
                                        R.string.cap_credit_min_pay,
                                        MoneyFormatter.formatMinor(minPay, entity.currency, locale)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }
            }

            if (!reorderMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (entity.isActive) {
                            Surface(
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onQuickAdd),
                                shape = RoundedCornerShape(10.dp),
                                color = colors.bgElevated,
                                border = BorderStroke(1.dp, colors.borderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = colors.accentBrand,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.cap_quick_op),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                        if (entity.isActive && type != AccountType.CREDIT && type != AccountType.CASH) {
                            Surface(
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpenRule),
                                shape = RoundedCornerShape(10.dp),
                                color = colors.bgElevated,
                                border = BorderStroke(1.dp, colors.borderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Percent,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.cap_yield_rule),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cap_more_actions),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = colors.bgSurface
                        ) {
                            if (entity.isActive && !entity.isDefault) {
                                DropdownMenuItem(
                                    text = {
                                        Text(stringResource(R.string.cap_set_primary), color = colors.textPrimary)
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Star, null, tint = colors.radarWarn) },
                                    onClick = {
                                        menuOpen = false
                                        onSetDefault()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cap_edit), color = colors.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.textSecondary) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (entity.isActive) R.string.cap_archive else R.string.cap_restore
                                        ),
                                        color = colors.textPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (entity.isActive) Icons.Rounded.Archive else Icons.Rounded.Unarchive,
                                        null,
                                        tint = colors.textSecondary
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onToggleArchive()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cap_delete), color = colors.moneyExpense) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = colors.moneyExpense)
                                },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriesTabContent(
    uiState: CapitalUiState,
    locale: AppLocale,
    onSelectCategoryKind: (String) -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (CategoryEntity) -> Unit,
    onChangeIcon: (CategoryEntity) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit
) {
    val colors = StrataTheme.colors
    val visibleCats =
        remember(uiState.categoryEntities, uiState.categoryKind) {
            uiState.categoryEntities.filter { it.kind == uiState.categoryKind }
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StrataSegmentedPill(
                    label = stringResource(R.string.cap_cat_expenses),
                    selected = uiState.categoryKind == "expense",
                    onClick = { onSelectCategoryKind("expense") },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.cap_cat_income),
                    selected = uiState.categoryKind == "income",
                    onClick = { onSelectCategoryKind("income") },
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onAddCategory),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accentBrand
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cap_add_category),
                            tint = colors.textOnAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (uiState.categoryKind == "expense" && uiState.monthlyBudgetLimitMinor > 0L) {
            item {
                val ratio =
                    (uiState.monthlyBudgetSpentMinor.toDouble() / uiState.monthlyBudgetLimitMinor.toDouble())
                        .toFloat()
                        .coerceIn(0f, 1f)
                val over = uiState.monthlyBudgetSpentMinor > uiState.monthlyBudgetLimitMinor
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.cap_budget_summary_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            if (over) {
                                StrataBadge(
                                    text = stringResource(R.string.cap_budget_over),
                                    containerColor = colors.moneyExpense.copy(alpha = 0.16f),
                                    contentColor = colors.moneyExpense
                                )
                            }
                        }
                        AmountText(
                            text =
                            stringResource(
                                R.string.cap_budget_spent_of,
                                MoneyFormatter.formatMinor(
                                    uiState.monthlyBudgetSpentMinor,
                                    uiState.baseCurrency,
                                    locale
                                ),
                                MoneyFormatter.formatMinor(
                                    uiState.monthlyBudgetLimitMinor,
                                    uiState.baseCurrency,
                                    locale
                                )
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (over) colors.moneyExpense else colors.textSecondary
                        )
                        StrataProgressBar(
                            progress = ratio,
                            color = if (over) colors.moneyExpense else colors.accentBrand,
                            height = 7.dp
                        )
                    }
                }
            }
        }

        if (visibleCats.isEmpty()) {
            item {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.cap_categories_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            itemsIndexed(visibleCats, key = { _, category -> category.id }) { _, cat ->
                CategoryRowCard(
                    entity = cat,
                    breakdown = uiState.categoryBreakdownById[cat.id],
                    baseCurrency = uiState.baseCurrency,
                    locale = locale,
                    onEdit = { onEditCategory(cat) },
                    onChangeIcon = { onChangeIcon(cat) },
                    onDelete = { onDeleteCategory(cat) }
                )
            }
        }
    }
}

@Composable
private fun CategoryRowCard(
    entity: CategoryEntity,
    breakdown: CategoryBreakdownItem?,
    baseCurrency: String,
    locale: AppLocale,
    onEdit: () -> Unit,
    onChangeIcon: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    var menuOpen by remember { mutableStateOf(false) }

    FrostedGlassCard(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onEdit),
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onChangeIcon),
                    shape = CircleShape,
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForCategory(entity.icon, entity.name),
                            contentDescription = stringResource(R.string.cap_change_icon),
                            tint = colors.accentBrand,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entity.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (entity.isPassive) {
                            StrataBadge(
                                text = stringResource(R.string.cap_passive_badge),
                                containerColor = colors.accentBrand.copy(alpha = 0.14f),
                                contentColor = colors.accentBrand
                            )
                        }
                    }
                    entity.hint?.takeIf { it.isNotBlank() }?.let { hint ->
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cap_more_actions),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = colors.bgSurface
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cap_edit), color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.textSecondary) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cap_change_icon), color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(iconForCategory(entity.icon, entity.name), null, tint = colors.textSecondary)
                            },
                            onClick = {
                                menuOpen = false
                                onChangeIcon()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cap_delete), color = colors.moneyExpense) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.moneyExpense) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (entity.kind == "expense" && entity.monthlyLimitMinor != null && entity.monthlyLimitMinor!! > 0L) {
                val spent = breakdown?.netSpentMinor ?: 0L
                val limit = entity.monthlyLimitMinor!!
                val ratio = (spent.toDouble() / limit.toDouble()).toFloat().coerceIn(0f, 1f)
                val over = spent > limit
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AmountText(
                            text =
                            stringResource(
                                R.string.cap_budget_spent_of,
                                MoneyFormatter.formatMinor(spent, baseCurrency, locale),
                                MoneyFormatter.formatMinor(limit, baseCurrency, locale)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (over) colors.moneyExpense else colors.textSecondary
                        )
                        if (over) {
                            Text(
                                text = stringResource(R.string.cap_budget_over),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.moneyExpense,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    StrataProgressBar(
                        progress = ratio,
                        color = if (over) colors.moneyExpense else colors.accentBrand,
                        height = 6.dp
                    )
                }
            } else if (entity.kind == "expense") {
                val spent = breakdown?.netSpentMinor ?: 0L
                if (spent > 0L) {
                    AmountText(
                        text = MoneyFormatter.formatMinor(spent, baseCurrency, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.cap_budget_no_limit),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
        }
    }
}

@Composable
internal fun GroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = StrataTheme.colors.textSecondary,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
    )
}

@Composable
internal fun ActionPillButton(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = StrataTheme.colors
    val bg =
        when {
            primary -> colors.accentBrand
            highlighted -> colors.accentBrand.copy(alpha = 0.16f)
            else -> colors.bgElevated
        }
    val fg =
        when {
            primary -> colors.textOnAccent
            highlighted -> colors.accentBrand
            else -> colors.textPrimary
        }
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(
            1.dp,
            if (primary ||
                highlighted
            ) {
                colors.accentBrand.copy(alpha = 0.5f)
            } else {
                colors.borderSubtle
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun accountTypeIcon(type: AccountType): ImageVector = when (type) {
    AccountType.DEBIT -> Icons.Rounded.AccountBalanceWallet
    AccountType.CREDIT -> Icons.Rounded.CreditCard
    AccountType.CASH -> Icons.Rounded.Payments
    AccountType.SAVINGS -> Icons.Rounded.Savings
    AccountType.DEPOSIT -> Icons.Rounded.AccountBalance
}

internal fun accountTypeLabelRes(type: AccountType): Int = when (type) {
    AccountType.DEBIT -> R.string.cap_type_debit
    AccountType.CREDIT -> R.string.cap_type_credit
    AccountType.CASH -> R.string.cap_type_cash
    AccountType.SAVINGS -> R.string.cap_type_savings
    AccountType.DEPOSIT -> R.string.cap_type_deposit
}

@Composable
internal fun radarToneColors(status: PromoRadarStatus): Pair<Color, Color> {
    val colors = StrataTheme.colors
    return when (status) {
        PromoRadarStatus.ACTIVE -> colors.radarOk.copy(alpha = 0.16f) to colors.radarOk
        PromoRadarStatus.EXPIRING_SOON -> colors.radarWarn.copy(alpha = 0.18f) to colors.radarWarn
        PromoRadarStatus.EXPIRED -> colors.radarExpired.copy(alpha = 0.16f) to colors.radarExpired
        PromoRadarStatus.BASE -> colors.bgElevated to colors.textSecondary
    }
}
