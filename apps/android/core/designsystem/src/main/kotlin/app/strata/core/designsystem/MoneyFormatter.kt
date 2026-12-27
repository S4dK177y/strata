package app.strata.core.designsystem

import app.strata.core.model.AppLocale
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

object MoneyFormatter {
    private val CURRENCY_SYMBOLS =
        mapOf(
            "RUB" to "₽",
            "USD" to "$",
            "EUR" to "€",
            "KZT" to "₸",
            "TRY" to "₺",
            "GBP" to "£"
        )

    fun symbolFor(currencyCode: String): String = CURRENCY_SYMBOLS[currencyCode.uppercase(Locale.US)] ?: currencyCode

    fun formatMinor(
        amountMinor: Long,
        currencyCode: String = "RUB",
        locale: AppLocale = AppLocale.RU,
        showSign: Boolean = false
    ): String {
        val isNegative = amountMinor < 0L
        val absMinor = abs(amountMinor)
        val whole = absMinor / 100L
        val frac = absMinor % 100L

        val symbols =
            DecimalFormatSymbols(if (locale == AppLocale.RU) Locale.forLanguageTag("ru-RU") else Locale.US).apply {
                groupingSeparator = if (locale == AppLocale.RU) '\u00A0' else ','
            }
        val intFmt = DecimalFormat("#,##0", symbols)
        val decSep = if (locale == AppLocale.RU) "," else "."
        val number = "${intFmt.format(whole)}$decSep${frac.toString().padStart(2, '0')}"
        val sign =
            when {
                isNegative -> "−"
                showSign && amountMinor > 0L -> "+"
                else -> ""
            }
        return "$sign$number ${symbolFor(currencyCode)}"
    }
}
