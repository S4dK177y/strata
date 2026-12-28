package app.strata.feature.pushcapture

import java.util.Locale

/**
 * Strictly rejects one-time passwords, 3DS codes, login confirmation messages, and PIN/CVC
 * notifications BEFORE any notification enters the local inspector ring buffer or parser.
 */
object OtpFilter {
    private val STRONG_PHRASES =
        listOf(
            "никому не сообщайте",
            "никому не говорите код",
            "не сообщайте код",
            "не сообщайте никому",
            "код подтверждения",
            "код подтверждения операции",
            "код для подтверждения",
            "одноразовый код",
            "код для входа",
            "вход в сбер",
            "вход в альфа",
            "вход в отп",
            "вход в т-банк",
            "вход в тинькофф",
            "вход в втб",
            "вход в озон",
            "вход в яндекс",
            "вход в райффайзен",
            "код безопасности",
            "код доступа",
            "подтверждение входа",
            "подтверждение операции",
            "для подтверждения",
            "код:",
            "код -",
            "пароль:",
            "пароль для",
            "одноразовый пароль",
            "пин-код",
            "pin-код",
            "pin код",
            "cvc",
            "cvv",
            "3-d secure",
            "3d-secure",
            "3d secure",
            "verification code",
            "one-time code",
            "one-time password",
            "security code",
            "do not share this code",
            "never share",
            "login code",
            "auth code"
        )

    private val OTP_CODE_REGEX =
        Regex(
            "(?iu)(?<![\\p{L}\\p{N}])(?:код|code|otp|пароль|password|passcode)" +
                "\\s*(?:[-:=—]|подтверждения|доступа|входа)?\\s*\\d{4,8}(?![\\p{L}\\p{N}])"
        )

    private val STANDALONE_OTP_REGEX =
        Regex("""(?iu)(?<![\p{L}\p{N}])otp(?![\p{L}\p{N}])""")

    private val OTP_BANK_BRAND_REGEX =
        Regex("""(?iu)(?:otp\s*bank|otp_bank|otp\s*банк|отп\s*банк|otpbank)""")

    fun isOtp(title: String, text: String): Boolean {
        val raw = "$title $text".trim()
        if (raw.isBlank()) return false
        // Strip legitimate marketing word "промокод" so it doesn't match "код"
        val normalized =
            raw.lowercase(Locale.ROOT)
                .replace("промокод", " ")
                .replace("promocode", " ")
                .replace("promo code", " ")
                .replace("штрихкод", " ")
                .replace("qr-код", " ")
                .replace("qr код", " ")
                .replace("мсс-код", " ")
                .replace("mcc-код", " ")
                .replace("код авторизации", " ")
                .replace(OTP_BANK_BRAND_REGEX, " otpbankbrand ")

        if (STRONG_PHRASES.any { normalized.contains(it) }) return true
        if (OTP_CODE_REGEX.containsMatchIn(normalized)) return true
        if (STANDALONE_OTP_REGEX.containsMatchIn(normalized)) return true
        return false
    }
}
