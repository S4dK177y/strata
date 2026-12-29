package app.strata.feature.operations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.data.TransactionSplitDraftInput
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.AmountCalculator
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.FinanceCategory
import app.strata.core.model.AppLocale
import java.util.UUID
import kotlin.math.abs

internal data class SplitDraftRow(
    val key: String = UUID.randomUUID().toString(),
    val categoryId: String? = null,
    val amountInput: String = "",
    val comment: String = ""
)

internal data class SplitRowsSummary(
    val parsedAmounts: List<Long?>,
    val sumMinor: Long,
    val allRowsValid: Boolean,
    val remainderMinor: Long?,
    val matched: Boolean
) {
    fun toDraftInputs(rows: List<SplitDraftRow>): List<TransactionSplitDraftInput> =
        rows.mapIndexedNotNull { idx, row ->
            val minor = parsedAmounts.getOrNull(idx) ?: return@mapIndexedNotNull null
            TransactionSplitDraftInput(
                categoryId = row.categoryId,
                amountMinor = minor,
                comment = row.comment.trim()
            )
        }
}

internal fun computeSplitRowsSummary(rows: List<SplitDraftRow>, totalMinor: Long?): SplitRowsSummary {
    val parsed = rows.map { AmountCalculator.evaluateAmountExpression(it.amountInput) }
    val allValid =
        rows.size in 2..BalancesEngine.MAX_TRANSACTION_SPLITS &&
            parsed.all { it != null && it > 0L }
    val sum = parsed.sumOf { if (it != null && it > 0L) it else 0L }
    val rem = totalMinor?.let { it - sum }
    val matched = allValid && totalMinor != null && totalMinor > 0L && sum == totalMinor
    return SplitRowsSummary(
        parsedAmounts = parsed,
        sumMinor = sum,
        allRowsValid = allValid,
        remainderMinor = rem,
        matched = matched
    )
}

@Composable
internal fun ReceiptSplitToggleChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = StrataTheme.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = colors.bgSurface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.CallSplit,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.ops_split_toggle_on),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }
    }
}

internal fun seedSplitRows(
    existingRows: List<SplitDraftRow>,
    amountInput: String,
    categoryId: String?
): List<SplitDraftRow> {
    if (existingRows.size >= 2) return existingRows
    val total = AmountCalculator.evaluateAmountExpression(amountInput)
    val half = total?.takeIf { it >= 2L }?.div(2L)
    val rest = if (total != null && half != null) total - half else null
    return listOf(
        SplitDraftRow(
            categoryId = categoryId,
            amountInput = half?.let { QuickAddFormLogic.minorToEditableInput(it) }.orEmpty()
        ),
        SplitDraftRow(
            categoryId = null,
            amountInput = rest?.let { QuickAddFormLogic.minorToEditableInput(it) }.orEmpty()
        )
    )
}

@Composable
internal fun ReceiptSplitEditorSection(
    rows: List<SplitDraftRow>,
    categories: List<FinanceCategory>,
    totalMinor: Long?,
    currency: String,
    locale: AppLocale,
    onRowsChange: (List<SplitDraftRow>) -> Unit,
    onDisableSplit: () -> Unit
) {
    val colors = StrataTheme.colors
    val summary = remember(rows, totalMinor) { computeSplitRowsSummary(rows, totalMinor) }
    var pickingForKey by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.CallSplit,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.ops_split_title, rows.size),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            TextButton(onClick = onDisableSplit) {
                Text(
                    text = stringResource(R.string.ops_split_toggle_off),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }
        }

        rows.forEach { row ->
            val catName =
                row.categoryId?.let { id -> categories.firstOrNull { it.id == id }?.name }
                    ?: stringResource(R.string.ops_no_category)
            SplitRowCard(
                row = row,
                categoryName = catName,
                canRemove = rows.size > 2,
                onPickCategory = { pickingForKey = row.key },
                onAmountChange = { raw ->
                    val clean = QuickAddFormLogic.sanitizeAmountInput(raw)
                    onRowsChange(rows.map { if (it.key == row.key) it.copy(amountInput = clean) else it })
                },
                onCommentChange = { text ->
                    if (text.length <= 500) {
                        onRowsChange(rows.map { if (it.key == row.key) it.copy(comment = text) else it })
                    }
                },
                onRemove = {
                    onRowsChange(rows.filterNot { it.key == row.key })
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (rows.size < BalancesEngine.MAX_TRANSACTION_SPLITS) {
                    TextButton(
                        onClick = {
                            val seed =
                                summary.remainderMinor?.takeIf { it > 0L }?.let {
                                    QuickAddFormLogic.minorToEditableInput(it)
                                }.orEmpty()
                            onRowsChange(rows + SplitDraftRow(amountInput = seed))
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            text = stringResource(R.string.ops_split_add_row),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (summary.remainderMinor != null && summary.remainderMinor > 0L && rows.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            val last = rows.last()
                            val current = AmountCalculator.evaluateAmountExpression(last.amountInput) ?: 0L
                            val nextAmt = QuickAddFormLogic.minorToEditableInput(current + summary.remainderMinor)
                            onRowsChange(rows.dropLast(1) + last.copy(amountInput = nextAmt))
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.ops_split_fill_remainder),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        val statusColor =
            when {
                summary.matched -> colors.moneyIncome
                summary.remainderMinor != null && summary.remainderMinor < 0L -> colors.moneyExpense
                else -> colors.radarWarn
            }
        val statusText =
            when {
                summary.matched -> stringResource(R.string.ops_split_matched)
                summary.remainderMinor != null && summary.remainderMinor < 0L ->
                    stringResource(
                        R.string.ops_split_over,
                        MoneyFormatter.formatMinor(abs(summary.remainderMinor), currency, locale)
                    )
                summary.remainderMinor != null ->
                    stringResource(
                        R.string.ops_split_remaining,
                        MoneyFormatter.formatMinor(summary.remainderMinor, currency, locale)
                    )
                else -> stringResource(R.string.ops_split_enter_total)
            }
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = statusColor
        )
    }

    val targetKey = pickingForKey
    if (targetKey != null) {
        SplitCategoryPickerDialog(
            categories = categories,
            selectedId = rows.firstOrNull { it.key == targetKey }?.categoryId,
            onSelect = { chosen ->
                onRowsChange(rows.map { if (it.key == targetKey) it.copy(categoryId = chosen) else it })
                pickingForKey = null
            },
            onDismiss = { pickingForKey = null }
        )
    }
}

@Composable
private fun SplitRowCard(
    row: SplitDraftRow,
    categoryName: String,
    canRemove: Boolean,
    onPickCategory: () -> Unit,
    onAmountChange: (String) -> Unit,
    onCommentChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val colors = StrataTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.bgSurface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.bgElevated,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = onPickCategory)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = row.amountInput,
                    onValueChange = onAmountChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ops_split_amount_hint),
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.width(104.dp)
                )
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.ops_split_remove_row),
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            OutlinedTextField(
                value = row.comment,
                onValueChange = onCommentChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.ops_split_note_hint),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SplitCategoryPickerDialog(
    categories: List<FinanceCategory>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    val options = listOf(null to stringResource(R.string.ops_no_category)) + categories.map { it.id to it.name }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = {
            Text(
                text = stringResource(R.string.ops_filters_category),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                items(options) { (id, label) ->
                    val isSelected = id == selectedId
                    Row(
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(id) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) colors.accentBrand else colors.textPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ops_bulk_cancel))
            }
        }
    )
}
