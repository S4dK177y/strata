package app.strata.feature.pushcapture

import app.strata.core.finance.AccountSelection
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import java.util.Locale

data class MatchableAccount(
    val account: FinanceAccount,
    val bankName: String? = null,
    val last4Digits: String? = null,
    val currency: String = "RUB"
)

object AccountCategoryMatcher {
    fun matchAccount(
        bank: BankSource,
        last4: String?,
        currency: String,
        accounts: List<MatchableAccount>
    ): MatchableAccount? {
        val active = accounts.filter { it.account.isActive && it.account.deletedAt == null }
        if (active.isEmpty()) return null

        // 1. Exact last4 match (preferring same bank if multiple cards share last4)
        if (!last4.isNullOrBlank()) {
            val byLast4 = active.filter { it.last4Digits?.trim() == last4 }
            if (byLast4.size == 1) return byLast4.first()
            if (byLast4.size > 1) {
                byLast4.firstOrNull { matchesBank(it, bank) }?.let { return it }
                return byLast4.firstOrNull { it.currency.equals(currency, true) } ?: byLast4.first()
            }
        }

        // 2. Bank name / account name match (prefer matching currency + default/debit)
        val byBank = active.filter { matchesBank(it, bank) }
        if (byBank.isNotEmpty()) {
            val sameCurrency = byBank.filter { it.currency.equals(currency, true) }.ifEmpty { byBank }
            val picked = AccountSelection.pickDefaultAccount(sameCurrency.map { it.account })
            return sameCurrency.firstOrNull { it.account.id == picked?.id } ?: sameCurrency.first()
        }

        // 3. Smart default account fallback
        val sameCurrency = active.filter { it.currency.equals(currency, true) }.ifEmpty { active }
        val picked = AccountSelection.pickDefaultAccount(sameCurrency.map { it.account })
        return sameCurrency.firstOrNull { it.account.id == picked?.id } ?: sameCurrency.first()
    }

    fun matchCategoryId(
        type: TransactionType,
        merchant: String,
        categories: List<FinanceCategory>,
        recentTransactions: List<FinanceTransaction>,
        categoryHints: Map<String, String?> = emptyMap(),
        merchantRules: List<MerchantCategoryRule> = emptyList(),
        rawText: String = ""
    ): String? {
        val expectedKind =
            when (type) {
                TransactionType.EXPENSE, TransactionType.COMPENSATION -> "expense"
                TransactionType.INCOME, TransactionType.PASSIVE_INCOME -> "income"
                else -> return null
            }
        val scopedCategories = categories.filter { it.kind == expectedKind }
        if (scopedCategories.isEmpty()) return null
        val allowedIds = scopedCategories.map { it.id }.toSet()

        // 0. Custom user merchant auto-categorization rules (highest priority)
        MerchantRuleEngine.matchCategoryId(
            rules = merchantRules,
            merchant = merchant,
            rawText = rawText,
            allowedCategoryIds = allowedIds
        )?.let { return it }

        val normMerchant = BankNotificationParser.normalizeMerchant(merchant)

        // 1. Historical confirmed transaction match by normalized merchant/comment
        if (normMerchant.length >= 3) {
            val historyMatch =
                recentTransactions
                    .asSequence()
                    .filter {
                        it.status == TransactionStatus.CONFIRMED &&
                            it.type == type &&
                            it.categoryId in allowedIds &&
                            it.comment.isNotBlank()
                    }
                    .firstOrNull { tx ->
                        val normComment = BankNotificationParser.normalizeMerchant(tx.comment)
                        normComment == normMerchant ||
                            normComment.contains(normMerchant) ||
                            (normComment.length >= 4 && normMerchant.contains(normComment))
                    }
            if (historyMatch != null) return historyMatch.categoryId
        }

        // 2. Passive income shortcut (cashback / interest)
        if (type == TransactionType.PASSIVE_INCOME) {
            scopedCategories.firstOrNull { it.isPassive }?.let { return it.id }
        }

        // 3. Lightweight keyword hint match against category name / hint
        if (normMerchant.isNotBlank()) {
            val keywords = keywordHintsFor(normMerchant)
            if (keywords.isNotEmpty()) {
                scopedCategories.firstOrNull { cat ->
                    val hay = "${cat.name} ${categoryHints[cat.id].orEmpty()}".lowercase(Locale.ROOT)
                    keywords.any { hay.contains(it) }
                }?.let { return it.id }
            }
        }
        return null
    }

    private fun matchesBank(item: MatchableAccount, bank: BankSource): Boolean {
        val hay = "${item.bankName.orEmpty()} ${item.account.name}".lowercase(Locale.ROOT)
        return bank.bankAliases.any { hay.contains(it) }
    }

    private fun keywordHintsFor(normMerchant: String): List<String> = when {
        listOf("пятероч", "перекрест", "магнит", "вкусвилл", "ашан", "лента", "самокат", "яндекс лавка", "продукты")
            .any { normMerchant.contains(it) } -> listOf("продукт", "еда", "супермаркет", "grocer", "food")
        listOf("кофе", "cofix", "surf", "шоколадница", "мак", "вкусно", "бургер", "kfc", "ресторан", "кафе", "додо")
            .any { normMerchant.contains(it) } -> listOf("кафе", "ресторан", "еда", "кофе", "cafe", "dining", "coffee")
        listOf("яндекс go", "яндекс такси", "uber", "ситимобил", "метро", "ржд", "аэрофлот", "азс", "лукойл", "газпром")
            .any { normMerchant.contains(it) } -> listOf("транспорт", "такси", "авто", "transport", "taxi", "fuel")
        listOf("аптека", "еаптека", "ригла", "инвитро", "клиника")
            .any { normMerchant.contains(it) } -> listOf("здоров", "аптек", "медиц", "health", "pharmacy")
        listOf("ozon", "wildberries", "яндекс маркет", "маркет", "озон")
            .any { normMerchant.contains(it) } -> listOf("покуп", "маркет", "шопинг", "shopping")
        else -> emptyList()
    }
}
