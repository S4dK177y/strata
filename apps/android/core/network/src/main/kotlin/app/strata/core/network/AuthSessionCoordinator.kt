package app.strata.core.network

import app.strata.core.security.AuthSessionStore
import app.strata.core.security.StoredAuthSession
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun interface ServerBaseUrlProvider {
    suspend fun resolveBaseUrl(): String
}

sealed interface SessionEvent {
    data class Revoked(val reason: String) : SessionEvent
}

@Singleton
class AuthSessionCoordinator
@Inject
constructor(
    private val sessionStore: AuthSessionStore,
    private val goTrueClient: SupabaseGoTrueClient
) {
    private val refreshMutex = Mutex()
    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    suspend fun getValidAccessToken(forceRefresh: Boolean = false): String? = refreshMutex.withLock {
        val session = sessionStore.getSession() ?: return@withLock null
        val nowSec = System.currentTimeMillis() / 1000L
        val needsRefresh = forceRefresh || session.expiresAtEpochSec <= nowSec + REFRESH_LEEWAY_SEC
        if (!needsRefresh) {
            return@withLock session.accessToken
        }

        try {
            val refreshed = goTrueClient.refreshToken(session.refreshToken)
            sessionStore.saveSession(refreshed)
            refreshed.accessToken
        } catch (e: StrataApiException) {
            if (e.statusCode == 400 || e.statusCode == 401) {
                sessionStore.clear()
                _events.tryEmit(SessionEvent.Revoked("session_revoked"))
                null
            } else {
                session.accessToken
            }
        }
    }

    suspend fun getCurrentSession(): StoredAuthSession? = sessionStore.getSession()

    suspend fun saveSession(session: StoredAuthSession) {
        sessionStore.saveSession(session)
    }

    suspend fun clearSession() {
        sessionStore.clear()
    }

    suspend fun emitRevoked(reason: String = "session_revoked") {
        sessionStore.clear()
        _events.tryEmit(SessionEvent.Revoked(reason))
    }

    private companion object {
        const val REFRESH_LEEWAY_SEC = 60L
    }
}
