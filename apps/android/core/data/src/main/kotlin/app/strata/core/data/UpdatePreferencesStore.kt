package app.strata.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.strata.core.model.AccentPalette
import app.strata.core.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.strataPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "strata_preferences"
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.EMERALD,
    val privacyBlur: Boolean = false,
    val customServerUrl: String = "",
    val lastNotifiedVersion: String = "",
    val lastUpdateCheckMs: Long = 0L,
    val backgroundSyncEnabled: Boolean = true,
    val backgroundSyncWifiOnly: Boolean = false,
    val backgroundSyncIntervalHours: Int = BackgroundSyncPolicy.DEFAULT_INTERVAL_HOURS
)

@Singleton
class UpdatePreferencesStore
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    val preferences: Flow<UserPreferences> =
        context.strataPreferencesDataStore.data.map { prefs ->
            UserPreferences(
                themeMode = ThemeMode.fromWireName(prefs[KEY_THEME_MODE]),
                accentPalette = AccentPalette.fromWireName(prefs[KEY_ACCENT_PALETTE]),
                privacyBlur = prefs[KEY_PRIVACY_BLUR] ?: false,
                customServerUrl = prefs[KEY_CUSTOM_SERVER_URL].orEmpty(),
                lastNotifiedVersion = prefs[KEY_LAST_NOTIFIED_VERSION].orEmpty(),
                lastUpdateCheckMs = prefs[KEY_LAST_UPDATE_CHECK_MS] ?: 0L,
                backgroundSyncEnabled = prefs[KEY_BG_SYNC_ENABLED] ?: true,
                backgroundSyncWifiOnly = prefs[KEY_BG_SYNC_WIFI_ONLY] ?: false,
                backgroundSyncIntervalHours = BackgroundSyncPolicy.normalizeIntervalHours(
                    prefs[KEY_BG_SYNC_INTERVAL_HOURS] ?: BackgroundSyncPolicy.DEFAULT_INTERVAL_HOURS
                )
            )
        }

    suspend fun snapshot(): UserPreferences = preferences.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.strataPreferencesDataStore.edit { it[KEY_THEME_MODE] = mode.wireName }
    }

    suspend fun setAccentPalette(accent: AccentPalette) {
        context.strataPreferencesDataStore.edit { it[KEY_ACCENT_PALETTE] = accent.wireName }
    }

    suspend fun setPrivacyBlur(enabled: Boolean) {
        context.strataPreferencesDataStore.edit { it[KEY_PRIVACY_BLUR] = enabled }
    }

    suspend fun setCustomServerUrl(url: String) {
        context.strataPreferencesDataStore.edit { it[KEY_CUSTOM_SERVER_URL] = url.trim() }
    }

    suspend fun markNotifiedVersion(tagName: String) {
        context.strataPreferencesDataStore.edit { it[KEY_LAST_NOTIFIED_VERSION] = tagName }
    }

    suspend fun markUpdateChecked(timestampMs: Long) {
        context.strataPreferencesDataStore.edit { it[KEY_LAST_UPDATE_CHECK_MS] = timestampMs }
    }

    suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        context.strataPreferencesDataStore.edit { it[KEY_BG_SYNC_ENABLED] = enabled }
    }

    suspend fun setBackgroundSyncWifiOnly(wifiOnly: Boolean) {
        context.strataPreferencesDataStore.edit { it[KEY_BG_SYNC_WIFI_ONLY] = wifiOnly }
    }

    suspend fun setBackgroundSyncIntervalHours(hours: Int) {
        val safeHours = BackgroundSyncPolicy.normalizeIntervalHours(hours)
        context.strataPreferencesDataStore.edit { it[KEY_BG_SYNC_INTERVAL_HOURS] = safeHours }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val KEY_PRIVACY_BLUR = booleanPreferencesKey("privacy_blur")
        val KEY_CUSTOM_SERVER_URL = stringPreferencesKey("custom_server_url")
        val KEY_LAST_NOTIFIED_VERSION = stringPreferencesKey("last_notified_version")
        val KEY_LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val KEY_BG_SYNC_ENABLED = booleanPreferencesKey("background_sync_enabled")
        val KEY_BG_SYNC_WIFI_ONLY = booleanPreferencesKey("background_sync_wifi_only")
        val KEY_BG_SYNC_INTERVAL_HOURS = androidx.datastore.preferences.core.intPreferencesKey(
            "background_sync_interval_hours"
        )
    }
}
