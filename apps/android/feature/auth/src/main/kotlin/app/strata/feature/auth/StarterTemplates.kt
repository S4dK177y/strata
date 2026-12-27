package app.strata.feature.auth

import app.strata.core.model.AppLocale

data class SupportedCurrencyOption(val code: String, val symbol: String, val labelRu: String, val labelEn: String)

data class StarterAccountTemplate(
    val key: String,
    val nameRu: String,
    val nameEn: String,
    val type: String,
    val initialBalanceText: String = "0",
    val creditLimitText: String = "0",
    val selected: Boolean = true
)

data class StarterCategoryTemplate(
    val key: String,
    val nameRu: String,
    val nameEn: String,
    val kind: String,
    val isPassive: Boolean = false,
    val icon: String,
    val selected: Boolean = true
)

object StarterTemplates {
    val CURRENCIES: List<SupportedCurrencyOption> =
        listOf(
            SupportedCurrencyOption("RUB", "₽", "RUB (₽)", "RUB (₽)"),
            SupportedCurrencyOption("USD", "$", "USD ($)", "USD ($)"),
            SupportedCurrencyOption("EUR", "€", "EUR (€)", "EUR (€)"),
            SupportedCurrencyOption("KZT", "₸", "KZT (₸)", "KZT (₸)"),
            SupportedCurrencyOption("TRY", "₺", "TRY (₺)", "TRY (₺)"),
            SupportedCurrencyOption("GBP", "£", "GBP (£)", "GBP (£)")
        )

    fun defaultAccounts(): List<StarterAccountTemplate> = listOf(
        StarterAccountTemplate("main-debit", "Основная карта", "Main Checking Card", "debit", selected = true),
        StarterAccountTemplate("cash-wallet", "Наличные", "Cash Wallet", "cash", selected = true),
        StarterAccountTemplate("savings-vault", "Накопительный счёт", "Savings Account", "savings", selected = true),
        StarterAccountTemplate("credit-card", "Кредитная карта", "Credit Card", "credit", selected = false)
    )

    fun defaultCategories(): List<StarterCategoryTemplate> = listOf(
        StarterCategoryTemplate("groceries", "Продукты", "Groceries", "expense", icon = "shopping-cart"),
        StarterCategoryTemplate("dining", "Кафе и рестораны", "Dining & Coffee", "expense", icon = "utensils"),
        StarterCategoryTemplate("transport", "Транспорт", "Transport", "expense", icon = "car"),
        StarterCategoryTemplate("housing", "Жильё и ЖКУ", "Housing & Utilities", "expense", icon = "home"),
        StarterCategoryTemplate("subscriptions", "Подписки и связь", "Subscriptions", "expense", icon = "smartphone"),
        StarterCategoryTemplate("health", "Здоровье", "Health", "expense", icon = "heart-pulse"),
        StarterCategoryTemplate(
            "shopping",
            "Покупки и одежда",
            "Shopping",
            "expense",
            icon = "shopping-bag",
            selected = false
        ),
        StarterCategoryTemplate(
            "travel",
            "Путешествия",
            "Travel",
            "expense",
            icon = "plane",
            selected = false
        ),
        StarterCategoryTemplate("salary", "Зарплата", "Salary", "income", icon = "briefcase"),
        StarterCategoryTemplate("freelance", "Подработка", "Freelance", "income", icon = "laptop", selected = false),
        StarterCategoryTemplate("cashback", "Кэшбэк", "Cashback", "income", isPassive = true, icon = "percent"),
        StarterCategoryTemplate(
            "interest",
            "Проценты по вкладу",
            "Savings Interest",
            "income",
            isPassive = true,
            icon = "landmark"
        )
    )

    fun localize(nameRu: String, nameEn: String, locale: AppLocale): String =
        if (locale == AppLocale.EN) nameEn else nameRu

    fun currencySymbol(code: String): String = CURRENCIES.firstOrNull { it.code == code }?.symbol ?: code
}
