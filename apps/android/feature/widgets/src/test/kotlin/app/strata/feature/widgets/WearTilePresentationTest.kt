package app.strata.feature.widgets

import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WearTilePresentationTest {
    private val enCopy =
        WearTileCopy(
            safeToSpendLabel = "Safe to spend",
            netWorthPrefix = "Net worth",
            quickAddLabel = "+ Add",
            signInLabel = "Sign in",
            draftsFormat = "%d drafts"
        )

    private val ruCopy =
        WearTileCopy(
            safeToSpendLabel = "Свободно",
            netWorthPrefix = "Капитал",
            quickAddLabel = "+ Ввод",
            signInLabel = "Войти",
            draftsFormat = "Черновиков: %d"
        )

    @Test
    fun `signed out snapshot prompts sign in`() {
        val model = WearTilePresentation.buildModel(WidgetSnapshot(signedIn = false), AppLocale.EN, enCopy)
        assertFalse(model.signedIn)
        assertFalse(model.isBlurred)
        assertEquals("Sign in", model.primaryValue)
        assertEquals("Sign in", model.quickAddLabel)
    }

    @Test
    fun `signed in snapshot formats safe to spend and net worth`() {
        val snap =
            WidgetSnapshot(
                signedIn = true,
                baseCurrency = "RUB",
                netWorthMinor = 15_000_000L,
                safeToSpendMinor = 4_250_000L,
                draftsCount = 0,
                privacyBlur = false,
                accent = AccentPalette.EMERALD
            )
        val enModel = WearTilePresentation.buildModel(snap, AppLocale.EN, enCopy)
        assertTrue(enModel.signedIn)
        assertTrue(enModel.primaryValue.contains("42,500"))
        assertTrue(enModel.secondaryLine.startsWith("Net worth · "))
        assertTrue(enModel.secondaryLine.contains("150,000"))

        val ruModel = WearTilePresentation.buildModel(snap, AppLocale.RU, ruCopy)
        assertEquals("Свободно", ruModel.primaryLabel)
        assertTrue(ruModel.secondaryLine.startsWith("Капитал · "))
    }

    @Test
    fun `privacy blur masks amounts and hides draft details`() {
        val snap =
            WidgetSnapshot(
                signedIn = true,
                baseCurrency = "RUB",
                netWorthMinor = 15_000_000L,
                safeToSpendMinor = 4_250_000L,
                draftsCount = 3,
                privacyBlur = true
            )
        val model = WearTilePresentation.buildModel(snap, AppLocale.EN, enCopy)
        assertTrue(model.isBlurred)
        assertEquals(WearTilePresentation.MASKED_VALUE, model.primaryValue)
        assertEquals("Net worth · ${WearTilePresentation.MASKED_VALUE}", model.secondaryLine)
    }

    @Test
    fun `drafts count appears when present and not blurred`() {
        val snap =
            WidgetSnapshot(
                signedIn = true,
                baseCurrency = "RUB",
                netWorthMinor = 10_000_000L,
                safeToSpendMinor = 2_000_000L,
                draftsCount = 2,
                privacyBlur = false
            )
        val model = WearTilePresentation.buildModel(snap, AppLocale.RU, ruCopy)
        assertEquals("Черновиков: 2", model.secondaryLine)
    }

    @Test
    fun `all five accent palettes resolve to non-zero opaque argb colors`() {
        val resolved = AccentPalette.entries.map { WearTilePresentation.resolveAccentArgb(it) }
        resolved.forEach { color ->
            assertNotEquals(0, color)
            // Alpha channel must be fully opaque (0xFF)
            assertEquals(0xFF, (color ushr 24) and 0xFF)
        }
        assertTrue(resolved.toSet().size >= 4)
    }
}
