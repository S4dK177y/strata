package app.strata.finance

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataTheme
import app.strata.core.network.ImportBackupResponseDto

private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024

@Composable
internal fun BackupRestoreTrigger(
    secState: SecurityUiState,
    onFileLoaded: (fileName: String, rawJson: String) -> Unit,
    onError: (String) -> Unit,
    onStrategyChange: (String) -> Unit,
    onRestoreProfileChange: (Boolean) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tooLargeMsg = stringResource(R.string.backup_restore_too_large)
    val invalidFileMsg = stringResource(R.string.backup_restore_invalid_file)

    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            runCatching {
                val resolver = context.contentResolver
                val name =
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: "strata-backup.json"
                val bytes =
                    resolver.openInputStream(uri)?.use { stream ->
                        val out = stream.readBytes()
                        if (out.size > MAX_BACKUP_BYTES) {
                            throw IllegalStateException(tooLargeMsg)
                        }
                        out
                    } ?: throw IllegalStateException(invalidFileMsg)
                onFileLoaded(name, bytes.decodeToString())
            }.onFailure { err ->
                onError(err.message ?: invalidFileMsg)
            }
        }

    StrataSecondaryButton(
        text = stringResource(R.string.backup_restore_button),
        onClick = { launcher.launch(arrayOf("application/json", "text/plain", "*/*")) },
        modifier = Modifier.fillMaxWidth()
    )

    if (secState.backupFileName != null || secState.backupBusy) {
        BackupRestoreDialog(
            secState = secState,
            onStrategyChange = onStrategyChange,
            onRestoreProfileChange = onRestoreProfileChange,
            onApply = onApply,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupRestoreDialog(
    secState: SecurityUiState,
    onStrategyChange: (String) -> Unit,
    onRestoreProfileChange: (Boolean) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    val preview = secState.backupPreview
    val hasChanges =
        preview != null &&
            (
                preview.summary.toCreate > 0 ||
                    preview.summary.toUpdate > 0 ||
                    preview.summary.profileWillUpdate
                )

    AlertDialog(
        onDismissRequest = { if (!secState.backupBusy) onDismiss() },
        containerColor = colors.bgSurface,
        icon = { Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = colors.accentBrand) },
        title = {
            Text(
                text = stringResource(R.string.backup_restore_title),
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                secState.backupFileName?.let { fname ->
                    Text(
                        text = fname,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = stringResource(R.string.backup_restore_strategy_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val strategies =
                        listOf(
                            "skip_existing" to stringResource(R.string.backup_restore_strategy_skip),
                            "prefer_newer" to stringResource(R.string.backup_restore_strategy_newer),
                            "overwrite_existing" to stringResource(R.string.backup_restore_strategy_overwrite)
                        )
                    strategies.forEach { (key, label) ->
                        val selected = secState.backupStrategy == key
                        Surface(
                            onClick = { if (!secState.backupBusy) onStrategyChange(key) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) colors.accentBrand else colors.bgElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentBrand else colors.borderSubtle
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) colors.textOnAccent else colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.backup_restore_profile_toggle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(
                        checked = secState.backupRestoreProfile,
                        onCheckedChange = { if (!secState.backupBusy) onRestoreProfileChange(it) }
                    )
                }

                if (secState.backupBusy) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.backup_restore_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }

                secState.backupError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.moneyExpense
                    )
                }

                preview?.let { p ->
                    BackupPreviewCountsGrid(p)
                    if (p.warnings.isNotEmpty()) {
                        Text(
                            text = p.warnings.take(3).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.radarWarn
                        )
                    }
                    if (p.errors.isNotEmpty()) {
                        Text(
                            text = p.errors.take(3).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.moneyExpense
                        )
                    }
                    if (!hasChanges && p.canApply) {
                        Text(
                            text = stringResource(R.string.backup_restore_nothing),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }

                val canApplyNow = preview != null && preview.canApply && hasChanges
                if (canApplyNow && !secState.backupBusy) {
                    StrataPrimaryButton(
                        text = stringResource(R.string.backup_restore_apply),
                        onClick = onApply,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !secState.backupBusy) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun BackupPreviewCountsGrid(preview: ImportBackupResponseDto) {
    val colors = StrataTheme.colors
    val skipped = preview.summary.conflictsSkipped + preview.summary.duplicatesSkipped
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BackupStatTile(
                label = stringResource(R.string.backup_restore_stat_new),
                value = preview.summary.toCreate,
                valueColor = colors.moneyIncome,
                modifier = Modifier.weight(1f)
            )
            BackupStatTile(
                label = stringResource(R.string.backup_restore_stat_update),
                value = preview.summary.toUpdate,
                valueColor = colors.accentBrand,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BackupStatTile(
                label = stringResource(R.string.backup_restore_stat_unchanged),
                value = preview.summary.unchanged,
                valueColor = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            BackupStatTile(
                label = stringResource(R.string.backup_restore_stat_skipped),
                value = skipped,
                valueColor = colors.radarWarn,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BackupStatTile(
    label: String,
    value: Int,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = StrataTheme.colors.bgElevated,
        border = BorderStroke(1.dp, StrataTheme.colors.borderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = StrataTheme.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor
            )
        }
    }
}
