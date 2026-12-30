package app.strata.finance

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import app.strata.feature.capital.CapitalScreen
import app.strata.feature.operations.OperationsScreen
import app.strata.feature.plans.PlansScreen
import app.strata.feature.storieswrapped.YearlyWrappedOverlay
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class ComposeScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val roborazziOptions =
        RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.02f)
        )

    private fun snap(name: String, isDark: Boolean, privacyBlur: Boolean = false, content: @Composable () -> Unit) {
        composeRule.setContent {
            StrataTheme(
                themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT,
                accent = AccentPalette.EMERALD,
                privacyBlur = privacyBlur
            ) {
                AuroraBackground {
                    content()
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "src/test/snapshots/images/$name.png",
            roborazziOptions = roborazziOptions
        )
    }

    @Composable
    private fun OverviewSnapshotBody(locale: AppLocale) {
        val snapshot = ScreenshotFixtures.overviewSnapshot(locale)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HeroSummaryCard(
                snapshot = snapshot,
                accent = AccentPalette.EMERALD,
                locale = locale,
                pendingCount = 0
            )
            OverviewPeriodKpiCard(
                snapshot = snapshot,
                locale = locale,
                onPeriodModeChange = {},
                onShiftPeriod = {}
            )
            OverviewCategoryBreakdownCard(
                snapshot = snapshot,
                locale = locale,
                onCategoryClick = {}
            )
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h920dp-xhdpi")
    fun overview_dark_en() = snap("overview_dark_en", isDark = true) {
        OverviewSnapshotBody(AppLocale.EN)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h920dp-xhdpi")
    fun overview_light_ru() = snap("overview_light_ru", isDark = false) {
        OverviewSnapshotBody(AppLocale.RU)
    }

    @Test
    @Config(qualifiers = "w360dp-h920dp-xhdpi")
    fun overview_privacy_blur_dark_en() = snap("overview_privacy_blur_dark_en", isDark = true, privacyBlur = true) {
        OverviewSnapshotBody(AppLocale.EN)
    }

    @Test
    fun operations_dark_en() = snap("operations_dark_en", isDark = true) {
        OperationsScreen(
            uiState = ScreenshotFixtures.operationsState(AppLocale.EN),
            baseCurrency = "RUB",
            locale = AppLocale.EN,
            onPeriodModeChange = {},
            onShiftPeriod = {},
            onSearchQueryChange = {},
            onQuickChipClick = {},
            onToggleDraftsBadge = {},
            onToggleFiltersExpanded = {},
            onTypeFilterChange = {},
            onAccountFilterChange = {},
            onCategoryFilterChange = {},
            onStatusFilterChange = {},
            onResetFilters = {},
            onTransactionClick = {},
            onConfirmDraft = {},
            onSoftDelete = {},
            onAddClick = {}
        )
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp-xhdpi")
    fun operations_light_ru() = snap("operations_light_ru", isDark = false) {
        OperationsScreen(
            uiState = ScreenshotFixtures.operationsState(AppLocale.RU),
            baseCurrency = "RUB",
            locale = AppLocale.RU,
            onPeriodModeChange = {},
            onShiftPeriod = {},
            onSearchQueryChange = {},
            onQuickChipClick = {},
            onToggleDraftsBadge = {},
            onToggleFiltersExpanded = {},
            onTypeFilterChange = {},
            onAccountFilterChange = {},
            onCategoryFilterChange = {},
            onStatusFilterChange = {},
            onResetFilters = {},
            onTransactionClick = {},
            onConfirmDraft = {},
            onSoftDelete = {},
            onAddClick = {}
        )
    }

    @Test
    fun capital_dark_en() = snap("capital_dark_en", isDark = true) {
        CapitalScreen(
            uiState = ScreenshotFixtures.capitalState(AppLocale.EN),
            locale = AppLocale.EN,
            onSelectTab = {},
            onSelectCategoryKind = {},
            onToggleShowArchived = {},
            onSetReorderMode = {},
            onSaveAccount = { _, _ -> },
            onSetDefaultAccount = {},
            onToggleArchiveAccount = {},
            onMoveAccountOrder = {},
            onDeleteAccount = {},
            onSaveCategory = { _, _ -> },
            onUpdateCategoryIcon = { _, _ -> },
            onDeleteCategory = {},
            onSaveSavingsRule = { _, _ -> },
            onDeleteSavingsRule = {},
            onUpdatePromoWarningDays = {},
            onRunSavingsAccrual = { _, _ -> },
            onOpenQuickAdd = {}
        )
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp-xhdpi")
    fun capital_light_ru() = snap("capital_light_ru", isDark = false) {
        CapitalScreen(
            uiState = ScreenshotFixtures.capitalState(AppLocale.RU),
            locale = AppLocale.RU,
            onSelectTab = {},
            onSelectCategoryKind = {},
            onToggleShowArchived = {},
            onSetReorderMode = {},
            onSaveAccount = { _, _ -> },
            onSetDefaultAccount = {},
            onToggleArchiveAccount = {},
            onMoveAccountOrder = {},
            onDeleteAccount = {},
            onSaveCategory = { _, _ -> },
            onUpdateCategoryIcon = { _, _ -> },
            onDeleteCategory = {},
            onSaveSavingsRule = { _, _ -> },
            onDeleteSavingsRule = {},
            onUpdatePromoWarningDays = {},
            onRunSavingsAccrual = { _, _ -> },
            onOpenQuickAdd = {}
        )
    }

    @Test
    fun plans_dark_en() = snap("plans_dark_en", isDark = true) {
        PlansScreen(
            uiState = ScreenshotFixtures.plansState(AppLocale.EN),
            locale = AppLocale.EN,
            savingsTabContent = {},
            onSelectTab = {},
            onShiftRecurringMonth = {},
            onSelectDebtFilter = {},
            onToggleShowArchivedGoals = {},
            onToggleShowClosedDebts = {},
            onSaveRecurring = { _, _ -> },
            onToggleRecurringActive = {},
            onDeleteRecurring = {},
            onMarkRecurringPaid = { _, _ -> },
            onUnmarkRecurringPaid = { _, _ -> },
            onSaveGoal = { _, _ -> },
            onToggleGoalArchive = {},
            onDeleteGoal = {},
            onTransferBetweenGoals = { _, _, _, _ -> },
            onSaveDebt = { _, _, _ -> },
            onCloseDebtManually = { _, _ -> },
            onReopenDebt = {},
            onPromoteToDebt = { _, _, _, _, _, _ -> },
            onDeleteDebt = {},
            onOpenQuickAdd = {},
            onEditTransaction = {}
        )
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp-xhdpi")
    fun plans_light_ru() = snap("plans_light_ru", isDark = false) {
        PlansScreen(
            uiState = ScreenshotFixtures.plansState(AppLocale.RU),
            locale = AppLocale.RU,
            savingsTabContent = {},
            onSelectTab = {},
            onShiftRecurringMonth = {},
            onSelectDebtFilter = {},
            onToggleShowArchivedGoals = {},
            onToggleShowClosedDebts = {},
            onSaveRecurring = { _, _ -> },
            onToggleRecurringActive = {},
            onDeleteRecurring = {},
            onMarkRecurringPaid = { _, _ -> },
            onUnmarkRecurringPaid = { _, _ -> },
            onSaveGoal = { _, _ -> },
            onToggleGoalArchive = {},
            onDeleteGoal = {},
            onTransferBetweenGoals = { _, _, _, _ -> },
            onSaveDebt = { _, _, _ -> },
            onCloseDebtManually = { _, _ -> },
            onReopenDebt = {},
            onPromoteToDebt = { _, _, _, _, _, _ -> },
            onDeleteDebt = {},
            onOpenQuickAdd = {},
            onEditTransaction = {}
        )
    }

    @Test
    fun settings_dark_en() = snap("settings_dark_en", isDark = true) {
        SettingsScreenContent(
            snapshot = ScreenshotFixtures.overviewSnapshot(AppLocale.EN),
            preferences = ScreenshotFixtures.userPreferences(isDark = true),
            currentLocale = AppLocale.EN,
            primaryAbi = "arm64-v8a",
            appLockSettings = ScreenshotFixtures.appLockSettings(),
            updateState = UpdateCheckState.Idle,
            needsNotificationPermission = false,
            secState = SecurityUiState(),
            onBack = {},
            onThemeModeChange = {},
            onAccentChange = {},
            onPrivacyBlurChange = {},
            onLocaleChange = {},
            onEnableAppLock = { _, _ -> },
            onSetBiometricEnabled = {},
            onSetLockTimeout = {},
            onDisableAppLock = {},
            onLockNow = {},
            onCustomServerUrlSave = {},
            onRequestNotificationPermission = {},
            onCheckUpdates = {},
            onDownloadUpdate = {},
            onInstallApk = {},
            onShareFile = { _, _ -> },
            onOpenPushCapture = {},
            onOpenAdmin = {},
            onToast = { _, _ -> },
            onSignOut = {}
        )
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp-xhdpi")
    fun settings_light_ru() = snap("settings_light_ru", isDark = false) {
        SettingsScreenContent(
            snapshot = ScreenshotFixtures.overviewSnapshot(AppLocale.RU),
            preferences = ScreenshotFixtures.userPreferences(isDark = false),
            currentLocale = AppLocale.RU,
            primaryAbi = "arm64-v8a",
            appLockSettings = ScreenshotFixtures.appLockSettings(),
            updateState = UpdateCheckState.Idle,
            needsNotificationPermission = false,
            secState = SecurityUiState(),
            onBack = {},
            onThemeModeChange = {},
            onAccentChange = {},
            onPrivacyBlurChange = {},
            onLocaleChange = {},
            onEnableAppLock = { _, _ -> },
            onSetBiometricEnabled = {},
            onSetLockTimeout = {},
            onDisableAppLock = {},
            onLockNow = {},
            onCustomServerUrlSave = {},
            onRequestNotificationPermission = {},
            onCheckUpdates = {},
            onDownloadUpdate = {},
            onInstallApk = {},
            onShareFile = { _, _ -> },
            onOpenPushCapture = {},
            onOpenAdmin = {},
            onToast = { _, _ -> },
            onSignOut = {}
        )
    }

    @Test
    fun wrapped_dark_en() = snap("wrapped_dark_en", isDark = true) {
        YearlyWrappedOverlay(
            report = ScreenshotFixtures.wrappedReport(AppLocale.EN),
            availableYears = listOf(2026),
            currency = "RUB",
            accent = AccentPalette.EMERALD,
            locale = AppLocale.EN,
            wrappedSettings = ScreenshotFixtures.wrappedSettings(),
            onSelectYear = {},
            onSaveCoefficients = { _, _, _, _, _ -> },
            onRenderShare = { _, _, _, _, _, _ -> },
            onShareFile = {},
            onClose = {}
        )
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp-xhdpi")
    fun wrapped_light_ru() = snap("wrapped_light_ru", isDark = false) {
        YearlyWrappedOverlay(
            report = ScreenshotFixtures.wrappedReport(AppLocale.RU),
            availableYears = listOf(2026),
            currency = "RUB",
            accent = AccentPalette.EMERALD,
            locale = AppLocale.RU,
            wrappedSettings = ScreenshotFixtures.wrappedSettings(),
            onSelectYear = {},
            onSaveCoefficients = { _, _, _, _, _ -> },
            onRenderShare = { _, _, _, _, _, _ -> },
            onShareFile = {},
            onClose = {}
        )
    }
}
