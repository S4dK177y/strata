package app.strata.finance

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.AppUpdateRepository
import app.strata.core.data.AuthGateState
import app.strata.core.data.AuthRepository
import app.strata.core.data.BackgroundSyncPolicy
import app.strata.core.data.DeltaSyncEngine
import app.strata.core.data.DeltaSyncWorker
import app.strata.core.data.DownloadUpdateEvent
import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.SmartReminderSettings
import app.strata.core.data.SmartRemindersWorker
import app.strata.core.data.SyncRunState
import app.strata.core.data.UpdateCheckOutcome
import app.strata.core.data.UpdateCheckWorker
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.data.UserPreferences
import app.strata.core.finance.AccountSelection
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.CategoryBreakdownItem
import app.strata.core.finance.ComparisonMode
import app.strata.core.finance.CreditCardSummary
import app.strata.core.finance.CurrencyConversionOptions
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.DebtsEngine
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceRecurringPaymentMark
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.MonthlySeriesPoint
import app.strata.core.finance.PeriodComparisonEngine
import app.strata.core.finance.PeriodComparisonResult
import app.strata.core.finance.PeriodSummary
import app.strata.core.finance.PromoRadarInfo
import app.strata.core.finance.RecurringEngine
import app.strata.core.finance.SafeToSpendCreditMode
import app.strata.core.finance.SavingsEngine
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.AppReleaseInfo
import app.strata.core.model.DashboardLayoutOrder
import app.strata.core.model.DashboardSectionId
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import app.strata.core.network.WrappedSettingsDto
import app.strata.core.security.AppLockManager
import app.strata.core.security.AppLockSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

enum class OverviewPeriodMode { MONTH, YEAR }

data class OverviewPeriodState(
    val mode: OverviewPeriodMode = OverviewPeriodMode.MONTH,
    val year: Int = LocalDate.now().year,
    val month: Int = LocalDate.now().monthValue,
    val comparisonMode: ComparisonMode = ComparisonMode.MOM
)

data class OverviewSnapshot(
    val userId: String = "",
    val role: String = "user",
    val aal: String = "aal1",
    val mfaEnabled: Boolean = false,
    val tourCompletedAt: String? = null,
    val wrappedSettings: WrappedSettingsDto = WrappedSettingsDto(),
    val displayName: String = "",
    val email: String? = null,
    val baseCurrency: String = "RUB",
    val netWorthMinor: Long = 0L,
    val safeToSpendMinor: Long = 0L,
    val creditDebtMinor: Long = 0L,
    val creditSummary: CreditCardSummary? = null,
    val savingsRadarByAccount: Map<String, PromoRadarInfo> = emptyMap(),
    val accounts: List<FinanceAccount> = emptyList(),
    val balances: Map<String, Long> = emptyMap(),
    val convertedBalances: Map<String, Long> = emptyMap(),
    val exchangeRates: ExchangeRatesConfig? = null,
    val missingRateCurrencies: List<String> = emptyList(),
    val categories: List<FinanceCategory> = emptyList(),
    val categoryIcons: Map<String, String?> = emptyMap(),
    val periodState: OverviewPeriodState = OverviewPeriodState(),
    val periodSummary: PeriodSummary = PeriodSummary(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0.0, 0),
    val periodComparison: PeriodComparisonResult? = null,
    val monthlySeries: List<MonthlySeriesPoint> = emptyList(),
    val categoryBreakdown: List<CategoryBreakdownItem> = emptyList(),
    val recentTransactions: List<FinanceTransaction> = emptyList(),
    val accountsCount: Int = 0,
    val categoriesCount: Int = 0,
    val transactionsCount: Int = 0,
    val savingsRulesCount: Int = 0,
    val goalsCount: Int = 0,
    val debtsCount: Int = 0,
    val recurringCount: Int = 0,
    val dashboardLayout: List<DashboardSectionId> = DashboardLayoutOrder.DEFAULT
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
    val goals: List<FinanceGoal>,
    val categoryIcons: Map<String, String?>
)

@HiltViewModel
class MainViewModel
@Inject
constructor(
    @param:ApplicationContext private val appContext: Context,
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

    private val _overviewPeriod = MutableStateFlow(OverviewPeriodState())
    val overviewPeriod: StateFlow<OverviewPeriodState> = _overviewPeriod.asStateFlow()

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
            financeRepository.goals,
            financeRepository.categoryIcons
        ) { recs, marks, rules, goals, icons -> LedgerPartB(recs, marks, rules, goals, icons) }

    val overviewSnapshot: StateFlow<OverviewSnapshot> =
        combine(gateState, ledgerPartA, ledgerPartB, overviewPeriod) { gate, partA, partB, period ->
            buildOverviewSnapshot(gate, partA, partB, period, json)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = OverviewSnapshot()
        )

    fun updateOverviewPeriod(
        mode: OverviewPeriodMode? = null,
        shiftDelta: Int = 0,
        comparisonMode: ComparisonMode? = null
    ) {
        _overviewPeriod.update { current ->
            val nextMode = mode ?: current.mode
            val nextComp = comparisonMode ?: current.comparisonMode
            val shifted =
                if (shiftDelta == 0) {
                    current.copy(mode = nextMode, comparisonMode = nextComp)
                } else {
                    when (nextMode) {
                        OverviewPeriodMode.YEAR ->
                            current.copy(mode = nextMode, year = current.year + shiftDelta, comparisonMode = nextComp)
                        OverviewPeriodMode.MONTH -> {
                            val ym = YearMonth.of(current.year, current.month).plusMonths(shiftDelta.toLong())
                            current.copy(
                                mode = nextMode,
                                year = ym.year,
                                month = ym.monthValue,
                                comparisonMode = nextComp
                            )
                        }
                    }
                }
            shifted
        }
    }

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

    fun updateDashboardLayout(order: List<DashboardSectionId>, onResult: ((Result<Unit>) -> Unit)? = null) {
        viewModelScope.launch {
            val result = authRepository.updateDashboardLayout(order)
            onResult?.invoke(result)
        }
    }

    fun completeSpotlightTour() {
        viewModelScope.launch {
            authRepository.markTourCompleted()
        }
    }

    fun setCustomServerUrl(url: String) {
        viewModelScope.launch { preferencesStore.setCustomServerUrl(url) }
    }

    fun updateBackgroundSync(enabled: Boolean? = null, wifiOnly: Boolean? = null, intervalHours: Int? = null) {
        viewModelScope.launch {
            enabled?.let { preferencesStore.setBackgroundSyncEnabled(it) }
            wifiOnly?.let { preferencesStore.setBackgroundSyncWifiOnly(it) }
            intervalHours?.let {
                preferencesStore.setBackgroundSyncIntervalHours(BackgroundSyncPolicy.normalizeIntervalHours(it))
            }
            val prefs = preferencesStore.snapshot()
            if (wifiOnly != null) {
                UpdateCheckWorker.schedulePeriodic(appContext, wifiOnly = prefs.backgroundSyncWifiOnly)
            }
            DeltaSyncWorker.schedulePeriodic(
                context = appContext,
                enabled = prefs.backgroundSyncEnabled && gateState.value is AuthGateState.Authenticated,
                wifiOnly = prefs.backgroundSyncWifiOnly,
                intervalHours = prefs.backgroundSyncIntervalHours
            )
        }
    }

    fun updateSmartReminders(
        transform: (SmartReminderSettings) -> SmartReminderSettings,
        runImmediateCheck: Boolean = false
    ) {
        viewModelScope.launch {
            preferencesStore.updateSmartReminders(transform)
            val prefs = preferencesStore.snapshot()
            val authed = gateState.value is AuthGateState.Authenticated
            SmartRemindersWorker.schedulePeriodic(
                context = appContext,
                enabled = authed && prefs.smartReminders.enabled
            )
            if (runImmediateCheck && authed && prefs.smartReminders.enabled) {
                SmartRemindersWorker.enqueueImmediateCheck(appContext, ignoreQuietHours = true)
            }
        }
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

    fun updateAppLockOptions(biometricEnabled: Boolean? = null, timeoutSeconds: Int? = null) {
        viewModelScope.launch {
            biometricEnabled?.let { appLockManager.setBiometricEnabled(it) }
            timeoutSeconds?.let { appLockManager.setTimeoutSeconds(it) }
        }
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
}

private fun buildOverviewSnapshot(
    gate: AuthGateState,
    partA: LedgerPartA,
    partB: LedgerPartB,
    period: OverviewPeriodState,
    json: Json
): OverviewSnapshot {
    val profile = (gate as? AuthGateState.Authenticated)?.profile
    val wrapped =
        profile?.wrappedSettingsJson?.let {
            runCatching { json.decodeFromString<WrappedSettingsDto>(it) }.getOrNull()
        }
    val creditMode = SafeToSpendCreditMode.fromWireName(wrapped?.safeToSpendCreditMode)
    val sortedAccounts = AccountSelection.sortAccountsForSelector(partA.accounts)
    val balances = BalancesEngine.computeAllAccountBalances(sortedAccounts, partA.transactions)
    val baseCurrency = profile?.baseCurrency ?: "RUB"
    val exchangeRates =
        wrapped?.exchangeRates?.let { r ->
            ExchangeRatesConfig(
                baseCurrency = r.baseCurrency,
                ratesMicro = r.ratesMicro,
                manualOverridesMicro = r.manualOverridesMicro,
                updatedAt = r.updatedAt,
                source = r.source
            )
        }
    val convAccounts =
        CurrencyConverter.convertAccountBalancesToBase(
            accounts = sortedAccounts,
            nativeBalances = balances,
            baseCurrency = baseCurrency,
            config = exchangeRates
        )
    val convTxs =
        CurrencyConverter.convertTransactionsToBase(
            transactions = partA.transactions,
            accounts = sortedAccounts,
            baseCurrency = baseCurrency,
            config = exchangeRates
        )
    val missingCurrencies = (convAccounts.missingCurrencies + convTxs.missingCurrencies).distinct().sorted()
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
            accounts = convAccounts.convertedAccounts,
            balances = convAccounts.convertedBalances,
            totalBorrowedRemainingMinor = debtsLedger.totalBorrowedRemainingMinor
        )
    val safeToSpend =
        BalancesEngine.computeSafeToSpend(
            accounts = convAccounts.convertedAccounts,
            balances = convAccounts.convertedBalances,
            unpaidActiveRecurringMinor = recurringSummary.unpaidActiveRecurringMinor,
            creditMode = creditMode
        )
    val creditDebt =
        BalancesEngine.computeCreditCardDebt(convAccounts.convertedAccounts, convAccounts.convertedBalances)
    val creditSummary =
        BalancesEngine.computeCreditCardSummary(
            convAccounts.convertedAccounts,
            convAccounts.convertedBalances,
            todayIso
        )
    val promoWarningDays = wrapped?.promoWarningDays ?: 14
    val savingsRadarByAccount =
        partB.savingsRules
            .filter { it.deletedAt == null }
            .associate { it.accountId to SavingsEngine.getPromoRadarStatus(it, todayIso, promoWarningDays) }
    val monthOrNull = if (period.mode == OverviewPeriodMode.YEAR) null else period.month
    val periodSummary = BalancesEngine.computePeriodSummary(convTxs.convertedTransactions, period.year, monthOrNull)
    val periodComparison =
        PeriodComparisonEngine.computePeriodComparison(
            categories = partA.categories,
            transactions = convTxs.convertedTransactions,
            year = period.year,
            month = monthOrNull,
            mode = period.comparisonMode
        )
    val monthlySeries =
        BalancesEngine.computeMonthlySeries(
            accounts = sortedAccounts,
            transactions = partA.transactions,
            debts = partA.debts,
            year = period.year,
            currencyOptions = CurrencyConversionOptions(baseCurrency = baseCurrency, exchangeRates = exchangeRates)
        )
    val categoryBreakdown =
        BalancesEngine.computeCategoryBreakdown(
            partA.categories,
            convTxs.convertedTransactions,
            period.year,
            monthOrNull
        )
            .filter { it.netSpentMinor > 0L || it.periodLimitMinor != null }
            .sortedByDescending { it.netSpentMinor }

    return OverviewSnapshot(
        userId = profile?.id.orEmpty(),
        role = profile?.role ?: "user",
        aal = profile?.aal ?: "aal1",
        mfaEnabled = profile?.mfaEnabled ?: false,
        tourCompletedAt = profile?.tourCompletedAt,
        wrappedSettings = wrapped ?: WrappedSettingsDto(),
        displayName = profile?.displayName.orEmpty(),
        email = profile?.email,
        baseCurrency = baseCurrency,
        netWorthMinor = netWorth,
        safeToSpendMinor = safeToSpend,
        creditDebtMinor = creditDebt,
        creditSummary = creditSummary,
        savingsRadarByAccount = savingsRadarByAccount,
        accounts = sortedAccounts,
        balances = balances,
        convertedBalances = convAccounts.convertedBalances,
        exchangeRates = exchangeRates,
        missingRateCurrencies = missingCurrencies,
        categories = partA.categories,
        categoryIcons = partB.categoryIcons,
        periodState = period,
        periodSummary = periodSummary,
        periodComparison = periodComparison,
        monthlySeries = monthlySeries,
        categoryBreakdown = categoryBreakdown,
        recentTransactions = partA.transactions.sortedByDescending { it.occurredAt }.take(5),
        accountsCount = sortedAccounts.size,
        categoriesCount = partA.categories.size,
        transactionsCount = partA.transactions.size,
        savingsRulesCount = partB.savingsRules.size,
        goalsCount = partB.goals.size,
        debtsCount = partA.debts.size,
        recurringCount = partB.recurringPayments.size,
        dashboardLayout = DashboardLayoutOrder.decodeJson(profile?.dashboardLayoutJson, json)
    )
}
