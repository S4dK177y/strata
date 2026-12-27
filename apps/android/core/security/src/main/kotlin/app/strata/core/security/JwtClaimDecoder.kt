package app.strata.core.security

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class DecodedJwtClaims(
    val sub: String?,
    val email: String?,
    val aal: String?,
    val sessionId: String?,
    val expEpochSec: Long?
)

/**
 * Pure-Kotlin JWT payload decoder (read-only claims inspection; server remains authoritative).
 */
object JwtClaimDecoder {
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(jwt: String): DecodedJwtClaims? = runCatching {
        val parts = jwt.split('.')
        if (parts.size < 2) return null
        val payloadBytes = Base64.getUrlDecoder().decode(padBase64Url(parts[1]))
        val obj = json.parseToJsonElement(String(payloadBytes, Charsets.UTF_8)).jsonObject
        DecodedJwtClaims(
            sub = obj["sub"]?.jsonPrimitive?.contentOrNull,
            email = obj["email"]?.jsonPrimitive?.contentOrNull,
            aal = obj["aal"]?.jsonPrimitive?.contentOrNull,
            sessionId = obj["session_id"]?.jsonPrimitive?.contentOrNull,
            expEpochSec = obj["exp"]?.jsonPrimitive?.longOrNull
        )
    }.getOrNull()

    private fun padBase64Url(raw: String): String {
        val rem = raw.length % 4
        return if (rem == 0) raw else raw + "=".repeat(4 - rem)
    }
}
