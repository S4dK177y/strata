package app.strata.feature.operations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OperationsBulkActionBar(
    selectedCount: Int,
    hasDraftSelected: Boolean,
    categories: List<FinanceCategory>,
    accounts: List<FinanceAccount>,
    onApplyCategory: (String?) -> Unit,
    onApplyAccount: (String) -> Unit,
    onConfirmDrafts: () -> Unit,
    onDeleteSelected: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedCount <= 0) return
    val colors = StrataTheme.colors
    var showCatPicker by remember { mutableStateOf(false) }
    var showAccPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.bgSurface,
        border = BorderStroke(1.dp, colors.borderStrong),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ops_bulk_selected_count, selectedCount),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                IconButton(onClick = onClearSelection, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ops_bulk_cancel),
                        tint = colors.textMuted
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BulkActionPill(
                    icon = Icons.Rounded.Label,
                    label = stringResource(R.string.ops_bulk_category),
                    tint = colors.textPrimary,
                    onClick = { showCatPicker = true }
                )
                if (accounts.isNotEmpty()) {
                    BulkActionPill(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        label = stringResource(R.string.ops_bulk_account),
                        tint = colors.textPrimary,
                        onClick = { showAccPicker = true }
                    )
                }
                if (hasDraftSelected) {
                    BulkActionPill(
                        icon = Icons.Rounded.Check,
                        label = stringResource(R.string.ops_bulk_confirm),
                        tint = colors.moneyIncome,
                        onClick = onConfirmDrafts
                    )
                }
                BulkActionPill(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(R.string.ops_bulk_delete),
                    tint = colors.moneyExpense,
                    onClick = { showDeleteConfirm = true }
                )
            }
        }
    }

    if (showCatPicker) {
        BulkOptionPickerDialog(
            title = stringResource(R.string.ops_bulk_cat_title),
            options =
            listOf(null to stringResource(R.string.ops_no_category)) +
                categories.filter { it.deletedAt == null }.map { it.id to it.name },
            onSelect = {
                onApplyCategory(it)
                showCatPicker = false
            },
            onDismiss = { showCatPicker = false }
        )
    }

    if (showAccPicker) {
        BulkOptionPickerDialog(
            title = stringResource(R.string.ops_bulk_acc_title),
            options =
            accounts.filter { it.deletedAt == null && it.isActive }.map { it.id to "${it.name} (${it.currency})" },
            onSelect = { chosen ->
                if (chosen != null) onApplyAccount(chosen)
                showAccPicker = false
            },
            onDismiss = { showAccPicker = false }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.bgSurface,
            title = {
                Text(
                    text = stringResource(R.string.ops_bulk_del_title, selectedCount),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.ops_bulk_del_body),
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSelected()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.ops_bulk_delete),
                        color = colors.moneyExpense,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.ops_bulk_cancel))
                }
            }
        )
    }
}

@Composable
private fun BulkActionPill(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val colors = StrataTheme.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = colors.bgElevated,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}

@Composable
private fun BulkOptionPickerDialog(
    title: String,
    options: List<Pair<String?, String>>,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(title, color = colors.textPrimary) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                items(options) { (id, label) ->
                    Row(
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(id) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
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
