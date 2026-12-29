package app.strata.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.FinanceTransaction
import app.strata.core.model.AppLocale
import app.strata.core.model.DashboardSectionId
import app.strata.feature.operations.R as OpsR

@Composable
internal fun dashboardSectionTitle(sectionId: DashboardSectionId): String = when (sectionId) {
    DashboardSectionId.ANALYTICS_KPIS -> stringResource(R.string.overview_layout_section_analytics_kpis)
    DashboardSectionId.CASHFLOW_TREND -> stringResource(R.string.overview_layout_section_cashflow_trend)
    DashboardSectionId.CATEGORY_BREAKDOWN -> stringResource(R.string.overview_layout_section_category_breakdown)
    DashboardSectionId.ACCOUNTS -> stringResource(R.string.overview_layout_section_accounts)
    DashboardSectionId.RECENT_OPERATIONS -> stringResource(R.string.overview_layout_section_recent_operations)
}

@Composable
internal fun OverviewLayoutToolbarRow(
    editingLayout: Boolean,
    onToggleEditing: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onToggleEditing,
                shape = RoundedCornerShape(999.dp),
                color = if (editingLayout) colors.accentBrand else colors.bgGlass,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (editingLayout) colors.accentBrand else colors.borderSubtle
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (editingLayout) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                        contentDescription = null,
                        tint = if (editingLayout) colors.textOnAccent else colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            if (editingLayout) R.string.overview_layout_done else R.string.overview_layout_order
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (editingLayout) colors.textOnAccent else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (editingLayout) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = colors.bgElevated,
                border = BorderStroke(1.dp, colors.accentBrand.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.overview_layout_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onReset) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = colors.accentBrand,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.overview_layout_reset),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentBrand,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OverviewEditableSectionContainer(
    sectionTitle: String,
    isFirst: Boolean,
    isLast: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = StrataTheme.colors
    val moveUpDesc = stringResource(R.string.overview_layout_move_up, sectionTitle)
    val moveDownDesc = stringResource(R.string.overview_layout_move_down, sectionTitle)
    val borderColor = colors.borderStrong

    Box(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 1.5.dp.toPx()
            val dashPx = 7.dp.toPx()
            val gapPx = 5.dp.toPx()
            val radiusPx = 22.dp.toPx()
            drawRoundRect(
                color = borderColor,
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(
                    width = strokePx,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f)
                )
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = !isFirst,
                        modifier = Modifier
                            .size(34.dp)
                            .semantics { contentDescription = moveUpDesc }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = moveUpDesc,
                            tint = if (isFirst) colors.textMuted.copy(alpha = 0.35f) else colors.textPrimary
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = !isLast,
                        modifier = Modifier
                            .size(34.dp)
                            .semantics { contentDescription = moveDownDesc }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = moveDownDesc,
                            tint = if (isLast) colors.textMuted.copy(alpha = 0.35f) else colors.textPrimary
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
internal fun OverviewAccountsSection(
    snapshot: OverviewSnapshot,
    accountCurrencies: Map<String, String>,
    locale: AppLocale,
    onCreateAccountClick: () -> Unit,
    onOpenCapital: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.overview_accounts_title, snapshot.accountsCount),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = StrataTheme.colors.textPrimary
        )
        if (snapshot.accounts.isEmpty()) {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.overview_accounts_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StrataTheme.colors.textSecondary
                    )
                    StrataSecondaryButton(
                        text = stringResource(OpsR.string.qa_create_account),
                        onClick = onCreateAccountClick
                    )
                }
            }
        } else {
            snapshot.accounts.forEach { acc ->
                AccountPreviewRow(
                    account = acc,
                    balanceMinor = snapshot.balances[acc.id] ?: acc.initialBalanceMinor,
                    currency = accountCurrencies[acc.id] ?: snapshot.baseCurrency,
                    baseCurrency = snapshot.baseCurrency,
                    exchangeRates = snapshot.exchangeRates,
                    radar = snapshot.savingsRadarByAccount[acc.id],
                    locale = locale,
                    onClick = onOpenCapital
                )
            }
        }
    }
}

@Composable
internal fun OverviewRecentSection(
    snapshot: OverviewSnapshot,
    categoryNames: Map<String, String>,
    accountNames: Map<String, String>,
    accountCurrencies: Map<String, String>,
    locale: AppLocale,
    showEmptyState: Boolean,
    onSeeAllTransactions: () -> Unit,
    onEditTransaction: (FinanceTransaction) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.overview_recent_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = StrataTheme.colors.textPrimary
            )
            if (snapshot.recentTransactions.isNotEmpty()) {
                TextButton(onClick = onSeeAllTransactions) {
                    Text(
                        text = stringResource(R.string.overview_see_all),
                        color = StrataTheme.colors.accentBrand
                    )
                }
            }
        }
        if (snapshot.recentTransactions.isEmpty()) {
            if (showEmptyState) {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.overview_recent_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StrataTheme.colors.textSecondary
                    )
                }
            }
        } else {
            snapshot.recentTransactions.forEach { tx ->
                val activeSplits = tx.splits.filter { it.deletedAt == null }
                val isSplit = activeSplits.size >= 2
                val splitNames =
                    if (isSplit) {
                        activeSplits.mapNotNull { sp -> sp.categoryId?.let { categoryNames[it] } }
                            .distinct()
                            .take(2)
                    } else {
                        emptyList()
                    }
                val resolvedCategoryName =
                    if (isSplit) {
                        splitNames.joinToString(", ").ifBlank { null }
                    } else {
                        tx.categoryId?.let { categoryNames[it] }
                    }
                val resolvedIconKey =
                    if (isSplit) {
                        activeSplits.firstOrNull()?.categoryId?.let { snapshot.categoryIcons[it] }
                    } else {
                        tx.categoryId?.let { snapshot.categoryIcons[it] }
                    }
                RecentTransactionRow(
                    tx = tx,
                    currency = tx.accountFromId?.let { accountCurrencies[it] } ?: snapshot.baseCurrency,
                    baseCurrency = snapshot.baseCurrency,
                    exchangeRates = snapshot.exchangeRates,
                    categoryName = resolvedCategoryName,
                    categoryIconKey = resolvedIconKey,
                    accountFromName = tx.accountFromId?.let { accountNames[it] },
                    accountToName = tx.accountToId?.let { accountNames[it] },
                    locale = locale,
                    onClick = { onEditTransaction(tx) }
                )
            }
        }
    }
}
