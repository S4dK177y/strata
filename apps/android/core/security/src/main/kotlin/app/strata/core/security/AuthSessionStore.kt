package app.strata.core.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.authSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "strata_auth_session"
)

@Serializable
data class StoredAuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
    val userId: String,
    val email: String?,
    val aal: String
)

/**
 * Persists the Supabase GoTrue session encrypted with `AndroidKeyStore` AES-256-GCM.
 */
@Singleton
class AuthSessionStore
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val crypto: KeystoreCrypto
) {
    private val json = Json { ignoreUnknownKeys = true }

    val sessionFlow: Flow<StoredAuthSession?> =
        context.authSessionDataStore.data.map { prefs ->
            val encrypted = prefs[KEY_ENCRYPTED_SESSION] ?: return@map null
            val decrypted = crypto.decrypt(encrypted) ?: return@map null
            runCatching { json.decodeFromString<StoredAuthSession>(decrypted) }.getOrNull()
        }

    suspend fun getSession(): StoredAuthSession? = sessionFlow.first()

    suspend fun saveSession(session: StoredAuthSession) {
        val raw = json.encodeToString(session)
        val encrypted = crypto.encrypt(raw)
        context.authSessionDataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_SESSION] = encrypted
        }
    }

    suspend fun clear() {
        context.authSessionDataStore.edit { prefs ->
            prefs.remove(KEY_ENCRYPTED_SESSION)
        }
    }

    private companion object {
        val KEY_ENCRYPTED_SESSION = stringPreferencesKey("encrypted_session_v1")
    }
}
