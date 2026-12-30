package app.strata.feature.pushcapture

import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class MerchantMatchMode {
    CONTAINS,
    STARTS_WITH,
    EXACT
}

@Serializable
data class MerchantCategoryRule(
    val id: String,
    val pattern: String,
    val categoryId: String,
    val matchType: MerchantMatchMode = MerchantMatchMode.CONTAINS,
    val enabled: Boolean = true
)

object MerchantRuleEngine {
    const val MAX_PATTERN_LENGTH = 120

    private val whitespaceRegex = Regex("\\s+")
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun normalize(text: String): String = text
        .trim()
        .lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace(whitespaceRegex, " ")

    fun validatePattern(pattern: String): String? {
        val trimmed = pattern.trim()
        return when {
            trimmed.isBlank() -> "empty"
            trimmed.length > MAX_PATTERN_LENGTH -> "too_long"
            else -> null
        }
    }

    fun matches(rule: MerchantCategoryRule, merchant: String, rawText: String = ""): Boolean {
        if (!rule.enabled) return false
        val needle = normalize(rule.pattern)
        if (needle.isBlank()) return false
        val normMerchant = normalize(merchant)
        val normRaw = normalize(rawText)

        return when (rule.matchType) {
            MerchantMatchMode.CONTAINS ->
                (normMerchant.isNotEmpty() && normMerchant.contains(needle)) ||
                    (normRaw.isNotEmpty() && normRaw.contains(needle))
            MerchantMatchMode.STARTS_WITH -> normMerchant.isNotEmpty() && normMerchant.startsWith(needle)
            MerchantMatchMode.EXACT -> normMerchant.isNotEmpty() && normMerchant == needle
        }
    }

    fun matchCategoryId(
        rules: List<MerchantCategoryRule>,
        merchant: String,
        rawText: String,
        allowedCategoryIds: Set<String>
    ): String? {
        if (rules.isEmpty() || allowedCategoryIds.isEmpty()) return null
        return rules
            .firstOrNull { rule ->
                rule.enabled &&
                    rule.categoryId in allowedCategoryIds &&
                    matches(rule = rule, merchant = merchant, rawText = rawText)
            }
            ?.categoryId
    }

    fun encodeRules(rules: List<MerchantCategoryRule>): String = json.encodeToString(rules)

    fun decodeRules(raw: String?): List<MerchantCategoryRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<MerchantCategoryRule>>(raw) }.getOrDefault(emptyList())
    }
}
