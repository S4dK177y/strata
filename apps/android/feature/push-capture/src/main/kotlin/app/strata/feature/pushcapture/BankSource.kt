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
    TBANK(
        wireName = "tbank",
        displayNameRu = "Т-Банк",
        displayNameEn = "T-Bank",
        defaultPackages =
        setOf(
            "com.idamob.tinkoff.android",
            "com.tbank.mobile",
            "ru.tbank.mobile",
            "com.tinkoff.goabroad"
        ),
        smsSenders = setOf("t-bank", "tbank", "tinkoff", "т-банк", "тбанк", "тинькофф", "тинькоф"),
        bankAliases = setOf("т-банк", "тбанк", "тинькофф", "тинькоф", "t-bank", "tbank", "tinkoff")
    ),
    VTB(
        wireName = "vtb",
        displayNameRu = "ВТБ",
        displayNameEn = "VTB",
        defaultPackages =
        setOf(
            "ru.vtb24.mobilebanking.android",
            "ru.vtb.mobilebanking.android",
            "ru.vtb.mobile"
        ),
        smsSenders = setOf("vtb", "vtb24", "втб", "втб-онлайн", "втб онлайн", "1000"),
        bankAliases = setOf("втб", "втб24", "втб онлайн", "vtb", "vtb24")
    ),
    OZON(
        wireName = "ozon",
        displayNameRu = "Озон Банк",
        displayNameEn = "Ozon Bank",
        defaultPackages = setOf("ru.ozon.fintech.finance", "ru.ozon.bank"),
        smsSenders = setOf("ozon bank", "ozon.bank", "ozonbank", "озон банк", "озонбанк", "ozon финансы"),
        bankAliases = setOf("озон банк", "озонбанк", "ozon bank", "ozonbank", "ozon карта", "озон карта")
    ),
    YANDEX_PAY(
        wireName = "yandex_pay",
        displayNameRu = "Яндекс Пэй",
        displayNameEn = "Yandex Pay",
        defaultPackages = setOf("com.yandex.bank", "ru.yandex.bank", "com.yandex.pay"),
        smsSenders =
        setOf(
            "yandex pay",
            "yandex bank",
            "ya.pay",
            "яндекс пэй",
            "яндекс пей",
            "яндекс банк",
            "я.пэй"
        ),
        bankAliases =
        setOf(
            "яндекс пэй",
            "яндекс пей",
            "яндекс банк",
            "яндекс карта",
            "yandex pay",
            "yandex bank",
            "я.пэй"
        )
    ),
    RAIFFEISEN(
        wireName = "raiffeisen",
        displayNameRu = "Райффайзен",
        displayNameEn = "Raiffeisen",
        defaultPackages = setOf("ru.raiffeisennews", "ru.raiffeisen.dbo.new", "ru.raiffeisen.mobile"),
        smsSenders = setOf("raiffeisen", "raif", "райффайзен", "райффайзенбанк", "райф"),
        bankAliases = setOf("райффайзен", "райффайзенбанк", "райф", "raiffeisen", "raif")
    ),
    OTP(
        wireName = "otp",
        displayNameRu = "ОТП Банк",
        displayNameEn = "OTP Bank",
        defaultPackages = setOf("ru.otpbank.mobile", "ru.otpbank.android"),
        smsSenders = setOf("otp bank", "otp_bank", "otp", "отп банк", "отп"),
        bankAliases = setOf("отп", "отп банк", "отпбанк", "otp", "otp bank", "otpbank")
    ),
    GENERIC(
        wireName = "generic",
        displayNameRu = "Другой банк",
        displayNameEn = "Other bank",
        defaultPackages = emptySet(),
        smsSenders = emptySet(),
        bankAliases = emptySet()
    );

    companion object {
        val NAMED_BANKS: List<BankSource> = entries.filter { it != GENERIC }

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
                "tinkoff",
                "tbank",
                "vtb",
                "ozon.fintech",
                "ozon.bank",
                "yandex.bank",
                "yandex.pay",
                "raiffeisen",
                "otpbank",
                "ru.otp",
                "gazprombank",
                "pochtabank",
                "mtsbank",
                "sovcombank",
                "rosbank"
            )

        fun detectFromPackage(packageName: String, customPackages: Set<String> = emptySet()): BankSource? {
            val pkg = packageName.trim().lowercase(Locale.ROOT)
            if (pkg.isBlank() || pkg in SMS_PACKAGES) return null
            NAMED_BANKS.firstOrNull { pkg in it.defaultPackages }?.let { return it }
            if (customPackages.any { it.equals(pkg, ignoreCase = true) }) {
                return detectHeuristicFromText(pkg)
            }
            return detectFromPackagePrefix(pkg)
        }

        private fun detectFromPackagePrefix(pkg: String): BankSource? = when {
            pkg.startsWith("ru.sberbank") || pkg.contains(".sbol") -> SBER
            pkg.startsWith("ru.alfabank") -> ALFA
            pkg.startsWith("com.idamob.tinkoff") ||
                pkg.startsWith("com.tbank") ||
                pkg.startsWith("ru.tbank") ||
                pkg.startsWith("ru.tinkoff") -> TBANK
            pkg.startsWith("ru.vtb") -> VTB
            pkg.startsWith("ru.ozon.fintech") || pkg.startsWith("ru.ozon.bank") -> OZON
            pkg.startsWith("com.yandex.bank") ||
                pkg.startsWith("ru.yandex.bank") ||
                pkg.startsWith("com.yandex.pay") -> YANDEX_PAY
            pkg.startsWith("ru.raiffeisen") -> RAIFFEISEN
            pkg.startsWith("ru.otpbank") -> OTP
            else -> null
        }

        fun detectFromSmsSender(sender: String, body: String): BankSource? {
            val normalizedSender = sender.trim().lowercase(Locale.ROOT).replace('ё', 'е')
            NAMED_BANKS.firstOrNull { bank ->
                bank.smsSenders.any { alias ->
                    normalizedSender == alias ||
                        normalizedSender.startsWith("$alias ") ||
                        normalizedSender.contains(alias)
                }
            }?.let { return it }

            val prefix = body.take(28).lowercase(Locale.ROOT).replace('ё', 'е')
            return detectFromSmsPrefix(prefix)
        }

        private fun detectFromSmsPrefix(prefix: String): BankSource? = when {
            prefix.startsWith("900") || prefix.startsWith("сбер") || prefix.startsWith("sber") -> SBER
            prefix.startsWith("альфа") || prefix.startsWith("alfa") -> ALFA
            prefix.startsWith("т-банк") ||
                prefix.startsWith("тбанк") ||
                prefix.startsWith("тинькофф") ||
                prefix.startsWith("tinkoff") ||
                prefix.startsWith("t-bank") ||
                prefix.startsWith("tbank") -> TBANK
            prefix.startsWith("1000") || prefix.startsWith("втб") || prefix.startsWith("vtb") -> VTB
            prefix.startsWith("озон банк") || prefix.startsWith("ozon bank") || prefix.startsWith("ozonbank") -> OZON
            prefix.startsWith("яндекс пэй") ||
                prefix.startsWith("яндекс пей") ||
                prefix.startsWith("yandex pay") ||
                prefix.startsWith("yandex bank") -> YANDEX_PAY
            prefix.startsWith("райффайзен") || prefix.startsWith("raiffeisen") || prefix.startsWith("raif") ->
                RAIFFEISEN
            prefix.startsWith("отп") || prefix.startsWith("otp") -> OTP
            else -> null
        }

        fun isLikelyBankPackage(packageName: String): Boolean {
            val pkg = packageName.trim().lowercase(Locale.ROOT)
            if (pkg.isBlank() || pkg in SMS_PACKAGES) return false
            if (NAMED_BANKS.any { pkg in it.defaultPackages }) return true
            return CANDIDATE_BANK_TOKENS.any { pkg.contains(it) }
        }

        fun detectHeuristicFromText(text: String): BankSource? {
            val lower = text.lowercase(Locale.ROOT).replace('ё', 'е')
            return NAMED_BANKS.firstOrNull { bank ->
                bank.bankAliases.any { lower.contains(it) }
            }
        }

        fun fromWireName(raw: String?): BankSource? = entries.firstOrNull { it.wireName.equals(raw?.trim(), true) }
    }
}
