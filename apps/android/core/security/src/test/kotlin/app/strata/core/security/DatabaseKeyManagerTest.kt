package app.strata.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseKeyManagerTest {
    @Test
    fun bytesToHexEncodesLowercaseFixedWidth() {
        val bytes = byteArrayOf(0x00, 0x0A, 0x1F, 0xFF.toByte())
        assertEquals("000a1fff", DatabaseKeyManager.bytesToHex(bytes))
    }

    @Test
    fun rawKeyLiteralProduces67ByteSqlCipherHexSyntax() {
        val raw = ByteArray(DatabaseKeyManager.KEY_BYTES) { it.toByte() }
        val hex = DatabaseKeyManager.bytesToHex(raw)
        assertTrue(DatabaseKeyManager.isValidHexKey(hex))
        val literal = DatabaseKeyManager.toRawSqlCipherKeyLiteral(hex.uppercase())
        assertTrue(literal.startsWith("x'"))
        assertTrue(literal.endsWith("'"))
        assertEquals(67, literal.length)
        assertEquals(67, literal.toByteArray(Charsets.UTF_8).size)
        assertEquals(literal, literal.lowercase())
    }

    @Test
    fun validationRejectsMalformedKeys() {
        assertFalse(DatabaseKeyManager.isValidHexKey(null))
        assertFalse(DatabaseKeyManager.isValidHexKey(""))
        assertFalse(DatabaseKeyManager.isValidHexKey("abcd"))
        assertFalse(DatabaseKeyManager.isValidHexKey("z".repeat(64)))
        assertFalse(DatabaseKeyManager.isValidHexKey("a".repeat(63)))
        assertFalse(DatabaseKeyManager.isValidHexKey("a".repeat(65)))
    }
}
