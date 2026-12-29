package app.strata.core.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Generates and persists a 256-bit random raw SQLCipher key wrapped by [KeystoreCrypto]
 * (`AES/GCM/NoPadding` inside `AndroidKeyStore`).
 *
 * Uses SQLCipher's raw key literal (`x'<64-hex>'`) to retain full 256-bit CSPRNG entropy
 * while bypassing PBKDF2 key derivation on every cold start.
 */
@Singleton
class DatabaseKeyManager
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val keystoreCrypto: KeystoreCrypto
) {
    private val lock = Any()

    fun getOrCreateRawKeyHex(): String = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(PREF_KEY_WRAPPED_HEX, null)
        if (!stored.isNullOrBlank()) {
            val decrypted = keystoreCrypto.decrypt(stored)
            check(decrypted != null && isValidHexKey(decrypted)) {
                "Stored SQLCipher database key could not be decrypted from AndroidKeyStore"
            }
            return@synchronized decrypted.lowercase()
        }

        val rawBytes = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val hexKey = bytesToHex(rawBytes)
        rawBytes.fill(0)
        val wrapped = keystoreCrypto.encrypt(hexKey)
        val committed = prefs.edit().putString(PREF_KEY_WRAPPED_HEX, wrapped).commit()
        check(committed) { "Failed to persist wrapped SQLCipher database key" }
        hexKey
    }

    companion object {
        const val KEY_BYTES = 32
        const val KEY_HEX_LENGTH = KEY_BYTES * 2
        private const val PREFS_NAME = "strata_db_key_prefs"
        private const val PREF_KEY_WRAPPED_HEX = "wrapped_sqlcipher_key_v1"
        private val HEX_DIGITS = "0123456789abcdef".toCharArray()

        fun bytesToHex(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = HEX_DIGITS[v ushr 4]
                out[i * 2 + 1] = HEX_DIGITS[v and 0x0F]
            }
            return String(out)
        }

        fun isValidHexKey(value: String?): Boolean {
            if (value == null || value.length != KEY_HEX_LENGTH) return false
            return value.all { ch ->
                ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
            }
        }

        fun toRawSqlCipherKeyLiteral(hexKey: String): String {
            require(isValidHexKey(hexKey)) {
                "SQLCipher raw key must be exactly $KEY_HEX_LENGTH hex characters"
            }
            return "x'${hexKey.lowercase()}'"
        }
    }
}
