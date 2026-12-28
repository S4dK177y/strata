package app.strata.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.AccountSecurityRepository
import app.strata.core.finance.SafeToSpendCreditMode
import app.strata.core.network.ActiveSessionDto
import app.strata.core.network.ExchangeRatesSettingsDto
import app.strata.core.network.GoTrueEnrollTotpResponseDto
import app.strata.core.network.WrappedSettingsDto
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityUiState(
    val busy: Boolean = false,
    val sessions: List<ActiveSessionDto> = emptyList(),
    val pendingEnroll: GoTrueEnrollTotpResponseDto? = null,
    val error: String? = null,
    val message: String? = null
)

@HiltViewModel
class AccountSecurityViewModel
@Inject
constructor(private val repo: AccountSecurityRepository) : ViewModel() {
    private val _state = MutableStateFlow(SecurityUiState())
    val state: StateFlow<SecurityUiState> = _state.asStateFlow()

    fun clearFeedback() {
        _state.update { it.copy(error = null, message = null) }
    }

    fun loadSessions() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            repo.listActiveSessions()
                .onSuccess { list -> _state.update { it.copy(busy = false, sessions = list) } }
                .onFailure { err -> _state.update { it.copy(busy = false, error = err.message) } }
        }
    }

    fun updateDisplayProfile(displayName: String, baseCurrency: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.updateProfileDetails(displayName = displayName, baseCurrency = baseCurrency)
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onDone(res)
        }
    }

    fun updateCreditMode(mode: SafeToSpendCreditMode, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = repo.updateWrappedSettings { it.copy(safeToSpendCreditMode = mode.wireName) }.map { }
            onDone(res)
        }
    }

    fun updateWrappedSettings(next: WrappedSettingsDto, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res =
                repo.updateWrappedSettings { cur ->
                    cur.copy(
                        coffeePriceMinor = next.coffeePriceMinor,
                        shawarmaPriceMinor = next.shawarmaPriceMinor,
                        subscriptionAvgMinor = next.subscriptionAvgMinor,
                        workHoursPerMonth = next.workHoursPerMonth
                    )
                }.map { }
            onDone(res)
        }
    }

    fun refreshExchangeRates(
        baseCurrency: String,
        currentOverrides: Map<String, Long>,
        onDone: (Result<ExchangeRatesSettingsDto>) -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val fetched = repo.fetchLiveExchangeRates(baseCurrency)
            if (fetched.isFailure) {
                val err = fetched.exceptionOrNull()
                _state.update { it.copy(busy = false, error = err?.message) }
                onDone(Result.failure(err ?: IllegalStateException("Failed to fetch rates")))
                return@launch
            }
            val data = fetched.getOrThrow()
            val next =
                ExchangeRatesSettingsDto(
                    baseCurrency = data.baseCurrency,
                    ratesMicro = data.ratesMicro,
                    manualOverridesMicro = currentOverrides,
                    updatedAt = data.updatedAt,
                    source = data.source
                )
            val saved = repo.saveExchangeRates(next)
            _state.update { it.copy(busy = false, error = saved.exceptionOrNull()?.message) }
            onDone(saved.map { next })
        }
    }

    fun saveExchangeRates(next: ExchangeRatesSettingsDto, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.saveExchangeRates(next)
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onDone(res)
        }
    }

    fun startTotpEnroll() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            repo.enrollTotp()
                .onSuccess { enroll -> _state.update { it.copy(busy = false, pendingEnroll = enroll) } }
                .onFailure { err -> _state.update { it.copy(busy = false, error = err.message) } }
        }
    }

    fun cancelTotpEnroll() {
        _state.update { it.copy(pendingEnroll = null, error = null) }
    }

    fun verifyTotpEnroll(code: String, onDone: (Result<Unit>) -> Unit) {
        val factorId = _state.value.pendingEnroll?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.verifyTotpAndUpgrade(factorId, code)
            _state.update {
                it.copy(
                    busy = false,
                    pendingEnroll = if (res.isSuccess) null else it.pendingEnroll,
                    error = res.exceptionOrNull()?.message
                )
            }
            onDone(res)
        }
    }

    fun unenrollTotp(code: String?, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.unenrollTotp(code)
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onDone(res)
        }
    }

    fun changeEmail(
        newEmail: String,
        mfaEnabled: Boolean,
        password: String?,
        totpCode: String?,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.changeEmail(newEmail, mfaEnabled, password, totpCode)
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onDone(res)
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.changePassword(currentPassword, newPassword)
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onDone(res)
        }
    }

    fun revokeSession(sessionId: String, onDone: (Result<Boolean>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.revokeSession(sessionId)
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            if (res.getOrNull() == false) loadSessions()
            onDone(res)
        }
    }

    fun revokeOtherSessions(onDone: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.revokeOtherSessions()
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            if (res.isSuccess) loadSessions()
            onDone(res)
        }
    }

    fun deleteAccount(password: String, totpCode: String?, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.deleteAccount(password, totpCode)
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onDone(res)
        }
    }

    fun exportJson(onReady: (Result<File>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.exportJsonFile()
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onReady(res)
        }
    }

    fun exportCsv(onReady: (Result<File>) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val res = repo.exportCsvFile()
            _state.update { it.copy(busy = false, error = res.exceptionOrNull()?.message) }
            onReady(res)
        }
    }
}
