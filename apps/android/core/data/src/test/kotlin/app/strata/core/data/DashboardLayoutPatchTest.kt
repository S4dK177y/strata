package app.strata.core.data

import app.strata.core.model.DashboardLayoutOrder
import app.strata.core.model.DashboardSectionId
import app.strata.core.network.ProfilePatchRequestDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DashboardLayoutPatchTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
            encodeDefaults = false
        }

    @Test
    fun patchSerializesOnlyDashboardLayoutWhenSet() {
        val customOrder =
            DashboardLayoutOrder.toWireNames(
                listOf(
                    DashboardSectionId.ACCOUNTS,
                    DashboardSectionId.RECENT_OPERATIONS,
                    DashboardSectionId.ANALYTICS_KPIS,
                    DashboardSectionId.CASHFLOW_TREND,
                    DashboardSectionId.CATEGORY_BREAKDOWN
                )
            )
        val encoded = json.encodeToString(ProfilePatchRequestDto(dashboardLayout = customOrder))
        val obj = json.parseToJsonElement(encoded).jsonObject
        assertEquals(setOf("dashboard_layout"), obj.keys)
        assertEquals(customOrder, obj["dashboard_layout"]?.jsonArray?.map { it.jsonPrimitive.content })
    }

    @Test
    fun unrelatedPatchOmitsDashboardLayout() {
        val encoded = json.encodeToString(ProfilePatchRequestDto(theme = "dark"))
        val obj = json.parseToJsonElement(encoded).jsonObject
        assertEquals(setOf("theme"), obj.keys)
        assertFalse(obj.containsKey("dashboard_layout"))
    }
}
