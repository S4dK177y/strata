package app.strata.feature.widgets

import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.design.tokens.StrataAccentKey
import app.strata.design.tokens.StrataTokens

data class WearTileCopy(
    val safeToSpendLabel: String,
    val netWorthPrefix: String,
    val quickAddLabel: String,
    val signInLabel: String,
    val draftsFormat: String
)

data class WearTileModel(
    val signedIn: Boolean,
    val primaryLabel: String,
    val primaryValue: String,
    val secondaryLine: String,
    val quickAddLabel: String,
    val accentHexArgb: Int,
    val isBlurred: Boolean
)

object WearTilePresentation {
    const val MASKED_VALUE = "••••"

    fun buildModel(snapshot: WidgetSnapshot, locale: AppLocale, copy: WearTileCopy): WearTileModel {
        val accentArgb = resolveAccentArgb(snapshot.accent)
        if (!snapshot.signedIn) {
            return WearTileModel(
                signedIn = false,
                primaryLabel = "Strata",
                primaryValue = copy.signInLabel,
                secondaryLine = copy.safeToSpendLabel,
                quickAddLabel = copy.signInLabel,
                accentHexArgb = accentArgb,
                isBlurred = false
            )
        }

        val primaryValue =
            if (snapshot.privacyBlur) {
                MASKED_VALUE
            } else {
                MoneyFormatter.formatMinor(snapshot.safeToSpendMinor, snapshot.baseCurrency, locale)
            }

        val secondaryLine =
            when {
                snapshot.privacyBlur -> "${copy.netWorthPrefix} · $MASKED_VALUE"
                snapshot.draftsCount > 0 -> String.format(copy.draftsFormat, snapshot.draftsCount)
                else -> {
                    val nw = MoneyFormatter.formatMinor(snapshot.netWorthMinor, snapshot.baseCurrency, locale)
                    "${copy.netWorthPrefix} · $nw"
                }
            }

        return WearTileModel(
            signedIn = true,
            primaryLabel = copy.safeToSpendLabel,
            primaryValue = primaryValue,
            secondaryLine = secondaryLine,
            quickAddLabel = copy.quickAddLabel,
            accentHexArgb = accentArgb,
            isBlurred = snapshot.privacyBlur
        )
    }

    fun resolveAccentArgb(accent: AccentPalette): Int {
        val key = StrataAccentKey.entries.firstOrNull { it.wireName == accent.wireName } ?: StrataAccentKey.EMERALD
        return StrataTokens.accent(key, darkTheme = true).accentBrand.toInt()
    }
}
