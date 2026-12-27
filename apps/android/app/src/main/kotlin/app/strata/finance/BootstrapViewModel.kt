package app.strata.finance

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.data.AppUpdateRepository
import app.strata.core.data.DownloadUpdateEvent
import app.strata.core.data.UpdateCheckOutcome
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.data.UserPreferences
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppReleaseInfo
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class BootstrapViewModel
@Inject
constructor(
    private val preferencesStore: UpdatePreferencesStore,
    private val updateRepository: AppUpdateRepository
) : ViewModel() {
    val preferences: StateFlow<UserPreferences> =
        preferencesStore.preferences.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    val primaryAbi: String = Build.SUPPORTED_ABIS?.firstOrNull() ?: "universal"

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesStore.setThemeMode(mode) }
    }

    fun setAccentPalette(accent: AccentPalette) {
        viewModelScope.launch { preferencesStore.setAccentPalette(accent) }
    }

    fun setPrivacyBlur(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPrivacyBlur(enabled) }
    }

    fun setCustomServerUrl(url: String) {
        viewModelScope.launch { preferencesStore.setCustomServerUrl(url) }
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
                            is UpdateCheckOutcome.UpToDate -> {
                                UpdateCheckState.UpToDate(outcome.currentVersion)
                            }

                            is UpdateCheckOutcome.UpdateFound -> {
                                UpdateCheckState.UpdateAvailable(
                                    release = outcome.release,
                                    matchedAbi = outcome.matchedAbi
                                )
                            }
                        }
                    },
                    onFailure = { err ->
                        UpdateCheckState.Error(err.message ?: "Failed to check updates")
                    }
                )
        }
    }

    fun downloadUpdate(release: AppReleaseInfo) {
        viewModelScope.launch {
            updateRepository.downloadAndVerify(release).collect { event ->
                _updateState.value =
                    when (event) {
                        is DownloadUpdateEvent.Progress -> {
                            UpdateCheckState.Downloading(release, event.percent)
                        }

                        DownloadUpdateEvent.Verifying -> {
                            UpdateCheckState.Verifying(release)
                        }

                        is DownloadUpdateEvent.Verified -> {
                            UpdateCheckState.ReadyToInstall(release, event.apkFile.absolutePath)
                        }

                        is DownloadUpdateEvent.Failed -> {
                            UpdateCheckState.Error(event.message)
                        }
                    }
            }
        }
    }
}
