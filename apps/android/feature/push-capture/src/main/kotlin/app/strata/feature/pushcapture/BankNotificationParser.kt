package app.strata.feature.pushcapture

import app.strata.core.finance.TransactionType
import java.security.MessageDigest
import java.util.Locale

data class ParsedBankTransaction(
    val bank: BankSource,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val last4: String?,
    val merchant: String,
    val occurredAtMs: Long,
    val minuteBucket2Min: Long,
    val externalHash: String
)

sealed interface ParseOutcome {
    data class Parsed(val transaction: ParsedBankTransaction) : ParseOutcome

    data object SkippedOtp : ParseOutcome

    data object SkippedDeclined : ParseOutcome

    data object SkippedNonTransaction : ParseOutcome
}

object BankNotificationParser {
    private val DECLINED_KEYWORDS =
        listOf(
            "отказ",
            "отклонен",
            "отклонён",
            "недостаточно средств",
            "отмена покупки",
            "не удалось оплатить",
            "не выполнена",
            "операция отменена",
            "declined",
            "insufficient funds",
            "payment failed"
        )

    private val PASSIVE_INCOME_KEYWORDS =
        listOf(
            "кэшбэк",
            "кешбэк",
            "cashback",
            "вознаграждени",
            "начисление процентов",
            "начислены проценты",
            "проценты на остаток",
            "бонусные рубли",
            "проценты по вкладу",
            "проценты по счету",
            "проценты по счёту",
            "дивиденд"
        )

    private val INCOME_KEYWORDS =
        listOf(
            "зачисление",
            "зачислено",
            "пополнение",
            "пополнено",
            "входящий перевод",
            "перевод от ",
            "получен перевод",
            "вам перевел",
            "вам перевела",
            "перевел вам",
            "перевела вам",
            "зарплата",
            "аванс",
            "возврат покупки",
            "возврат средств",
            "возврат ",
            "поступление",
            "получено ",
            "deposit",
            "refund",
            "salary"
        )

    private val EXPENSE_KEYWORDS =
        listOf(
            "покупка",
            "оплата",
            "оплачено",
            "списание",
            "списано",
            "перевод по сбп",
            "перевод сбп",
            "исходящий перевод",
            "перевод ",
            "выдача наличных",
            "снятие наличных",
            "снятие ",
            "выдача ",
            "платёж",
            "платеж",
            "автоплатеж",
            "автоплатёж",
            "комиссия",
            "подписка",
            "purchase",
            "payment",
            "withdrawal"
        )

    private val SPAM_KEYWORDS =
        listOf(
            "кредит одобрен",
            "спецпредложение",
            "персональное предложение",
            "скидка до",
            "оцените приложение",
            "выгодный вклад",
            "доставка карты",
            "уведомление об обновлении"
        )

    private val AMOUNT_REGEX =
        Regex(
            "(?iu)(?<![\\p{N}*•])([+−–-]?)\\s*" +
                "((?:\\d{1,3}(?:[\\s\\u00A0\\u202F]\\d{3})+|\\d+)(?:[.,]\\d{1,2})?)" +
                "[\\s\\u00A0\\u202F]*(₽|руб\\.?|р\\.?|rub|\\$|usd|€|eur)(?![\\p{L}\\p{N}])"
        )

    private val LAST4_REGEX =
        Regex(
            "(?iu)(?:mir|visa|mastercard|mc|карт[аыуе]|сч[её]т[ауе]?|мир|счет)" +
                "\\s*[-–—]?\\s*(?:[*•·]{1,4})?\\s*(\\d{4})(?!\\d)|(?:[*•·]{1,4})\\s*(\\d{4})(?!\\d)"
        )

    private val BALANCE_TAIL_REGEX =
        Regex("""(?iu)\s*(?:баланс|доступно|остаток|balance)[:\s].*$""")

    private val MERCHANT_CLEAN_PREFIX_REGEX =
        Regex(
            "(?iu)^(?:покупка|оплата|оплачено|списание|списано|зачисление|зачислено|" +
                "пополнение|пополнено|перевод по сбп|перевод сбп|перевод от|перевод|" +
                "возврат покупки|возврат средств|возврат|выдача наличных|снятие наличных|" +
                "снятие|кэшбэк|кешбэк|cashback|платеж|платёж|автоплатеж|автоплатёж|" +
                "начисление процентов|начислены проценты|поступление|зарплата|аванс)" +
                "\\s*(?:в|из|от|на|через|по)?\\s*"
        )

    private val BANK_NAME_CLEAN_REGEX =
        Regex(
            "(?iu)(?<![\\p{L}\\p{N}])(?:сбербанк|сбер|sberbank|sber|альфа-банк|альфабанк|альфа|" +
                "alfa-bank|alfabank|отп\\s*банк|отп|otp\\s*bank|otp)(?![\\p{L}\\p{N}])"
        )

    private val TX_WORD_CLEAN_REGEX =
        Regex(
            "(?iu)(?<![\\p{L}\\p{N}])(?:покупка|оплата|оплачено|списание|списано|зачисление|зачислено|" +
                "пополнение|пополнено|перевод по сбп|перевод сбп|исходящий перевод|" +
                "входящий перевод|перевод|возврат покупки|возврат средств|возврат|" +
                "выдача наличных|снятие наличных|снятие|кэшбэк|кешбэк|cashback|" +
                "начисление процентов|начислены проценты|зарплата|аванс|поступление)(?![\\p{L}\\p{N}])"
        )

    private val TIMESTAMP_CLEAN_REGEX =
        Regex(
            "(?iu)(?<![\\p{L}\\p{N}])" +
                "(?:в\\s+\\d{1,2}:\\d{2}|\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}|\\d{1,2}:\\d{2})" +
                "(?![\\p{L}\\p{N}])"
        )

    private val CARD_WORD_CLEAN_REGEX =
        Regex(
            "(?iu)(?<![\\p{L}\\p{N}])(?:mir|visa|mastercard|карт[аыуе]|сч[её]т[ауе]?|мир|счет)(?![\\p{L}\\p{N}])"
        )

    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val PUNCT_CLEAN_REGEX = Regex("""^[\s.,:;!?\-–—/\\·•]+|[\s.,:;!?\-–—/\\·•]+$""")
    private val MIDDOT_SEPARATOR_REGEX = Regex("""\s*[·•]+\s*""")
    private val TRAILING_PREP_REGEX = Regex("""(?iu)\s+(?:со|с|на|по|из|от|в|для)$""")
    private val LEADING_PREP_REGEX = Regex("""(?iu)^(?:со|с|на|по|из|от|в|для)\s+""")

    fun parse(
        bank: BankSource,
        title: String,
        text: String,
        occurredAtMs: Long,
        defaultCurrency: String = "RUB"
    ): ParseOutcome {
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        val combined = listOf(cleanTitle, cleanText).filter { it.isNotBlank() }.joinToString(". ")
        val lower = combined.lowercase(Locale.ROOT)
        return when {
            combined.isBlank() -> ParseOutcome.SkippedNonTransaction
            OtpFilter.isOtp(cleanTitle, cleanText) -> ParseOutcome.SkippedOtp
            DECLINED_KEYWORDS.any { lower.contains(it) } -> ParseOutcome.SkippedDeclined
            SPAM_KEYWORDS.any { lower.contains(it) } -> ParseOutcome.SkippedNonTransaction
            else -> parseTransactionBody(bank, cleanTitle, cleanText, combined, lower, occurredAtMs, defaultCurrency)
        }
    }

    private fun parseTransactionBody(
        bank: BankSource,
        cleanTitle: String,
        cleanText: String,
        combined: String,
        lower: String,
        occurredAtMs: Long,
        defaultCurrency: String
    ): ParseOutcome {
        val amountMatch = findOperationAmount(stripBalanceTail(combined)) ?: return ParseOutcome.SkippedNonTransaction
        val amountMinor = parseMinorAmount(amountMatch.groupValues[2]) ?: return ParseOutcome.SkippedNonTransaction
        if (amountMinor <= 0L) return ParseOutcome.SkippedNonTransaction

        val txType = classifyType(lower, amountMatch.groupValues[1]) ?: return ParseOutcome.SkippedNonTransaction
        val currency = normalizeCurrency(amountMatch.groupValues[3], defaultCurrency)
        val last4 = extractLast4(combined)
        val merchant = extractMerchant(cleanTitle, cleanText, amountMatch.value, last4)
        val minuteBucket2Min = occurredAtMs / TWO_MINUTES_MS
        val hash = computeExternalHash(bank, txType, amountMinor, last4, merchant, minuteBucket2Min)
        return ParseOutcome.Parsed(
            ParsedBankTransaction(
                bank = bank,
                type = txType,
                amountMinor = amountMinor,
                currency = currency,
                last4 = last4,
                merchant = merchant,
                occurredAtMs = occurredAtMs,
                minuteBucket2Min = minuteBucket2Min,
                externalHash = hash
            )
        )
    }

    fun computeExternalHash(
        bank: BankSource,
        type: TransactionType,
        amountMinor: Long,
        last4: String?,
        merchant: String,
        minuteBucket2Min: Long
    ): String {
        val merchantNorm = normalizeMerchant(merchant)
        val seed = "${bank.wireName}|${type.wireName}|$amountMinor|${last4.orEmpty()}|$merchantNorm|$minuteBucket2Min"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "apush:$hex"
    }

    internal fun normalizeMerchant(merchant: String): String = merchant
        .lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
        .take(40)

    private fun stripBalanceTail(text: String): String = text.replace(BALANCE_TAIL_REGEX, "").trim()

    private fun findOperationAmount(text: String): MatchResult? = AMOUNT_REGEX.findAll(text).firstOrNull { match ->
        // Skip numbers explicitly preceded by "баланс" / "доступно" / "остаток"
        val prefix = text.substring(maxOf(0, match.range.first - 14), match.range.first).lowercase(Locale.ROOT)
        !prefix.contains("баланс") && !prefix.contains("доступно") && !prefix.contains("остаток")
    }

    private fun parseMinorAmount(raw: String): Long? {
        val cleaned =
            raw.replace("\u00A0", "")
                .replace("\u202F", "")
                .replace(" ", "")
                .replace(',', '.')
        val parts = cleaned.split('.')
        if (parts.size > 2) return null
        val major = parts[0].toLongOrNull() ?: return null
        val minor =
            if (parts.size == 2) {
                val frac = parts[1].take(2).padEnd(2, '0')
                frac.toLongOrNull() ?: return null
            } else {
                0L
            }
        return runCatching { Math.addExact(Math.multiplyExact(major, 100L), minor) }.getOrNull()
    }

    private fun normalizeCurrency(raw: String, fallback: String): String {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return when {
            lower == "₽" || lower.startsWith("р") || lower == "rub" -> "RUB"
            lower == "$" || lower == "usd" -> "USD"
            lower == "€" || lower == "eur" -> "EUR"
            else -> fallback
        }
    }

    private fun classifyType(lower: String, sign: String): TransactionType? = when {
        PASSIVE_INCOME_KEYWORDS.any { lower.contains(it) } -> TransactionType.PASSIVE_INCOME
        INCOME_KEYWORDS.any { lower.contains(it) } -> TransactionType.INCOME
        EXPENSE_KEYWORDS.any { lower.contains(it) } -> TransactionType.EXPENSE
        sign == "+" -> TransactionType.INCOME
        sign == "-" || sign == "−" || sign == "–" -> TransactionType.EXPENSE
        else -> null
    }

    private fun extractLast4(text: String): String? {
        val matches = LAST4_REGEX.findAll(text).toList()
        for (match in matches) {
            val digits = match.groupValues[1].ifBlank { match.groupValues[2] }
            if (digits.length == 4) return digits
        }
        return null
    }

    private fun extractMerchant(title: String, text: String, amountRaw: String, last4: String?): String {
        val source = text.ifBlank { title }
        var candidate = stripBalanceTail(source)
        // Strip card prefix like "MIR-4821", "Счёт *1234", "••9901"
        candidate = candidate.replace(LAST4_REGEX, " ")
        candidate = candidate.replace(amountRaw, " ")
        candidate = candidate.replace(TIMESTAMP_CLEAN_REGEX, " ")
        candidate = candidate.replace(CARD_WORD_CLEAN_REGEX, " ")
        if (last4 != null) {
            candidate = candidate.replace(last4, " ")
        }
        // Strip bank names so merchant stays concise
        candidate = candidate.replace(BANK_NAME_CLEAN_REGEX, " ")
        candidate = candidate.replace(TX_WORD_CLEAN_REGEX, " ")
        candidate = candidate.replace(MERCHANT_CLEAN_PREFIX_REGEX, " ")
        candidate = candidate.replace(MIDDOT_SEPARATOR_REGEX, " ")
        candidate = candidate.replace(MULTI_SPACE_REGEX, " ")
        candidate = candidate.replace(PUNCT_CLEAN_REGEX, "").trim()
        repeat(3) {
            candidate = candidate.replace(TRAILING_PREP_REGEX, "").trim()
            candidate = candidate.replace(LEADING_PREP_REGEX, "").trim()
            candidate = candidate.replace(PUNCT_CLEAN_REGEX, "").trim()
        }

        if (candidate.isBlank() && title.isNotBlank() && title != source) {
            return extractMerchant("", title, amountRaw, last4)
        }
        return candidate.take(64)
    }

    private const val TWO_MINUTES_MS = 120_000L
}
