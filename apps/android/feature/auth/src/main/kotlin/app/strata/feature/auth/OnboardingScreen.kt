package app.strata.feature.auth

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.database.CachedProfileEntity
import app.strata.core.designsystem.AccentSwatchRow
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.AmountCalculator
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.ThemeMode

@Composable
fun OnboardingScreen(
    profile: CachedProfileEntity,
    currentLocale: AppLocale,
    onLocaleChange: (AppLocale) -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = StrataTheme.colors
    val invalidExprMsg = stringResource(R.string.onboarding_account_invalid_expr)

    LaunchedEffect(profile.id) {
        viewModel.seedDefaults(
            displayName = profile.displayName,
            locale = currentLocale,
            theme = ThemeMode.fromWireName(profile.theme),
            accent = AccentPalette.fromWireName(profile.accent),
            currency = profile.baseCurrency,
            privacyBlur = profile.privacyBlurDefault
        )
    }

    AuroraBackground {
        Column(
            modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StepProgressHeader(step = state.step)

            when (state.step) {
                1 -> OnboardingStepProfile(
                    state = state,
                    onDisplayNameChange = viewModel::onDisplayNameChange,
                    onCurrencyChange = viewModel::onCurrencyChange,
                    onThemeChange = viewModel::onThemeChange,
                    onAccentChange = viewModel::onAccentChange,
                    onLocaleChange = { next ->
                        viewModel.onLocaleChange(next)
                        onLocaleChange(next)
                    },
                    onPrivacyBlurChange = viewModel::onPrivacyBlurChange
                )
                2 -> OnboardingStepAccounts(
                    state = state,
                    onToggle = viewModel::toggleAccount,
                    onBalanceChange = viewModel::updateAccountBalance,
                    onCreditLimitChange = viewModel::updateAccountCreditLimit
                )
                else -> OnboardingStepCategories(
                    state = state,
                    onToggle = viewModel::toggleCategory
                )
            }

            if (!state.errorText.isNullOrBlank()) {
                StatusBanner(text = state.errorText.orEmpty(), isError = true)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.step > 1) {
                    StrataSecondaryButton(
                        text = stringResource(R.string.onboarding_back),
                        enabled = !state.isSubmitting,
                        onClick = { viewModel.setStep(state.step - 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
                StrataPrimaryButton(
                    text = stringResource(
                        if (state.step < 3) R.string.onboarding_next else R.string.onboarding_finish
                    ),
                    loading = state.isSubmitting,
                    onClick = {
                        if (state.step < 3) {
                            viewModel.setStep(state.step + 1)
                        } else {
                            viewModel.complete(invalidExprMsg)
                        }
                    },
                    modifier = Modifier.weight(if (state.step > 1) 1.4f else 1f)
                )
            }
            Text(
                text = stringResource(R.string.onboarding_step_indicator, state.step),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun StepProgressHeader(step: Int) {
    val colors = StrataTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (i in 1..3) {
            Box(
                modifier =
                Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (i <= step) colors.accentBrand else colors.borderSubtle)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingStepProfile(
    state: OnboardingUiState,
    onDisplayNameChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onLocaleChange: (AppLocale) -> Unit,
    onPrivacyBlurChange: (Boolean) -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.onboarding_step1_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.onboarding_step1_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            StrataTextField(
                value = state.displayName,
                onValueChange = onDisplayNameChange,
                label = stringResource(R.string.onboarding_display_name)
            )
            Text(
                text = stringResource(R.string.onboarding_currency_label),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (currency in StarterTemplates.CURRENCIES) {
                    val selected = state.baseCurrency == currency.code
                    SelectableChip(
                        label = if (state.locale == AppLocale.EN) currency.labelEn else currency.labelRu,
                        selected = selected,
                        onClick = { onCurrencyChange(currency.code) }
                    )
                }
            }
            Text(
                text = stringResource(R.string.onboarding_theme_label),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = stringResource(R.string.auth_theme_light),
                    selected = state.themeMode == ThemeMode.LIGHT,
                    onClick = { onThemeChange(ThemeMode.LIGHT) },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.auth_theme_dark),
                    selected = state.themeMode == ThemeMode.DARK,
                    onClick = { onThemeChange(ThemeMode.DARK) },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = stringResource(R.string.auth_theme_system),
                    selected = state.themeMode == ThemeMode.SYSTEM,
                    onClick = { onThemeChange(ThemeMode.SYSTEM) },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = stringResource(R.string.onboarding_accent_label),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            AccentSwatchRow(selected = state.accentPalette, onSelect = onAccentChange)
            Text(
                text = stringResource(R.string.onboarding_language_label),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataSegmentedPill(
                    label = "Русский",
                    selected = state.locale == AppLocale.RU,
                    onClick = { onLocaleChange(AppLocale.RU) },
                    modifier = Modifier.weight(1f)
                )
                StrataSegmentedPill(
                    label = "English",
                    selected = state.locale == AppLocale.EN,
                    onClick = { onLocaleChange(AppLocale.EN) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.onboarding_privacy_blur),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = state.privacyBlurDefault,
                    onCheckedChange = onPrivacyBlurChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.textOnAccent,
                        checkedTrackColor = colors.accentBrand,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.bgElevated,
                        uncheckedBorderColor = colors.borderStrong
                    )
                )
            }
        }
    }
}

@Composable
private fun OnboardingStepAccounts(
    state: OnboardingUiState,
    onToggle: (String) -> Unit,
    onBalanceChange: (String, String) -> Unit,
    onCreditLimitChange: (String, String) -> Unit
) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.onboarding_step2_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.onboarding_step2_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            for (acc in state.accounts) {
                val evaluated = AmountCalculator.evaluateSignedAmountExpression(acc.initialBalanceText)
                val isValid = acc.initialBalanceText.isBlank() || evaluated != null
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.bgCanvas.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (acc.selected) colors.accentBrand.copy(alpha = 0.55f) else colors.borderSubtle
                    )
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { onToggle(acc.key) }
                        ) {
                            Checkbox(
                                checked = acc.selected,
                                onCheckedChange = { onToggle(acc.key) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.accentBrand,
                                    checkmarkColor = colors.textOnAccent,
                                    uncheckedColor = colors.textMuted
                                )
                            )
                            Text(
                                text = StarterTemplates.localize(acc.nameRu, acc.nameEn, state.locale),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                        }
                        if (acc.selected) {
                            StrataTextField(
                                value = acc.initialBalanceText,
                                onValueChange = { onBalanceChange(acc.key, it) },
                                label = stringResource(R.string.onboarding_account_balance),
                                isError = !isValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                            )
                            val previewText =
                                if (isValid) {
                                    val formatted = MoneyFormatter.formatMinor(
                                        evaluated ?: 0L,
                                        state.baseCurrency,
                                        state.locale
                                    )
                                    stringResource(R.string.onboarding_account_preview, formatted)
                                } else {
                                    stringResource(R.string.onboarding_account_invalid_expr)
                                }
                            Text(
                                text = previewText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isValid) colors.accentSecondary else colors.moneyExpense
                            )
                            if (acc.type == "credit") {
                                StrataTextField(
                                    value = acc.creditLimitText,
                                    onValueChange = { onCreditLimitChange(acc.key, it) },
                                    label = stringResource(R.string.onboarding_account_credit_limit),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingStepCategories(state: OnboardingUiState, onToggle: (String) -> Unit) {
    val colors = StrataTheme.colors
    val expenses = state.categories.filter { it.kind == "expense" }
    val incomes = state.categories.filter { it.kind == "income" }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.onboarding_step3_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.onboarding_step3_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Text(
                text = stringResource(R.string.onboarding_cat_expense),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (cat in expenses) {
                    SelectableChip(
                        label = StarterTemplates.localize(cat.nameRu, cat.nameEn, state.locale),
                        selected = cat.selected,
                        onClick = { onToggle(cat.key) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.onboarding_cat_income),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (cat in incomes) {
                    val baseLabel = StarterTemplates.localize(cat.nameRu, cat.nameEn, state.locale)
                    val label =
                        if (cat.isPassive) {
                            "$baseLabel · ${stringResource(R.string.onboarding_cat_passive)}"
                        } else {
                            baseLabel
                        }
                    SelectableChip(
                        label = label,
                        selected = cat.selected,
                        onClick = { onToggle(cat.key) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectableChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = StrataTheme.colors
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentBrand.copy(alpha = 0.2f) else colors.bgElevated,
        border = BorderStroke(1.dp, if (selected) colors.accentBrand else colors.borderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
