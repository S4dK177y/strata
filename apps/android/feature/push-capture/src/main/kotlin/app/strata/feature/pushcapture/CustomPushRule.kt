package app.strata.feature.pushcapture

import app.strata.core.finance.TransactionType
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class RuleMatchMode {
    SUBSTRING,
    REGEX
}

@Serializable
data class CustomPushRule(
    val id: String,
    val name: String,
    val pattern: String,
    val matchMode: RuleMatchMode = RuleMatchMode.SUBSTRING,
    val typeOverride: String? = null,
    val bankOverride: String? = null,
    val merchantOverride: String? = null,
    val packageFilter: String? = null,
    val enabled: Boolean = true
) {
    fun resolvedType(): TransactionType? = typeOverride?.let { raw ->
        TransactionType.entries.firstOrNull { it.wireName.equals(raw.trim(), ignoreCase = true) }
    }

    fun resolvedBank(): BankSource? = BankSource.fromWireName(bankOverride)
}

object CustomRuleEngine {
    private const val MAX_PATTERN_LENGTH = 200

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun validatePattern(pattern: String, mode: RuleMatchMode): String? {
        val trimmed = pattern.trim()
        return when {
            trimmed.isBlank() -> "empty"
            trimmed.length > MAX_PATTERN_LENGTH -> "too_long"
            mode == RuleMatchMode.REGEX && runCatching { Regex(trimmed, RegexOption.IGNORE_CASE) }.isFailure ->
                "invalid_regex"
            else -> null
        }
    }

    fun findMatchingRule(
        rules: List<CustomPushRule>,
        packageName: String,
        title: String,
        text: String
    ): CustomPushRule? {
        if (rules.isEmpty()) return null
        val pkgLower = packageName.trim().lowercase(Locale.ROOT)
        val combined = "$title $text"
        val combinedNorm = combined.lowercase(Locale.ROOT).replace('ё', 'е')

        return rules.firstOrNull { rule ->
            matchesRule(rule, pkgLower, combined, combinedNorm)
        }
    }

    private fun matchesRule(rule: CustomPushRule, pkgLower: String, combined: String, combinedNorm: String): Boolean {
        if (!rule.enabled) return false
        val pattern = rule.pattern.trim()
        if (pattern.isBlank()) return false

        val pkgFilter = rule.packageFilter?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (pkgFilter.isNotBlank() && !pkgLower.contains(pkgFilter)) {
            return false
        }

        return when (rule.matchMode) {
            RuleMatchMode.SUBSTRING -> {
                val needle = pattern.lowercase(Locale.ROOT).replace('ё', 'е')
                combinedNorm.contains(needle)
            }
            RuleMatchMode.REGEX -> {
                runCatching { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(combined) }
                    .getOrDefault(false)
            }
        }
    }

    fun encodeRules(rules: List<CustomPushRule>): String = json.encodeToString(rules)

    fun decodeRules(raw: String?): List<CustomPushRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<CustomPushRule>>(raw) }.getOrDefault(emptyList())
    }
}
