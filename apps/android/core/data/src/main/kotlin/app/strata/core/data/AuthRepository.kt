package app.strata.core.data

import android.content.Context
import app.strata.core.database.CachedProfileDao
import app.strata.core.database.CachedProfileEntity
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.DashboardLayoutOrder
import app.strata.core.model.DashboardSectionId
import app.strata.core.model.ThemeMode
import app.strata.core.network.AuthSessionCoordinator
import app.strata.core.network.OnboardingCompleteRequestDto
import app.strata.core.network.ProfilePatchRequestDto
import app.strata.core.network.SessionEvent
import app.strata.core.network.SignUpOutcome
import app.strata.core.network.StrataApiClient
import app.strata.core.network.StrataApiException
import app.strata.core.network.SupabaseGoTrueClient
import app.strata.core.network.WrappedSettingsDto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

sealed interface AuthGateState {
    data object Loading : AuthGateState

    data class Unauthenticated(val reason: String? = null) : AuthGateState

    data class NeedsMfa(val email: String?) : AuthGateState

    data class NeedsInvite(val email: String?) : AuthGateState

    data class NeedsOnboarding(val profile: CachedProfileEntity) : AuthGateState

    data class Authenticated(val profile: CachedProfileEntity) : AuthGateState
}

@Singleton
class AuthRepository
@Inject
constructor(
    @param:ApplicationContext private val appContext: Context,
    private val goTrueClient: SupabaseGoTrueClient,
    private val sessionCoordinator: AuthSessionCoordinator,
    private val apiClient: StrataApiClient,
    private val cachedProfileDao: CachedProfileDao,
    private val preferencesStore: UpdatePreferencesStore,
    private val syncEngine: DeltaSyncEngine
) {
    private val profileJson = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pendingDashboardLayout: List<String>? = null
    private var pendingTourCompletedAt: String? = null
    private val _gateState = MutableStateFlow<AuthGateState>(AuthGateState.Loading)
    val gateState: StateFlow<AuthGateState> = _gateState.asStateFlow()

    init {
        scope.launch {
            sessionCoordinator.events.collect { event ->
                if (event is SessionEvent.Revoked) {
                    pendingDashboardLayout = null
                    DeltaSyncWorker.cancelAll(appContext)
                    SmartRemindersWorker.cancelAll(appContext)
                    preferencesStore.clearSentReminderKeys()
                    syncEngine.clearAllUserLocalData()
                    _gateState.value = AuthGateState.Unauthenticated(reason = event.reason)
                }
            }
        }
    }

    suspend fun bootstrapSession() {
        val session = sessionCoordinator.getCurrentSession()
        if (session == null) {
            DeltaSyncWorker.cancelAll(appContext)
            SmartRemindersWorker.cancelAll(appContext)
            if (cachedProfileDao.get() != null) {
                syncEngine.clearAllUserLocalData()
            }
            _gateState.value = AuthGateState.Unauthenticated()
            return
        }

        // Instant offline-first boot using cached profile when available
        val cached = cachedProfileDao.get()
        if (cached != null && !cached.mfaRequired && !cached.inviteRequired) {
            _gateState.value =
                if (cached.onboardingCompleted) {
                    AuthGateState.Authenticated(cached)
                } else {
                    AuthGateState.NeedsOnboarding(cached)
                }
            syncPreferencesFromProfile(cached)
        }

        refreshGateFromServer(fallbackEmail = session.email, hasCached = cached != null)
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = runCatching {
        val result = goTrueClient.signInWithPasswordDetailed(email, password)
        val session = result.session
        sessionCoordinator.saveSession(session)
        if (session.aal != "aal2") {
            if (result.hasVerifiedFactor) {
                _gateState.value = AuthGateState.NeedsMfa(session.email)
                return@runCatching
            }
            val factors = runCatching { goTrueClient.getVerifiedTotpFactors(session.accessToken) }
            if (factors.getOrNull()?.isNotEmpty() == true) {
                _gateState.value = AuthGateState.NeedsMfa(session.email)
                return@runCatching
            }
        }
        try {
            refreshGateFromServer(fallbackEmail = session.email, hasCached = false)
        } catch (e: StrataApiException) {
            sessionCoordinator.clearSession()
            throw e
        } catch (e: IOException) {
            sessionCoordinator.clearSession()
            throw e
        }
    }

    suspend fun signUp(email: String, password: String): Result<Boolean> = runCatching {
        when (val outcome = goTrueClient.signUp(email, password)) {
            SignUpOutcome.ConfirmationRequired -> true
            is SignUpOutcome.Authenticated -> {
                sessionCoordinator.saveSession(outcome.session)
                refreshGateFromServer(fallbackEmail = outcome.session.email, hasCached = false)
                false
            }
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        goTrueClient.sendPasswordReset(email)
    }

    suspend fun verifyMfaTotp(code: String): Result<Unit> = runCatching {
        val token = sessionCoordinator.getValidAccessToken()
            ?: throw StrataApiException(401, "UNAUTHORIZED", "Session expired")
        val factors = goTrueClient.getVerifiedTotpFactors(token)
        if (factors.isEmpty()) {
            refreshGateFromServer(fallbackEmail = sessionCoordinator.getCurrentSession()?.email, hasCached = false)
            return@runCatching
        }

        var lastError: Exception? = null
        var upgraded = false
        for (factor in factors) {
            try {
                val nextSession = goTrueClient.challengeAndVerifyTotp(token, factor.id, code)
                sessionCoordinator.saveSession(nextSession)
                upgraded = true
                break
            } catch (e: StrataApiException) {
                lastError = e
            }
        }
        if (!upgraded) {
            throw lastError ?: StrataApiException(400, "INVALID_TOTP", "Invalid verification code")
        }
        refreshGateFromServer(fallbackEmail = sessionCoordinator.getCurrentSession()?.email, hasCached = false)
    }

    suspend fun redeemInvite(code: String): Result<Unit> = runCatching {
        apiClient.redeemInvite(code)
        refreshGateFromServer(fallbackEmail = sessionCoordinator.getCurrentSession()?.email, hasCached = false)
    }

    suspend fun completeOnboarding(request: OnboardingCompleteRequestDto): Result<Unit> = runCatching {
        apiClient.completeOnboarding(request)
        refreshGateFromServer(fallbackEmail = sessionCoordinator.getCurrentSession()?.email, hasCached = false)
        scope.launch { syncEngine.syncNow(triggerAccrual = false) }
    }

    suspend fun updateProfilePreferences(
        locale: AppLocale? = null,
        theme: ThemeMode? = null,
        accent: AccentPalette? = null,
        privacyBlurDefault: Boolean? = null
    ) {
        val patch =
            ProfilePatchRequestDto(
                locale = locale?.wireName,
                theme = theme?.wireName,
                accent = accent?.wireName,
                privacyBlurDefault = privacyBlurDefault
            )
        runCatching {
            val updated = apiClient.patchMe(patch).toCachedEntity()
            cachedProfileDao.upsert(updated)
            if (_gateState.value is AuthGateState.Authenticated) {
                _gateState.value = AuthGateState.Authenticated(updated)
            }
        }
    }

    suspend fun updatePromoWarningDays(days: Int): Result<Unit> {
        val validDays = if (days in listOf(7, 14, 30)) days else 14
        val current = cachedProfileDao.get()
        val existingWrapped =
            current?.wrappedSettingsJson?.let {
                runCatching { profileJson.decodeFromString<WrappedSettingsDto>(it) }.getOrNull()
            } ?: WrappedSettingsDto()
        val merged = existingWrapped.copy(promoWarningDays = validDays)
        if (current != null) {
            val optimistic = current.copy(wrappedSettingsJson = profileJson.encodeToString(merged))
            cachedProfileDao.upsert(optimistic)
            if (_gateState.value is AuthGateState.Authenticated) {
                _gateState.value = AuthGateState.Authenticated(optimistic)
            }
        }
        return runCatching {
            val updated = apiClient.patchMe(ProfilePatchRequestDto(wrappedSettings = merged)).toCachedEntity()
            cachedProfileDao.upsert(updated)
            if (_gateState.value is AuthGateState.Authenticated) {
                _gateState.value = AuthGateState.Authenticated(updated)
            }
        }
    }

    suspend fun updateDashboardLayout(order: List<DashboardSectionId>): Result<Unit> {
        val normalizedWire =
            DashboardLayoutOrder.toWireNames(
                DashboardLayoutOrder.normalize(order.map { it.wireName })
            )
        val encoded = profileJson.encodeToString(normalizedWire)
        val current = cachedProfileDao.get()
        if (current != null) {
            val optimistic = current.copy(dashboardLayoutJson = encoded)
            cachedProfileDao.upsert(optimistic)
            if (_gateState.value is AuthGateState.Authenticated) {
                _gateState.value = AuthGateState.Authenticated(optimistic)
            }
        }
        pendingDashboardLayout = normalizedWire
        return runCatching {
            val updated = apiClient.patchMe(ProfilePatchRequestDto(dashboardLayout = normalizedWire)).toCachedEntity()
            pendingDashboardLayout = null
            cachedProfileDao.upsert(updated)
            if (_gateState.value is AuthGateState.Authenticated) {
                _gateState.value = AuthGateState.Authenticated(updated)
            }
        }
    }

    suspend fun markTourCompleted(completedAtIso: String = java.time.Instant.now().toString()): Result<Unit> {
        val current = cachedProfileDao.get()
        if (current != null) {
            val optimistic = current.copy(tourCompletedAt = completedAtIso)
            cachedProfileDao.upsert(optimistic)
            if (_gateState.value is AuthGateState.Authenticated) {
                _gateState.value = AuthGateState.Authenticated(optimistic)
            }
        }
        pendingTourCompletedAt = completedAtIso
        return runCatching {
            val updated = apiClient.patchMe(ProfilePatchRequestDto(tourCompletedAt = completedAtIso)).toCachedEntity()
            pendingTourCompletedAt = null
            cachedProfileDao.upsert(updated)
            if (_gateState.value is AuthGateState.Authenticated) {
                _gateState.value = AuthGateState.Authenticated(updated)
            }
        }
    }

    suspend fun refreshGateQuietly() {
        val fallbackEmail = sessionCoordinator.getCurrentSession()?.email
        refreshGateFromServer(fallbackEmail = fallbackEmail, hasCached = true)
    }

    suspend fun signOut(reason: String? = null) {
        val session = sessionCoordinator.getCurrentSession()
        if (session != null) {
            goTrueClient.signOutLocal(session.accessToken)
        }
        pendingDashboardLayout = null
        pendingTourCompletedAt = null
        sessionCoordinator.clearSession()
        DeltaSyncWorker.cancelAll(appContext)
        SmartRemindersWorker.cancelAll(appContext)
        preferencesStore.clearSentReminderKeys()
        syncEngine.clearAllUserLocalData()
        _gateState.value = AuthGateState.Unauthenticated(reason = reason)
    }

    private suspend fun refreshGateFromServer(fallbackEmail: String?, hasCached: Boolean) {
        try {
            val pendingLayout = pendingDashboardLayout
            if (pendingLayout != null) {
                runCatching {
                    apiClient.patchMe(ProfilePatchRequestDto(dashboardLayout = pendingLayout))
                    pendingDashboardLayout = null
                }
            }
            val pendingTourAt = pendingTourCompletedAt
            if (pendingTourAt != null) {
                runCatching {
                    apiClient.patchMe(ProfilePatchRequestDto(tourCompletedAt = pendingTourAt))
                    pendingTourCompletedAt = null
                }
            }
            val me = apiClient.getMe()
            val cached = me.toCachedEntity()
            val previous = cachedProfileDao.get()
            if (previous != null && previous.id != cached.id) {
                pendingDashboardLayout = null
                pendingTourCompletedAt = null
                syncEngine.clearAllUserLocalData()
            }
            cachedProfileDao.upsert(cached)
            syncPreferencesFromProfile(cached)
            _gateState.value =
                when {
                    cached.mfaRequired -> AuthGateState.NeedsMfa(cached.email ?: fallbackEmail)
                    cached.inviteRequired -> AuthGateState.NeedsInvite(cached.email ?: fallbackEmail)
                    !cached.onboardingCompleted -> AuthGateState.NeedsOnboarding(cached)
                    else -> {
                        val prefs = preferencesStore.snapshot()
                        DeltaSyncWorker.schedulePeriodic(
                            context = appContext,
                            enabled = prefs.backgroundSyncEnabled,
                            wifiOnly = prefs.backgroundSyncWifiOnly,
                            intervalHours = prefs.backgroundSyncIntervalHours
                        )
                        SmartRemindersWorker.schedulePeriodic(
                            context = appContext,
                            enabled = prefs.smartReminders.enabled
                        )
                        scope.launch { syncEngine.syncNow(triggerAccrual = true) }
                        AuthGateState.Authenticated(cached)
                    }
                }
        } catch (e: StrataApiException) {
            when {
                e.statusCode == 401 -> {
                    DeltaSyncWorker.cancelAll(appContext)
                    SmartRemindersWorker.cancelAll(appContext)
                    preferencesStore.clearSentReminderKeys()
                    syncEngine.clearAllUserLocalData()
                    _gateState.value =
                        AuthGateState.Unauthenticated(
                            reason = if (e.errorCode == "SESSION_REVOKED") "session_revoked" else null
                        )
                }
                e.errorCode == "MFA_REQUIRED" -> _gateState.value = AuthGateState.NeedsMfa(fallbackEmail)
                e.errorCode == "INVITE_REQUIRED" -> _gateState.value = AuthGateState.NeedsInvite(fallbackEmail)
                !hasCached -> throw e
            }
        } catch (e: IOException) {
            if (!hasCached) throw e
        }
    }

    private suspend fun syncPreferencesFromProfile(profile: CachedProfileEntity) {
        preferencesStore.setThemeMode(ThemeMode.fromWireName(profile.theme))
        preferencesStore.setAccentPalette(AccentPalette.fromWireName(profile.accent))
        preferencesStore.setPrivacyBlur(profile.privacyBlurDefault)
    }
}
