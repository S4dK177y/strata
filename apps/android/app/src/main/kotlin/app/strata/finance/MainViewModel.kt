package app.strata.finance

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.AppUpdateRepository
import app.strata.core.data.AuthGateState
import app.strata.core.data.AuthRepository
import app.strata.core.data.DeltaSyncEngine
import app.strata.core.data.DownloadUpdateEvent
import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.SyncRunState
import app.strata.core.data.UpdateCheckOutcome
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.data.UserPreferences
import app.strata.core.finance.AccountSelection
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.DebtsEngine
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceRecurringPaymentMark
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.RecurringEngine
import app.strata.core.finance.SafeToSpendCreditMode
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.AppReleaseInfo
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import app.strata.core.network.WrappedSettingsDto
import app.strata.core.security.AppLockManager
import app.strata.core.security.AppLockSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

data class OverviewSnapshot(
    val userId: String = "",
    val role: String = "user",
    val aal: String = "aal1",
    val mfaEnabled: Boolean = false,
    val wrappedSettings: WrappedSettingsDto = WrappedSettingsDto(),
    val displayName: String = "",
    val email: String? = null,
    val baseCurrency: String = "RUB",
    val netWorthMinor: Long = 0L,
    val safeToSpendMinor: Long = 0L,
    val creditDebtMinor: Long = 0L,
    val accounts: List<FinanceAccount> = emptyList(),
    val balances: Map<String, Long> = emptyMap(),
    val categories: List<FinanceCategory> = emptyList(),
    val recentTransactions: List<FinanceTransaction> = emptyList(),
    val accountsCount: Int = 0,
    val categoriesCount: Int = 0,
    val transactionsCount: Int = 0,
    val savingsRulesCount: Int = 0,
    val goalsCount: Int = 0,
    val debtsCount: Int = 0,
    val recurringCount: Int = 0
)

private data class LedgerPartA(
    val accounts: List<FinanceAccount>,
    val categories: List<FinanceCategory>,
    val transactions: List<FinanceTransaction>,
    val debts: List<FinanceDebt>
)

private data class LedgerPartB(
    val recurringPayments: List<FinanceRecurringPayment>,
    val recurringMarks: List<FinanceRecurringPaymentMark>,
    val savingsRules: List<FinanceSavingsRule>,
    val goals: List<FinanceGoal>
)

@HiltViewModel
class MainViewModel
@Inject
constructor(
    private val authRepository: AuthRepository,
    private val financeRepository: FinanceLocalRepository,
    private val syncEngine: DeltaSyncEngine,
    private val appLockManager: AppLockManager,
    private val preferencesStore: UpdatePreferencesStore,
    private val updateRepository: AppUpdateRepository,
    private val widgetRefreshTrigger: app.strata.core.data.WidgetRefreshTrigger,
    private val json: Json
) : ViewModel() {
    val gateState: StateFlow<AuthGateState> = authRepository.gateState
    val isLocked: StateFlow<Boolean> = appLockManager.isLocked
    val syncState: StateFlow<SyncRunState> = syncEngine.syncState

    val preferences: StateFlow<UserPreferences> =
        preferencesStore.preferences.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    val appLockSettings: StateFlow<AppLockSettings> =
        appLockManager.settingsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppLockSettings()
        )

    val pendingMutationsCount: StateFlow<Int> =
        financeRepository.pendingMutationsCount.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    private val ledgerPartA =
        combine(
            financeRepository.accounts,
            financeRepository.categories,
            financeRepository.transactions,
            financeRepository.debts
        ) { accs, cats, txs, debts -> LedgerPartA(accs, cats, txs, debts) }

    private val ledgerPartB =
        combine(
            financeRepository.recurringPayments,
            financeRepository.recurringPaymentMarks,
            financeRepository.savingsRules,
            financeRepository.goals
        ) { recs, marks, rules, goals -> LedgerPartB(recs, marks, rules, goals) }

    val overviewSnapshot: StateFlow<OverviewSnapshot> =
        combine(gateState, ledgerPartA, ledgerPartB) { gate, partA, partB ->
            buildOverviewSnapshot(gate, partA, partB)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = OverviewSnapshot()
        )

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    val primaryAbi: String = Build.SUPPORTED_ABIS?.firstOrNull() ?: "universal"
    private var bootstrapped = false

    fun bootstrap() {
        if (bootstrapped) return
        bootstrapped = true
        viewModelScope.launch {
            appLockManager.evaluateOnAppStart()
            authRepository.bootstrapSession()
        }
    }

    fun onAppBackgrounded() {
        appLockManager.onAppBackgrounded()
    }

    fun onAppForegrounded() {
        viewModelScope.launch {
            if (gateState.value is AuthGateState.Authenticated) {
                appLockManager.onAppForegrounded()
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesStore.setThemeMode(mode)
            if (gateState.value is AuthGateState.Authenticated) {
                authRepository.updateProfilePreferences(theme = mode)
            }
        }
    }

    fun setAccentPalette(accent: AccentPalette) {
        viewModelScope.launch {
            preferencesStore.setAccentPalette(accent)
            runCatching { widgetRefreshTrigger.refreshAll() }
            if (gateState.value is AuthGateState.Authenticated) {
                authRepository.updateProfilePreferences(accent = accent)
            }
        }
    }

    fun setPrivacyBlur(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setPrivacyBlur(enabled)
            runCatching { widgetRefreshTrigger.refreshAll() }
            if (gateState.value is AuthGateState.Authenticated) {
                authRepository.updateProfilePreferences(privacyBlurDefault = enabled)
            }
        }
    }

    fun syncLocalePreference(locale: AppLocale) {
        viewModelScope.launch {
            if (gateState.value is AuthGateState.Authenticated) {
                authRepository.updateProfilePreferences(locale = locale)
            }
        }
    }

    fun setCustomServerUrl(url: String) {
        viewModelScope.launch { preferencesStore.setCustomServerUrl(url) }
    }

    fun syncNow(onDone: ((Result<SyncRunState.Succeeded>) -> Unit)? = null) {
        viewModelScope.launch {
            val result = syncEngine.syncNow(triggerAccrual = true)
            if (result.isSuccess) {
                authRepository.refreshGateQuietly()
            }
            onDone?.invoke(result)
        }
    }

    fun createQuickTransaction(
        type: String,
        amountMinor: Long,
        accountId: String?,
        categoryId: String?,
        comment: String,
        onDone: () -> Unit
    ) {
        val userId = (gateState.value as? AuthGateState.Authenticated)?.profile?.id ?: return
        viewModelScope.launch {
            financeRepository.createTransactionOffline(
                userId = userId,
                type = type,
                amountMinor = amountMinor,
                accountFromId = accountId,
                categoryId = categoryId,
                comment = comment
            )
            onDone()
        }
    }

    fun createQuickAccount(
        name: String,
        type: String,
        currency: String,
        initialBalanceMinor: Long,
        onDone: () -> Unit
    ) {
        val userId = (gateState.value as? AuthGateState.Authenticated)?.profile?.id ?: return
        viewModelScope.launch {
            financeRepository.createAccountOffline(
                userId = userId,
                name = name,
                type = type,
                currency = currency,
                initialBalanceMinor = initialBalanceMinor
            )
            onDone()
        }
    }

    fun enableAppLock(pin: String, biometricEnabled: Boolean) {
        viewModelScope.launch { appLockManager.enableWithPin(pin, biometricEnabled) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { appLockManager.setBiometricEnabled(enabled) }
    }

    fun setLockTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { appLockManager.setTimeoutSeconds(seconds) }
    }

    fun disableAppLock() {
        viewModelScope.launch { appLockManager.disableLock() }
    }

    fun lockNow() {
        appLockManager.lockNow()
    }

    fun signOut() {
        viewModelScope.launch {
            appLockManager.disableLock()
            authRepository.signOut()
        }
    }

    fun checkForUpdates() {
        if (_updateState.value is UpdateCheckState.Checking) return
        _updateState.value = UpdateCheckState.Checking
        viewModelScope.launch {
            val result = updateRepository.checkForUpdates()
            _updateState.value =
                result.fold(
                    onSuccess = { outcome ->
                        when (outcome) {
                            is UpdateCheckOutcome.UpToDate -> UpdateCheckState.UpToDate(outcome.currentVersion)
                            is UpdateCheckOutcome.UpdateFound -> UpdateCheckState.UpdateAvailable(
                                release = outcome.release,
                                matchedAbi = outcome.matchedAbi
                            )
                        }
                    },
                    onFailure = { err -> UpdateCheckState.Error(err.message ?: "Failed to check updates") }
                )
        }
    }

    fun downloadUpdate(release: AppReleaseInfo) {
        viewModelScope.launch {
            updateRepository.downloadAndVerify(release).collect { event ->
                _updateState.value =
                    when (event) {
                        is DownloadUpdateEvent.Progress -> UpdateCheckState.Downloading(release, event.percent)
                        DownloadUpdateEvent.Verifying -> UpdateCheckState.Verifying(release)
                        is DownloadUpdateEvent.Verified -> UpdateCheckState.ReadyToInstall(
                            release,
                            event.apkFile.absolutePath
                        )
                        is DownloadUpdateEvent.Failed -> UpdateCheckState.Error(event.message)
                    }
            }
        }
    }

    private fun buildOverviewSnapshot(gate: AuthGateState, partA: LedgerPartA, partB: LedgerPartB): OverviewSnapshot {
        val profile = (gate as? AuthGateState.Authenticated)?.profile
        val wrapped =
            profile?.wrappedSettingsJson?.let {
                runCatching { json.decodeFromString<WrappedSettingsDto>(it) }.getOrNull()
            }
        val creditMode = SafeToSpendCreditMode.fromWireName(wrapped?.safeToSpendCreditMode)
        val sortedAccounts = AccountSelection.sortAccountsForSelector(partA.accounts)
        val balances = BalancesEngine.computeAllAccountBalances(sortedAccounts, partA.transactions)
        val today = LocalDate.now()
        val todayIso = today.toString()
        val debtsLedger = DebtsEngine.computeDebtsLedger(partA.debts, partA.transactions, asOfDate = todayIso)
        val recurringSummary =
            RecurringEngine.evaluateRecurringPayments(
                payments = partB.recurringPayments,
                marks = partB.recurringMarks,
                transactions = partA.transactions,
                year = today.year,
                month = today.monthValue,
                asOfDate = todayIso
            )

        val netWorth =
            BalancesEngine.computeNetWorth(
                accounts = sortedAccounts,
                balances = balances,
                totalBorrowedRemainingMinor = debtsLedger.totalBorrowedRemainingMinor
            )
        val safeToSpend =
            BalancesEngine.computeSafeToSpend(
                accounts = sortedAccounts,
                balances = balances,
                unpaidActiveRecurringMinor = recurringSummary.unpaidActiveRecurringMinor,
                creditMode = creditMode
            )
        val creditDebt = BalancesEngine.computeCreditCardDebt(sortedAccounts, balances)

        return OverviewSnapshot(
            userId = profile?.id.orEmpty(),
            role = profile?.role ?: "user",
            aal = profile?.aal ?: "aal1",
            mfaEnabled = profile?.mfaEnabled ?: false,
            wrappedSettings = wrapped ?: WrappedSettingsDto(),
            displayName = profile?.displayName.orEmpty(),
            email = profile?.email,
            baseCurrency = profile?.baseCurrency ?: "RUB",
            netWorthMinor = netWorth,
            safeToSpendMinor = safeToSpend,
            creditDebtMinor = creditDebt,
            accounts = sortedAccounts,
            balances = balances,
            categories = partA.categories,
            recentTransactions = partA.transactions.sortedByDescending { it.occurredAt }.take(5),
            accountsCount = sortedAccounts.size,
            categoriesCount = partA.categories.size,
            transactionsCount = partA.transactions.size,
            savingsRulesCount = partB.savingsRules.size,
            goalsCount = partB.goals.size,
            debtsCount = partA.debts.size,
            recurringCount = partB.recurringPayments.size
        )
    }
}
