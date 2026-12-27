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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AppLocale
import app.strata.core.security.PrivacyFlagHelper
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val viewModel: BootstrapViewModel by viewModels()
    private var needsNotificationPermission by mutableStateOf(false)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            needsNotificationPermission = !granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshNotificationPermissionState()

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()

            LaunchedEffect(prefs.privacyBlur) {
                PrivacyFlagHelper.applyFlagSecure(window, prefs.privacyBlur)
            }

            val currentLocale = resolveCurrentLocale()

            StrataTheme(
                themeMode = prefs.themeMode,
                accent = prefs.accentPalette,
                privacyBlur = prefs.privacyBlur
            ) {
                StrataBootstrapScreen(
                    preferences = prefs,
                    currentLocale = currentLocale,
                    primaryAbi = viewModel.primaryAbi,
                    updateState = updateState,
                    needsNotificationPermission = needsNotificationPermission,
                    onThemeModeChange = viewModel::setThemeMode,
                    onAccentChange = viewModel::setAccentPalette,
                    onPrivacyBlurChange = viewModel::setPrivacyBlur,
                    onLocaleChange = ::applyLocale,
                    onCustomServerUrlSave = viewModel::setCustomServerUrl,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onCheckUpdates = viewModel::checkForUpdates,
                    onDownloadUpdate = viewModel::downloadUpdate,
                    onInstallApk = ::installVerifiedApk
                )
            }
        }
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
                .makeText(this, getString(R.string.bootstrap_updates_install_permission), Toast.LENGTH_LONG)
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
}
