package app.strata.feature.capital

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.AccountDraftInput
import app.strata.core.data.AuthRepository
import app.strata.core.data.CapitalRepository
import app.strata.core.data.CategoryDraftInput
import app.strata.core.data.DeltaSyncEngine
import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.SavingsRuleDraftInput
import app.strata.core.data.toExchangeRatesConfig
import app.strata.core.data.toFinance
import app.strata.core.data.toWrappedSettings
import app.strata.core.database.AccountEntity
import app.strata.core.database.CachedProfileEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.CategoryBreakdownItem
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.ExchangeRatesConfig
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.PromoRadarInfo
import app.strata.core.finance.SavingsEngine
import app.strata.core.finance.SavingsPortfolioSummary
import app.strata.core.network.SavingsAccrualRunResponseDto
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CapitalTab { ACCOUNTS, CATEGORIES, YIELD }

data class CapitalUiState(
    val userId: String = "",
    val baseCurrency: String = "RUB",
    val selectedTab: CapitalTab = CapitalTab.ACCOUNTS,
    val categoryKind: String = "expense",
    val showArchivedAccounts: Boolean = false,
    val reorderMode: Boolean = false,
    val promoWarningDays: Int = 14,
    val asOfDate: String = LocalDate.now().toString(),
    val accountEntities: List<AccountEntity> = emptyList(),
    val accounts: List<FinanceAccount> = emptyList(),
    val accountBalances: Map<String, Long> = emptyMap(),
    val accountCurrencies: Map<String, String> = emptyMap(),
    val exchangeRates: ExchangeRatesConfig? = null,
    val missingRateCurrencies: List<String> = emptyList(),
    val portfolioSummary: CapitalPortfolioSummary =
        CapitalPortfolioSummary(0L, 0L, 0L, 0L, 0L, 0, 0, 0, false, 0),
    val categoryEntities: List<CategoryEntity> = emptyList(),
    val categories: List<FinanceCategory> = emptyList(),
    val categoryBreakdownById: Map<String, CategoryBreakdownItem> = emptyMap(),
    val monthlyBudgetSpentMinor: Long = 0L,
    val monthlyBudgetLimitMinor: Long = 0L,
    val savingsRules: List<FinanceSavingsRule> = emptyList(),
    val savingsSummary: SavingsPortfolioSummary =
        SavingsPortfolioSummary(emptyList(), 0L, 0.0, 0L, 0L, 0, 0, 0, 0),
    val radarByAccountId: Map<String, PromoRadarInfo> = emptyMap(),
    val defaultInterestCategoryId: String? = null,
    val accrualBusyRuleId: String? = null,
    val accrualAllBusy: Boolean = false
)

private data class CapitalUiToggles(
    val selectedTab: CapitalTab = CapitalTab.ACCOUNTS,
    val categoryKind: String = "expense",
    val showArchivedAccounts: Boolean = false,
    val reorderMode: Boolean = false,
    val accrualBusyRuleId: String? = null,
    val accrualAllBusy: Boolean = false
)

private data class CapitalRawData(
    val profile: CachedProfileEntity?,
    val accountEntities: List<AccountEntity>,
    val categoryEntities: List<CategoryEntity>,
    val savingsRules: List<FinanceSavingsRule>,
    val transactions: List<FinanceTransaction>
)

@HiltViewModel
class CapitalViewModel
@Inject
constructor(
    private val financeRepository: FinanceLocalRepository,
    private val capitalPlansRepository: CapitalRepository,
    private val authRepository: AuthRepository,
    private val syncEngine: DeltaSyncEngine
) : ViewModel() {
    private val toggles = MutableStateFlow(CapitalUiToggles())

    private val rawData =
        combine(
            financeRepository.cachedProfile,
            financeRepository.accountEntities,
            financeRepository.categoryEntities,
            financeRepository.savingsRules,
            financeRepository.transactions
        ) { profile, accs, cats, rules, txs ->
            CapitalRawData(profile, accs, cats, rules, txs)
        }

    val uiState: StateFlow<CapitalUiState> =
        combine(rawData, toggles) { data, t ->
            buildState(data, t)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CapitalUiState()
        )

    fun selectTab(tab: CapitalTab) {
        toggles.value = toggles.value.copy(selectedTab = tab)
    }

    fun selectCategoryKind(kind: String) {
        toggles.value = toggles.value.copy(categoryKind = kind)
    }

    fun toggleShowArchived() {
        toggles.value = toggles.value.copy(showArchivedAccounts = !toggles.value.showArchivedAccounts)
    }

    fun setReorderMode(enabled: Boolean) {
        toggles.value = toggles.value.copy(reorderMode = enabled)
    }

    fun saveAccount(accountId: String?, input: AccountDraftInput, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            capitalPlansRepository.saveAccountOffline(userId, accountId, input)
            onDone()
        }
    }

    fun setDefaultAccount(accountId: String, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            if (capitalPlansRepository.setDefaultAccountOffline(userId, accountId)) {
                onDone()
            }
        }
    }

    fun toggleArchiveAccount(accountId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.toggleArchiveAccountOffline(accountId)) {
                onDone()
            }
        }
    }

    fun moveAccountOrder(orderedIds: List<String>, onDone: () -> Unit) {
        viewModelScope.launch {
            capitalPlansRepository.reorderAccountsOffline(orderedIds)
            onDone()
        }
    }

    fun deleteAccount(accountId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.softDeleteAccountOffline(accountId)) {
                onDone()
            }
        }
    }

    fun saveCategory(categoryId: String?, input: CategoryDraftInput, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            capitalPlansRepository.saveCategoryOffline(userId, categoryId, input)
            onDone()
        }
    }

    fun updateCategoryIcon(categoryId: String, iconKey: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.updateCategoryIconOffline(categoryId, iconKey)) {
                onDone()
            }
        }
    }

    fun deleteCategory(categoryId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.softDeleteCategoryOffline(categoryId)) {
                onDone()
            }
        }
    }

    fun saveSavingsRule(ruleId: String?, input: SavingsRuleDraftInput, onDone: () -> Unit) {
        val userId = uiState.value.userId.ifBlank { return }
        viewModelScope.launch {
            capitalPlansRepository.saveSavingsRuleOffline(userId, ruleId, input)
            onDone()
        }
    }

    fun deleteSavingsRule(ruleId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            if (capitalPlansRepository.softDeleteSavingsRuleOffline(ruleId)) {
                onDone()
            }
        }
    }

    fun updatePromoWarningDays(days: Int, onDone: () -> Unit) {
        viewModelScope.launch {
            authRepository.updatePromoWarningDays(days)
            onDone()
        }
    }

    fun runSavingsAccrual(ruleId: String? = null, onResult: (Result<SavingsAccrualRunResponseDto>) -> Unit) {
        if (toggles.value.accrualAllBusy || toggles.value.accrualBusyRuleId != null) return
        toggles.value =
            if (ruleId == null) {
                toggles.value.copy(accrualAllBusy = true)
            } else {
                toggles.value.copy(accrualBusyRuleId = ruleId)
            }
        viewModelScope.launch {
            val result = syncEngine.runSavingsAccrualNow(ruleId)
            toggles.value = toggles.value.copy(accrualAllBusy = false, accrualBusyRuleId = null)
            onResult(result)
        }
    }

    private fun buildState(data: CapitalRawData, t: CapitalUiToggles): CapitalUiState {
        val today = LocalDate.now()
        val asOfDate = today.toString()
        val promoWarningDays = data.profile?.toWrappedSettings()?.promoWarningDays ?: 14
        val baseCurrency = data.profile?.baseCurrency ?: "RUB"
        val exchangeRates = data.profile?.toExchangeRatesConfig()
        val accounts = data.accountEntities.map { it.toFinance() }
        val categories = data.categoryEntities.map { it.toFinance() }
        val balances = BalancesEngine.computeAllAccountBalances(accounts, data.transactions)
        val convAccounts =
            CurrencyConverter.convertAccountBalancesToBase(
                accounts = accounts,
                nativeBalances = balances,
                baseCurrency = baseCurrency,
                config = exchangeRates
            )
        val convTxs =
            CurrencyConverter.convertTransactionsToBase(
                transactions = data.transactions,
                accounts = accounts,
                baseCurrency = baseCurrency,
                config = exchangeRates
            )
        val portfolio =
            CapitalLogic.computePortfolioSummary(convAccounts.convertedAccounts, convAccounts.convertedBalances)

        val breakdown =
            BalancesEngine.computeCategoryBreakdown(
                categories = categories,
                transactions = convTxs.convertedTransactions,
                year = today.year,
                month = today.monthValue
            )
        val breakdownById = breakdown.associateBy { it.categoryId }
        val budgetLimitMinor = breakdown.mapNotNull { it.monthlyLimitMinor }.sum()
        val budgetSpentMinor = breakdown.filter { it.monthlyLimitMinor != null }.sumOf { it.netSpentMinor }

        val savingsSummary =
            SavingsEngine.computeSavingsPortfolioSummary(
                accounts = convAccounts.convertedAccounts,
                rules = data.savingsRules,
                balances = convAccounts.convertedBalances,
                asOfDate = asOfDate,
                warningThresholdDays = promoWarningDays
            )
        val radarByAccount =
            data.savingsRules
                .filter { it.deletedAt == null }
                .associate { it.accountId to SavingsEngine.getPromoRadarStatus(it, asOfDate, promoWarningDays) }

        return CapitalUiState(
            userId = data.profile?.id.orEmpty(),
            baseCurrency = baseCurrency,
            selectedTab = t.selectedTab,
            categoryKind = t.categoryKind,
            showArchivedAccounts = t.showArchivedAccounts,
            reorderMode = t.reorderMode,
            promoWarningDays = promoWarningDays,
            asOfDate = asOfDate,
            accountEntities = data.accountEntities,
            accounts = accounts,
            accountBalances = balances,
            accountCurrencies = data.accountEntities.associate { it.id to it.currency },
            exchangeRates = exchangeRates,
            missingRateCurrencies = convAccounts.missingCurrencies,
            portfolioSummary = portfolio,
            categoryEntities = data.categoryEntities,
            categories = categories,
            categoryBreakdownById = breakdownById,
            monthlyBudgetSpentMinor = budgetSpentMinor,
            monthlyBudgetLimitMinor = budgetLimitMinor,
            savingsRules = data.savingsRules,
            savingsSummary = savingsSummary,
            radarByAccountId = radarByAccount,
            defaultInterestCategoryId = CapitalLogic.resolveDefaultInterestCategoryId(categories),
            accrualBusyRuleId = t.accrualBusyRuleId,
            accrualAllBusy = t.accrualAllBusy
        )
    }
}
