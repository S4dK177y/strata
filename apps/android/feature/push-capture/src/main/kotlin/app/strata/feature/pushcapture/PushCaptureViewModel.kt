package app.strata.feature.pushcapture

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.toFinance
import app.strata.core.database.StrataDatabase
import app.strata.core.finance.FinanceCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PushTesterFeedback(
    val status: InspectorEntryStatus?,
    val otpBlocked: Boolean = false,
    val summary: String? = null,
    val accountName: String? = null,
    val categoryName: String? = null,
    val createdTxId: String? = null
)

@HiltViewModel
class PushCaptureViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val pushPreferencesStore: PushCapturePreferencesStore,
    private val inspectorBuffer: PushInspectorBuffer,
    private val processor: PushCaptureProcessor,
    private val database: StrataDatabase
) : ViewModel() {
    val settings: StateFlow<PushCaptureSettings> =
        pushPreferencesStore.settings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PushCaptureSettings()
        )

    val categories: StateFlow<List<FinanceCategory>> =
        database.categoryDao().observeActive()
            .map { entities -> entities.map { it.toFinance() } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList()
            )

    val inspectorEntries: StateFlow<List<InspectedNotification>> = inspectorBuffer.entries

    private val _listenerGranted = MutableStateFlow(isListenerPermissionGranted())
    val listenerGranted: StateFlow<Boolean> = _listenerGranted.asStateFlow()

    private val _testerFeedback = MutableStateFlow<PushTesterFeedback?>(null)
    val testerFeedback: StateFlow<PushTesterFeedback?> = _testerFeedback.asStateFlow()

    fun refreshListenerStatus() {
        _listenerGranted.value = isListenerPermissionGranted()
    }

    fun setAutoCaptureEnabled(enabled: Boolean) {
        viewModelScope.launch { pushPreferencesStore.setAutoCaptureEnabled(enabled) }
    }

    fun setNotifyOnDraft(enabled: Boolean) {
        viewModelScope.launch { pushPreferencesStore.setNotifyOnDraft(enabled) }
    }

    fun addCustomPackage(packageName: String) {
        viewModelScope.launch { pushPreferencesStore.addCustomPackage(packageName) }
    }

    fun removeCustomPackage(packageName: String) {
        viewModelScope.launch { pushPreferencesStore.removeCustomPackage(packageName) }
    }

    fun saveCustomRule(rule: CustomPushRule) {
        viewModelScope.launch { pushPreferencesStore.upsertCustomRule(rule) }
    }

    fun toggleCustomRule(ruleId: String, enabled: Boolean) {
        viewModelScope.launch { pushPreferencesStore.toggleCustomRule(ruleId, enabled) }
    }

    fun deleteCustomRule(ruleId: String) {
        viewModelScope.launch { pushPreferencesStore.removeCustomRule(ruleId) }
    }

    fun saveMerchantRule(rule: MerchantCategoryRule) {
        viewModelScope.launch { pushPreferencesStore.upsertMerchantRule(rule) }
    }

    fun toggleMerchantRule(ruleId: String, enabled: Boolean) {
        viewModelScope.launch { pushPreferencesStore.toggleMerchantRule(ruleId, enabled) }
    }

    fun deleteMerchantRule(ruleId: String) {
        viewModelScope.launch { pushPreferencesStore.removeMerchantRule(ruleId) }
    }

    fun clearInspector() {
        inspectorBuffer.clear()
        _testerFeedback.value = null
    }

    fun runTester(bank: BankSource, title: String, text: String, createDraft: Boolean) {
        viewModelScope.launch {
            if (OtpFilter.isOtp(title, text)) {
                _testerFeedback.value = PushTesterFeedback(status = null, otpBlocked = true)
                return@launch
            }
            if (!createDraft) {
                val outcome =
                    BankNotificationParser.parse(
                        bank = bank,
                        title = title,
                        text = text,
                        occurredAtMs = System.currentTimeMillis(),
                        customRules = settings.value.customRules
                    )
                _testerFeedback.value =
                    when (outcome) {
                        ParseOutcome.SkippedOtp -> PushTesterFeedback(status = null, otpBlocked = true)
                        ParseOutcome.SkippedDeclined -> PushTesterFeedback(status = InspectorEntryStatus.DECLINED)
                        ParseOutcome.SkippedNonTransaction ->
                            PushTesterFeedback(status = InspectorEntryStatus.IGNORED_NON_TX)
                        is ParseOutcome.Parsed -> {
                            val tx = outcome.transaction
                            val sign =
                                when (tx.type) {
                                    app.strata.core.finance.TransactionType.EXPENSE -> "−"
                                    else -> "+"
                                }
                            val appLocale =
                                if (java.util.Locale.getDefault().language.startsWith("ru")) {
                                    app.strata.core.model.AppLocale.RU
                                } else {
                                    app.strata.core.model.AppLocale.EN
                                }
                            val formatted =
                                app.strata.core.designsystem.MoneyFormatter.formatMinor(
                                    tx.amountMinor,
                                    tx.currency,
                                    appLocale,
                                    showSign = false
                                )
                            val summary =
                                buildList {
                                    add("$sign$formatted")
                                    if (tx.merchant.isNotBlank()) add(tx.merchant)
                                    tx.last4?.let { add("••$it") }
                                }.joinToString(" · ")
                            val catEntities = database.categoryDao().getActive()
                            val catList = catEntities.map { it.toFinance() }
                            val catHints = catEntities.associate { it.id to it.hint }
                            val recentTxs = database.transactionDao().getActive().take(250).map { it.toFinance() }
                            val matchedCatId =
                                AccountCategoryMatcher.matchCategoryId(
                                    type = tx.type,
                                    merchant = tx.merchant,
                                    categories = catList,
                                    recentTransactions = recentTxs,
                                    categoryHints = catHints,
                                    merchantRules = pushPreferencesStore.snapshot().merchantRules,
                                    rawText = "$title $text"
                                )
                            val matchedCatName = catList.firstOrNull { it.id == matchedCatId }?.name
                            PushTesterFeedback(
                                status = InspectorEntryStatus.PARSED_DRAFT,
                                summary = summary,
                                categoryName = matchedCatName
                            )
                        }
                    }
            } else {
                val pkg = bank.defaultPackages.firstOrNull() ?: "app.strata.custom.bank"
                val res =
                    processor.processIncomingNotification(
                        packageName = pkg,
                        title = title,
                        text = text,
                        timestampMs = System.currentTimeMillis(),
                        forceSource = bank,
                        fromManualTester = true
                    )
                val summary =
                    res.parsed?.let { tx ->
                        val sign =
                            when (tx.type) {
                                app.strata.core.finance.TransactionType.EXPENSE -> "−"
                                else -> "+"
                            }
                        val appLocale =
                            if (java.util.Locale.getDefault().language.startsWith("ru")) {
                                app.strata.core.model.AppLocale.RU
                            } else {
                                app.strata.core.model.AppLocale.EN
                            }
                        val formatted =
                            app.strata.core.designsystem.MoneyFormatter.formatMinor(
                                tx.amountMinor,
                                tx.currency,
                                appLocale,
                                showSign = false
                            )
                        buildList {
                            add("$sign$formatted")
                            if (tx.merchant.isNotBlank()) add(tx.merchant)
                            tx.last4?.let { add("••$it") }
                        }.joinToString(" · ")
                    }
                _testerFeedback.value =
                    PushTesterFeedback(
                        status = res.status,
                        otpBlocked = res.status == null,
                        summary = summary,
                        accountName = res.accountName,
                        categoryName = res.categoryName,
                        createdTxId = res.createdTxId
                    )
            }
        }
    }

    private fun isListenerPermissionGranted(): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        val target = ComponentName(context, StrataNotificationListenerService::class.java).flattenToString()
        return flat.split(':').any { it.equals(target, ignoreCase = true) }
    }
}
