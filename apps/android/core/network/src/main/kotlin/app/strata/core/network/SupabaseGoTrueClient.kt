package app.strata.core.network

import app.strata.core.security.JwtClaimDecoder
import app.strata.core.security.StoredAuthSession
import app.strata.core.security.StrataAppBuildInfo
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class GoTrueErrorDto(
    val msg: String? = null,
    val message: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    @SerialName("error_code") val errorCode: String? = null
)

@Serializable
data class GoTrueTokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long = 3600L,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val user: GoTrueUserDto? = null
)

@Serializable
data class GoTrueFactorDto(
    val id: String,
    @SerialName("factor_type") val factorType: String = "totp",
    val status: String = "unverified"
)

@Serializable
data class GoTrueUserDto(val id: String, val email: String? = null, val factors: List<GoTrueFactorDto>? = null)

data class PasswordSignInResult(val session: StoredAuthSession, val hasVerifiedFactor: Boolean)

@Serializable
data class GoTrueSignUpResponseDto(
    val id: String? = null,
    val email: String? = null,
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val user: GoTrueUserDto? = null
)

@Serializable
private data class GoTruePasswordRequest(val email: String, val password: String)

@Serializable
private data class GoTrueRefreshRequest(@SerialName("refresh_token") val refreshToken: String)

@Serializable
private data class GoTrueRecoverRequest(val email: String)

@Serializable
private data class GoTrueChallengeResponse(val id: String)

@Serializable
private data class GoTrueVerifyRequest(@SerialName("challenge_id") val challengeId: String, val code: String)

@Serializable
data class GoTrueTotpDataDto(
    @SerialName("qr_code") val qrCode: String? = null,
    val secret: String = "",
    val uri: String = ""
)

@Serializable
data class GoTrueEnrollTotpResponseDto(
    val id: String,
    val type: String = "totp",
    @SerialName("friendly_name") val friendlyName: String? = null,
    val totp: GoTrueTotpDataDto? = null
)

@Serializable
internal data class GoTrueEnrollFactorRequest(
    @SerialName("factor_type") val factorType: String,
    @SerialName("friendly_name") val friendlyName: String
)

@Serializable
private data class GoTrueUpdateEmailRequest(val email: String)

@Serializable
private data class GoTrueUpdatePasswordRequest(val password: String)

sealed interface SignUpOutcome {
    data class Authenticated(val session: StoredAuthSession) : SignUpOutcome

    data object ConfirmationRequired : SignUpOutcome
}

@Singleton
class SupabaseGoTrueClient
@Inject
constructor(
    private val httpClient: HttpClient,
    private val json: Json,
    private val buildInfo: StrataAppBuildInfo
) {
    private val baseUrl: String
        get() = buildInfo.supabaseUrl.trimEnd('/')

    private fun requireConfigured() {
        if (baseUrl.isBlank() || buildInfo.supabaseAnonKey.isBlank()) {
            throw StrataApiException(
                statusCode = 500,
                errorCode = "SUPABASE_NOT_CONFIGURED",
                message = "Supabase URL or anon key is missing in this build"
            )
        }
    }

    suspend fun signInWithPassword(email: String, password: String): StoredAuthSession =
        signInWithPasswordDetailed(email, password).session

    suspend fun signInWithPasswordDetailed(email: String, password: String): PasswordSignInResult {
        requireConfigured()
        val response =
            httpClient.post("$baseUrl/auth/v1/token?grant_type=password") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                contentType(ContentType.Application.Json)
                setBody(GoTruePasswordRequest(email.trim(), password))
            }
        val body = parseSuccessOrThrow<GoTrueTokenResponseDto>(response)
        val hasVerified = body.user?.factors.orEmpty().any { it.status == "verified" }
        return PasswordSignInResult(
            session = body.toStoredSession(fallbackEmail = email.trim()),
            hasVerifiedFactor = hasVerified
        )
    }

    suspend fun signUp(email: String, password: String): SignUpOutcome {
        requireConfigured()
        val response =
            httpClient.post("$baseUrl/auth/v1/signup") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                contentType(ContentType.Application.Json)
                setBody(GoTruePasswordRequest(email.trim(), password))
            }
        val body = parseSuccessOrThrow<GoTrueSignUpResponseDto>(response)
        val access = body.accessToken
        val refresh = body.refreshToken
        return if (!access.isNullOrBlank() && !refresh.isNullOrBlank()) {
            val claims = JwtClaimDecoder.decode(access)
            val exp =
                body.expiresAt
                    ?: claims?.expEpochSec
                    ?: (System.currentTimeMillis() / 1000L + (body.expiresIn ?: 3600L))
            SignUpOutcome.Authenticated(
                StoredAuthSession(
                    accessToken = access,
                    refreshToken = refresh,
                    expiresAtEpochSec = exp,
                    userId = body.user?.id ?: body.id ?: claims?.sub.orEmpty(),
                    email = body.user?.email ?: body.email ?: claims?.email ?: email.trim(),
                    aal = claims?.aal ?: "aal1"
                )
            )
        } else {
            SignUpOutcome.ConfirmationRequired
        }
    }

    suspend fun refreshToken(refreshToken: String): StoredAuthSession {
        requireConfigured()
        val response =
            httpClient.post("$baseUrl/auth/v1/token?grant_type=refresh_token") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                contentType(ContentType.Application.Json)
                setBody(GoTrueRefreshRequest(refreshToken))
            }
        val body = parseSuccessOrThrow<GoTrueTokenResponseDto>(response)
        return body.toStoredSession(fallbackEmail = null)
    }

    suspend fun signOutLocal(accessToken: String) {
        if (baseUrl.isBlank() || buildInfo.supabaseAnonKey.isBlank()) return
        runCatching {
            httpClient.post("$baseUrl/auth/v1/logout?scope=local") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
            }
        }
    }

    suspend fun sendPasswordReset(email: String) {
        requireConfigured()
        val response =
            httpClient.post("$baseUrl/auth/v1/recover") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                contentType(ContentType.Application.Json)
                setBody(GoTrueRecoverRequest(email.trim()))
            }
        if (!response.status.isSuccess()) {
            throw buildErrorException(response)
        }
    }

    suspend fun getVerifiedTotpFactors(accessToken: String): List<GoTrueFactorDto> {
        requireConfigured()
        val response =
            httpClient.get("$baseUrl/auth/v1/user") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
            }
        val user = parseSuccessOrThrow<GoTrueUserDto>(response)
        return user.factors.orEmpty().filter { it.factorType == "totp" && it.status == "verified" }
    }

    suspend fun challengeAndVerifyTotp(accessToken: String, factorId: String, code: String): StoredAuthSession {
        requireConfigured()
        val challengeResponse =
            httpClient.post("$baseUrl/auth/v1/factors/$factorId/challenge") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
        val challenge = parseSuccessOrThrow<GoTrueChallengeResponse>(challengeResponse)

        val verifyResponse =
            httpClient.post("$baseUrl/auth/v1/factors/$factorId/verify") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                contentType(ContentType.Application.Json)
                setBody(GoTrueVerifyRequest(challengeId = challenge.id, code = code))
            }
        val upgraded = parseSuccessOrThrow<GoTrueTokenResponseDto>(verifyResponse)
        return upgraded.toStoredSession(fallbackEmail = null)
    }

    suspend fun enrollTotp(
        accessToken: String,
        friendlyName: String = "Strata Authenticator"
    ): GoTrueEnrollTotpResponseDto {
        requireConfigured()
        val response =
            httpClient.post("$baseUrl/auth/v1/factors") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                contentType(ContentType.Application.Json)
                setBody(GoTrueEnrollFactorRequest(factorType = "totp", friendlyName = friendlyName))
            }
        return parseSuccessOrThrow(response)
    }

    suspend fun unenrollFactor(accessToken: String, factorId: String) {
        requireConfigured()
        val response =
            httpClient.delete("$baseUrl/auth/v1/factors/$factorId") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
            }
        if (!response.status.isSuccess()) {
            throw buildErrorException(response)
        }
    }

    suspend fun updateUserEmail(accessToken: String, newEmail: String) {
        requireConfigured()
        val response =
            httpClient.put("$baseUrl/auth/v1/user") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                contentType(ContentType.Application.Json)
                setBody(GoTrueUpdateEmailRequest(newEmail.trim()))
            }
        if (!response.status.isSuccess()) {
            throw buildErrorException(response)
        }
    }

    suspend fun updateUserPassword(accessToken: String, newPassword: String) {
        requireConfigured()
        val response =
            httpClient.put("$baseUrl/auth/v1/user") {
                expectSuccess = false
                header("apikey", buildInfo.supabaseAnonKey)
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                contentType(ContentType.Application.Json)
                setBody(GoTrueUpdatePasswordRequest(newPassword))
            }
        if (!response.status.isSuccess()) {
            throw buildErrorException(response)
        }
    }

    private fun GoTrueTokenResponseDto.toStoredSession(fallbackEmail: String?): StoredAuthSession {
        val claims = JwtClaimDecoder.decode(accessToken)
        val exp =
            expiresAt
                ?: claims?.expEpochSec
                ?: (System.currentTimeMillis() / 1000L + expiresIn)
        return StoredAuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = exp,
            userId = user?.id ?: claims?.sub.orEmpty(),
            email = user?.email ?: claims?.email ?: fallbackEmail,
            aal = claims?.aal ?: "aal1"
        )
    }

    private suspend inline fun <reified T> parseSuccessOrThrow(response: HttpResponse): T {
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw buildErrorException(response.status.value, text)
        }
        return json.decodeFromString(text)
    }

    private suspend fun buildErrorException(response: HttpResponse): StrataApiException =
        buildErrorException(response.status.value, response.bodyAsText())

    private fun buildErrorException(statusCode: Int, rawText: String): StrataApiException {
        val dto = runCatching { json.decodeFromString<GoTrueErrorDto>(rawText) }.getOrNull()
        val message = dto?.msg ?: dto?.errorDescription ?: dto?.message ?: dto?.error ?: "Authentication failed"
        val code = dto?.errorCode ?: dto?.error ?: "AUTH_ERROR"
        return StrataApiException(statusCode = statusCode, errorCode = code, message = message)
    }
}
