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
}
