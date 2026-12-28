package app.strata.feature.plans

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataProgressBar
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.GoalPortfolioItem
import app.strata.core.finance.GoalPriority
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun GoalsSection(
    uiState: PlansUiState,
    locale: AppLocale,
    onAdd: () -> Unit,
    onEdit: (FinanceGoal) -> Unit,
    onOpenTransfer: (String?) -> Unit,
    onToggleArchive: (String) -> Unit,
    onToggleShowArchived: () -> Unit,
    onDelete: (FinanceGoal) -> Unit,
    onOpenQuickAdd: (QuickAddPreset) -> Unit
) {
    val colors = StrataTheme.colors
    val summary = uiState.goalsSummary

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.goal_summary_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(
                                R.string.goal_achieved_count,
                                summary.achievedCount,
                                summary.activeCount
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    AmountText(
                        text =
                        stringResource(
                            R.string.goal_saved_of,
                            MoneyFormatter.formatMinor(summary.totalSavedMinor, uiState.baseCurrency, locale),
                            MoneyFormatter.formatMinor(summary.totalTargetMinor, uiState.baseCurrency, locale)
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    StrataProgressBar(
                        progress = summary.overallProgress.toFloat(),
                        color = colors.goalEnvelope,
                        height = 7.dp
                    )
                    Text(
                        text =
                        stringResource(
                            R.string.goal_monthly_plan,
                            MoneyFormatter.formatMinor(summary.totalMonthlyPlanMinor, uiState.baseCurrency, locale)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlansActionPill(
                    icon = Icons.Rounded.Add,
                    label = stringResource(R.string.goal_add),
                    primary = true,
                    onClick = onAdd
                )
                if (summary.activeItems.size >= 2) {
                    PlansActionPill(
                        icon = Icons.Rounded.SwapHoriz,
                        label = stringResource(R.string.goal_transfer),
                        primary = false,
                        onClick = { onOpenTransfer(null) }
                    )
                }
            }
        }

        if (summary.storageAllocation.isNotEmpty()) {
            item {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.goal_allocation_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        summary.storageAllocation.values.forEach { alloc ->
                            val currency = uiState.accountCurrencies[alloc.accountId] ?: uiState.baseCurrency
                            val over = alloc.freeMinor < 0L
                            val ratio =
                                if (alloc.accountBalanceMinor > 0L) {
                                    (alloc.allocatedMinor.toDouble() / alloc.accountBalanceMinor.toDouble()).toFloat()
                                } else {
                                    1f
                                }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = alloc.accountName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textPrimary
                                    )
                                    AmountText(
                                        text = MoneyFormatter.formatMinor(alloc.accountBalanceMinor, currency, locale),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                StrataProgressBar(
                                    progress = ratio,
                                    color = if (over) colors.moneyExpense else colors.goalEnvelope,
                                    height = 5.dp
                                )
                                Text(
                                    text =
                                    if (over) {
                                        stringResource(
                                            R.string.goal_allocation_over,
                                            MoneyFormatter.formatMinor(abs(alloc.freeMinor), currency, locale)
                                        )
                                    } else {
                                        stringResource(
                                            R.string.goal_allocation_line,
                                            MoneyFormatter.formatMinor(alloc.allocatedMinor, currency, locale),
                                            MoneyFormatter.formatMinor(alloc.freeMinor, currency, locale)
                                        )
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (over) colors.moneyExpense else colors.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (summary.activeItems.isEmpty()) {
            item {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.goal_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(summary.activeItems, key = { it.goal.id }) { item ->
                val currency =
                    item.goal.storageAccountId?.let { uiState.accountCurrencies[it] } ?: uiState.baseCurrency
                GoalCard(
                    item = item,
                    currency = currency,
                    locale = locale,
                    canTransfer = summary.activeItems.size >= 2,
                    onEdit = { onEdit(item.goal) },
                    onContribute = { onOpenQuickAdd(PlansLogic.buildGoalContributePreset(item, uiState.accounts)) },
                    onTransfer = { onOpenTransfer(item.goal.id) },
                    onToggleArchive = { onToggleArchive(item.goal.id) },
                    onDelete = { onDelete(item.goal) }
                )
            }
        }

        if (summary.archivedItems.isNotEmpty()) {
            item {
                Row(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleShowArchived)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.goal_archived_header, summary.archivedItems.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                    Icon(
                        imageVector =
                        if (uiState.showArchivedGoals) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                }
            }
            if (uiState.showArchivedGoals) {
                items(summary.archivedItems, key = { "arch_${it.goal.id}" }) { item ->
                    val currency =
                        item.goal.storageAccountId?.let { uiState.accountCurrencies[it] } ?: uiState.baseCurrency
                    GoalCard(
                        item = item,
                        currency = currency,
                        locale = locale,
                        canTransfer = false,
                        onEdit = { onEdit(item.goal) },
                        onContribute = {},
                        onTransfer = {},
                        onToggleArchive = { onToggleArchive(item.goal.id) },
                        onDelete = { onDelete(item.goal) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalCard(
    item: GoalPortfolioItem,
    currency: String,
    locale: AppLocale,
    canTransfer: Boolean,
    onEdit: () -> Unit,
    onContribute: () -> Unit,
    onTransfer: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    val goal = item.goal
    val env = item.envelope
    var menuOpen by remember { mutableStateOf(false) }

    val (priorityBg, priorityFg) =
        when (goal.priority) {
            GoalPriority.HIGH -> colors.moneyExpense.copy(alpha = 0.16f) to colors.moneyExpense
            GoalPriority.MEDIUM -> colors.radarWarn.copy(alpha = 0.16f) to colors.radarWarn
            GoalPriority.LOW -> colors.bgElevated to colors.textSecondary
        }

    FrostedGlassCard(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onEdit),
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StrataBadge(
                            text = stringResource(goalPriorityLabelRes(goal.priority)),
                            containerColor = priorityBg,
                            contentColor = priorityFg
                        )
                        item.storageAccount?.let { acc ->
                            val rateSuffix =
                                if (env.effectiveRate > 0.0) {
                                    " · ${((env.effectiveRate * 1000).roundToInt() / 10.0)}%"
                                } else {
                                    ""
                                }
                            StrataBadge(
                                text = "${acc.name}$rateSuffix",
                                containerColor = colors.bgElevated,
                                contentColor = colors.textSecondary
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.plans_more),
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
                            text = { Text(stringResource(R.string.plans_edit), color = colors.textPrimary) },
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
                                        if (goal.isArchived) R.string.goal_restore else R.string.goal_archive
                                    ),
                                    color = colors.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (goal.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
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
                            text = { Text(stringResource(R.string.plans_delete), color = colors.moneyExpense) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.moneyExpense) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AmountText(
                    text =
                    stringResource(
                        R.string.goal_saved_of,
                        MoneyFormatter.formatMinor(env.currentMinor, currency, locale),
                        MoneyFormatter.formatMinor(goal.targetAmountMinor, currency, locale)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "${(env.progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (env.isAchieved) colors.radarOk else colors.goalEnvelope
                )
            }

            StrataProgressBar(
                progress = env.progress.toFloat(),
                color = if (env.isAchieved) colors.radarOk else colors.goalEnvelope,
                height = 7.dp
            )

            val nperLine =
                when {
                    env.isAchieved -> stringResource(R.string.goal_achieved)
                    env.monthsToGoal != null && env.estimatedYearMonth != null -> {
                        val months = env.monthsToGoal!!
                        val mLabel = pluralStringResource(R.plurals.goal_months, months, months)
                        "$mLabel · ${PlansLogic.formatYearMonth(env.estimatedYearMonth!!, locale)}"
                    }
                    else -> stringResource(R.string.goal_nper_no_plan)
                }
            Text(
                text = nperLine,
                style = MaterialTheme.typography.labelSmall,
                color = if (env.isAchieved) colors.radarOk else colors.textSecondary
            )

            if (!goal.isArchived) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlansActionPill(
                        icon = Icons.Rounded.Add,
                        label = stringResource(R.string.goal_contribute),
                        primary = true,
                        onClick = onContribute
                    )
                    if (canTransfer) {
                        PlansActionPill(
                            icon = Icons.Rounded.SwapHoriz,
                            label = stringResource(R.string.goal_transfer),
                            primary = false,
                            onClick = onTransfer
                        )
                    }
                }
            }
        }
    }
}

internal fun goalPriorityLabelRes(priority: GoalPriority): Int = when (priority) {
    GoalPriority.HIGH -> R.string.goal_priority_high
    GoalPriority.MEDIUM -> R.string.goal_priority_medium
    GoalPriority.LOW -> R.string.goal_priority_low
}
