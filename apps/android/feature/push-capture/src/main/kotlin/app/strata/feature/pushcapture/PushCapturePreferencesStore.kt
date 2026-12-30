package app.strata.feature.pushcapture

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
    val customPackages: Set<String> = emptySet(),
    val customRules: List<CustomPushRule> = emptyList(),
    val merchantRules: List<MerchantCategoryRule> = emptyList()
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
                customPackages = prefs[KEY_CUSTOM_PACKAGES].orEmpty(),
                customRules = CustomRuleEngine.decodeRules(prefs[KEY_CUSTOM_RULES]),
                merchantRules = MerchantRuleEngine.decodeRules(prefs[KEY_MERCHANT_RULES])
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

    suspend fun upsertCustomRule(rule: CustomPushRule) {
        context.pushCaptureDataStore.edit { prefs ->
            val current = CustomRuleEngine.decodeRules(prefs[KEY_CUSTOM_RULES]).toMutableList()
            val idx = current.indexOfFirst { it.id == rule.id }
            if (idx >= 0) {
                current[idx] = rule
            } else {
                current.add(rule)
            }
            prefs[KEY_CUSTOM_RULES] = CustomRuleEngine.encodeRules(current)
        }
    }

    suspend fun toggleCustomRule(ruleId: String, enabled: Boolean) {
        context.pushCaptureDataStore.edit { prefs ->
            val updated =
                CustomRuleEngine.decodeRules(prefs[KEY_CUSTOM_RULES]).map { rule ->
                    if (rule.id == ruleId) rule.copy(enabled = enabled) else rule
                }
            prefs[KEY_CUSTOM_RULES] = CustomRuleEngine.encodeRules(updated)
        }
    }

    suspend fun removeCustomRule(ruleId: String) {
        context.pushCaptureDataStore.edit { prefs ->
            val updated = CustomRuleEngine.decodeRules(prefs[KEY_CUSTOM_RULES]).filterNot { it.id == ruleId }
            prefs[KEY_CUSTOM_RULES] = CustomRuleEngine.encodeRules(updated)
        }
    }

    suspend fun upsertMerchantRule(rule: MerchantCategoryRule) {
        context.pushCaptureDataStore.edit { prefs ->
            val current = MerchantRuleEngine.decodeRules(prefs[KEY_MERCHANT_RULES]).toMutableList()
            val idx = current.indexOfFirst { it.id == rule.id }
            if (idx >= 0) {
                current[idx] = rule
            } else {
                current.add(rule)
            }
            prefs[KEY_MERCHANT_RULES] = MerchantRuleEngine.encodeRules(current)
        }
    }

    suspend fun toggleMerchantRule(ruleId: String, enabled: Boolean) {
        context.pushCaptureDataStore.edit { prefs ->
            val updated =
                MerchantRuleEngine.decodeRules(prefs[KEY_MERCHANT_RULES]).map { rule ->
                    if (rule.id == ruleId) rule.copy(enabled = enabled) else rule
                }
            prefs[KEY_MERCHANT_RULES] = MerchantRuleEngine.encodeRules(updated)
        }
    }

    suspend fun removeMerchantRule(ruleId: String) {
        context.pushCaptureDataStore.edit { prefs ->
            val updated = MerchantRuleEngine.decodeRules(prefs[KEY_MERCHANT_RULES]).filterNot { it.id == ruleId }
            prefs[KEY_MERCHANT_RULES] = MerchantRuleEngine.encodeRules(updated)
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("auto_capture_enabled")
        val KEY_NOTIFY_DRAFT = booleanPreferencesKey("notify_on_draft")
        val KEY_CUSTOM_PACKAGES = stringSetPreferencesKey("custom_bank_packages")
        val KEY_CUSTOM_RULES = stringPreferencesKey("custom_push_rules_json")
        val KEY_MERCHANT_RULES = stringPreferencesKey("custom_merchant_category_rules_json")
    }
}
