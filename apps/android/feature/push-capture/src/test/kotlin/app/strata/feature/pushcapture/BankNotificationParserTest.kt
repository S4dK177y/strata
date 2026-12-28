package app.strata.feature.pushcapture

import app.strata.core.finance.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankNotificationParserTest {
    private val baseMs = 1_765_000_080_000L // aligned cleanly inside a 2-min bucket

    private fun parseOk(bank: BankSource, title: String, text: String, atMs: Long = baseMs): ParsedBankTransaction {
        val outcome = BankNotificationParser.parse(bank, title, text, atMs)
        assertTrue("Expected Parsed for [$title | $text], got $outcome", outcome is ParseOutcome.Parsed)
        return (outcome as ParseOutcome.Parsed).transaction
    }

    // --- Sber ---
    @Test
    fun sberSmsPurchaseWithCommaAndBalance() {
        val tx = parseOk(BankSource.SBER, "900", "MIR-4821 15:42 Покупка 640,50р ПЯТЕРОЧКА Баланс: 14 200р")
        assertEquals(BankSource.SBER, tx.bank)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(64050L, tx.amountMinor)
        assertEquals("RUB", tx.currency)
        assertEquals("4821", tx.last4)
        assertTrue(tx.merchant.contains("ПЯТЕРОЧКА", ignoreCase = true))
        assertTrue(tx.externalHash.startsWith("apush:"))
    }

    @Test
    fun sberPushExpenseWithNbspThousands() {
        val tx = parseOk(BankSource.SBER, "СберБанк", "Покупка 12\u00A0450,99\u202F₽ OZON карта ••4821")
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(1_245_099L, tx.amountMinor)
        assertEquals("4821", tx.last4)
        assertEquals("OZON", tx.merchant)
    }

    @Test
    fun sberSalaryIncome() {
        val tx = parseOk(BankSource.SBER, "900", "MIR-4821 10:00 Зачисление зарплаты 85 000р Баланс: 95 000р")
        assertEquals(TransactionType.INCOME, tx.type)
        assertEquals(8_500_000L, tx.amountMinor)
        assertEquals("4821", tx.last4)
    }

    @Test
    fun sberIncomingTransfer() {
        val tx = parseOk(BankSource.SBER, "900", "СЧЁТ *1234 Перевод от Иван И. 3 500р Баланс: 10 000р")
        assertEquals(TransactionType.INCOME, tx.type)
        assertEquals(350_000L, tx.amountMinor)
        assertEquals("1234", tx.last4)
    }

    @Test
    fun sberOutgoingSbpTransfer() {
        val tx = parseOk(BankSource.SBER, "СберБанк", "Перевод по СБП 1 200 ₽ с карты *4821")
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(120_000L, tx.amountMinor)
        assertEquals("4821", tx.last4)
    }

    @Test
    fun sberCashbackPassiveIncome() {
        val tx = parseOk(BankSource.SBER, "СберБанк", "Зачисление кэшбэка 450,25 ₽ на карту *4821")
        assertEquals(TransactionType.PASSIVE_INCOME, tx.type)
        assertEquals(45_025L, tx.amountMinor)
    }

    @Test
    fun sberRefundIsIncome() {
        val tx = parseOk(BankSource.SBER, "900", "MIR-4821 Возврат покупки 2 100,00р WILDBERRIES")
        assertEquals(TransactionType.INCOME, tx.type)
        assertEquals(210_000L, tx.amountMinor)
        assertEquals("4821", tx.last4)
    }

    @Test
    fun sberPromoCodeDoesNotTriggerOtpFilter() {
        val tx = parseOk(BankSource.SBER, "СберБанк", "Покупка 990 ₽ Самокат (промокод учтён) ••4821")
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(99_000L, tx.amountMinor)
    }

    // --- Alfa-Bank ---
    @Test
    fun alfaPushExpense() {
        val tx = parseOk(BankSource.ALFA, "Альфа-Банк", "Списание 1 250,00 ₽ · ВкусВилл · ••9901")
        assertEquals(BankSource.ALFA, tx.bank)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(125_000L, tx.amountMinor)
        assertEquals("9901", tx.last4)
        assertTrue(tx.merchant.contains("ВкусВилл", ignoreCase = true))
    }

    @Test
    fun alfaCashbackPassiveIncome() {
        val tx = parseOk(BankSource.ALFA, "Альфа-Банк", "Зачисление 1 250 ₽ · Кэшбэк за ноябрь на счёт *9901")
        assertEquals(TransactionType.PASSIVE_INCOME, tx.type)
        assertEquals(125_000L, tx.amountMinor)
        assertEquals("9901", tx.last4)
        assertFalse("Merchant must not contain middot: '${tx.merchant}'", tx.merchant.contains("·"))
        assertFalse("Merchant must not end with 'на': '${tx.merchant}'", tx.merchant.endsWith("на"))
    }

    @Test
    fun alfaInterestPassiveIncome() {
        val tx = parseOk(BankSource.ALFA, "Alfa-Bank", "Начисление процентов 3 452,05 RUB по счёту *7788")
        assertEquals(TransactionType.PASSIVE_INCOME, tx.type)
        assertEquals(345_205L, tx.amountMinor)
        assertEquals("7788", tx.last4)
    }

    @Test
    fun alfaUsdAndEurCurrencies() {
        val usd = parseOk(BankSource.ALFA, "Alfa-Bank", "Purchase 49.99 USD card *5511 Netflix")
        assertEquals(TransactionType.EXPENSE, usd.type)
        assertEquals(4999L, usd.amountMinor)
        assertEquals("USD", usd.currency)
        assertEquals("5511", usd.last4)

        val eur = parseOk(BankSource.ALFA, "Alfa-Bank", "Payment 15,50 € card *5511 Bolt")
        assertEquals(TransactionType.EXPENSE, eur.type)
        assertEquals(1550L, eur.amountMinor)
        assertEquals("EUR", eur.currency)
    }

    @Test
    fun alfaDepositIncome() {
        val tx = parseOk(BankSource.ALFA, "AlfaBank", "Пополнение 50 000 ₽ на счёт *9901")
        assertEquals(TransactionType.INCOME, tx.type)
        assertEquals(5_000_000L, tx.amountMinor)
    }

    // --- OTP Bank ---
    @Test
    fun otpBankPurchaseDoesNotSelfBlockAsOtpCode() {
        val tx = parseOk(BankSource.OTP, "OTP Bank", "Оплата 499.00 RUB по карте *3104 Cofix")
        assertEquals(BankSource.OTP, tx.bank)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(49_900L, tx.amountMinor)
        assertEquals("RUB", tx.currency)
        assertEquals("3104", tx.last4)
        assertTrue(tx.merchant.contains("Cofix", ignoreCase = true))
    }

    @Test
    fun otpBankRuPushCashback() {
        val tx = parseOk(BankSource.OTP, "ОТП Банк", "Зачислен кешбэк 320,00 ₽ на карту ••3104")
        assertEquals(TransactionType.PASSIVE_INCOME, tx.type)
        assertEquals(32_000L, tx.amountMinor)
        assertEquals("3104", tx.last4)
    }

    @Test
    fun otpBankWithdrawal() {
        val tx = parseOk(BankSource.OTP, "OTP_Bank", "Выдача наличных 5 000 руб. карта *3104 Баланс 10 000 руб.")
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(500_000L, tx.amountMinor)
        assertEquals("3104", tx.last4)
    }

    @Test
    fun otpBankAuthCodeIsStrictlyBlocked() {
        val outcome =
            BankNotificationParser.parse(
                BankSource.OTP,
                "OTP Bank",
                "Никому не сообщайте код подтверждения 847291 для оплаты 1 200 RUB",
                baseMs
            )
        assertEquals(ParseOutcome.SkippedOtp, outcome)
    }

    // --- OTP negative filter tests ---
    @Test
    fun otpCodesAcrossFormatsAreAlwaysRejected() {
        val samples =
            listOf(
                "900" to "Никому не сообщайте код 482910 для входа в СберБанк Онлайн",
                "Alfa-Bank" to "Код: 5512. Для подтверждения операции на сумму 2500р",
                "OTP Bank" to "Одноразовый пароль для входа: 912345",
                "Sberbank" to "3-D Secure code 7741 for 1000 RUB",
                "Alfa-Bank" to "Verification code: 339911 — never share it",
                "900" to "Не сообщайте код сотрудникам банка: 1122",
                "Alfa-Bank" to "CVC код вашей карты обновлён",
                "900" to "Ваш OTP 654321 для подтверждения"
            )
        samples.forEach { (title, text) ->
            assertTrue("Expected OTP block for [$title | $text]", OtpFilter.isOtp(title, text))
            assertEquals(
                ParseOutcome.SkippedOtp,
                BankNotificationParser.parse(BankSource.SBER, title, text, baseMs)
            )
        }
    }

    // --- Declined & Non-transaction ---
    @Test
    fun declinedOperationsAreSkipped() {
        val res1 = BankNotificationParser.parse(BankSource.SBER, "900", "MIR-4821 Отказ Покупка 5000р OZON", baseMs)
        val res2 =
            BankNotificationParser.parse(
                BankSource.ALFA,
                "Альфа-Банк",
                "Недостаточно средств для оплаты 1 200 ₽ Яндекс Go",
                baseMs
            )
        val res3 = BankNotificationParser.parse(BankSource.OTP, "OTP Bank", "Payment declined 50 USD", baseMs)
        assertEquals(ParseOutcome.SkippedDeclined, res1)
        assertEquals(ParseOutcome.SkippedDeclined, res2)
        assertEquals(ParseOutcome.SkippedDeclined, res3)
    }

    @Test
    fun marketingAndBalanceOnlyAreSkipped() {
        val promo =
            BankNotificationParser.parse(
                BankSource.ALFA,
                "Альфа-Банк",
                "Вам одобрен кредит на 500 000 ₽ на выгодных условиях",
                baseMs
            )
        val balanceOnly =
            BankNotificationParser.parse(
                BankSource.SBER,
                "900",
                "MIR-4821 Баланс: 14 200,50р",
                baseMs
            )
        assertEquals(ParseOutcome.SkippedNonTransaction, promo)
        assertEquals(ParseOutcome.SkippedNonTransaction, balanceOnly)
    }

    // --- Deduplication hash ---
    @Test
    fun duplicatePushAndSmsInsideSame2MinBucketShareExternalHash() {
        val push = parseOk(BankSource.SBER, "СберБанк", "Покупка 640,50 ₽ Пятёрочка ••4821", baseMs + 5_000L)
        val sms =
            parseOk(
                BankSource.SBER,
                "900",
                "MIR-4821 Покупка 640,50р Пятёрочка Баланс: 10 000р",
                baseMs + 40_000L
            )
        assertEquals(push.merchant, sms.merchant)
        assertEquals(push.externalHash, sms.externalHash)
    }

    @Test
    fun different2MinBucketProducesDifferentHash() {
        val first = parseOk(BankSource.SBER, "900", "MIR-4821 Покупка 640,50р ПЯТЕРОЧКА", baseMs)
        val later = parseOk(BankSource.SBER, "900", "MIR-4821 Покупка 640,50р ПЯТЕРОЧКА", baseMs + 130_000L)
        assertNotEquals(first.externalHash, later.externalHash)
    }

    // --- Package & SMS sender detection ---
    @Test
    fun packageAndSmsDetectionCoversSupportedBanks() {
        assertEquals(BankSource.SBER, BankSource.detectFromPackage("ru.sberbankmobile"))
        assertEquals(BankSource.SBER, BankSource.detectFromPackage("ru.sberbank.sbol.alt"))
        assertEquals(BankSource.ALFA, BankSource.detectFromPackage("ru.alfabank.mobile.android"))
        assertEquals(BankSource.ALFA, BankSource.detectFromPackage("ru.alfabank.oavdo.amc"))
        assertEquals(BankSource.OTP, BankSource.detectFromPackage("ru.otpbank.mobile"))
        assertNull(BankSource.detectFromPackage("org.telegram.messenger"))
        assertFalse(BankSource.isLikelyBankPackage("org.telegram.messenger"))
        assertTrue(BankSource.isLikelyBankPackage("com.example.sbol.clone"))

        assertEquals(BankSource.SBER, BankSource.detectFromSmsSender("900", "Покупка 100р"))
        assertEquals(BankSource.ALFA, BankSource.detectFromSmsSender("Alfa-Bank", "Списание 200р"))
        assertEquals(BankSource.OTP, BankSource.detectFromSmsSender("OTP Bank", "Оплата 300 RUB"))
        assertNull(BankSource.detectFromSmsSender("Mom", "Купи молока"))
    }
}
