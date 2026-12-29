package app.strata.core.database

import app.strata.core.security.DatabaseKeyManager
import java.io.File
import java.io.FileInputStream
import net.zetetic.database.sqlcipher.SQLiteDatabase

/**
 * Performs a safe, one-time migration from an unencrypted SQLite file (`strata.db`)
 * to a SQLCipher 4 encrypted database using a raw 256-bit key (`x'<64-hex>'`).
 */
object SqlCipherMigration {
    private val SQLITE_HEADER_BYTES = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    fun isPlaintextSqliteFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < SQLITE_HEADER_BYTES.size) {
            return false
        }
        val header = ByteArray(SQLITE_HEADER_BYTES.size)
        val bytesRead = FileInputStream(file).use { it.read(header) }
        return bytesRead == SQLITE_HEADER_BYTES.size && header.contentEquals(SQLITE_HEADER_BYTES)
    }

    fun escapeSqlStringLiteral(value: String): String = value.replace("'", "''")

    fun migratePlaintextToSqlCipherIfNeeded(dbFile: File, rawHexKey: String) {
        if (!isPlaintextSqliteFile(dbFile)) return

        val keyLiteral = DatabaseKeyManager.toRawSqlCipherKeyLiteral(rawHexKey)
        val keyBytes = keyLiteral.toByteArray(Charsets.UTF_8)
        val parentDir = checkNotNull(dbFile.parentFile) { "Database parent directory is null" }
        val tempFile = File(parentDir, "${dbFile.name}.enc.tmp")
        val backupFile = File(parentDir, "${dbFile.name}.pre_enc.bak")

        deleteSqliteSidecars(tempFile)
        tempFile.delete()
        backupFile.delete()
        check(tempFile.createNewFile()) { "Failed to create temporary encrypted database file" }

        val oldVersion: Int
        val plainDb =
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                ByteArray(0),
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY,
                null,
                null
            )
        try {
            plainDb.rawExecSQL("PRAGMA wal_checkpoint(TRUNCATE);")
            if (plainDb.isWriteAheadLoggingEnabled) {
                plainDb.disableWriteAheadLogging()
            }
            oldVersion = plainDb.version
            plainDb.rawExecSQL("ATTACH DATABASE ? AS encrypted KEY ?;", tempFile.absolutePath, keyLiteral)
            plainDb.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { it.moveToFirst() }
            plainDb.rawExecSQL("DETACH DATABASE encrypted;")
        } finally {
            plainDb.close()
        }

        check(tempFile.length() > 0L && !isPlaintextSqliteFile(tempFile)) {
            tempFile.delete()
            "Encrypted database export produced empty or plaintext output"
        }

        val encryptedDb =
            SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                keyBytes,
                null,
                SQLiteDatabase.OPEN_READWRITE,
                null,
                null
            )
        try {
            encryptedDb.version = oldVersion
            val check =
                encryptedDb.rawQuery("PRAGMA quick_check", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else ""
                }
            check(check.equals("ok", ignoreCase = true)) {
                "SQLCipher quick_check failed after migration: $check"
            }
        } finally {
            encryptedDb.close()
            keyBytes.fill(0)
        }

        swapEncryptedIntoPlace(dbFile, tempFile, backupFile)
    }

    private fun swapEncryptedIntoPlace(dbFile: File, tempFile: File, backupFile: File) {
        deleteSqliteSidecars(dbFile)
        check(dbFile.renameTo(backupFile)) {
            tempFile.delete()
            "Failed to move plaintext database to backup path"
        }
        val movedNew = tempFile.renameTo(dbFile)
        if (!movedNew) {
            backupFile.renameTo(dbFile)
            tempFile.delete()
            error("Failed to promote encrypted database into place; plaintext restored")
        }
        deleteSqliteSidecars(backupFile)
        backupFile.delete()
    }

    private fun deleteSqliteSidecars(base: File) {
        val parent = base.parentFile ?: return
        listOf("-wal", "-shm", "-journal").forEach { suffix ->
            File(parent, base.name + suffix).delete()
        }
    }
}
