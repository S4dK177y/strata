package app.strata.finance

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.data.AuthGateState
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.StrataSkeletonCard
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AppLocale
import app.strata.core.model.ThemeMode
import app.strata.core.security.PrivacyFlagHelper
import app.strata.feature.auth.AppLockScreen
import app.strata.feature.auth.AuthScreen
import app.strata.feature.auth.InviteGateScreen
import app.strata.feature.auth.MfaVerifyScreen
import app.strata.feature.auth.OnboardingScreen
import app.strata.feature.widgets.StrataWidgetIntents
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var needsNotificationPermission by mutableStateOf(false)
    private var openDraftsToken by mutableStateOf(0)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            needsNotificationPermission = !granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshNotificationPermissionState()
        handleNavigationIntent(intent)
        viewModel.bootstrap()

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val gateState by viewModel.gateState.collectAsStateWithLifecycle()
            val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
            val appLockSettings by viewModel.appLockSettings.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val syncState by viewModel.syncState.collectAsStateWithLifecycle()
            val pendingCount by viewModel.pendingMutationsCount.collectAsStateWithLifecycle()
            val overview by viewModel.overviewSnapshot.collectAsStateWithLifecycle()

            var showAuthUpdatesDialog by remember { mutableStateOf(false) }

            LaunchedEffect(prefs.privacyBlur, isLocked) {
                PrivacyFlagHelper.applyFlagSecure(window, prefs.privacyBlur || isLocked)
            }

            val isDarkTheme =
                when (prefs.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
            LaunchedEffect(isDarkTheme) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDarkTheme
                controller.isAppearanceLightNavigationBars = !isDarkTheme
            }

            val currentLocale = resolveCurrentLocale()

            StrataTheme(
                themeMode = prefs.themeMode,
                accent = prefs.accentPalette,
                privacyBlur = prefs.privacyBlur
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isLocked && gateState !is AuthGateState.Unauthenticated) {
                        AppLockScreen()
                    } else {
                        when (val gate = gateState) {
                            AuthGateState.Loading -> {
                                AuroraBackground {
                                    Column(
                                        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        StrataSkeletonCard()
                                        StrataSkeletonCard()
                                    }
                                }
                            }

                            is AuthGateState.Unauthenticated -> {
                                AuthScreen(
                                    currentLocale = currentLocale,
                                    sessionReason = gate.reason,
                                    onLocaleChange = ::applyLocale,
                                    onCheckUpdatesClick = {
                                        showAuthUpdatesDialog = true
                                        viewModel.checkForUpdates()
                                    },
                                    brandLogo = {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_strata_logo),
                                            contentDescription = stringResource(R.string.app_name),
                                            modifier = Modifier.size(60.dp).clip(RoundedCornerShape(18.dp))
                                        )
                                    }
                                )
                            }

                            is AuthGateState.NeedsMfa -> {
                                MfaVerifyScreen(email = gate.email, accent = prefs.accentPalette)
                            }

                            is AuthGateState.NeedsInvite -> {
                                InviteGateScreen(email = gate.email)
                            }

                            is AuthGateState.NeedsOnboarding -> {
                                OnboardingScreen(
                                    profile = gate.profile,
                                    currentLocale = currentLocale,
                                    onLocaleChange = ::applyLocale
                                )
                            }

                            is AuthGateState.Authenticated -> {
                                MainShellScreen(
                                    snapshot = overview,
                                    preferences = prefs,
                                    currentLocale = currentLocale,
                                    primaryAbi = viewModel.primaryAbi,
                                    appLockSettings = appLockSettings,
                                    syncState = syncState,
                                    pendingMutationsCount = pendingCount,
                                    updateState = updateState,
                                    needsNotificationPermission = needsNotificationPermission,
                                    onSyncNow = viewModel::syncNow,
                                    onQuickAddAccount = viewModel::createQuickAccount,
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onAccentChange = viewModel::setAccentPalette,
                                    onPrivacyBlurChange = viewModel::setPrivacyBlur,
                                    onBackgroundSyncEnabledChange = {
                                        viewModel.updateBackgroundSync(enabled = it)
                                    },
                                    onBackgroundSyncWifiOnlyChange = {
                                        viewModel.updateBackgroundSync(wifiOnly = it)
                                    },
                                    onBackgroundSyncIntervalChange = {
                                        viewModel.updateBackgroundSync(intervalHours = it)
                                    },
                                    onUpdateSmartReminders = { transform, runNow ->
                                        viewModel.updateSmartReminders(transform, runNow)
                                    },
                                    onLocaleChange = { locale ->
                                        viewModel.syncLocalePreference(locale)
                                        applyLocale(locale)
                                    },
                                    onEnableAppLock = viewModel::enableAppLock,
                                    onSetBiometricEnabled = { viewModel.updateAppLockOptions(biometricEnabled = it) },
                                    onSetLockTimeout = { viewModel.updateAppLockOptions(timeoutSeconds = it) },
                                    onDisableAppLock = viewModel::disableAppLock,
                                    onLockNow = viewModel::lockNow,
                                    onCustomServerUrlSave = viewModel::setCustomServerUrl,
                                    onRequestNotificationPermission = ::requestNotificationPermission,
                                    onCheckUpdates = viewModel::checkForUpdates,
                                    onDownloadUpdate = viewModel::downloadUpdate,
                                    onInstallApk = ::installVerifiedApk,
                                    onShareFile = ::shareExportedFile,
                                    onSignOut = viewModel::signOut,
                                    onOverviewPeriodModeChange = { viewModel.updateOverviewPeriod(mode = it) },
                                    onShiftOverviewPeriod = { viewModel.updateOverviewPeriod(shiftDelta = it) },
                                    onComparisonModeChange = { viewModel.updateOverviewPeriod(comparisonMode = it) },
                                    onUpdateDashboardLayout = viewModel::updateDashboardLayout,
                                    onCompleteTour = viewModel::completeSpotlightTour,
                                    openDraftsToken = openDraftsToken
                                )
                            }
                        }
                    }
                }

                if (showAuthUpdatesDialog) {
                    AlertDialog(
                        onDismissRequest = { showAuthUpdatesDialog = false },
                        containerColor = StrataTheme.colors.bgSurface,
                        title = { Text(stringResource(R.string.settings_updates_title)) },
                        text = {
                            UpdatesCardContent(
                                updateState = updateState,
                                needsNotificationPermission = needsNotificationPermission,
                                onRequestNotificationPermission = ::requestNotificationPermission,
                                onCheckUpdates = viewModel::checkForUpdates,
                                onDownloadUpdate = viewModel::downloadUpdate,
                                onInstallApk = ::installVerifiedApk
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { showAuthUpdatesDialog = false }) {
                                Text(stringResource(R.string.common_close), color = StrataTheme.colors.accentBrand)
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent?) {
        if (intent?.action == StrataWidgetIntents.ACTION_OPEN_DRAFTS) {
            openDraftsToken += 1
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        viewModel.onAppBackgrounded()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshNotificationPermissionState()
    }

    private fun refreshNotificationPermissionState() {
        needsNotificationPermission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            } else {
                false
            }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun resolveCurrentLocale(): AppLocale {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val tag = if (!appLocales.isEmpty) appLocales[0]?.language else resources.configuration.locales[0]?.language
        return AppLocale.fromWireName(tag)
    }

    private fun applyLocale(locale: AppLocale) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(locale.wireName))
    }

    private fun installVerifiedApk(apkFile: File) {
        if (!packageManager.canRequestPackageInstalls()) {
            Toast
                .makeText(this, getString(R.string.updates_install_permission), Toast.LENGTH_LONG)
                .show()
            val settingsIntent =
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
            startActivity(settingsIntent)
            return
        }

        val apkUri =
            FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                apkFile
            )
        val installIntent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        startActivity(installIntent)
    }

    private fun shareExportedFile(file: File, mimeType: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val shareIntent =
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            startActivity(Intent.createChooser(shareIntent, file.name))
        }
    }
}
