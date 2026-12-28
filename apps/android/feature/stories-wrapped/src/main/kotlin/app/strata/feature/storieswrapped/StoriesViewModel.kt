package app.strata.feature.storieswrapped

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.AccountSecurityRepository
import app.strata.core.data.FinanceLocalRepository
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.DebtsEngine
import app.strata.core.finance.FinanceWrappedSettings
import app.strata.core.finance.WrappedEngine
import app.strata.core.finance.YearlyWrappedReport
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.network.StoryFeedItemDto
import app.strata.core.network.StrataApiClient
import app.strata.core.network.WrappedSettingsDto
import app.strata.core.network.getStoriesFeed
import app.strata.core.network.markStoryViewed
import app.strata.core.network.suspendRunCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class StoriesUiState(
    val storiesEnabled: Boolean = false,
    val stories: List<StoryFeedItemDto> = emptyList(),
    val wrappedEligibility: WrappedEligibility = WrappedEligibility(false, false, LocalDate.now().year),
    val availableYears: List<Int> = listOf(LocalDate.now().year),
    val selectedYear: Int = LocalDate.now().year,
    val wrappedReport: YearlyWrappedReport? = null,
    val wrappedSettings: WrappedSettingsDto = WrappedSettingsDto(),
    val baseCurrency: String = "RUB",
    val isLoading: Boolean = false
)

private data class StoriesLedgerBundle(
    val accounts: List<app.strata.core.finance.FinanceAccount>,
    val categories: List<app.strata.core.finance.FinanceCategory>,
    val transactions: List<app.strata.core.finance.FinanceTransaction>,
    val debts: List<app.strata.core.finance.FinanceDebt>
)

@HiltViewModel
class StoriesViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val apiClient: StrataApiClient,
    private val financeRepository: FinanceLocalRepository,
    private val accountSecurityRepository: AccountSecurityRepository,
    private val json: Json
) : ViewModel() {
    private val remoteStories = MutableStateFlow<List<StoryFeedItemDto>>(emptyList())
    private val storiesEnabled = MutableStateFlow(false)
    private val selectedYear = MutableStateFlow(LocalDate.now().year)
    private val isLoading = MutableStateFlow(false)

    private val ledgerBundle =
        combine(
            financeRepository.accounts,
            financeRepository.categories,
            financeRepository.transactions,
            financeRepository.debts
        ) { accs, cats, txs, debts -> StoriesLedgerBundle(accs, cats, txs, debts) }

    val uiState: StateFlow<StoriesUiState> =
        combine(
            remoteStories,
            storiesEnabled,
            selectedYear,
            combine(
                financeRepository.cachedProfile,
                financeRepository.cachedFeatureFlags,
                ledgerBundle,
                isLoading
            ) { profile, flags, ledger, loading -> Pair(Triple(profile, flags, ledger), loading) }
        ) { stories, enabled, year, (bundle, loading) ->
            val (profile, flags, ledger) = bundle
            val isAdmin = profile?.role == "admin"
            val currentYear = LocalDate.now().year
            val eligibility = WrappedFeatureLogic.resolveWrappedEligibility(flags, isAdmin, currentYear)
            val years = WrappedFeatureLogic.extractAvailableYears(ledger.transactions, eligibility.targetYear)
            val effectiveYear = if (year in years) year else eligibility.targetYear

            val dtoSettings =
                profile?.wrappedSettingsJson?.let {
                    runCatching { json.decodeFromString<WrappedSettingsDto>(it) }.getOrNull()
                } ?: WrappedSettingsDto()
            val financeSettings =
                FinanceWrappedSettings(
                    coffeePriceMinor = dtoSettings.coffeePriceMinor ?: 25_000L,
                    shawarmaPriceMinor = dtoSettings.shawarmaPriceMinor ?: 35_000L,
                    subscriptionAvgMinor = dtoSettings.subscriptionAvgMinor ?: 39_900L,
                    workHoursPerMonth = dtoSettings.workHoursPerMonth ?: 160
                )

            val balances = BalancesEngine.computeAllAccountBalances(ledger.accounts, ledger.transactions)
            val debtsLedger =
                DebtsEngine.computeDebtsLedger(ledger.debts, ledger.transactions, LocalDate.now().toString())
            val netWorth =
                BalancesEngine.computeNetWorth(ledger.accounts, balances, debtsLedger.totalBorrowedRemainingMinor)
            val report =
                WrappedEngine.computeYearlyWrapped(
                    year = effectiveYear,
                    accounts = ledger.accounts,
                    categories = ledger.categories,
                    transactions = ledger.transactions,
                    debts = ledger.debts,
                    currentNetWorthMinor = netWorth,
                    settings = financeSettings
                )

            StoriesUiState(
                storiesEnabled = enabled,
                stories = stories,
                wrappedEligibility = eligibility,
                availableYears = years,
                selectedYear = effectiveYear,
                wrappedReport = report,
                wrappedSettings = dtoSettings,
                baseCurrency = profile?.baseCurrency ?: "RUB",
                isLoading = loading
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StoriesUiState()
        )

    fun refreshStories() {
        viewModelScope.launch {
            isLoading.value = true
            suspendRunCatching { apiClient.getStoriesFeed() }
                .onSuccess { feed ->
                    storiesEnabled.value = feed.enabled
                    remoteStories.value = feed.stories
                }
            isLoading.value = false
        }
    }

    fun markStoryViewed(storyId: String) {
        remoteStories.update { list ->
            list.map { if (it.id == storyId) it.copy(isViewed = true) else it }
        }
        viewModelScope.launch {
            suspendRunCatching { apiClient.markStoryViewed(storyId) }
        }
    }

    fun selectWrappedYear(year: Int) {
        selectedYear.value = year
    }

    fun saveWrappedCoefficients(
        coffeeMinor: Long,
        shawarmaMinor: Long,
        subscriptionMinor: Long,
        workHours: Int,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res =
                accountSecurityRepository.updateWrappedSettings { cur ->
                    cur.copy(
                        coffeePriceMinor = coffeeMinor.coerceAtLeast(100L),
                        shawarmaPriceMinor = shawarmaMinor.coerceAtLeast(100L),
                        subscriptionAvgMinor = subscriptionMinor.coerceAtLeast(100L),
                        workHoursPerMonth = workHours.coerceIn(1, 744)
                    )
                }.map { }
            onDone(res)
        }
    }

    fun renderShareCard(
        report: YearlyWrappedReport,
        currency: String,
        accent: AccentPalette,
        locale: AppLocale,
        privacyBlur: Boolean,
        onReady: (File) -> Unit
    ) {
        viewModelScope.launch {
            val file =
                withContext(Dispatchers.Default) {
                    WrappedShareCardRenderer.renderToPng(context, report, currency, accent, locale, privacyBlur)
                }
            onReady(file)
        }
    }
}
