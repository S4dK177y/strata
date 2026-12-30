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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.FinanceCategory
import java.util.UUID

@Composable
internal fun MerchantRulesCard(
    rules: List<MerchantCategoryRule>,
    categories: List<FinanceCategory>,
    onAddClick: () -> Unit,
    onEditClick: (MerchantCategoryRule) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = StrataTheme.colors
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.push_merchant_rules_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.push_merchant_rules_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                TextButton(onClick = onAddClick) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.accentBrand
                    )
                    Text(
                        text = stringResource(R.string.push_merchant_rules_add),
                        color = colors.accentBrand,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (rules.isEmpty()) {
                Text(
                    text = stringResource(R.string.push_merchant_rules_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                rules.forEach { rule ->
                    MerchantRuleRow(
                        rule = rule,
                        categoryName = categoryNames[rule.categoryId],
                        onClick = { onEditClick(rule) },
                        onToggle = { enabled -> onToggle(rule.id, enabled) },
                        onDelete = { onDelete(rule.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MerchantRuleRow(
    rule: MerchantCategoryRule,
    categoryName: String?,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = StrataTheme.colors
    val modeLabel =
        when (rule.matchType) {
            MerchantMatchMode.CONTAINS -> stringResource(R.string.push_merchant_mode_contains)
            MerchantMatchMode.STARTS_WITH -> stringResource(R.string.push_merchant_mode_starts)
            MerchantMatchMode.EXACT -> stringResource(R.string.push_merchant_mode_exact)
        }
    val archivedLabel = stringResource(R.string.push_merchant_category_archived)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.bgElevated,
        border = BorderStroke(1.dp, if (rule.enabled) colors.borderSubtle else colors.borderSubtle.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = rule.pattern,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (rule.enabled) colors.textPrimary else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = onToggle,
                        colors =
                        SwitchDefaults.colors(
                            checkedThumbColor = colors.textOnAccent,
                            checkedTrackColor = colors.accentBrand
                        )
                    )
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.push_merchant_delete_cd),
                            tint = colors.moneyExpense,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StrataBadge(
                    text = modeLabel,
                    containerColor = colors.bgSurface,
                    contentColor = colors.textSecondary
                )
                StrataBadge(
                    text = "→ ${categoryName ?: archivedLabel}",
                    containerColor =
                    if (categoryName != null) {
                        colors.accentBrand.copy(alpha = 0.14f)
                    } else {
                        colors.radarWarn.copy(alpha = 0.14f)
                    },
                    contentColor = if (categoryName != null) colors.accentBrand else colors.radarWarn
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MerchantRuleEditorSheet(
    initialRule: MerchantCategoryRule?,
    categories: List<FinanceCategory>,
    onDismiss: () -> Unit,
    onSave: (MerchantCategoryRule) -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var pattern by remember(initialRule) { mutableStateOf(initialRule?.pattern.orEmpty()) }
    var matchType by remember(initialRule) { mutableStateOf(initialRule?.matchType ?: MerchantMatchMode.CONTAINS) }
    var selectedCategoryId by remember(initialRule) { mutableStateOf(initialRule?.categoryId.orEmpty()) }
    var patternError by remember { mutableStateOf<String?>(null) }
    var categoryError by remember { mutableStateOf(false) }

    val errEmpty = stringResource(R.string.push_rule_err_empty)
    val errTooLong = stringResource(R.string.push_merchant_err_too_long)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text =
                stringResource(
                    if (initialRule == null) {
                        R.string.push_merchant_rule_editor_new
                    } else {
                        R.string.push_merchant_rule_editor_edit
                    }
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            StrataTextField(
                value = pattern,
                onValueChange = {
                    pattern = it
                    patternError = null
                },
                label = stringResource(R.string.push_merchant_pattern_label),
                placeholder = stringResource(R.string.push_merchant_pattern_hint)
            )
            patternError?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.moneyExpense
                )
            }

            Text(
                text = stringResource(R.string.push_merchant_mode_label),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StrataSegmentedPill(
                    label = stringResource(R.string.push_merchant_mode_contains),
                    selected = matchType == MerchantMatchMode.CONTAINS,
                    onClick = { matchType = MerchantMatchMode.CONTAINS },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.push_merchant_mode_starts),
                    selected = matchType == MerchantMatchMode.STARTS_WITH,
                    onClick = { matchType = MerchantMatchMode.STARTS_WITH },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.push_merchant_mode_exact),
                    selected = matchType == MerchantMatchMode.EXACT,
                    onClick = { matchType = MerchantMatchMode.EXACT },
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = stringResource(R.string.push_merchant_category_label),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            if (categories.isEmpty()) {
                Text(
                    text = stringResource(R.string.push_merchant_category_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val isSelected = selectedCategoryId == cat.id
                        val kindLabel =
                            stringResource(
                                if (cat.kind == "income") {
                                    R.string.push_merchant_kind_income
                                } else {
                                    R.string.push_merchant_kind_expense
                                }
                            )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color =
                            if (isSelected) {
                                colors.accentBrand.copy(alpha = 0.16f)
                            } else {
                                colors.bgElevated
                            },
                            border = BorderStroke(1.dp, if (isSelected) colors.accentBrand else colors.borderSubtle),
                            modifier =
                            Modifier.clickable {
                                selectedCategoryId = cat.id
                                categoryError = false
                            }
                        ) {
                            Text(
                                text = "${cat.name} · $kindLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) colors.accentBrand else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
            if (categoryError) {
                Text(
                    text = stringResource(R.string.push_merchant_err_category),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.moneyExpense
                )
            }

            StrataPrimaryButton(
                text = stringResource(R.string.push_merchant_save),
                onClick = {
                    val patErr = MerchantRuleEngine.validatePattern(pattern)
                    when (patErr) {
                        "empty" -> patternError = errEmpty
                        "too_long" -> patternError = errTooLong
                        else -> patternError = null
                    }
                    categoryError = selectedCategoryId.isBlank()
                    if (patErr == null && !categoryError) {
                        onSave(
                            MerchantCategoryRule(
                                id = initialRule?.id ?: UUID.randomUUID().toString(),
                                pattern = pattern.trim(),
                                categoryId = selectedCategoryId,
                                matchType = matchType,
                                enabled = initialRule?.enabled ?: true
                            )
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
