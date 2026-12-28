package app.strata.feature.pushcapture

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.pushCaptureDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "strata_push_capture"
)

data class PushCaptureSettings(
    val autoCaptureEnabled: Boolean = true,
    val notifyOnDraft: Boolean = true,
    val customPackages: Set<String> = emptySet()
)

@Singleton
class PushCapturePreferencesStore
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    val settings: Flow<PushCaptureSettings> =
        context.pushCaptureDataStore.data.map { prefs ->
            PushCaptureSettings(
                autoCaptureEnabled = prefs[KEY_ENABLED] ?: true,
                notifyOnDraft = prefs[KEY_NOTIFY_DRAFT] ?: true,
                customPackages = prefs[KEY_CUSTOM_PACKAGES].orEmpty()
            )
        }

    suspend fun snapshot(): PushCaptureSettings = settings.first()

    suspend fun setAutoCaptureEnabled(enabled: Boolean) {
        context.pushCaptureDataStore.edit { it[KEY_ENABLED] = enabled }
    }

    suspend fun setNotifyOnDraft(enabled: Boolean) {
        context.pushCaptureDataStore.edit { it[KEY_NOTIFY_DRAFT] = enabled }
    }

    suspend fun addCustomPackage(packageName: String) {
        val clean = packageName.trim().lowercase()
        if (clean.isBlank()) return
        context.pushCaptureDataStore.edit { prefs ->
            prefs[KEY_CUSTOM_PACKAGES] = prefs[KEY_CUSTOM_PACKAGES].orEmpty() + clean
        }
    }

    suspend fun removeCustomPackage(packageName: String) {
        val clean = packageName.trim().lowercase()
        context.pushCaptureDataStore.edit { prefs ->
            prefs[KEY_CUSTOM_PACKAGES] = prefs[KEY_CUSTOM_PACKAGES].orEmpty() - clean
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("auto_capture_enabled")
        val KEY_NOTIFY_DRAFT = booleanPreferencesKey("notify_on_draft")
        val KEY_CUSTOM_PACKAGES = stringSetPreferencesKey("custom_bank_packages")
    }
}
