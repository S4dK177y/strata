package app.strata.feature.pushcapture

import java.util.Locale

enum class BankSource(
    val wireName: String,
    val displayNameRu: String,
    val displayNameEn: String,
    val defaultPackages: Set<String>,
    val smsSenders: Set<String>,
    val bankAliases: Set<String>
) {
    SBER(
        wireName = "sber",
        displayNameRu = "Сбер",
        displayNameEn = "Sber",
        defaultPackages = setOf("ru.sberbankmobile", "ru.sberbank.sbol"),
        smsSenders = setOf("900", "sberbank", "sber", "сбербанк", "сбер"),
        bankAliases = setOf("сбер", "сбербанк", "sber", "sberbank", "сбол", "sbol")
    ),
    ALFA(
        wireName = "alfa",
        displayNameRu = "Альфа-Банк",
        displayNameEn = "Alfa-Bank",
        defaultPackages =
        setOf(
            "ru.alfabank.mobile.android",
            "ru.alfabank.oavdo.amc",
            "ru.alfabank.mobile.android.alfa"
        ),
        smsSenders = setOf("alfa-bank", "alfabank", "alfa", "альфа-банк", "альфабанк", "альфа"),
        bankAliases = setOf("альфа", "альфа-банк", "альфабанк", "alfa", "alfabank", "alfa-bank")
    ),
    OTP(
        wireName = "otp",
        displayNameRu = "ОТП Банк",
        displayNameEn = "OTP Bank",
        defaultPackages = setOf("ru.otpbank.mobile", "ru.otpbank.android"),
        smsSenders = setOf("otp bank", "otp_bank", "otp", "отп банк", "отп"),
        bankAliases = setOf("отп", "отп банк", "отпбанк", "otp", "otp bank", "otpbank")
    );

    companion object {
        val SMS_PACKAGES: Set<String> =
            setOf(
                "com.google.android.apps.messaging",
                "com.android.mms",
                "com.android.messaging",
                "com.samsung.android.messaging"
            )

        private val CANDIDATE_BANK_TOKENS =
            listOf(
                "sber",
                "sbol",
                "alfa",
                "otpbank",
                "ru.otp"
            )

        fun detectFromPackage(packageName: String, customPackages: Set<String> = emptySet()): BankSource? {
            val pkg = packageName.trim().lowercase(Locale.ROOT)
            if (pkg.isBlank()) return null
            if (pkg in SMS_PACKAGES) return null
            entries.firstOrNull { pkg in it.defaultPackages }?.let { return it }
            if (customPackages.any { it.equals(pkg, ignoreCase = true) }) {
                return detectHeuristicFromText(pkg)
            }
            return when {
                pkg.startsWith("ru.sberbank") || pkg.contains(".sbol") -> SBER
                pkg.startsWith("ru.alfabank") -> ALFA
                pkg.startsWith("ru.otpbank") -> OTP
                else -> null
            }
        }

        fun detectFromSmsSender(sender: String, body: String): BankSource? {
            val normalizedSender = sender.trim().lowercase(Locale.ROOT)
            entries.firstOrNull { bank ->
                bank.smsSenders.any { alias ->
                    normalizedSender == alias ||
                        normalizedSender.startsWith("$alias ") ||
                        normalizedSender.contains(alias)
                }
            }?.let { return it }
            // Handle SMS notifications formatted as "900: Покупка 500р ..."
            val prefix = body.take(24).lowercase(Locale.ROOT)
            return when {
                prefix.startsWith("900") || prefix.startsWith("сбер") || prefix.startsWith("sber") -> SBER
                prefix.startsWith("альфа") || prefix.startsWith("alfa") -> ALFA
                prefix.startsWith("отп") || prefix.startsWith("otp") -> OTP
                else -> null
            }
        }

        fun isLikelyBankPackage(packageName: String): Boolean {
            val pkg = packageName.trim().lowercase(Locale.ROOT)
            if (pkg.isBlank() || pkg in SMS_PACKAGES) return false
            if (entries.any { pkg in it.defaultPackages }) return true
            return CANDIDATE_BANK_TOKENS.any { pkg.contains(it) }
        }

        fun detectHeuristicFromText(text: String): BankSource? {
            val lower = text.lowercase(Locale.ROOT)
            return entries.firstOrNull { bank ->
                bank.bankAliases.any { lower.contains(it) }
            }
        }

        fun fromWireName(raw: String?): BankSource? = entries.firstOrNull { it.wireName.equals(raw?.trim(), true) }
    }
}
