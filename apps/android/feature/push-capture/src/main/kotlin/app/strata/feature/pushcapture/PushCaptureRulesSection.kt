package app.strata.feature.pushcapture

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.TransactionType
import java.util.Locale
import java.util.UUID

@Composable
internal fun CustomRulesCard(
    rules: List<CustomPushRule>,
    onAddClick: () -> Unit,
    onEditClick: (CustomPushRule) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.push_rules_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.push_rules_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                TextButton(onClick = onAddClick) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = colors.accentBrand,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.push_rules_add),
                        color = colors.accentBrand,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                }
            }

            if (rules.isEmpty()) {
                Text(
                    text = stringResource(R.string.push_rules_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            } else {
                rules.forEach { rule ->
                    CustomRuleRow(
                        rule = rule,
                        onEdit = { onEditClick(rule) },
                        onToggle = { onToggle(rule.id, it) },
                        onDelete = { onDelete(rule.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomRuleRow(rule: CustomPushRule, onEdit: () -> Unit, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    val colors = StrataTheme.colors
    val isRu = Locale.getDefault().language.startsWith("ru")
    val modeLabel =
        stringResource(
            if (rule.matchMode == RuleMatchMode.REGEX) R.string.push_rule_mode_regex else R.string.push_rule_mode_sub
        )
    val typeLabel =
        when (rule.resolvedType()) {
            TransactionType.EXPENSE -> stringResource(R.string.push_rule_type_expense)
            TransactionType.INCOME -> stringResource(R.string.push_rule_type_income)
            TransactionType.PASSIVE_INCOME -> stringResource(R.string.push_rule_type_passive)
            else -> null
        }
    val bankLabel = rule.resolvedBank()?.let { if (isRu) it.displayNameRu else it.displayNameEn }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.bgElevated,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.name.ifBlank { rule.pattern },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = rule.pattern,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                    colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = colors.bgSurface,
                        checkedTrackColor = colors.accentBrand,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.bgSurface
                    )
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.push_rule_delete_cd),
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StrataBadge(
                    text = modeLabel,
                    containerColor = colors.bgSurface,
                    contentColor = colors.textSecondary
                )
                if (typeLabel != null) {
                    StrataBadge(
                        text = typeLabel,
                        containerColor = colors.bgSurface,
                        contentColor = colors.accentBrand
                    )
                }
                if (bankLabel != null) {
                    StrataBadge(
                        text = bankLabel,
                        containerColor = colors.bgSurface,
                        contentColor = colors.textPrimary
                    )
                }
                rule.merchantOverride?.takeIf { it.isNotBlank() }?.let { merchant ->
                    StrataBadge(
                        text = "→ $merchant",
                        containerColor = colors.bgSurface,
                        contentColor = colors.textSecondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CustomRuleEditorSheet(
    initialRule: CustomPushRule?,
    onDismiss: () -> Unit,
    onSave: (CustomPushRule) -> Unit
) {
    val colors = StrataTheme.colors
    val isRu = Locale.getDefault().language.startsWith("ru")
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initialRule) { mutableStateOf(initialRule?.name.orEmpty()) }
    var matchMode by remember(initialRule) { mutableStateOf(initialRule?.matchMode ?: RuleMatchMode.SUBSTRING) }
    var pattern by remember(initialRule) { mutableStateOf(initialRule?.pattern.orEmpty()) }
    var typeOverride by remember(initialRule) { mutableStateOf(initialRule?.typeOverride) }
    var bankOverride by remember(initialRule) { mutableStateOf(initialRule?.bankOverride) }
    var merchantOverride by remember(initialRule) { mutableStateOf(initialRule?.merchantOverride.orEmpty()) }
    var packageFilter by remember(initialRule) { mutableStateOf(initialRule?.packageFilter.orEmpty()) }
    var attemptedSave by remember(initialRule) { mutableStateOf(false) }

    val patternErrorCode = CustomRuleEngine.validatePattern(pattern, matchMode)
    val patternErrorText =
        if (attemptedSave || pattern.isNotBlank()) {
            when (patternErrorCode) {
                "empty" -> stringResource(R.string.push_rule_err_empty)
                "too_long" -> stringResource(R.string.push_rule_err_too_long)
                "invalid_regex" -> stringResource(R.string.push_rule_err_regex)
                else -> null
            }
        } else {
            null
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface
    ) {
        Column(
            modifier =
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text =
                stringResource(
                    if (initialRule == null) R.string.push_rule_editor_new else R.string.push_rule_editor_edit
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )

            StrataTextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.push_rule_name_label),
                singleLine = true
            )

            Text(
                text = stringResource(R.string.push_rule_mode_label),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.push_rule_mode_sub),
                    selected = matchMode == RuleMatchMode.SUBSTRING,
                    onClick = { matchMode = RuleMatchMode.SUBSTRING },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.push_rule_mode_regex),
                    selected = matchMode == RuleMatchMode.REGEX,
                    onClick = { matchMode = RuleMatchMode.REGEX },
                    modifier = Modifier.weight(1f)
                )
            }

            StrataTextField(
                value = pattern,
                onValueChange = { pattern = it },
                label = stringResource(R.string.push_rule_pattern_label),
                singleLine = true
            )
            if (patternErrorText != null) {
                Text(
                    text = patternErrorText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.moneyExpense
                )
            }

            Text(
                text = stringResource(R.string.push_rule_type_label),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val typeOptions =
                    listOf(
                        null to stringResource(R.string.push_rule_auto),
                        TransactionType.EXPENSE.wireName to stringResource(R.string.push_rule_type_expense),
                        TransactionType.INCOME.wireName to stringResource(R.string.push_rule_type_income),
                        TransactionType.PASSIVE_INCOME.wireName to stringResource(R.string.push_rule_type_passive)
                    )
                typeOptions.forEach { (wire, label) ->
                    StrataSegmentedPill(
                        label = label,
                        selected = typeOverride == wire,
                        onClick = { typeOverride = wire }
                    )
                }
            }

            Text(
                text = stringResource(R.string.push_rule_bank_label),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StrataSegmentedPill(
                    label = stringResource(R.string.push_rule_auto),
                    selected = bankOverride == null,
                    onClick = { bankOverride = null }
                )
                BankSource.NAMED_BANKS.forEach { bank ->
                    StrataSegmentedPill(
                        label = if (isRu) bank.displayNameRu else bank.displayNameEn,
                        selected = bankOverride == bank.wireName,
                        onClick = { bankOverride = bank.wireName }
                    )
                }
            }

            StrataTextField(
                value = merchantOverride,
                onValueChange = { merchantOverride = it },
                label = stringResource(R.string.push_rule_merchant_label),
                singleLine = true
            )

            StrataTextField(
                value = packageFilter,
                onValueChange = { packageFilter = it },
                label = stringResource(R.string.push_rule_package_label),
                singleLine = true
            )

            StrataPrimaryButton(
                text = stringResource(R.string.push_rule_save),
                onClick = {
                    attemptedSave = true
                    if (patternErrorCode == null) {
                        val cleanPattern = pattern.trim()
                        val cleanName = name.trim().ifBlank { cleanPattern.take(36) }
                        onSave(
                            CustomPushRule(
                                id = initialRule?.id ?: UUID.randomUUID().toString(),
                                name = cleanName,
                                pattern = cleanPattern,
                                matchMode = matchMode,
                                typeOverride = typeOverride,
                                bankOverride = bankOverride,
                                merchantOverride = merchantOverride.trim().takeIf { it.isNotBlank() },
                                packageFilter = packageFilter.trim().takeIf { it.isNotBlank() },
                                enabled = initialRule?.enabled ?: true
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
