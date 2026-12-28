package app.strata.core.data

import android.content.Context
import app.strata.core.database.CachedProfileDao
import app.strata.core.network.ActiveSessionDto
import app.strata.core.network.AuthSessionCoordinator
import app.strata.core.network.ExchangeRatesResponseDto
import app.strata.core.network.ExchangeRatesSettingsDto
import app.strata.core.network.GoTrueEnrollTotpResponseDto
import app.strata.core.network.ProfilePatchRequestDto
import app.strata.core.network.StrataApiClient
import app.strata.core.network.StrataApiException
import app.strata.core.network.SupabaseGoTrueClient
import app.strata.core.network.WrappedSettingsDto
import app.strata.core.network.deleteAccount
import app.strata.core.network.downloadExportCsv
import app.strata.core.network.downloadExportJson
import app.strata.core.network.getActiveSessions
import app.strata.core.network.revokeOtherSessions
import app.strata.core.network.revokeSession
import app.strata.core.network.suspendRunCatching
import app.strata.core.network.verifyPassword
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

@Singleton
class AccountSecurityRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val goTrueClient: SupabaseGoTrueClient,
    private val sessionCoordinator: AuthSessionCoordinator,
    private val apiClient: StrataApiClient,
    private val cachedProfileDao: CachedProfileDao,
    private val authRepository: AuthRepository
) {
    private val profileJson = Json { ignoreUnknownKeys = true }

    suspend fun updateProfileDetails(
        displayName: String? = null,
        baseCurrency: String? = null,
        wrappedSettings: WrappedSettingsDto? = null
    ): Result<Unit> = suspendRunCatching {
        val updated =
            apiClient.patchMe(
                ProfilePatchRequestDto(
                    displayName = displayName?.trim(),
                    baseCurrency = baseCurrency?.trim()?.uppercase(),
                    wrappedSettings = wrappedSettings
                )
            )
        cachedProfileDao.upsert(updated.toCachedEntity())
        authRepository.refreshGateQuietly()
    }

    suspend fun updateWrappedSettings(
        transform: (WrappedSettingsDto) -> WrappedSettingsDto
    ): Result<WrappedSettingsDto> = suspendRunCatching {
        val cached = cachedProfileDao.get()
        val current =
            cached?.wrappedSettingsJson?.let {
                suspendRunCatching { profileJson.decodeFromString<WrappedSettingsDto>(it) }.getOrNull()
            } ?: WrappedSettingsDto()
        val next = transform(current)
        val updated = apiClient.patchMe(ProfilePatchRequestDto(wrappedSettings = next))
        cachedProfileDao.upsert(updated.toCachedEntity())
        authRepository.refreshGateQuietly()
        next
    }

    suspend fun fetchLiveExchangeRates(baseCurrency: String): Result<ExchangeRatesResponseDto> = suspendRunCatching {
        apiClient.getExchangeRates(baseCurrency)
    }

    suspend fun saveExchangeRates(next: ExchangeRatesSettingsDto): Result<Unit> =
        updateWrappedSettings { it.copy(exchangeRates = next) }.map { }

    suspend fun enrollTotp(): Result<GoTrueEnrollTotpResponseDto> = suspendRunCatching {
        val token = requireAccessToken()
        goTrueClient.enrollTotp(token)
    }

    suspend fun verifyTotpAndUpgrade(factorId: String, code: String): Result<Unit> = suspendRunCatching {
        val token = requireAccessToken()
        val upgraded = goTrueClient.challengeAndVerifyTotp(token, factorId, code.trim())
        sessionCoordinator.saveSession(upgraded)
        authRepository.refreshGateQuietly()
    }

    suspend fun unenrollTotp(code: String? = null): Result<Unit> = suspendRunCatching {
        var token = requireAccessToken()
        val verified = goTrueClient.getVerifiedTotpFactors(token)
        if (!code.isNullOrBlank() && verified.isNotEmpty()) {
            val upgraded = goTrueClient.challengeAndVerifyTotp(token, verified.first().id, code.trim())
            sessionCoordinator.saveSession(upgraded)
            token = upgraded.accessToken
        }
        verified.forEach { factor -> goTrueClient.unenrollFactor(token, factor.id) }
        val refreshed = sessionCoordinator.getValidAccessToken(forceRefresh = true) ?: token
        val currentSession = sessionCoordinator.getCurrentSession()
        if (currentSession != null) {
            sessionCoordinator.saveSession(currentSession.copy(accessToken = refreshed, aal = "aal1"))
        }
        authRepository.refreshGateQuietly()
    }

    suspend fun changeEmail(newEmail: String, mfaEnabled: Boolean, password: String?, totpCode: String?): Result<Unit> =
        suspendRunCatching {
            var token = requireAccessToken()
            if (mfaEnabled) {
                val code = totpCode?.trim().orEmpty()
                val factor =
                    goTrueClient.getVerifiedTotpFactors(token).firstOrNull()
                        ?: throw StrataApiException(400, "MFA_NOT_FOUND", "No verified 2FA factor found")
                val upgraded = goTrueClient.challengeAndVerifyTotp(token, factor.id, code)
                sessionCoordinator.saveSession(upgraded)
                token = upgraded.accessToken
            } else {
                apiClient.verifyPassword(password.orEmpty())
            }
            goTrueClient.updateUserEmail(token, newEmail.trim())
        }

    suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit> = suspendRunCatching {
        apiClient.verifyPassword(currentPassword)
        val token = requireAccessToken()
        goTrueClient.updateUserPassword(token, newPassword)
    }

    suspend fun listActiveSessions(): Result<List<ActiveSessionDto>> = suspendRunCatching {
        apiClient.getActiveSessions().sessions
    }

    suspend fun revokeSession(sessionId: String): Result<Boolean> = suspendRunCatching {
        val res = apiClient.revokeSession(sessionId)
        if (res.signedOutCurrent) {
            authRepository.signOut()
        }
        res.signedOutCurrent
    }

    suspend fun revokeOtherSessions(): Result<Int> = suspendRunCatching {
        apiClient.revokeOtherSessions().revokedCount
    }

    suspend fun deleteAccount(password: String, totpCode: String?): Result<Unit> = suspendRunCatching {
        apiClient.deleteAccount(password, totpCode?.takeIf { it.isNotBlank() })
        authRepository.signOut()
    }

    suspend fun exportJsonFile(): Result<File> = suspendRunCatching {
        val bytes = apiClient.downloadExportJson()
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "strata-backup-${LocalDate.now()}.json")
        file.writeBytes(bytes)
        file
    }

    suspend fun exportCsvFile(): Result<File> = suspendRunCatching {
        val bytes = apiClient.downloadExportCsv()
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "strata-transactions-${LocalDate.now()}.csv")
        file.writeBytes(bytes)
        file
    }

    private suspend fun requireAccessToken(): String = sessionCoordinator.getValidAccessToken()
        ?: throw StrataApiException(401, "UNAUTHORIZED", "Authentication required")
}
