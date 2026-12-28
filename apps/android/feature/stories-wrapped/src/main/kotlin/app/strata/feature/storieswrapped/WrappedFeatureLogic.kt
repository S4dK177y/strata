package app.strata.feature.storieswrapped

import app.strata.core.database.CachedFeatureFlagEntity
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.FinanceTransaction
import java.time.Instant

data class WrappedEligibility(val visible: Boolean, val isAdminPreview: Boolean, val targetYear: Int)

object WrappedFeatureLogic {
    fun isWithinScheduleWindow(
        startsAt: String?,
        endsAt: String?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        val startMs = startsAt?.takeIf {
            it.isNotBlank()
        }?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        val endMs = endsAt?.takeIf {
            it.isNotBlank()
        }?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        if (startMs != null && nowEpochMs < startMs) return false
        if (endMs != null && nowEpochMs > endMs) return false
        return true
    }

    fun evaluateFlagVisible(
        flag: CachedFeatureFlagEntity?,
        isAdmin: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Pair<Boolean, Boolean> {
        if (flag == null) return false to false
        val inWindow = isWithinScheduleWindow(flag.startsAt, flag.endsAt, nowEpochMs)
        if (flag.enabled && inWindow) return true to false
        if (isAdmin && flag.adminPreview) return true to true
        return false to false
    }

    fun resolveWrappedEligibility(
        flags: List<CachedFeatureFlagEntity>,
        isAdmin: Boolean,
        currentYear: Int,
        nowEpochMs: Long = System.currentTimeMillis()
    ): WrappedEligibility {
        val wrappedFlag =
            flags.firstOrNull { it.key == "wrapped_$currentYear" }
                ?: flags.firstOrNull { it.key.startsWith("wrapped_") }
        val year =
            wrappedFlag?.key?.removePrefix("wrapped_")?.toIntOrNull()
                ?: currentYear
        val (visible, preview) = evaluateFlagVisible(wrappedFlag, isAdmin, nowEpochMs)
        return WrappedEligibility(visible = visible, isAdminPreview = preview, targetYear = year)
    }

    fun extractAvailableYears(transactions: List<FinanceTransaction>, defaultYear: Int): List<Int> {
        val txYears =
            transactions
                .asSequence()
                .filter { it.deletedAt == null }
                .map { BalancesEngine.extractYearMonth(it.occurredAt).year }
                .filter { it in 2015..2100 }
                .toSet()
        return (txYears + defaultYear).sortedDescending()
    }
}
