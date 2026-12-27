package app.strata.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.AuthRepository
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.data.UserPreferences
import app.strata.core.designsystem.AuthVisualState
import app.strata.core.designsystem.OtpCodeStatus
import app.strata.core.finance.AmountCalculator
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.ThemeMode
import app.strata.core.network.OnboardingAccountInputDto
import app.strata.core.network.OnboardingCategoryInputDto
import app.strata.core.network.OnboardingCompleteRequestDto
import app.strata.core.security.AppLockManager
import app.strata.core.security.AppLockSettings
import app.strata.core.security.PinVerifyResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode { SIGN_IN, SIGN_UP, RESET }

data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val visualState: AuthVisualState = AuthVisualState.IDLE,
    val errorText: String? = null,
    val infoText: String? = null,
    val infoIsConfirmation: Boolean = false,
    val infoIsReset: Boolean = false,
    val flashTrigger: Int = 0
)

@HiltViewModel
class AuthViewModel
@Inject
constructor(
    private val authRepository: AuthRepository,
    private val preferencesStore: UpdatePreferencesStore
) : ViewModel() {
    val preferences: StateFlow<UserPreferences> =
        preferencesStore.preferences.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setMode(mode: AuthMode) {
        _uiState.update {
            it.copy(
                mode = mode,
                errorText = null,
                infoText = null,
                infoIsConfirmation = false,
                infoIsReset = false
            )
        }
    }

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, errorText = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorText = null) }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update { it.copy(confirmPassword = value, errorText = null) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesStore.setThemeMode(mode) }
    }

    fun setCustomServerUrl(url: String) {
        viewModelScope.launch { preferencesStore.setCustomServerUrl(url) }
    }

    fun submit(invalidEmailMsg: String, shortPasswordMsg: String, mismatchMsg: String) {
        val current = _uiState.value
        if (current.visualState != AuthVisualState.IDLE) return

        val email = current.email.trim()
        if (email.isEmpty() || !email.contains("@") || !email.contains(".")) {
            _uiState.update { it.copy(errorText = invalidEmailMsg) }
            return
        }

        if (current.mode != AuthMode.RESET && current.password.length < MIN_PASSWORD_LENGTH) {
            _uiState.update { it.copy(errorText = shortPasswordMsg) }
            return
        }

        if (current.mode == AuthMode.SIGN_UP && current.password != current.confirmPassword) {
            _uiState.update { it.copy(errorText = mismatchMsg) }
            return
        }

        _uiState.update {
            it.copy(
                visualState = AuthVisualState.SUBMITTING,
                errorText = null,
                infoText = null,
                infoIsConfirmation = false,
                infoIsReset = false
            )
        }

        viewModelScope.launch {
            when (current.mode) {
                AuthMode.SIGN_IN -> {
                    authRepository.signIn(email, current.password).fold(
                        onSuccess = {
                            val needsMfa = authRepository.gateState.value is app.strata.core.data.AuthGateState.NeedsMfa
                            if (needsMfa) {
                                _uiState.update { it.copy(visualState = AuthVisualState.IDLE) }
                            } else {
                                _uiState.update {
                                    it.copy(
                                        visualState = AuthVisualState.ENTERING,
                                        flashTrigger = it.flashTrigger + 1
                                    )
                                }
                                delay(240L)
                                _uiState.update { it.copy(visualState = AuthVisualState.IDLE) }
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    visualState = AuthVisualState.IDLE,
                                    errorText = err.message ?: "Sign in failed"
                                )
                            }
                        }
                    )
                }

                AuthMode.SIGN_UP -> {
                    authRepository.signUp(email, current.password).fold(
                        onSuccess = { confirmationRequired ->
                            val nextVisual =
                                if (confirmationRequired) AuthVisualState.IDLE else AuthVisualState.ENTERING
                            _uiState.update {
                                it.copy(
                                    visualState = nextVisual,
                                    infoIsConfirmation = confirmationRequired,
                                    flashTrigger = if (confirmationRequired) it.flashTrigger else it.flashTrigger + 1
                                )
                            }
                            if (!confirmationRequired) {
                                delay(240L)
                                _uiState.update { it.copy(visualState = AuthVisualState.IDLE) }
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    visualState = AuthVisualState.IDLE,
                                    errorText = err.message ?: "Sign up failed"
                                )
                            }
                        }
                    )
                }

                AuthMode.RESET -> {
                    authRepository.sendPasswordReset(email).fold(
                        onSuccess = {
                            _uiState.update {
                                it.copy(
                                    visualState = AuthVisualState.IDLE,
                                    infoIsReset = true
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    visualState = AuthVisualState.IDLE,
                                    errorText = err.message ?: "Reset failed"
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}

data class MfaUiState(
    val code: String = "",
    val status: OtpCodeStatus = OtpCodeStatus.IDLE,
    val errorText: String? = null,
    val flashTrigger: Int = 0
)

@HiltViewModel
class MfaViewModel
@Inject
constructor(private val authRepository: AuthRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(MfaUiState())
    val uiState: StateFlow<MfaUiState> = _uiState.asStateFlow()

    fun onCodeChange(value: String) {
        if (_uiState.value.status == OtpCodeStatus.VERIFYING || _uiState.value.status == OtpCodeStatus.SUCCESS) return
        _uiState.update { it.copy(code = value, status = OtpCodeStatus.IDLE, errorText = null) }
    }

    fun verify(code: String, fallbackError: String) {
        if (code.length != 6 || _uiState.value.status == OtpCodeStatus.VERIFYING) return
        _uiState.update { it.copy(status = OtpCodeStatus.VERIFYING, errorText = null) }
        viewModelScope.launch {
            authRepository.verifyMfaTotp(code).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            status = OtpCodeStatus.SUCCESS,
                            flashTrigger = it.flashTrigger + 1
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            status = OtpCodeStatus.ERROR,
                            errorText = err.message?.takeIf { msg -> msg.isNotBlank() } ?: fallbackError
                        )
                    }
                    delay(420L)
                    _uiState.update {
                        if (it.status == OtpCodeStatus.ERROR) {
                            it.copy(code = "", status = OtpCodeStatus.IDLE)
                        } else {
                            it
                        }
                    }
                }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.signOut() }
    }
}

data class InviteUiState(val code: String = "", val isSubmitting: Boolean = false, val errorText: String? = null)

@HiltViewModel
class InviteViewModel
@Inject
constructor(private val authRepository: AuthRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(InviteUiState())
    val uiState: StateFlow<InviteUiState> = _uiState.asStateFlow()

    fun onCodeChange(value: String) {
        _uiState.update { it.copy(code = value.uppercase(), errorText = null) }
    }

    fun redeem(emptyError: String) {
        val code = _uiState.value.code.trim()
        if (code.isEmpty()) {
            _uiState.update { it.copy(errorText = emptyError) }
            return
        }
        _uiState.update { it.copy(isSubmitting = true, errorText = null) }
        viewModelScope.launch {
            authRepository.redeemInvite(code).fold(
                onSuccess = { _uiState.update { it.copy(isSubmitting = false) } },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isSubmitting = false, errorText = err.message ?: "Invalid invite code")
                    }
                }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.signOut() }
    }
}

data class OnboardingUiState(
    val step: Int = 1,
    val displayName: String = "",
    val baseCurrency: String = "RUB",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.EMERALD,
    val locale: AppLocale = AppLocale.RU,
    val privacyBlurDefault: Boolean = false,
    val accounts: List<StarterAccountTemplate> = StarterTemplates.defaultAccounts(),
    val categories: List<StarterCategoryTemplate> = StarterTemplates.defaultCategories(),
    val isSubmitting: Boolean = false,
    val errorText: String? = null
)

@HiltViewModel
class OnboardingViewModel
@Inject
constructor(
    private val authRepository: AuthRepository,
    private val preferencesStore: UpdatePreferencesStore
) : ViewModel() {
    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun seedDefaults(
        displayName: String,
        locale: AppLocale,
        theme: ThemeMode,
        accent: AccentPalette,
        currency: String,
        privacyBlur: Boolean
    ) {
        _uiState.update {
            if (it.displayName.isEmpty() && it.step == 1) {
                it.copy(
                    displayName = displayName,
                    locale = locale,
                    themeMode = theme,
                    accentPalette = accent,
                    baseCurrency = currency.ifBlank { "RUB" },
                    privacyBlurDefault = privacyBlur
                )
            } else {
                it
            }
        }
    }

    fun setStep(step: Int) {
        _uiState.update { it.copy(step = step.coerceIn(1, 3), errorText = null) }
    }

    fun onDisplayNameChange(value: String) {
        _uiState.update { it.copy(displayName = value) }
    }

    fun onCurrencyChange(code: String) {
        _uiState.update { it.copy(baseCurrency = code) }
    }

    fun onThemeChange(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch { preferencesStore.setThemeMode(mode) }
    }

    fun onAccentChange(accent: AccentPalette) {
        _uiState.update { it.copy(accentPalette = accent) }
        viewModelScope.launch { preferencesStore.setAccentPalette(accent) }
    }

    fun onLocaleChange(locale: AppLocale) {
        _uiState.update { it.copy(locale = locale) }
    }

    fun onPrivacyBlurChange(enabled: Boolean) {
        _uiState.update { it.copy(privacyBlurDefault = enabled) }
        viewModelScope.launch { preferencesStore.setPrivacyBlur(enabled) }
    }

    fun toggleAccount(key: String) {
        _uiState.update { state ->
            state.copy(
                accounts = state.accounts.map { if (it.key == key) it.copy(selected = !it.selected) else it }
            )
        }
    }

    fun updateAccountBalance(key: String, text: String) {
        _uiState.update { state ->
            state.copy(
                accounts = state.accounts.map { if (it.key == key) it.copy(initialBalanceText = text) else it }
            )
        }
    }

    fun updateAccountCreditLimit(key: String, text: String) {
        _uiState.update { state ->
            state.copy(
                accounts = state.accounts.map { if (it.key == key) it.copy(creditLimitText = text) else it }
            )
        }
    }

    fun toggleCategory(key: String) {
        _uiState.update { state ->
            state.copy(
                categories = state.categories.map { if (it.key == key) it.copy(selected = !it.selected) else it }
            )
        }
    }

    fun complete(invalidExprMsg: String) {
        val state = _uiState.value
        if (state.isSubmitting) return

        val selectedAccounts = state.accounts.filter { it.selected }
        val accountInputs = mutableListOf<OnboardingAccountInputDto>()
        for (acc in selectedAccounts) {
            val initMinor =
                if (acc.initialBalanceText.isBlank()) {
                    0L
                } else {
                    AmountCalculator.evaluateSignedAmountExpression(acc.initialBalanceText)
                        ?: run {
                            _uiState.update { it.copy(step = 2, errorText = invalidExprMsg) }
                            return
                        }
                }
            val limitMinor =
                if (acc.type != "credit" || acc.creditLimitText.isBlank()) {
                    0L
                } else {
                    AmountCalculator.evaluateSignedAmountExpression(acc.creditLimitText)?.coerceAtLeast(0L)
                        ?: run {
                            _uiState.update { it.copy(step = 2, errorText = invalidExprMsg) }
                            return
                        }
                }
            accountInputs.add(
                OnboardingAccountInputDto(
                    name = StarterTemplates.localize(acc.nameRu, acc.nameEn, state.locale),
                    type = acc.type,
                    currency = state.baseCurrency,
                    initialBalanceMinor = initMinor,
                    creditLimitMinor = limitMinor
                )
            )
        }

        val catInputs =
            state.categories.filter { it.selected }.map { cat ->
                OnboardingCategoryInputDto(
                    name = StarterTemplates.localize(cat.nameRu, cat.nameEn, state.locale),
                    kind = cat.kind,
                    isPassive = cat.isPassive,
                    icon = cat.icon
                )
            }

        _uiState.update { it.copy(isSubmitting = true, errorText = null) }
        viewModelScope.launch {
            val req =
                OnboardingCompleteRequestDto(
                    displayName = state.displayName.trim().ifBlank { null },
                    locale = state.locale.wireName,
                    baseCurrency = state.baseCurrency,
                    theme = state.themeMode.wireName,
                    accent = state.accentPalette.wireName,
                    privacyBlurDefault = state.privacyBlurDefault,
                    accounts = accountInputs,
                    categories = catInputs
                )
            authRepository.completeOnboarding(req).fold(
                onSuccess = { _uiState.update { it.copy(isSubmitting = false) } },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isSubmitting = false, errorText = err.message ?: "Failed to save onboarding")
                    }
                }
            )
        }
    }
}

data class AppLockUiState(
    val enteredPin: String = "",
    val errorKind: String? = null,
    val remainingAttempts: Int = 5,
    val lockoutRemainingSec: Int = 0
)

@HiltViewModel
class AppLockViewModel
@Inject
constructor(
    private val appLockManager: AppLockManager,
    private val authRepository: AuthRepository
) : ViewModel() {
    val settings: StateFlow<AppLockSettings> =
        appLockManager.settingsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppLockSettings()
        )

    private val _uiState = MutableStateFlow(AppLockUiState())
    val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

    fun onDigit(digit: String) {
        val current = _uiState.value
        if (current.lockoutRemainingSec > 0 || current.enteredPin.length >= 4) return
        val nextPin = current.enteredPin + digit
        _uiState.update { it.copy(enteredPin = nextPin, errorKind = null) }
        if (nextPin.length == 4) {
            verifyPin(nextPin)
        }
    }

    fun onBackspace() {
        _uiState.update {
            if (it.enteredPin.isNotEmpty()) {
                it.copy(enteredPin = it.enteredPin.dropLast(1), errorKind = null)
            } else {
                it
            }
        }
    }

    private fun verifyPin(pin: String) {
        viewModelScope.launch {
            when (val result = appLockManager.verifyPin(pin)) {
                PinVerifyResult.Success -> {
                    _uiState.update { AppLockUiState() }
                }

                is PinVerifyResult.WrongPin -> {
                    _uiState.update {
                        it.copy(
                            enteredPin = "",
                            errorKind = "wrong_pin",
                            remainingAttempts = result.remainingAttempts
                        )
                    }
                }

                is PinVerifyResult.LockedOut -> {
                    startLockoutCountdown(result.remainingSeconds)
                }
            }
        }
    }

    private fun startLockoutCountdown(initialSeconds: Int) {
        viewModelScope.launch {
            var remaining = initialSeconds
            while (remaining > 0) {
                _uiState.update {
                    it.copy(
                        enteredPin = "",
                        errorKind = "locked_out",
                        lockoutRemainingSec = remaining
                    )
                }
                delay(1_000L)
                remaining--
            }
            _uiState.update { it.copy(errorKind = null, lockoutRemainingSec = 0) }
        }
    }

    fun onBiometricSuccess() {
        viewModelScope.launch {
            appLockManager.unlockViaBiometric()
            _uiState.update { AppLockUiState() }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            appLockManager.disableLock()
            authRepository.signOut()
        }
    }
}
