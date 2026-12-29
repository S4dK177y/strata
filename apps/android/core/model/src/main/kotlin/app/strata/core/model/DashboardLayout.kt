package app.strata.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class DashboardSectionId(val wireName: String) {
    @SerialName("analytics_kpis")
    ANALYTICS_KPIS("analytics_kpis"),

    @SerialName("cashflow_trend")
    CASHFLOW_TREND("cashflow_trend"),

    @SerialName("category_breakdown")
    CATEGORY_BREAKDOWN("category_breakdown"),

    @SerialName("accounts")
    ACCOUNTS("accounts"),

    @SerialName("recent_operations")
    RECENT_OPERATIONS("recent_operations")
    ;

    companion object {
        fun fromWireName(value: String?): DashboardSectionId? = entries.firstOrNull { it.wireName == value }
    }
}

object DashboardLayoutOrder {
    val DEFAULT: List<DashboardSectionId> =
        listOf(
            DashboardSectionId.ANALYTICS_KPIS,
            DashboardSectionId.CASHFLOW_TREND,
            DashboardSectionId.CATEGORY_BREAKDOWN,
            DashboardSectionId.ACCOUNTS,
            DashboardSectionId.RECENT_OPERATIONS
        )

    fun normalize(raw: List<String>?): List<DashboardSectionId> {
        val result = mutableListOf<DashboardSectionId>()
        val seen = mutableSetOf<DashboardSectionId>()

        if (!raw.isNullOrEmpty()) {
            for (item in raw) {
                val parsed = DashboardSectionId.fromWireName(item)
                if (parsed != null && seen.add(parsed)) {
                    result.add(parsed)
                }
            }
        }

        for (fallback in DEFAULT) {
            if (seen.add(fallback)) {
                result.add(fallback)
            }
        }

        return result
    }

    fun moveBy(current: List<DashboardSectionId>, index: Int, delta: Int): List<DashboardSectionId> {
        if (delta == 0 || index !in current.indices) return current
        val targetIndex = index + delta
        if (targetIndex !in current.indices) return current
        val next = current.toMutableList()
        val moved = next.removeAt(index)
        next.add(targetIndex, moved)
        return next
    }

    fun toWireNames(order: List<DashboardSectionId>): List<String> = order.map { it.wireName }

    fun decodeJson(rawJson: String?, json: Json = Json): List<DashboardSectionId> {
        if (rawJson.isNullOrBlank()) return DEFAULT
        val decoded = runCatching { json.decodeFromString<List<String>>(rawJson) }.getOrNull()
        return normalize(decoded)
    }
}
