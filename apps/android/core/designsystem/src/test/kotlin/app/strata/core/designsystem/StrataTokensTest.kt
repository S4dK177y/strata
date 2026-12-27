package app.strata.core.designsystem

import app.strata.design.tokens.StrataAccentKey
import app.strata.design.tokens.StrataTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrataTokensTest {
    @Test
    fun allFiveAccentsGenerateLightAndDarkTokensWithHeroStops() {
        assertEquals(5, StrataTokens.accents.size)
        for (accent in StrataTokens.accents) {
            assertTrue(
                "Expected hero stops for ${accent.wireName} light",
                accent.light().heroGradientStops.isNotEmpty()
            )
            assertTrue("Expected hero stops for ${accent.wireName} dark", accent.dark().heroGradientStops.isNotEmpty())
        }
        assertEquals(StrataAccentKey.SUNSET, StrataAccentKey.fromWireName("sunset"))
        assertEquals(StrataAccentKey.EMERALD, StrataAccentKey.fromWireName("unknown"))
    }
}
