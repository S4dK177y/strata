package app.strata.core.security

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityLogicTest {
    @Test
    fun hashesAndVerifiesPinWithRandomSalt() {
        val h1 = PinHashManager.hashPin("4821")
        val h2 = PinHashManager.hashPin("4821")
        assertTrue(h1.saltBase64 != h2.saltBase64)
        assertTrue(PinHashManager.verifyPin("4821", h1.hashBase64, h1.saltBase64))
        assertTrue(PinHashManager.verifyPin("4821", h2.hashBase64, h2.saltBase64))
        assertFalse(PinHashManager.verifyPin("0000", h1.hashBase64, h1.saltBase64))
    }

    @Test
    fun decodesJwtClaimsCleanly() {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"HS256"}""".toByteArray())
        val claimsJson =
            """{"sub":"u-1","email":"qa@strata.app","aal":"aal2","session_id":"s-9","exp":2000000000}"""
        val payload =
            Base64.getUrlEncoder().withoutPadding().encodeToString(claimsJson.toByteArray())
        val claims = JwtClaimDecoder.decode("$header.$payload.sig")
        assertNotNull(claims)
        assertEquals("u-1", claims?.sub)
        assertEquals("qa@strata.app", claims?.email)
        assertEquals("aal2", claims?.aal)
        assertEquals("s-9", claims?.sessionId)
        assertEquals(2_000_000_000L, claims?.expEpochSec)
        assertNull(JwtClaimDecoder.decode("invalid"))
    }
}
