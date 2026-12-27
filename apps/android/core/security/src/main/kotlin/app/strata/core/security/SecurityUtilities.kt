package app.strata.core.security

import android.os.Build
import android.view.Window
import android.view.WindowManager
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

data class StrataAppBuildInfo(
    val versionName: String,
    val versionCode: Int,
    val githubRepo: String,
    val defaultApiBaseUrl: String,
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = ""
)

class UserAgentProvider(private val buildInfo: StrataAppBuildInfo) {
    fun headerValue(): String {
        val release = Build.VERSION.RELEASE ?: "unknown"
        val model = Build.MODEL ?: "Android"
        return "StrataAndroid/${buildInfo.versionName} (Android $release; $model)"
    }
}

object Sha256Verifier {
    private const val BUFFER_SIZE = 8192

    fun computeHex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(Locale.US, byte) }
    }

    fun verifyFile(file: File, expectedSha256Hex: String): Boolean {
        if (!file.exists()) return false
        val actual = file.inputStream().use { computeHex(it) }
        return actual.equals(expectedSha256Hex.trim(), ignoreCase = true)
    }

    fun findChecksumForAsset(checksumsText: String, assetName: String): String? = checksumsText
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull { line ->
            val parts = line.split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val hash = parts[0].trim()
            val fileName = parts[1].trim().removePrefix("*").substringAfterLast('/')
            if (fileName == assetName && hash.length == 64 && hash.all { it.isHexDigit() }) {
                hash.lowercase(Locale.US)
            } else {
                null
            }
        }.firstOrNull()

    private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}

object PrivacyFlagHelper {
    fun applyFlagSecure(window: Window, enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
