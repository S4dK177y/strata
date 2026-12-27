package app.strata.core.security

import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Sha256VerifierTest {
    @Test
    fun computesExpectedSha256Hex() {
        val digest = Sha256Verifier.computeHex(ByteArrayInputStream("strata".toByteArray(Charsets.UTF_8)))
        assertEquals("82ba7e1f6f4171d3648bb4f785ca31992efe32df6e024acb5bccd297feb2f263", digest)
    }

    @Test
    fun parsesStandardSha256SumsFormat() {
        val validHash = "a".repeat(64)
        val otherHash = "b".repeat(64)
        val content =
            """
            # comment line
            $validHash  strata-v0.10.0-arm64-v8a.apk
            $otherHash *./strata-v0.10.0-universal.apk
            """.trimIndent()
        assertEquals(validHash, Sha256Verifier.findChecksumForAsset(content, "strata-v0.10.0-arm64-v8a.apk"))
        assertEquals(otherHash, Sha256Verifier.findChecksumForAsset(content, "strata-v0.10.0-universal.apk"))
        assertNull(Sha256Verifier.findChecksumForAsset(content, "strata-v0.10.0-x86_64.apk"))
    }

    @Test
    fun verifiesTemporaryFileAndRejectsMismatch() {
        val temp = File.createTempFile("strata-sha-test", ".bin")
        try {
            temp.writeText("hello-strata", Charsets.UTF_8)
            val expected = Sha256Verifier.computeHex(temp.inputStream())
            assertTrue(Sha256Verifier.verifyFile(temp, expected))
            assertFalse(Sha256Verifier.verifyFile(temp, "0".repeat(64)))
        } finally {
            temp.delete()
        }
    }
}
