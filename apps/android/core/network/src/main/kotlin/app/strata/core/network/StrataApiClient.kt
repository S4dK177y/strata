package app.strata.core.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Singleton
class StrataApiClient
@Inject
constructor(
    internal val httpClient: HttpClient,
    internal val json: Json,
    private val sessionCoordinator: AuthSessionCoordinator,
    private val baseUrlProvider: ServerBaseUrlProvider
) {
    internal suspend fun baseUrl(): String = baseUrlProvider.resolveBaseUrl().trimEnd('/')

    suspend fun getHealth(): HealthResponseDto {
        val response =
            httpClient.get("${baseUrl()}/api/v1/health") {
                expectSuccess = false
            }
        return parseOrThrow(response)
    }

    suspend fun getMe(): MeResponseDto = authedGet("/api/v1/me")

    suspend fun patchMe(patch: ProfilePatchRequestDto): MeResponseDto = authedPatch("/api/v1/me", patch)

    suspend fun getExchangeRates(baseCurrency: String? = null): ExchangeRatesResponseDto =
        executeAuthedWithRetry { token ->
            httpClient.get("${baseUrl()}/api/v1/exchange-rates") {
                expectSuccess = false
                header(HttpHeaders.Authorization, "Bearer $token")
                if (!baseCurrency.isNullOrBlank()) {
                    parameter("base", baseCurrency.trim().uppercase())
                }
            }
        }

    suspend fun getFeatureFlags(): FeatureFlagsResponseDto {
        val token = sessionCoordinator.getValidAccessToken()
        val response =
            httpClient.get("${baseUrl()}/api/v1/feature-flags") {
                expectSuccess = false
                if (!token.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
            }
        return parseOrThrow(response)
    }

    suspend fun redeemInvite(code: String): RedeemInviteResponseDto =
        authedPost("/api/v1/invites/redeem", RedeemInviteRequestDto(code.trim()))

    suspend fun completeOnboarding(request: OnboardingCompleteRequestDto): OnboardingCompleteResponseDto =
        authedPost("/api/v1/onboarding/complete", request)

    suspend fun syncPull(since: String?, limit: Int = 500): SyncPullResponseDto = executeAuthedWithRetry { token ->
        httpClient.get("${baseUrl()}/api/v1/sync") {
            expectSuccess = false
            header(HttpHeaders.Authorization, "Bearer $token")
            if (!since.isNullOrBlank()) parameter("since", since)
            parameter("limit", limit)
        }
    }

    suspend fun syncPush(request: SyncPushRequestDto): SyncPushResponseDto = authedPost("/api/v1/sync/push", request)

    suspend fun createTransactionWithDebt(
        request: TransactionWithDebtCreateRequestDto
    ): TransactionWithDebtResponseDto = authedPost("/api/v1/transactions/with-debt", request)

    suspend fun runSavingsAccrual(ruleId: String? = null, periodKey: String? = null): SavingsAccrualRunResponseDto {
        val body =
            buildJsonObject {
                if (!ruleId.isNullOrBlank()) put("rule_id", ruleId)
                if (!periodKey.isNullOrBlank()) put("period_key", periodKey)
            }
        return authedPost("/api/v1/savings-rules/accrue", body)
    }

    internal suspend inline fun <reified T> authedGet(path: String): T = executeAuthedWithRetry { token ->
        httpClient.get("${baseUrl()}$path") {
            expectSuccess = false
            header(HttpHeaders.Authorization, "Bearer $token")
        }
    }

    internal suspend inline fun <reified B, reified T> authedPost(path: String, body: B): T =
        executeAuthedWithRetry { token ->
            httpClient.post("${baseUrl()}$path") {
                expectSuccess = false
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }

    internal suspend inline fun <reified B, reified T> authedPatch(path: String, body: B): T =
        executeAuthedWithRetry { token ->
            httpClient.patch("${baseUrl()}$path") {
                expectSuccess = false
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }

    internal suspend inline fun <reified T> authedDelete(path: String): T = executeAuthedWithRetry { token ->
        httpClient.delete("${baseUrl()}$path") {
            expectSuccess = false
            header(HttpHeaders.Authorization, "Bearer $token")
        }
    }

    internal suspend fun authedGetBytes(path: String): ByteArray {
        val token = requireToken()
        var response =
            httpClient.get("${baseUrl()}$path") {
                expectSuccess = false
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        if (response.status.value == 401) {
            val refreshed = sessionCoordinator.getValidAccessToken(forceRefresh = true)
            if (!refreshed.isNullOrBlank()) {
                response =
                    httpClient.get("${baseUrl()}$path") {
                        expectSuccess = false
                        header(HttpHeaders.Authorization, "Bearer $refreshed")
                    }
            }
        }
        if (!response.status.isSuccess()) {
            val text = response.bodyAsText()
            val err = runCatching { json.decodeFromString<ApiErrorDto>(text) }.getOrNull()
            throw StrataApiException(
                response.status.value,
                err?.error ?: "HTTP_${response.status.value}",
                err?.message ?: "Export failed (${response.status.value})"
            )
        }
        return response.bodyAsBytes()
    }

    internal suspend inline fun <reified T> executeAuthedWithRetry(
        requestBlock: suspend (token: String) -> HttpResponse
    ): T {
        val token = requireToken()
        val firstResponse = requestBlock(token)
        if (firstResponse.status.value == 401) {
            val firstText = firstResponse.bodyAsText()
            val firstErr = runCatching { json.decodeFromString<ApiErrorDto>(firstText) }.getOrNull()
            val errorCode = firstErr?.error ?: "HTTP_401"
            if (errorCode != "SESSION_REVOKED") {
                val refreshed = sessionCoordinator.getValidAccessToken(forceRefresh = true)
                if (!refreshed.isNullOrBlank()) {
                    return parseOrThrow(requestBlock(refreshed))
                }
            } else {
                sessionCoordinator.emitRevoked("session_revoked")
            }
            throw StrataApiException(401, errorCode, firstErr?.message ?: "Authentication required")
        }
        return parseOrThrow(firstResponse)
    }

    private suspend fun requireToken(): String = sessionCoordinator.getValidAccessToken()
        ?: throw StrataApiException(401, "UNAUTHORIZED", "Authentication required")

    private suspend inline fun <reified T> parseOrThrow(response: HttpResponse): T {
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val apiErr = runCatching { json.decodeFromString<ApiErrorDto>(text) }.getOrNull()
            val errorCode = apiErr?.error ?: "HTTP_${response.status.value}"
            val message = apiErr?.message ?: "Request failed (${response.status.value})"
            if (response.status.value == 401 && errorCode == "SESSION_REVOKED") {
                sessionCoordinator.emitRevoked("session_revoked")
            }
            throw StrataApiException(response.status.value, errorCode, message)
        }
        return json.decodeFromString(text)
    }
}
