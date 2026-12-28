package app.strata.feature.pushcapture

import app.strata.core.finance.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpandedBanksAndRulesTest {
    private val baseMs = 1_765_000_080_000L

    private fun parseOk(
        bank: BankSource,
        title: String,
        text: String,
        atMs: Long = baseMs,
        rules: List<CustomPushRule> = emptyList(),
        pkg: String = ""
    ): ParsedBankTransaction {
        val outcome = BankNotificationParser.parse(bank, title, text, atMs, "RUB", rules, pkg)
        assertTrue("Expected Parsed for [$title | $text], got $outcome", outcome is ParseOutcome.Parsed)
        return (outcome as ParseOutcome.Parsed).transaction
    }

    // --- T-Bank (Tinkoff) ---
    @Test
    fun tbankPurchaseTopupSbpCashbackRefundAndDetection() {
        assertEquals(BankSource.TBANK, BankSource.detectFromPackage("com.idamob.tinkoff.android"))
        assertEquals(BankSource.TBANK, BankSource.detectFromPackage("ru.tbank.mobile"))
        assertEquals(BankSource.TBANK, BankSource.detectFromSmsSender("T-Bank", "Покупка 100р"))
        assertEquals(BankSource.TBANK, BankSource.detectFromSmsSender("Тинькофф", "Покупка 100р"))

        val buy = parseOk(BankSource.TBANK, "Т-Банк", "Покупка, карта *4812. 1 490 ₽. ВкусВилл. Доступно 25 300 ₽")
        assertEquals(TransactionType.EXPENSE, buy.type)
        assertEquals(149_000L, buy.amountMinor)
        assertEquals("4812", buy.last4)
        assertTrue(buy.merchant.contains("ВкусВилл", ignoreCase = true))

        val topup = parseOk(BankSource.TBANK, "T-Bank", "Пополнение, счёт *4812. +10 000 ₽. Доступно 35 300 ₽")
        assertEquals(TransactionType.INCOME, topup.type)
        assertEquals(1_000_000L, topup.amountMinor)

        val sbp = parseOk(BankSource.TBANK, "Т-Банк", "Перевод по СБП 2 500 ₽ с карты *4812")
        assertEquals(TransactionType.EXPENSE, sbp.type)
        assertEquals(250_000L, sbp.amountMinor)

        val cb = parseOk(BankSource.TBANK, "Т-Банк", "Начислен кэшбэк 615,40 ₽ на карту *4812")
        assertEquals(TransactionType.PASSIVE_INCOME, cb.type)
        assertEquals(61_540L, cb.amountMinor)

        val refund = parseOk(BankSource.TBANK, "Т-Банк", "Возврат 1 490 ₽ ВкусВилл карта *4812")
        assertEquals(TransactionType.INCOME, refund.type)
        assertEquals(149_000L, refund.amountMinor)

        val atm = parseOk(BankSource.TBANK, "Т-Банк", "Снятие наличных 5 000 ₽ *4812 Доступно 20 000 ₽")
        assertEquals(TransactionType.EXPENSE, atm.type)
        assertEquals(500_000L, atm.amountMinor)
    }

    // --- VTB ---
    @Test
    fun vtbPurchaseSalarySbpCashbackRefundAndDetection() {
        assertEquals(BankSource.VTB, BankSource.detectFromPackage("ru.vtb24.mobilebanking.android"))
        assertEquals(BankSource.VTB, BankSource.detectFromPackage("ru.vtb.mobilebanking.android"))
        assertEquals(BankSource.VTB, BankSource.detectFromSmsSender("1000", "Покупка 100р"))
        assertEquals(BankSource.VTB, BankSource.detectFromSmsSender("VTB", "Покупка 100р"))

        val buy = parseOk(BankSource.VTB, "1000", "Покупка 890,50р *7712 ЛЕНТА Баланс 15 000р")
        assertEquals(TransactionType.EXPENSE, buy.type)
        assertEquals(89_050L, buy.amountMinor)
        assertEquals("7712", buy.last4)
        assertTrue(buy.merchant.contains("ЛЕНТА", ignoreCase = true))

        val salary = parseOk(BankSource.VTB, "ВТБ", "Зачисление зарплаты 95 000 ₽ на счёт *7712")
        assertEquals(TransactionType.INCOME, salary.type)
        assertEquals(9_500_000L, salary.amountMinor)

        val sbp = parseOk(BankSource.VTB, "ВТБ", "Перевод через СБП 3 200 ₽ ••7712")
        assertEquals(TransactionType.EXPENSE, sbp.type)
        assertEquals(320_000L, sbp.amountMinor)

        val cb = parseOk(BankSource.VTB, "ВТБ", "Начисление кэшбэка 412,00 ₽ ••7712")
        assertEquals(TransactionType.PASSIVE_INCOME, cb.type)
        assertEquals(41_200L, cb.amountMinor)

        val refund = parseOk(BankSource.VTB, "ВТБ", "Возврат покупки 890,50 ₽ ЛЕНТА *7712")
        assertEquals(TransactionType.INCOME, refund.type)
        assertEquals(89_050L, refund.amountMinor)
    }

    // --- Ozon Bank ---
    @Test
    fun ozonPurchaseNarrowNbspTopupSbpCashbackRefundAndDetection() {
        assertEquals(BankSource.OZON, BankSource.detectFromPackage("ru.ozon.fintech.finance"))
        assertEquals(BankSource.OZON, BankSource.detectFromSmsSender("Ozon Bank", "Оплата 100 ₽"))

        val buy = parseOk(BankSource.OZON, "Озон Банк", "Оплата 2\u202F499 ₽ · OZON · карта ••1122")
        assertEquals(TransactionType.EXPENSE, buy.type)
        assertEquals(249_900L, buy.amountMinor)
        assertEquals("1122", buy.last4)
        assertFalse(buy.merchant.contains("·"))

        val topup = parseOk(BankSource.OZON, "Ozon Bank", "Пополнение карты 5 000 ₽ через СБП ••1122")
        assertEquals(TransactionType.INCOME, topup.type)
        assertEquals(500_000L, topup.amountMinor)

        val sbpOut = parseOk(BankSource.OZON, "Озон Банк", "Перевод по СБП 1 100 ₽ ••1122")
        assertEquals(TransactionType.EXPENSE, sbpOut.type)
        assertEquals(110_000L, sbpOut.amountMinor)

        val refund = parseOk(BankSource.OZON, "Озон Банк", "Возврат средств 2 499 ₽ OZON ••1122")
        assertEquals(TransactionType.INCOME, refund.type)
        assertEquals(249_900L, refund.amountMinor)

        val cb = parseOk(BankSource.OZON, "Озон Банк", "Кэшбэк 185,50 ₽ за покупки ••1122")
        assertEquals(TransactionType.PASSIVE_INCOME, cb.type)
        assertEquals(18_550L, cb.amountMinor)
    }

    // --- Yandex Pay ---
    @Test
    fun yandexPayPurchaseSaveInterestCashbackAndIgnorePoints() {
        assertEquals(BankSource.YANDEX_PAY, BankSource.detectFromPackage("com.yandex.bank"))
        assertEquals(BankSource.YANDEX_PAY, BankSource.detectFromSmsSender("Yandex Pay", "Покупка 100 ₽"))

        val buy = parseOk(BankSource.YANDEX_PAY, "Яндекс Пэй", "Покупка 540 ₽ Карта Пэй *3390 Яндекс Лавка")
        assertEquals(TransactionType.EXPENSE, buy.type)
        assertEquals(54_000L, buy.amountMinor)
        assertEquals("3390", buy.last4)

        val topup = parseOk(BankSource.YANDEX_PAY, "Яндекс Пэй", "Пополнение 7 000 ₽ ••3390")
        assertEquals(TransactionType.INCOME, topup.type)
        assertEquals(700_000L, topup.amountMinor)

        val sbp = parseOk(BankSource.YANDEX_PAY, "Яндекс Пэй", "Перевод по СБП 900 ₽ ••3390")
        assertEquals(TransactionType.EXPENSE, sbp.type)
        assertEquals(90_000L, sbp.amountMinor)

        val refund = parseOk(BankSource.YANDEX_PAY, "Яндекс Пэй", "Возврат 540 ₽ Яндекс Лавка *3390")
        assertEquals(TransactionType.INCOME, refund.type)
        assertEquals(54_000L, refund.amountMinor)

        val saveInterest =
            parseOk(BankSource.YANDEX_PAY, "Яндекс Пэй", "Начислены проценты 1 240,80 ₽ проценты по Сейву *3390")
        assertEquals(TransactionType.PASSIVE_INCOME, saveInterest.type)
        assertEquals(124_080L, saveInterest.amountMinor)

        val pointsOnly =
            BankNotificationParser.parse(BankSource.YANDEX_PAY, "Яндекс Пэй", "Начислено 250 баллов Плюса", baseMs)
        assertEquals(ParseOutcome.SkippedNonTransaction, pointsOnly)
    }

    // --- Raiffeisen ---
    @Test
    fun raiffeisenTranslitSmsAndCyrillicPushYoNormalization() {
        assertEquals(BankSource.RAIFFEISEN, BankSource.detectFromPackage("ru.raiffeisennews"))
        assertEquals(BankSource.RAIFFEISEN, BankSource.detectFromSmsSender("Raiffeisen", "Pokupka 100 RUR"))

        val translit =
            parseOk(
                BankSource.RAIFFEISEN,
                "Raiffeisen",
                "Pokupka 1 850.00 RUR; Karta *9102; YANDEX.EDA; Dostupno 32 100.00 RUR"
            )
        assertEquals(TransactionType.EXPENSE, translit.type)
        assertEquals(185_000L, translit.amountMinor)
        assertEquals("RUB", translit.currency)
        assertEquals("9102", translit.last4)
        assertTrue(translit.merchant.contains("YANDEX.EDA", ignoreCase = true))

        val cyr1 = parseOk(BankSource.RAIFFEISEN, "Райффайзен", "Покупка 760 ₽ Перекрёсток карта *9102")
        val cyr2 = parseOk(BankSource.RAIFFEISEN, "Райффайзен", "Покупка 760 ₽ Перекресток карта *9102")
        assertEquals(cyr1.externalHash, cyr2.externalHash)

        val deposit = parseOk(BankSource.RAIFFEISEN, "Райффайзен", "Zachislenie 12 000.00 RUR; Schet *9102")
        assertEquals(TransactionType.INCOME, deposit.type)
        assertEquals(1_200_000L, deposit.amountMinor)
        assertEquals("9102", deposit.last4)

        val cb = parseOk(BankSource.RAIFFEISEN, "Райффайзен", "Начислен кешбэк 550,00 ₽ *9102")
        assertEquals(TransactionType.PASSIVE_INCOME, cb.type)
        assertEquals(55_000L, cb.amountMinor)

        val refund = parseOk(BankSource.RAIFFEISEN, "Райффайзен", "Vozvrat 420.50 RUR; Karta *9102; OZON")
        assertEquals(TransactionType.INCOME, refund.type)
        assertEquals(42_050L, refund.amountMinor)
    }

    // --- Universal Heuristic Fallback ---
    @Test
    fun genericBankSmsHeuristicMatchesBankingMessagesAndRejectsPersonalChat() {
        assertTrue(
            BankNotificationParser.looksLikeGenericBankSms(
                "MyRegionalBank",
                "Покупка 450 ₽ карта *5544 Пекарня. Баланс 8 900 ₽"
            )
        )
        assertFalse(
            BankNotificationParser.looksLikeGenericBankSms(
                "Иван",
                "привет, кинь 500 ₽ за обед"
            )
        )
        assertFalse(
            BankNotificationParser.looksLikeGenericBankSms(
                "MyRegionalBank",
                "Никому не сообщайте код 123456 для входа. Покупка 450 ₽ *5544"
            )
        )
    }

    // --- Custom User Rules & Hard OTP Barrier ---
    @Test
    fun customRulesSupportSubstringRegexOverridesValidationAndJsonRoundtrip() {
        assertEquals("empty", CustomRuleEngine.validatePattern("   ", RuleMatchMode.SUBSTRING))
        assertEquals("invalid_regex", CustomRuleEngine.validatePattern("[unclosed", RuleMatchMode.REGEX))
        assertNull(CustomRuleEngine.validatePattern("coffee\\s+shop", RuleMatchMode.REGEX))

        val subRule =
            CustomPushRule(
                id = "r1",
                name = "Перекресток",
                pattern = "перекресток",
                matchMode = RuleMatchMode.SUBSTRING,
                typeOverride = TransactionType.EXPENSE.wireName,
                bankOverride = BankSource.GENERIC.wireName,
                merchantOverride = "Перекрёсток",
                enabled = true
            )
        val regexRule =
            CustomPushRule(
                id = "r2",
                name = "Partner bonus",
                pattern = "bonus\\s+payout",
                matchMode = RuleMatchMode.REGEX,
                typeOverride = TransactionType.PASSIVE_INCOME.wireName,
                bankOverride = BankSource.TBANK.wireName,
                packageFilter = "com.partner.app",
                enabled = true
            )
        val disabledRule =
            CustomPushRule(
                id = "r3",
                name = "Disabled",
                pattern = "test",
                typeOverride = TransactionType.INCOME.wireName,
                enabled = false
            )

        val encoded = CustomRuleEngine.encodeRules(listOf(subRule, regexRule, disabledRule))
        val decoded = CustomRuleEngine.decodeRules(encoded)
        assertEquals(3, decoded.size)
        assertEquals(emptyList<CustomPushRule>(), CustomRuleEngine.decodeRules("{corrupt"))

        val txSub =
            parseOk(
                BankSource.SBER,
                "MyBank",
                "Операция 990 ₽ в Перекрёсток",
                rules = decoded
            )
        assertEquals(BankSource.GENERIC, txSub.bank)
        assertEquals(TransactionType.EXPENSE, txSub.type)
        assertEquals("Перекрёсток", txSub.merchant)

        val txRegex =
            parseOk(
                BankSource.GENERIC,
                "Partner",
                "Bonus payout 750 ₽",
                rules = decoded,
                pkg = "com.partner.app"
            )
        assertEquals(BankSource.TBANK, txRegex.bank)
        assertEquals(TransactionType.PASSIVE_INCOME, txRegex.type)
        assertEquals(75_000L, txRegex.amountMinor)

        assertNull(CustomRuleEngine.findMatchingRule(decoded, "other.app", "Partner", "Bonus payout 750 ₽"))
        assertNull(CustomRuleEngine.findMatchingRule(decoded, "", "Title", "test 100 ₽"))
    }

    @Test
    fun otpBarrierAlwaysBlocksAllNewBanksEvenWithCatchAllCustomRule() {
        val catchAll =
            listOf(
                CustomPushRule(
                    id = "all",
                    name = "Catch all",
                    pattern = ".*",
                    matchMode = RuleMatchMode.REGEX,
                    typeOverride = TransactionType.EXPENSE.wireName,
                    enabled = true
                )
            )
        val otpSamples =
            listOf(
                BankSource.TBANK to ("Т-Банк" to "Никому не сообщайте код 481920 для входа в Т-Банк"),
                BankSource.VTB to ("1000" to "Код подтверждения операции 774120. Никому не говорите код"),
                BankSource.OZON to ("Ozon Bank" to "Одноразовый код 339911 для входа в Озон Банк"),
                BankSource.YANDEX_PAY to ("Яндекс Пэй" to "Код 552014 для входа в Яндекс. Никому не сообщайте"),
                BankSource.RAIFFEISEN to ("Raiffeisen" to "3D-Secure verification code 908172. Do not share this code")
            )
        for ((bank, pair) in otpSamples) {
            val outcome = BankNotificationParser.parse(bank, pair.first, pair.second, baseMs, "RUB", catchAll)
            assertEquals("OTP must be blocked for $bank", ParseOutcome.SkippedOtp, outcome)
            assertNotNull(OtpFilter.isOtp(pair.first, pair.second))
            assertTrue(OtpFilter.isOtp(pair.first, pair.second))
        }
    }
}
