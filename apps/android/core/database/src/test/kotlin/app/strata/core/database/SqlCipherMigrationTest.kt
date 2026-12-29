package app.strata.core.database

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SqlCipherMigrationTest {
    @Test
    fun detectsPlaintextSqliteHeaderOnly() {
        val dir = Files.createTempDirectory("strata-sqlcipher-test").toFile()
        try {
            val missing = File(dir, "missing.db")
            assertFalse(SqlCipherMigration.isPlaintextSqliteFile(missing))

            val shortFile = File(dir, "short.db").apply { writeBytes("SQLite".toByteArray()) }
            assertFalse(SqlCipherMigration.isPlaintextSqliteFile(shortFile))

            val encrypted = File(dir, "enc.db").apply { writeBytes(ByteArray(64) { (it * 7 + 3).toByte() }) }
            assertFalse(SqlCipherMigration.isPlaintextSqliteFile(encrypted))

            val plain =
                File(dir, "plain.db").apply {
                    val bytes = ByteArray(64)
                    val hdr = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
                    System.arraycopy(hdr, 0, bytes, 0, hdr.size)
                    writeBytes(bytes)
                }
            assertTrue(SqlCipherMigration.isPlaintextSqliteFile(plain))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun escapesSingleQuotesInSqlStringLiteral() {
        assertEquals(
            "/data/user/0/app/o''brien/strata.db",
            SqlCipherMigration.escapeSqlStringLiteral("/data/user/0/app/o'brien/strata.db")
        )
    }
}
