package app.strata.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.network.ExchangeRatesSettingsDto

private val ALL_SUPPORTED_CURRENCIES = listOf("RUB", "USD", "EUR", "KZT", "TRY", "GBP")

@Composable
fun ExchangeRatesSettingsCard(
    baseCurrency: String,
    currentRates: ExchangeRatesSettingsDto?,
    busy: Boolean,
    onRefresh: (currentOverrides: Map<String, Long>, onResult: (Result<ExchangeRatesSettingsDto>) -> Unit) -> Unit,
    onSave: (next: ExchangeRatesSettingsDto, onResult: (Result<Unit>) -> Unit) -> Unit,
    onToast: (String, Boolean) -> Unit
) {
    val colors = StrataTheme.colors
    val normalizedBase = baseCurrency.uppercase().ifBlank { "RUB" }
    val effectiveDto =
        remember(currentRates, normalizedBase) {
            val baseDto = currentRates ?: ExchangeRatesSettingsDto(baseCurrency = normalizedBase)
            if (baseDto.baseCurrency.equals(normalizedBase, ignoreCase = true)) {
                baseDto
            } else {
                val rebased =
                    CurrencyConverter.rebaseExchangeRates(
                        config =
                        ExchangeRatesConfig(
                            baseCurrency = baseDto.baseCurrency,
                            ratesMicro = baseDto.ratesMicro,
                            manualOverridesMicro = baseDto.manualOverridesMicro,
                            updatedAt = baseDto.updatedAt,
                            source = baseDto.source
                        ),
                        newBaseCurrency = normalizedBase
                    )
                ExchangeRatesSettingsDto(
                    baseCurrency = rebased.baseCurrency,
                    ratesMicro = rebased.ratesMicro,
                    manualOverridesMicro = rebased.manualOverridesMicro,
                    updatedAt = rebased.updatedAt,
                    source = rebased.source
                )
            }
        }

    val effectiveConfig =
        remember(effectiveDto) {
            ExchangeRatesConfig(
                baseCurrency = effectiveDto.baseCurrency,
                ratesMicro = effectiveDto.ratesMicro,
                manualOverridesMicro = effectiveDto.manualOverridesMicro,
                updatedAt = effectiveDto.updatedAt,
                source = effectiveDto.source
            )
        }

    val draftInputs =
        remember(effectiveDto) {
            mutableStateMapOf<String, String>().apply {
                effectiveDto.manualOverridesMicro.forEach { (code, micro) ->
                    put(code, CurrencyConverter.formatRateFromMicro(micro))
                }
            }
        }
    var localBusy by remember { mutableStateOf(false) }

    val otherCurrencies = remember(normalizedBase) { ALL_SUPPORTED_CURRENCIES.filter { it != normalizedBase } }
    val refreshedMsg = stringResource(R.string.fx_refreshed_toast)
    val refreshFailMsg = stringResource(R.string.fx_refresh_failed_toast)
    val savedMsg = stringResource(R.string.fx_saved_toast)
    val invalidMsg = stringResource(R.string.fx_invalid_rate)
    val errGeneric = stringResource(R.string.sec_toast_error)

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.fx_card_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.fx_card_subtitle, normalizedBase),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Text(
                text =
                effectiveDto.updatedAt?.take(16)?.replace('T', ' ')?.let {
                    stringResource(R.string.fx_updated_at, it)
                } ?: stringResource(R.string.fx_never_updated),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )

            StrataSecondaryButton(
                text = stringResource(R.string.fx_refresh),
                enabled = !busy && !localBusy,
                onClick = {
                    localBusy = true
                    onRefresh(effectiveDto.manualOverridesMicro) { res ->
                        localBusy = false
                        if (res.isSuccess) {
                            onToast(refreshedMsg, true)
                        } else {
                            onToast(refreshFailMsg, false)
                        }
                    }
                }
            )

            HorizontalDivider(color = colors.borderSubtle)

            otherCurrencies.forEach { code ->
                val hasManual = (effectiveDto.manualOverridesMicro[code] ?: 0L) > 0L
                val effectiveRate = CurrencyConverter.resolveEffectiveRateMicro(code, normalizedBase, effectiveConfig)
                val pairValue = effectiveRate?.let { CurrencyConverter.formatRateFromMicro(it) } ?: "—"
                val inputVal = draftInputs[code].orEmpty()

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = code,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            when {
                                hasManual ->
                                    StrataBadge(
                                        text = stringResource(R.string.fx_badge_manual),
                                        containerColor = colors.radarWarn.copy(alpha = 0.16f),
                                        contentColor = colors.radarWarn
                                    )
                                effectiveRate != null ->
                                    StrataBadge(
                                        text = stringResource(R.string.fx_badge_auto),
                                        containerColor = colors.moneyIncome.copy(alpha = 0.16f),
                                        contentColor = colors.moneyIncome
                                    )
                                else ->
                                    StrataBadge(
                                        text = stringResource(R.string.fx_badge_missing),
                                        containerColor = colors.moneyExpense.copy(alpha = 0.16f),
                                        contentColor = colors.moneyExpense
                                    )
                            }
                        }
                        Text(
                            text = stringResource(R.string.fx_pair_hint, code, pairValue, normalizedBase),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StrataTextField(
                            value = inputVal,
                            onValueChange = { draftInputs[code] = it },
                            label = stringResource(R.string.fx_override_label, code, normalizedBase),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        if (inputVal.isNotBlank() || hasManual) {
                            IconButton(
                                onClick = { draftInputs.remove(code) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = stringResource(R.string.fx_reset_override),
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            StrataPrimaryButton(
                text = stringResource(R.string.fx_save_overrides),
                enabled = !busy && !localBusy,
                onClick = {
                    val nextOverrides = linkedMapOf<String, Long>()
                    for (code in otherCurrencies) {
                        val raw = draftInputs[code].orEmpty().trim()
                        if (raw.isEmpty()) continue
                        val micro = CurrencyConverter.parseRateToMicro(raw)
                        if (micro == null) {
                            onToast("$code: $invalidMsg", false)
                            return@StrataPrimaryButton
                        }
                        nextOverrides[code] = micro
                    }
                    val next =
                        effectiveDto.copy(
                            baseCurrency = normalizedBase,
                            manualOverridesMicro = nextOverrides
                        )
                    localBusy = true
                    onSave(next) { res ->
                        localBusy = false
                        onToast(res.exceptionOrNull()?.message ?: savedMsg.ifBlank { errGeneric }, res.isSuccess)
                    }
                }
            )
        }
    }
}
