package app.strata.feature.storieswrapped

import app.strata.core.database.CachedFeatureFlagEntity
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedFeatureLogicTest {
    private val nowMs = 1_766_900_000_000L // ~2025-12-28

    @Test
    fun respectsScheduleWindowAndAdminPreview() {
        val activeFlag =
            CachedFeatureFlagEntity(
                key = "wrapped_2026",
                enabled = true,
                adminPreview = false,
                startsAt = null,
                endsAt = null,
                configJson = "{}",
                updatedAt = ""
            )
        assertEquals(true to false, WrappedFeatureLogic.evaluateFlagVisible(activeFlag, isAdmin = false, nowMs))

        val previewFlag = activeFlag.copy(enabled = false, adminPreview = true)
        assertEquals(false to false, WrappedFeatureLogic.evaluateFlagVisible(previewFlag, isAdmin = false, nowMs))
        assertEquals(true to true, WrappedFeatureLogic.evaluateFlagVisible(previewFlag, isAdmin = true, nowMs))

        val futureFlag = activeFlag.copy(startsAt = "2099-01-01T00:00:00Z")
        assertFalse(WrappedFeatureLogic.isWithinScheduleWindow(futureFlag.startsAt, futureFlag.endsAt, nowMs))
        assertEquals(false to false, WrappedFeatureLogic.evaluateFlagVisible(futureFlag, isAdmin = false, nowMs))
    }

    @Test
    fun extractsSortedAvailableYearsIncludingDefault() {
        val txs =
            listOf(
                FinanceTransaction(
                    id = "1",
                    occurredAt = "2024-05-01T10:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = 100L,
                    status = TransactionStatus.CONFIRMED
                ),
                FinanceTransaction(
                    id = "2",
                    occurredAt = "2026-01-10T10:00:00Z",
                    type = TransactionType.INCOME,
                    amountMinor = 200L,
                    status = TransactionStatus.CONFIRMED
                ),
                FinanceTransaction(
                    id = "3",
                    occurredAt = "2020-01-01T10:00:00Z",
                    type = TransactionType.EXPENSE,
                    amountMinor = 300L,
                    status = TransactionStatus.CONFIRMED,
                    deletedAt = "2020-01-02T00:00:00Z"
                )
            )
        val years = WrappedFeatureLogic.extractAvailableYears(txs, defaultYear = 2025)
        assertEquals(listOf(2026, 2025, 2024), years)
        assertTrue(2020 !in years)
    }
}
