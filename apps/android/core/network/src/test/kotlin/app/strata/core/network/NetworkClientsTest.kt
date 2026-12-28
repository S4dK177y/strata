package app.strata.core.network

import app.strata.core.security.StrataAppBuildInfo
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.util.Base64
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkClientsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun fakeJwt(sub: String, aal: String, exp: Long): String {
        val h = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"HS256"}""".toByteArray())
        val p =
            Base64.getUrlEncoder().withoutPadding().encodeToString(
                """{"sub":"$sub","email":"qa@strata.app","aal":"$aal","exp":$exp}""".toByteArray()
            )
        return "$h.$p.sig"
    }

    @Test
    fun goTrueSignInAndMfaUpgradeDecodeSessionClaims() = runTest {
        val aal1Jwt = fakeJwt("u-123", "aal1", 2_000_000_000L)
        val aal2Jwt = fakeJwt("u-123", "aal2", 2_000_003_600L)
        val engine =
            MockEngine { request ->
                val url = request.url.toString()
                when {
                    url.contains("grant_type=password") ->
                        respond(
                            content =
                            """{"access_token":"$aal1Jwt","refresh_token":"ref-1","expires_in":3600,""" +
                                """"user":{"id":"u-123","email":"qa@strata.app"}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    url.endsWith("/factors/f-1/challenge") ->
                        respond(
                            content = """{"id":"ch-1"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    url.endsWith("/factors/f-1/verify") ->
                        respond(
                            content =
                            """{"access_token":"$aal2Jwt","refresh_token":"ref-2","expires_in":3600,""" +
                                """"user":{"id":"u-123","email":"qa@strata.app"}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    else -> respond("{}", HttpStatusCode.NotFound)
                }
            }
        val client = HttpClient(engine) { install(ContentNegotiation) { json(json) } }
        val goTrue =
            SupabaseGoTrueClient(
                httpClient = client,
                json = json,
                buildInfo =
                StrataAppBuildInfo(
                    versionName = "0.11.0",
                    versionCode = 1100000,
                    githubRepo = "S4dK177y/strata",
                    defaultApiBaseUrl = "https://strata.example",
                    supabaseUrl = "https://demo.supabase.co",
                    supabaseAnonKey = "anon-key"
                )
            )
        val s1 = goTrue.signInWithPassword("qa@strata.app", "secret123")
        assertEquals("u-123", s1.userId)
        assertEquals("aal1", s1.aal)

        val s2 = goTrue.challengeAndVerifyTotp(s1.accessToken, "f-1", "123456")
        assertEquals("aal2", s2.aal)
        assertEquals("ref-2", s2.refreshToken)
    }

    @Test
    fun parsesGoTrueAndStrataApiErrorsCleanly() {
        val raw = """{"error":"MFA_REQUIRED","message":"Two-factor verification required"}"""
        val parsed = json.decodeFromString<ApiErrorDto>(raw)
        assertEquals("MFA_REQUIRED", parsed.error)
        assertTrue(parsed.message.contains("Two-factor"))
    }

    @Test
    fun handlesNullFactorsAndMixedMfaFactorStatuses() = runTest {
        val lenientJson =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                explicitNulls = false
                coerceInputValues = true
            }
        val nullFactorsUser = lenientJson.decodeFromString<GoTrueUserDto>("""{"id":"u-1","factors":null}""")
        assertTrue(nullFactorsUser.factors.isNullOrEmpty())

        val jwt = fakeJwt("u-mfa", "aal1", 2_000_000_000L)
        val mixedBody =
            """{"access_token":"$jwt","refresh_token":"r1","expires_in":3600,""" +
                """"user":{"id":"u-mfa","email":"mfa@strata.app","factors":[""" +
                """{"id":"f1","factor_type":"totp","status":"unverified"},""" +
                """{"id":"f2","factor_type":"totp","status":"verified"}]}}"""
        val unverifiedOnlyBody =
            """{"access_token":"$jwt","refresh_token":"r2","expires_in":3600,""" +
                """"user":{"id":"u-mfa","email":"mfa@strata.app","factors":[""" +
                """{"id":"f1","factor_type":"totp","status":"unverified"}]}}"""

        var callCount = 0
        val engine =
            MockEngine {
                callCount++
                respond(
                    content = if (callCount == 1) mixedBody else unverifiedOnlyBody,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        val client = HttpClient(engine) { install(ContentNegotiation) { json(lenientJson) } }
        val goTrue =
            SupabaseGoTrueClient(
                httpClient = client,
                json = lenientJson,
                buildInfo =
                StrataAppBuildInfo(
                    versionName = "0.11.0",
                    versionCode = 1100000,
                    githubRepo = "S4dK177y/strata",
                    defaultApiBaseUrl = "https://strata.example",
                    supabaseUrl = "https://demo.supabase.co",
                    supabaseAnonKey = "anon-key"
                )
            )
        val mixedRes = goTrue.signInWithPasswordDetailed("mfa@strata.app", "secret123")
        assertTrue(mixedRes.hasVerifiedFactor)
        val unverifiedRes = goTrue.signInWithPasswordDetailed("mfa@strata.app", "secret123")
        assertTrue(!unverifiedRes.hasVerifiedFactor)
    }

    @Test
    fun `enroll factor request always serializes factor_type even with encodeDefaults false`() {
        val strictJson = kotlinx.serialization.json.Json { encodeDefaults = false }
        val encoded =
            strictJson.encodeToString(
                GoTrueEnrollFactorRequest.serializer(),
                GoTrueEnrollFactorRequest(factorType = "totp", friendlyName = "Strata Authenticator")
            )
        assertTrue(encoded.contains("\"factor_type\":\"totp\""))
        assertTrue(encoded.contains("\"friendly_name\":\"Strata Authenticator\""))
    }

    @Test
    fun `transaction with debt request and response serialize cleanly with encodeDefaults false`() {
        val strictJson =
            Json {
                encodeDefaults = false
                ignoreUnknownKeys = true
            }
        val req =
            TransactionWithDebtCreateRequestDto(
                transactionId = "50000000-0000-4000-8000-000000000001",
                debtId = "40000000-0000-4000-8000-000000000001",
                occurredAt = "2026-12-28T10:00:00.000Z",
                type = "debt_given",
                amountMinor = 50000L,
                accountFromId = "10000000-0000-4000-8000-000000000001",
                comment = "Заём",
                status = "confirmed",
                source = "android",
                debt =
                TransactionWithDebtDebtInputDto(
                    counterparty = "Алексей",
                    openedAt = "2026-12-28",
                    dueDate = "2027-01-10",
                    manualRepaidMinor = 0L,
                    comment = ""
                )
            )
        val encoded = strictJson.encodeToString(TransactionWithDebtCreateRequestDto.serializer(), req)
        assertTrue(encoded.contains("\"type\":\"debt_given\""))
        assertTrue(encoded.contains("\"status\":\"confirmed\""))
        assertTrue(encoded.contains("\"source\":\"android\""))
        assertTrue(encoded.contains("\"manual_repaid_minor\":0"))
        assertTrue(encoded.contains("\"counterparty\":\"Алексей\""))

        val replayJson =
            """{"debt":{"id":"40000000-0000-4000-8000-000000000001","user_id":"u-1","direction":"lent",""" +
                """"counterparty":"Алексей","amount_minor":50000,"manual_repaid_minor":0,""" +
                """"opened_at":"2026-12-28","due_date":"2027-01-10","comment":"",""" +
                """"created_at":"2026-12-28T10:00:00.000Z","updated_at":"2026-12-28T10:00:00.000Z",""" +
                """"deleted_at":null},""" +
                """"transaction":{"id":"50000000-0000-4000-8000-000000000001","user_id":"u-1",""" +
                """"occurred_at":"2026-12-28T10:00:00.000Z","type":"debt_given","amount_minor":50000,""" +
                """"debt_id":"40000000-0000-4000-8000-000000000001","comment":"Заём","status":"confirmed",""" +
                """"source":"android","created_at":"2026-12-28T10:00:00.000Z",""" +
                """"updated_at":"2026-12-28T10:00:00.000Z","deleted_at":null},"idempotent_replay":true}"""
        val decoded = strictJson.decodeFromString<TransactionWithDebtResponseDto>(replayJson)
        assertTrue(decoded.idempotentReplay)
        assertEquals("lent", decoded.debt.direction)
        assertEquals(decoded.debt.id, decoded.transaction.debtId)

        val dupErr = strictJson.decodeFromString<ApiErrorDto>(
            """{"error":"DUPLICATE_TRANSACTION","message":"Duplicate external_hash"}"""
        )
        assertEquals("DUPLICATE_TRANSACTION", dupErr.error)
    }

    @Test
    fun `ExchangeRatesResponseDto and WrappedSettingsDto roundtrip cleanly`() {
        val strictJson =
            Json {
                encodeDefaults = false
                ignoreUnknownKeys = true
            }
        val rawResp =
            """{"base_currency":"RUB","rates_micro":{"RUB":1000000,"USD":92500000,"EUR":100000000},""" +
                """"updated_at":"2026-12-28T11:00:00.000Z","source":"open_er_api"}"""
        val resp = strictJson.decodeFromString<ExchangeRatesResponseDto>(rawResp)
        assertEquals("RUB", resp.baseCurrency)
        assertEquals(92_500_000L, resp.ratesMicro["USD"])
        assertEquals("open_er_api", resp.source)

        val wrapped =
            WrappedSettingsDto(
                exchangeRates =
                ExchangeRatesSettingsDto(
                    baseCurrency = "RUB",
                    ratesMicro = resp.ratesMicro,
                    manualOverridesMicro = mapOf("USD" to 90_000_000L),
                    updatedAt = resp.updatedAt,
                    source = resp.source
                )
            )
        val encoded = strictJson.encodeToString(WrappedSettingsDto.serializer(), wrapped)
        val decoded = strictJson.decodeFromString<WrappedSettingsDto>(encoded)
        assertEquals(90_000_000L, decoded.exchangeRates?.manualOverridesMicro?.get("USD"))
        assertEquals(100_000_000L, decoded.exchangeRates?.ratesMicro?.get("EUR"))
    }
}
