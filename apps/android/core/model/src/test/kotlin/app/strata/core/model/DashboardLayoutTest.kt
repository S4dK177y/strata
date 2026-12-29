package app.strata.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardLayoutTest {
    @Test
    fun defaultMatchesWebContract() {
        assertEquals(
            listOf(
                "analytics_kpis",
                "cashflow_trend",
                "category_breakdown",
                "accounts",
                "recent_operations"
            ),
            DashboardLayoutOrder.toWireNames(DashboardLayoutOrder.DEFAULT)
        )
    }

    @Test
    fun normalizeNullAndEmptyReturnDefault() {
        assertEquals(DashboardLayoutOrder.DEFAULT, DashboardLayoutOrder.normalize(null))
        assertEquals(DashboardLayoutOrder.DEFAULT, DashboardLayoutOrder.normalize(emptyList()))
    }

    @Test
    fun normalizeDeduplicatesDropsUnknownAndAppendsMissing() {
        val result =
            DashboardLayoutOrder.normalize(
                listOf(
                    "accounts",
                    "unknown_card",
                    "",
                    "recent_operations",
                    "accounts",
                    "category_breakdown"
                )
            )
        assertEquals(
            listOf(
                DashboardSectionId.ACCOUNTS,
                DashboardSectionId.RECENT_OPERATIONS,
                DashboardSectionId.CATEGORY_BREAKDOWN,
                DashboardSectionId.ANALYTICS_KPIS,
                DashboardSectionId.CASHFLOW_TREND
            ),
            result
        )
    }

    @Test
    fun decodeJsonHandlesValidMalformedAndBlank() {
        assertEquals(
            listOf(
                DashboardSectionId.RECENT_OPERATIONS,
                DashboardSectionId.ANALYTICS_KPIS,
                DashboardSectionId.CASHFLOW_TREND,
                DashboardSectionId.CATEGORY_BREAKDOWN,
                DashboardSectionId.ACCOUNTS
            ),
            DashboardLayoutOrder.decodeJson("""["recent_operations","analytics_kpis"]""")
        )
        assertEquals(DashboardLayoutOrder.DEFAULT, DashboardLayoutOrder.decodeJson("{not-an-array}"))
        assertEquals(DashboardLayoutOrder.DEFAULT, DashboardLayoutOrder.decodeJson("   "))
        assertEquals(DashboardLayoutOrder.DEFAULT, DashboardLayoutOrder.decodeJson(null))
    }

    @Test
    fun moveByReordersWithinBoundsAndIgnoresInvalidMoves() {
        val start = DashboardLayoutOrder.DEFAULT
        val movedDown = DashboardLayoutOrder.moveBy(start, 0, 1)
        assertEquals(
            listOf(
                DashboardSectionId.CASHFLOW_TREND,
                DashboardSectionId.ANALYTICS_KPIS,
                DashboardSectionId.CATEGORY_BREAKDOWN,
                DashboardSectionId.ACCOUNTS,
                DashboardSectionId.RECENT_OPERATIONS
            ),
            movedDown
        )
        val movedUp = DashboardLayoutOrder.moveBy(movedDown, 4, -1)
        assertEquals(
            listOf(
                DashboardSectionId.CASHFLOW_TREND,
                DashboardSectionId.ANALYTICS_KPIS,
                DashboardSectionId.CATEGORY_BREAKDOWN,
                DashboardSectionId.RECENT_OPERATIONS,
                DashboardSectionId.ACCOUNTS
            ),
            movedUp
        )
        assertEquals(start, DashboardLayoutOrder.moveBy(start, 0, -1))
        assertEquals(start, DashboardLayoutOrder.moveBy(start, 4, 1))
        assertEquals(start, DashboardLayoutOrder.moveBy(start, -1, 1))
        assertEquals(start, DashboardLayoutOrder.moveBy(start, 2, 0))
    }
}
