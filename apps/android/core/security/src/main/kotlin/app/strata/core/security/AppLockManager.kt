package app.strata.core.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appLockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "strata_app_lock"
)

data class AppLockSettings(
    val isLockEnabled: Boolean = false,
    val isBiometricEnabled: Boolean = true,
    val hasPin: Boolean = false,
    val timeoutSeconds: Int = 30,
    val failedAttempts: Int = 0,
    val lockoutUntilMs: Long = 0L
)

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult

    data class WrongPin(val remainingAttempts: Int) : PinVerifyResult

    data class LockedOut(val remainingSeconds: Int) : PinVerifyResult
}

@Singleton
class AppLockManager
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private var lastBackgroundedMs: Long = 0L
    private var initialCheckDone: Boolean = false

    val settingsFlow: Flow<AppLockSettings> =
        context.appLockDataStore.data.map { prefs ->
            val pinHash = prefs[KEY_PIN_HASH]
            AppLockSettings(
                isLockEnabled = prefs[KEY_LOCK_ENABLED] ?: false,
                isBiometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: true,
                hasPin = !pinHash.isNullOrBlank(),
                timeoutSeconds = prefs[KEY_TIMEOUT_SECONDS] ?: DEFAULT_TIMEOUT_SECONDS,
                failedAttempts = prefs[KEY_FAILED_ATTEMPTS] ?: 0,
                lockoutUntilMs = prefs[KEY_LOCKOUT_UNTIL_MS] ?: 0L
            )
        }

    suspend fun evaluateOnAppStart() {
        if (initialCheckDone) return
        initialCheckDone = true
        val settings = settingsFlow.first()
        if (settings.isLockEnabled && settings.hasPin) {
            _isLocked.value = true
        }
    }

    fun onAppBackgrounded(nowMs: Long = System.currentTimeMillis()) {
        lastBackgroundedMs = nowMs
    }

    suspend fun onAppForegrounded(nowMs: Long = System.currentTimeMillis()) {
        val settings = settingsFlow.first()
        if (!settings.isLockEnabled || !settings.hasPin) {
            _isLocked.value = false
            return
        }
        if (lastBackgroundedMs > 0L) {
            val elapsedSec = (nowMs - lastBackgroundedMs) / 1000L
            if (elapsedSec >= settings.timeoutSeconds) {
                _isLocked.value = true
            }
        }
    }

    fun lockNow() {
        _isLocked.value = true
    }

    suspend fun unlockViaBiometric() {
        resetFailures()
        _isLocked.value = false
    }

    suspend fun enableWithPin(pin: String, biometricEnabled: Boolean) {
        val hashed = PinHashManager.hashPin(pin)
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_PIN_HASH] = hashed.hashBase64
            prefs[KEY_PIN_SALT] = hashed.saltBase64
            prefs[KEY_LOCK_ENABLED] = true
            prefs[KEY_BIOMETRIC_ENABLED] = biometricEnabled
            prefs[KEY_FAILED_ATTEMPTS] = 0
            prefs[KEY_LOCKOUT_UNTIL_MS] = 0L
        }
        _isLocked.value = false
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun setTimeoutSeconds(seconds: Int) {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_TIMEOUT_SECONDS] = seconds.coerceAtLeast(0)
        }
    }

    suspend fun disableLock() {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_LOCK_ENABLED] = false
            prefs.remove(KEY_PIN_HASH)
            prefs.remove(KEY_PIN_SALT)
            prefs[KEY_FAILED_ATTEMPTS] = 0
            prefs[KEY_LOCKOUT_UNTIL_MS] = 0L
        }
        _isLocked.value = false
    }

    suspend fun verifyPin(pin: String, nowMs: Long = System.currentTimeMillis()): PinVerifyResult {
        val prefs = context.appLockDataStore.data.first()
        val lockoutUntil = prefs[KEY_LOCKOUT_UNTIL_MS] ?: 0L
        if (lockoutUntil > nowMs) {
            val remainingSec = ((lockoutUntil - nowMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            return PinVerifyResult.LockedOut(remainingSec)
        }

        val hash = prefs[KEY_PIN_HASH]
        val salt = prefs[KEY_PIN_SALT]
        if (hash.isNullOrBlank() || salt.isNullOrBlank()) {
            _isLocked.value = false
            return PinVerifyResult.Success
        }

        return if (PinHashManager.verifyPin(pin, hash, salt)) {
            resetFailures()
            _isLocked.value = false
            PinVerifyResult.Success
        } else {
            val attempts = (prefs[KEY_FAILED_ATTEMPTS] ?: 0) + 1
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                context.appLockDataStore.edit { p ->
                    p[KEY_FAILED_ATTEMPTS] = 0
                    p[KEY_LOCKOUT_UNTIL_MS] = nowMs + LOCKOUT_DURATION_MS
                }
                PinVerifyResult.LockedOut((LOCKOUT_DURATION_MS / 1000L).toInt())
            } else {
                context.appLockDataStore.edit { p ->
                    p[KEY_FAILED_ATTEMPTS] = attempts
                }
                PinVerifyResult.WrongPin(MAX_FAILED_ATTEMPTS - attempts)
            }
        }
    }

    private suspend fun resetFailures() {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_FAILED_ATTEMPTS] = 0
            prefs[KEY_LOCKOUT_UNTIL_MS] = 0L
        }
    }

    private companion object {
        val KEY_LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val KEY_PIN_HASH = stringPreferencesKey("pin_hash")
        val KEY_PIN_SALT = stringPreferencesKey("pin_salt")
        val KEY_TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val KEY_FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val KEY_LOCKOUT_UNTIL_MS = longPreferencesKey("lockout_until_ms")

        const val DEFAULT_TIMEOUT_SECONDS = 30
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L
    }
}
