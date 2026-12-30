package app.strata.finance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.data.SyncRunState
import app.strata.core.data.UserPreferences
import app.strata.core.designsystem.AmountText
import app.strata.core.designsystem.AuroraBackground
import app.strata.core.designsystem.LiquidPillBottomBar
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.designsystem.PredictiveBackContainer
import app.strata.core.designsystem.StrataHapticType
import app.strata.core.designsystem.StrataNavTab
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.designsystem.StrataToastHost
import app.strata.core.designsystem.StrataToastKind
import app.strata.core.designsystem.rememberStrataHaptics
import app.strata.core.designsystem.rememberStrataToastState
import app.strata.core.designsystem.toTokenKey
import app.strata.core.finance.AmountCalculator
import app.strata.core.finance.ComparisonMode
import app.strata.core.finance.FinanceTransaction
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.core.model.AppReleaseInfo
import app.strata.core.model.DashboardLayoutOrder
import app.strata.core.model.DashboardSectionId
import app.strata.core.model.QuickAddPreset
import app.strata.core.model.SpotlightStepId
import app.strata.core.model.SpotlightTourState
import app.strata.core.model.ThemeMode
import app.strata.core.model.UpdateCheckState
import app.strata.core.network.StoryFeedItemDto
import app.strata.core.security.AppLockSettings
import app.strata.design.tokens.StrataTokens
import app.strata.feature.admin.AdminScreen
import app.strata.feature.capital.CapitalScreen
import app.strata.feature.capital.CapitalViewModel
import app.strata.feature.capital.R as CapR
import app.strata.feature.capital.SavingsRadarSection
import app.strata.feature.operations.OperationsScreen
import app.strata.feature.operations.OperationsViewModel
import app.strata.feature.operations.R as OpsR
import app.strata.feature.operations.ReceiptQuickAddSheet
import app.strata.feature.plans.PlansScreen
import app.strata.feature.plans.PlansViewModel
import app.strata.feature.plans.R as PlansR
import app.strata.feature.pushcapture.PushCaptureScreen
import app.strata.feature.storieswrapped.StoriesStripRow
import app.strata.feature.storieswrapped.StoriesViewModel
import app.strata.feature.storieswrapped.StoryPlayerOverlay
import app.strata.feature.storieswrapped.YearlyWrappedOverlay
import java.io.File

private fun handleStoryRoute(
    route: String,
    onOpenWrapped: () -> Unit,
    onSelectTab: (StrataNavTab) -> Unit,
    onOpenSettings: () -> Unit
) {
    when {
        route.startsWith("/wrapped") -> onOpenWrapped()
        route.startsWith("/plans") -> onSelectTab(StrataNavTab.PLANS)
        route.startsWith("/capital") -> onSelectTab(StrataNavTab.CAPITAL)
        route.startsWith("/operations") -> onSelectTab(StrataNavTab.OPERATIONS)
        route.startsWith("/settings") -> onOpenSettings()
    }
}

private sealed interface QuickAddTarget {
    data class New(val preset: QuickAddPreset? = null) : QuickAddTarget

    data class Edit(val transaction: FinanceTransaction) : QuickAddTarget
}

@Composable
fun MainShellScreen(
    snapshot: OverviewSnapshot,
    preferences: UserPreferences,
    currentLocale: AppLocale,
    primaryAbi: String,
    appLockSettings: AppLockSettings,
    syncState: SyncRunState,
    pendingMutationsCount: Int,
    updateState: UpdateCheckState,
    needsNotificationPermission: Boolean,
    onSyncNow: ((Result<SyncRunState.Succeeded>) -> Unit) -> Unit,
    onQuickAddAccount: (String, String, String, Long, () -> Unit) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onPrivacyBlurChange: (Boolean) -> Unit,
    onBackgroundSyncEnabledChange: (Boolean) -> Unit = {},
    onBackgroundSyncWifiOnlyChange: (Boolean) -> Unit = {},
    onBackgroundSyncIntervalChange: (Int) -> Unit = {},
    onUpdateSmartReminders: (
        (app.strata.core.data.SmartReminderSettings) -> app.strata.core.data.SmartReminderSettings,
        Boolean
    ) -> Unit = { _, _ -> },
    onLocaleChange: (AppLocale) -> Unit,
    onEnableAppLock: (String, Boolean) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetLockTimeout: (Int) -> Unit,
    onDisableAppLock: () -> Unit,
    onLockNow: () -> Unit,
    onCustomServerUrlSave: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit,
    onShareFile: (File, String) -> Unit = { _, _ -> },
    onSignOut: () -> Unit,
    onOverviewPeriodModeChange: (OverviewPeriodMode) -> Unit = {},
    onShiftOverviewPeriod: (Int) -> Unit = {},
    onComparisonModeChange: (ComparisonMode) -> Unit = {},
    onUpdateDashboardLayout: (List<DashboardSectionId>, ((Result<Unit>) -> Unit)?) -> Unit = { _, _ -> },
    onCompleteTour: () -> Unit = {},
    openDraftsToken: Int = 0,
    operationsViewModel: OperationsViewModel = hiltViewModel(),
    capitalViewModel: CapitalViewModel = hiltViewModel(),
    plansViewModel: PlansViewModel = hiltViewModel(),
    storiesViewModel: StoriesViewModel = hiltViewModel()
) {
    val opsState by operationsViewModel.uiState.collectAsStateWithLifecycle()
    val capitalState by capitalViewModel.uiState.collectAsStateWithLifecycle()
    val plansState by plansViewModel.uiState.collectAsStateWithLifecycle()
    val storiesState by storiesViewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(StrataNavTab.OVERVIEW) }
    var quickAddTarget by remember { mutableStateOf<QuickAddTarget?>(null) }
    var showCreateAccountDialog by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPushCapture by rememberSaveable { mutableStateOf(false) }
    var showAdmin by rememberSaveable { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<StoryFeedItemDto?>(null) }
    var showWrapped by remember { mutableStateOf(false) }
    val toastState = rememberStrataToastState()
    val haptics = rememberStrataHaptics()
    val spotlightRegistry = rememberSpotlightTargetRegistry()
    var tourState by remember { mutableStateOf(SpotlightTourState()) }

    SpotlightAutoStartEffect(
        userId = snapshot.userId,
        tourCompletedAt = snapshot.tourCompletedAt,
        isOverviewTab = selectedTab == StrataNavTab.OVERVIEW,
        noOverlayOpen = !showSettings && !showPushCapture && !showAdmin && !showWrapped && activeStory == null,
        tourState = tourState,
        onStart = { tourState = tourState.start() }
    )

    androidx.compose.runtime.LaunchedEffect(snapshot.userId) {
        if (snapshot.userId.isNotBlank()) {
            storiesViewModel.refreshStories()
        }
    }

    androidx.compose.runtime.LaunchedEffect(openDraftsToken) {
        if (openDraftsToken > 0) {
            selectedTab = StrataNavTab.OPERATIONS
            operationsViewModel.setStatusFilter(app.strata.core.finance.TransactionStatus.DRAFT)
        }
    }

    val syncSuccessFmt = stringResource(R.string.sync_toast_ok)
    val syncFailMsg = stringResource(R.string.sync_toast_offline)
    val savedOfflineMsg = stringResource(OpsR.string.ops_saved_toast)
    val updatedMsg = stringResource(OpsR.string.ops_updated_toast)
    val confirmedMsg = stringResource(OpsR.string.ops_draft_confirmed_toast)
    val draftNeedsAccountMsg = stringResource(OpsR.string.ops_draft_needs_account)
    val deletedMsg = stringResource(OpsR.string.ops_deleted_toast)
    val undoLabel = stringResource(OpsR.string.ops_undo)
    val restoredMsg = stringResource(OpsR.string.ops_restored_toast)
    val layoutResetMsg = stringResource(R.string.overview_layout_reset_toast)
    val layoutOfflineMsg = stringResource(R.string.overview_layout_offline_toast)

    val capSavedMsg = stringResource(CapR.string.cap_toast_saved)
    val capDeletedMsg = stringResource(CapR.string.cap_toast_deleted)
    val capPrimaryMsg = stringResource(CapR.string.cap_toast_primary_set)
    val capOrderMsg = stringResource(CapR.string.cap_toast_order_saved)
    val capWindowMsg = stringResource(CapR.string.cap_toast_window_saved)
    val capAccrualCreatedFmt = stringResource(CapR.string.cap_toast_accrual_created)
    val capAccrualNoneMsg = stringResource(CapR.string.cap_toast_accrual_none)
    val capAccrualOfflineMsg = stringResource(CapR.string.cap_toast_accrual_offline)

    val plansSavedMsg = stringResource(PlansR.string.plans_toast_saved)
    val plansDeletedMsg = stringResource(PlansR.string.plans_toast_deleted)
    val plansMarkedMsg = stringResource(PlansR.string.plans_toast_marked)
    val plansUnmarkedMsg = stringResource(PlansR.string.plans_toast_unmarked)
    val plansPromotedMsg = stringResource(PlansR.string.plans_toast_promoted)
    val plansClosedMsg = stringResource(PlansR.string.plans_toast_closed)
    val plansReopenedMsg = stringResource(PlansR.string.plans_toast_reopened)
    val plansTransferredMsg = stringResource(PlansR.string.plans_toast_transferred)
    val bulkUpdatedFmt = stringResource(OpsR.string.ops_bulk_updated_toast)
    val bulkDeletedFmt = stringResource(OpsR.string.ops_bulk_deleted_toast)
    val bulkRestoredFmt = stringResource(OpsR.string.ops_bulk_restored_toast)
    val bulkUndoLabel = stringResource(OpsR.string.ops_bulk_undo)

    fun handleAccrualRun(ruleId: String?) {
        capitalViewModel.runSavingsAccrual(ruleId) { result ->
            result.fold(
                onSuccess = { resp ->
                    if (resp.created.isNotEmpty()) {
                        toastState.show(String.format(capAccrualCreatedFmt, resp.created.size), StrataToastKind.SUCCESS)
                    } else {
                        toastState.show(capAccrualNoneMsg, StrataToastKind.INFO)
                    }
                },
                onFailure = { toastState.show(capAccrualOfflineMsg, StrataToastKind.INFO) }
            )
        }
    }

    val navLabels =
        mapOf(
            StrataNavTab.OVERVIEW to stringResource(R.string.nav_overview),
            StrataNavTab.OPERATIONS to stringResource(R.string.nav_operations),
            StrataNavTab.CAPITAL to stringResource(R.string.nav_capital),
            StrataNavTab.PLANS to stringResource(R.string.nav_plans)
        )

    fun triggerSoftDelete(tx: FinanceTransaction) {
        haptics.perform(StrataHapticType.TOGGLE_OFF)
        operationsViewModel.softDelete(tx.id) {
            toastState.show(
                text = deletedMsg,
                kind = StrataToastKind.INFO,
                actionLabel = undoLabel,
                onAction = {
                    haptics.perform(StrataHapticType.CONFIRM)
                    operationsViewModel.undoLastDelete {
                        toastState.show(restoredMsg, StrataToastKind.SUCCESS)
                    }
                }
            )
        }
    }

    val showSyncToast: (Result<SyncRunState.Succeeded>) -> Unit = { result ->
        result.fold(
            onSuccess = { ok ->
                toastState.show(
                    String.format(syncSuccessFmt, ok.pushedCount, ok.pulledCount),
                    StrataToastKind.SUCCESS
                )
            },
            onFailure = { toastState.show(syncFailMsg, StrataToastKind.ERROR) }
        )
    }

    if (showPushCapture) {
        val backToSettings = {
            showPushCapture = false
            showSettings = true
        }
        PredictiveBackContainer(onDismiss = backToSettings) {
            AuroraBackground {
                Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    PushCaptureScreen(onBack = backToSettings)
                }
            }
        }
        return
    }

    if (showAdmin && snapshot.role == "admin") {
        val backToSettings = {
            showAdmin = false
            showSettings = true
        }
        PredictiveBackContainer(onDismiss = backToSettings) {
            AuroraBackground {
                Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    AdminScreen(
                        isAdmin = true,
                        aal = snapshot.aal,
                        onBack = backToSettings,
                        onOpenSecurity = backToSettings
                    )
                }
            }
        }
        return
    }

    if (showSettings) {
        PredictiveBackContainer(onDismiss = { showSettings = false }) {
            AuroraBackground {
                Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                    SettingsScreen(
                        snapshot = snapshot,
                        preferences = preferences,
                        currentLocale = currentLocale,
                        primaryAbi = primaryAbi,
                        appLockSettings = appLockSettings,
                        updateState = updateState,
                        needsNotificationPermission = needsNotificationPermission,
                        onBack = { showSettings = false },
                        onThemeModeChange = onThemeModeChange,
                        onAccentChange = onAccentChange,
                        onPrivacyBlurChange = onPrivacyBlurChange,
                        onBackgroundSyncEnabledChange = onBackgroundSyncEnabledChange,
                        onBackgroundSyncWifiOnlyChange = onBackgroundSyncWifiOnlyChange,
                        onBackgroundSyncIntervalChange = onBackgroundSyncIntervalChange,
                        onUpdateSmartReminders = onUpdateSmartReminders,
                        onLocaleChange = onLocaleChange,
                        onEnableAppLock = onEnableAppLock,
                        onSetBiometricEnabled = onSetBiometricEnabled,
                        onSetLockTimeout = onSetLockTimeout,
                        onDisableAppLock = onDisableAppLock,
                        onLockNow = {
                            showSettings = false
                            onLockNow()
                        },
                        onCustomServerUrlSave = onCustomServerUrlSave,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onCheckUpdates = onCheckUpdates,
                        onDownloadUpdate = onDownloadUpdate,
                        onInstallApk = onInstallApk,
                        onShareFile = onShareFile,
                        onOpenPushCapture = {
                            showSettings = false
                            showPushCapture = true
                        },
                        onReplayTour = {
                            showSettings = false
                            selectedTab = StrataNavTab.OVERVIEW
                            tourState = tourState.start()
                        },
                        onOpenAdmin = {
                            if (snapshot.role == "admin") {
                                showSettings = false
                                showAdmin = true
                            }
                        },
                        onToast = { msg, ok ->
                            toastState.show(msg, if (ok) StrataToastKind.SUCCESS else StrataToastKind.ERROR)
                        },
                        onSignOut = {
                            showSettings = false
                            onSignOut()
                        }
                    )
                }
            }
        }
        return
    }

    val openStory = activeStory
    if (openStory != null) {
        PredictiveBackContainer(onDismiss = { activeStory = null }) {
            StoryPlayerOverlay(
                story = openStory,
                locale = currentLocale,
                onClose = { activeStory = null },
                onInternalRoute = { route ->
                    handleStoryRoute(
                        route = route,
                        onOpenWrapped = { showWrapped = true },
                        onSelectTab = { selectedTab = it },
                        onOpenSettings = { showSettings = true }
                    )
                }
            )
        }
        return
    }

    val wrappedReport = storiesState.wrappedReport
    if (showWrapped && wrappedReport != null) {
        PredictiveBackContainer(onDismiss = { showWrapped = false }) {
            YearlyWrappedOverlay(
                report = wrappedReport,
                availableYears = storiesState.availableYears,
                currency = storiesState.baseCurrency,
                accent = preferences.accentPalette,
                locale = currentLocale,
                wrappedSettings = storiesState.wrappedSettings,
                onSelectYear = storiesViewModel::selectWrappedYear,
                onSaveCoefficients = storiesViewModel::saveWrappedCoefficients,
                onRenderShare = storiesViewModel::renderShareCard,
                onShareFile = { file -> onShareFile(file, "image/png") },
                onClose = { showWrapped = false }
            )
        }
        return
    }

    BackHandler(enabled = selectedTab != StrataNavTab.OVERVIEW && !tourState.active) {
        haptics.perform(StrataHapticType.TAB_SWITCH)
        selectedTab = StrataNavTab.OVERVIEW
    }

    AuroraBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                ShellTopBar(
                    displayName = snapshot.displayName.ifBlank { snapshot.email.orEmpty() },
                    privacyBlur = preferences.privacyBlur,
                    syncState = syncState,
                    pendingCount = pendingMutationsCount,
                    onTogglePrivacy = {
                        val next = !preferences.privacyBlur
                        haptics.perform(toggleHaptic(next))
                        onPrivacyBlurChange(next)
                    },
                    onSyncClick = { onSyncNow(showSyncToast) },
                    onSettingsClick = { showSettings = true },
                    privacyModifier = Modifier.spotlightTarget(SpotlightStepId.PRIVACY_BLUR, spotlightRegistry),
                    settingsModifier = Modifier.spotlightTarget(SpotlightStepId.SETTINGS_PUSH, spotlightRegistry),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        StrataNavTab.OVERVIEW -> {
                            OverviewTabContent(
                                snapshot = snapshot,
                                storiesState = storiesState,
                                accountCurrencies = opsState.accountCurrencies,
                                accent = preferences.accentPalette,
                                locale = currentLocale,
                                pendingMutationsCount = pendingMutationsCount,
                                onOpenWrapped = { showWrapped = true },
                                onOpenStory = { story ->
                                    storiesViewModel.markStoryViewed(story.id)
                                    activeStory = story
                                },
                                onCreateAccountClick = { showCreateAccountDialog = true },
                                onSeeAllTransactions = { selectedTab = StrataNavTab.OPERATIONS },
                                onEditTransaction = { tx -> quickAddTarget = QuickAddTarget.Edit(tx) },
                                onPeriodModeChange = onOverviewPeriodModeChange,
                                onShiftPeriod = onShiftOverviewPeriod,
                                onComparisonModeChange = onComparisonModeChange,
                                onOpenSettings = { showSettings = true },
                                onOpenCapital = { selectedTab = StrataNavTab.CAPITAL },
                                heroModifier = Modifier.spotlightTarget(
                                    SpotlightStepId.HERO_BALANCE,
                                    spotlightRegistry
                                ),
                                onUpdateDashboardLayout = { order, isReset ->
                                    haptics.perform(layoutHaptic(isReset))
                                    if (isReset) {
                                        toastState.show(layoutResetMsg, StrataToastKind.SUCCESS)
                                    }
                                    onUpdateDashboardLayout(order) { res ->
                                        if (res.isFailure) {
                                            toastState.show(layoutOfflineMsg, StrataToastKind.INFO)
                                        }
                                    }
                                },
                                onCategoryClick = { catId ->
                                    operationsViewModel.focusCategoryForPeriod(
                                        categoryId = catId,
                                        isWholeYear = snapshot.periodState.mode == OverviewPeriodMode.YEAR,
                                        year = snapshot.periodState.year,
                                        month = snapshot.periodState.month
                                    )
                                    selectedTab = StrataNavTab.OPERATIONS
                                }
                            )
                        }

                        StrataNavTab.OPERATIONS -> {
                            OperationsScreen(
                                uiState = opsState,
                                baseCurrency = snapshot.baseCurrency,
                                locale = currentLocale,
                                onPeriodModeChange = operationsViewModel::setPeriodMode,
                                onShiftPeriod = operationsViewModel::shiftPeriod,
                                onSearchQueryChange = operationsViewModel::setSearchQuery,
                                onQuickChipClick = operationsViewModel::selectQuickChip,
                                onToggleDraftsBadge = operationsViewModel::toggleDraftsFilter,
                                onToggleFiltersExpanded = operationsViewModel::toggleFiltersExpanded,
                                onTypeFilterChange = operationsViewModel::setTypeFilter,
                                onAccountFilterChange = operationsViewModel::setAccountFilter,
                                onCategoryFilterChange = operationsViewModel::setCategoryFilter,
                                onStatusFilterChange = operationsViewModel::setStatusFilter,
                                onResetFilters = operationsViewModel::resetFilters,
                                onTransactionClick = { tx -> quickAddTarget = QuickAddTarget.Edit(tx) },
                                onConfirmDraft = { tx ->
                                    operationsViewModel.confirmDraft(
                                        tx = tx,
                                        onNeedEdit = { missingAccTx ->
                                            toastState.show(draftNeedsAccountMsg, StrataToastKind.INFO)
                                            quickAddTarget = QuickAddTarget.Edit(missingAccTx)
                                        },
                                        onConfirmed = {
                                            haptics.perform(StrataHapticType.CONFIRM)
                                            toastState.show(confirmedMsg, StrataToastKind.SUCCESS)
                                        }
                                    )
                                },
                                onSoftDelete = ::triggerSoftDelete,
                                onAddClick = { quickAddTarget = QuickAddTarget.New() },
                                onEnterSelectionMode = operationsViewModel::enterSelectionMode,
                                onToggleSelection = operationsViewModel::toggleSelection,
                                onToggleSelectAll = operationsViewModel::toggleSelectAllVisible,
                                onClearSelection = operationsViewModel::clearSelection,
                                onBulkUpdate = { spec ->
                                    operationsViewModel.bulkUpdate(spec) { count ->
                                        toastState.show(String.format(bulkUpdatedFmt, count), StrataToastKind.SUCCESS)
                                    }
                                },
                                onBulkDelete = {
                                    operationsViewModel.bulkDelete { count ->
                                        toastState.show(
                                            text = String.format(bulkDeletedFmt, count),
                                            kind = StrataToastKind.INFO,
                                            actionLabel = bulkUndoLabel,
                                            onAction = {
                                                operationsViewModel.undoLastBulkDelete { restored ->
                                                    toastState.show(
                                                        String.format(bulkRestoredFmt, restored),
                                                        StrataToastKind.SUCCESS
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            )
                        }

                        StrataNavTab.CAPITAL -> {
                            CapitalScreen(
                                uiState = capitalState,
                                locale = currentLocale,
                                onSelectTab = capitalViewModel::selectTab,
                                onSelectCategoryKind = capitalViewModel::selectCategoryKind,
                                onToggleShowArchived = capitalViewModel::toggleShowArchived,
                                onSetReorderMode = capitalViewModel::setReorderMode,
                                onSaveAccount = { id, input ->
                                    capitalViewModel.saveAccount(id, input) {
                                        toastState.show(capSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onSetDefaultAccount = { id ->
                                    capitalViewModel.setDefaultAccount(id) {
                                        toastState.show(capPrimaryMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onToggleArchiveAccount = { id ->
                                    capitalViewModel.toggleArchiveAccount(id) {
                                        toastState.show(capSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onMoveAccountOrder = { orderedIds ->
                                    capitalViewModel.moveAccountOrder(orderedIds) {
                                        toastState.show(capOrderMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onDeleteAccount = { id ->
                                    capitalViewModel.deleteAccount(id) {
                                        toastState.show(capDeletedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onSaveCategory = { id, input ->
                                    capitalViewModel.saveCategory(id, input) {
                                        toastState.show(capSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onUpdateCategoryIcon = { id, key ->
                                    capitalViewModel.updateCategoryIcon(id, key) {
                                        toastState.show(capSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onDeleteCategory = { id ->
                                    capitalViewModel.deleteCategory(id) {
                                        toastState.show(capDeletedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onSaveSavingsRule = { id, input ->
                                    capitalViewModel.saveSavingsRule(id, input) {
                                        toastState.show(capSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onDeleteSavingsRule = { id ->
                                    capitalViewModel.deleteSavingsRule(id) {
                                        toastState.show(capDeletedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onUpdatePromoWarningDays = { days ->
                                    capitalViewModel.updatePromoWarningDays(days) {
                                        toastState.show(capWindowMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onRunSavingsAccrual = { ruleId, _ -> handleAccrualRun(ruleId) },
                                onOpenQuickAdd = { preset -> quickAddTarget = QuickAddTarget.New(preset) }
                            )
                        }

                        StrataNavTab.PLANS -> {
                            PlansScreen(
                                uiState = plansState,
                                locale = currentLocale,
                                exchangeRates = snapshot.exchangeRates,
                                savingsTabContent = {
                                    SavingsRadarSection(
                                        uiState = capitalState,
                                        locale = currentLocale,
                                        onUpdatePromoWarningDays = { days ->
                                            capitalViewModel.updatePromoWarningDays(days) {
                                                toastState.show(capWindowMsg, StrataToastKind.SUCCESS)
                                            }
                                        },
                                        onRunSavingsAccrual = { ruleId, _ -> handleAccrualRun(ruleId) },
                                        onSaveSavingsRule = { id, input ->
                                            capitalViewModel.saveSavingsRule(id, input) {
                                                toastState.show(capSavedMsg, StrataToastKind.SUCCESS)
                                            }
                                        },
                                        onDeleteSavingsRule = { id ->
                                            capitalViewModel.deleteSavingsRule(id) {
                                                toastState.show(capDeletedMsg, StrataToastKind.INFO)
                                            }
                                        },
                                        onOpenQuickAdd = { preset -> quickAddTarget = QuickAddTarget.New(preset) }
                                    )
                                },
                                onSelectTab = plansViewModel::selectTab,
                                onShiftRecurringMonth = plansViewModel::shiftRecurringMonth,
                                onSelectDebtFilter = plansViewModel::selectDebtFilter,
                                onToggleShowArchivedGoals = plansViewModel::toggleShowArchivedGoals,
                                onToggleShowClosedDebts = plansViewModel::toggleShowClosedDebts,
                                onSaveRecurring = { id, input ->
                                    plansViewModel.saveRecurringPayment(id, input) {
                                        toastState.show(plansSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onToggleRecurringActive = plansViewModel::toggleRecurringActive,
                                onDeleteRecurring = { id ->
                                    plansViewModel.deleteRecurringPayment(id) {
                                        toastState.show(plansDeletedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onMarkRecurringPaid = { id, period ->
                                    plansViewModel.markRecurringPaid(id, period) {
                                        toastState.show(plansMarkedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onUnmarkRecurringPaid = { id, period ->
                                    plansViewModel.unmarkRecurringPaid(id, period) {
                                        toastState.show(plansUnmarkedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onSaveGoal = { id, input ->
                                    plansViewModel.saveGoal(id, input) {
                                        toastState.show(plansSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onToggleGoalArchive = plansViewModel::toggleGoalArchive,
                                onDeleteGoal = { id ->
                                    plansViewModel.deleteGoal(id) {
                                        toastState.show(plansDeletedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onTransferBetweenGoals = { fromId, toId, amountMinor, comment ->
                                    plansViewModel.transferBetweenGoals(fromId, toId, amountMinor, comment) {
                                        toastState.show(plansTransferredMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onSaveDebt = { id, input, linkedAccId ->
                                    plansViewModel.saveDebt(id, input, linkedAccId) {
                                        toastState.show(plansSavedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onCloseDebtManually = { id, repaidTx ->
                                    plansViewModel.closeDebtManually(id, repaidTx) {
                                        toastState.show(plansClosedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onReopenDebt = { id ->
                                    plansViewModel.reopenDebt(id) {
                                        toastState.show(plansReopenedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onPromoteToDebt = { txId, dir, cp, amount, openedAt, comment ->
                                    plansViewModel.promoteToDebt(txId, dir, cp, amount, openedAt, comment) {
                                        toastState.show(plansPromotedMsg, StrataToastKind.SUCCESS)
                                    }
                                },
                                onDeleteDebt = { id ->
                                    plansViewModel.deleteDebt(id) {
                                        toastState.show(plansDeletedMsg, StrataToastKind.INFO)
                                    }
                                },
                                onOpenQuickAdd = { preset -> quickAddTarget = QuickAddTarget.New(preset) },
                                onEditTransaction = { tx -> quickAddTarget = QuickAddTarget.Edit(tx) }
                            )
                        }
                    }
                }
            }

            LiquidPillBottomBar(
                selectedTab = selectedTab,
                labels = navLabels,
                onTabSelected = { selectedTab = it },
                onQuickAddClick = { quickAddTarget = QuickAddTarget.New() },
                quickAddContentDescription = stringResource(R.string.quick_add_title),
                quickAddModifier = Modifier.spotlightTarget(SpotlightStepId.QUICK_ADD, spotlightRegistry),
                capitalTabModifier = Modifier.spotlightTarget(SpotlightStepId.CAPITAL_TAB, spotlightRegistry),
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            StrataToastHost(
                state = toastState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 116.dp, start = 16.dp, end = 16.dp)
            )

            SpotlightTourOverlay(
                state = tourState,
                registry = spotlightRegistry,
                onNext = {
                    val nextState = tourState.next()
                    tourState = nextState
                    if (!nextState.active) onCompleteTour()
                },
                onPrevious = { tourState = tourState.previous() },
                onSkip = {
                    tourState = tourState.finish()
                    onCompleteTour()
                },
                onDone = {
                    tourState = tourState.finish()
                    onCompleteTour()
                }
            )
        }
    }

    val currentTarget = quickAddTarget
    if (currentTarget != null) {
        val editingTx = (currentTarget as? QuickAddTarget.Edit)?.transaction
        val preset = (currentTarget as? QuickAddTarget.New)?.preset
        ReceiptQuickAddSheet(
            accounts = opsState.accounts,
            accountBalances = opsState.accountBalances,
            accountCurrencies = opsState.accountCurrencies,
            categories = opsState.categories,
            categoryIcons = opsState.categoryIcons,
            goals = opsState.goals,
            debts = opsState.debts,
            baseCurrency = snapshot.baseCurrency,
            locale = currentLocale,
            editingTx = editingTx,
            preset = preset,
            onDismiss = { quickAddTarget = null },
            onSubmit = { editId, input ->
                quickAddTarget = null
                operationsViewModel.saveTransaction(snapshot.userId, editId, input) {
                    toastState.show(
                        if (editId != null) updatedMsg else savedOfflineMsg,
                        StrataToastKind.SUCCESS
                    )
                }
            },
            onDelete = { tx ->
                quickAddTarget = null
                triggerSoftDelete(tx)
            },
            onRequestCreateAccount = {
                quickAddTarget = null
                showCreateAccountDialog = true
            }
        )
    }

    if (showCreateAccountDialog) {
        QuickCreateAccountDialog(
            baseCurrency = snapshot.baseCurrency,
            locale = currentLocale,
            onDismiss = { showCreateAccountDialog = false },
            onCreate = { name, initMinor ->
                showCreateAccountDialog = false
                onQuickAddAccount(name, "debit", snapshot.baseCurrency, initMinor) {
                    toastState.show(savedOfflineMsg, StrataToastKind.SUCCESS)
                }
            }
        )
    }
}

private fun toggleHaptic(enabled: Boolean): StrataHapticType =
    if (enabled) StrataHapticType.TOGGLE_ON else StrataHapticType.TOGGLE_OFF

private fun layoutHaptic(isReset: Boolean): StrataHapticType =
    if (isReset) StrataHapticType.CONFIRM else StrataHapticType.TAB_SWITCH

@Composable
private fun ShellTopBar(
    displayName: String,
    privacyBlur: Boolean,
    syncState: SyncRunState,
    pendingCount: Int,
    onTogglePrivacy: () -> Unit,
    onSyncClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    privacyModifier: Modifier = Modifier,
    settingsModifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            if (displayName.isNotBlank()) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onSyncClick, enabled = syncState !is SyncRunState.Syncing) {
                when {
                    syncState is SyncRunState.Syncing -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.accentBrand
                        )
                    }
                    pendingCount > 0 -> {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = stringResource(R.string.sync_now),
                            tint = colors.accentSecondary
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = stringResource(R.string.sync_now),
                            tint = colors.textSecondary
                        )
                    }
                }
            }
            IconButton(onClick = onTogglePrivacy, modifier = privacyModifier) {
                Icon(
                    imageVector = if (privacyBlur) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(R.string.settings_privacy_blur),
                    tint = if (privacyBlur) colors.accentBrand else colors.textSecondary
                )
            }
            IconButton(onClick = onSettingsClick, modifier = settingsModifier) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                    tint = colors.textSecondary
                )
            }
        }
    }
}

@Composable
internal fun HeroSummaryCard(
    snapshot: OverviewSnapshot,
    accent: AccentPalette,
    locale: AppLocale,
    pendingCount: Int,
    onOpenSettings: () -> Unit = {},
    onOpenCapital: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    val stops = StrataTokens.accent(accent.toTokenKey(), colors.isDark).heroGradientStops.map { Color(it) }
    val gradient = Brush.linearGradient(colors = stops)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.bgSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier =
            Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.overview_net_worth),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (pendingCount > 0) {
                                    Icons.Rounded.CloudUpload
                                } else {
                                    Icons.Rounded.CloudDone
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (pendingCount > 0) {
                                    stringResource(R.string.sync_pending_badge, pendingCount)
                                } else {
                                    stringResource(R.string.sync_synced_badge)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
                AmountText(
                    text = MoneyFormatter.formatMinor(snapshot.netWorthMinor, snapshot.baseCurrency, locale),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                if (snapshot.missingRateCurrencies.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StrataTheme.colors.radarWarn.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, StrataTheme.colors.radarWarn.copy(alpha = 0.7f)),
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onOpenSettings)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.currency_missing_rates_banner,
                                snapshot.missingRateCurrencies.joinToString(", ")
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.overview_safe_to_spend),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        AmountText(
                            text = MoneyFormatter.formatMinor(snapshot.safeToSpendMinor, snapshot.baseCurrency, locale),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                    if (snapshot.creditDebtMinor > 0L) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.overview_credit_debt),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            AmountText(
                                text = MoneyFormatter.formatMinor(
                                    snapshot.creditDebtMinor,
                                    snapshot.baseCurrency,
                                    locale
                                ),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }
                snapshot.creditSummary?.takeIf { it.hasCreditCards }?.let { summary ->
                    HeroCreditCoverageStrip(
                        creditSummary = summary,
                        baseCurrency = snapshot.baseCurrency,
                        locale = locale,
                        onClick = onOpenCapital
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickCreateAccountDialog(
    baseCurrency: String,
    locale: AppLocale,
    onDismiss: () -> Unit,
    onCreate: (name: String, initialMinor: Long) -> Unit
) {
    val colors = StrataTheme.colors
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val invalidAmountMsg = stringResource(R.string.quick_add_invalid_amount)
    val invalidNameMsg = stringResource(R.string.quick_add_invalid_name)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.quick_add_account)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorText = null
                    },
                    label = stringResource(R.string.quick_add_account_name)
                )
                StrataTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorText = null
                    },
                    label = stringResource(R.string.quick_add_initial_balance),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )
                val preview = AmountCalculator.evaluateSignedAmountExpression(amountText.ifBlank { "0" })
                if (preview != null) {
                    Text(
                        text = MoneyFormatter.formatMinor(preview, baseCurrency, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentSecondary
                    )
                }
                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.moneyExpense
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                StrataPrimaryButton(
                    text = stringResource(R.string.common_save),
                    onClick = {
                        val trimmed = name.trim()
                        val initMinor = AmountCalculator.evaluateSignedAmountExpression(amountText.ifBlank { "0" })
                        when {
                            trimmed.isEmpty() -> errorText = invalidNameMsg
                            initMinor == null -> errorText = invalidAmountMsg
                            else -> onCreate(trimmed, initMinor)
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun OverviewTabContent(
    snapshot: OverviewSnapshot,
    storiesState: app.strata.feature.storieswrapped.StoriesUiState,
    accountCurrencies: Map<String, String>,
    accent: AccentPalette,
    locale: AppLocale,
    pendingMutationsCount: Int,
    onOpenWrapped: () -> Unit,
    onOpenStory: (StoryFeedItemDto) -> Unit,
    onCreateAccountClick: () -> Unit,
    onSeeAllTransactions: () -> Unit,
    onEditTransaction: (FinanceTransaction) -> Unit,
    onPeriodModeChange: (OverviewPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onComparisonModeChange: (ComparisonMode) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCapital: () -> Unit = {},
    heroModifier: Modifier = Modifier,
    onUpdateDashboardLayout: (List<DashboardSectionId>, Boolean) -> Unit = { _, _ -> },
    onCategoryClick: (String) -> Unit
) {
    val categoryNames = remember(snapshot.categories) { snapshot.categories.associate { it.id to it.name } }
    val accountNames = remember(snapshot.accounts) { snapshot.accounts.associate { it.id to it.name } }
    var editingLayout by rememberSaveable { mutableStateOf(false) }
    val layoutOrder = snapshot.dashboardLayout
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "overview_stories") {
            StoriesStripRow(
                stories = storiesState.stories,
                wrappedEligibility = storiesState.wrappedEligibility,
                locale = locale,
                onOpenWrapped = onOpenWrapped,
                onOpenStory = onOpenStory
            )
        }
        item(key = "overview_hero") {
            HeroSummaryCard(
                snapshot = snapshot,
                accent = accent,
                locale = locale,
                pendingCount = pendingMutationsCount,
                onOpenSettings = onOpenSettings,
                onOpenCapital = onOpenCapital,
                modifier = heroModifier
            )
        }
        item(key = "overview_layout_toolbar") {
            OverviewLayoutToolbarRow(
                editingLayout = editingLayout,
                onToggleEditing = { editingLayout = !editingLayout },
                onReset = { onUpdateDashboardLayout(DashboardLayoutOrder.DEFAULT, true) }
            )
        }
        items(layoutOrder, key = { "section_${it.wireName}" }) { sectionId ->
            val idx = layoutOrder.indexOf(sectionId)
            val shouldRender =
                editingLayout ||
                    sectionId != DashboardSectionId.RECENT_OPERATIONS ||
                    snapshot.recentTransactions.isNotEmpty()
            if (shouldRender) {
                val sectionContent: @Composable () -> Unit = {
                    when (sectionId) {
                        DashboardSectionId.ANALYTICS_KPIS ->
                            OverviewPeriodKpiCard(
                                snapshot = snapshot,
                                locale = locale,
                                onPeriodModeChange = onPeriodModeChange,
                                onShiftPeriod = onShiftPeriod,
                                onComparisonModeChange = onComparisonModeChange
                            )
                        DashboardSectionId.CASHFLOW_TREND ->
                            OverviewTrendChartCard(
                                snapshot = snapshot,
                                locale = locale
                            )
                        DashboardSectionId.CATEGORY_BREAKDOWN ->
                            OverviewCategoryBreakdownCard(
                                snapshot = snapshot,
                                locale = locale,
                                onCategoryClick = onCategoryClick
                            )
                        DashboardSectionId.ACCOUNTS ->
                            OverviewAccountsSection(
                                snapshot = snapshot,
                                accountCurrencies = accountCurrencies,
                                locale = locale,
                                onCreateAccountClick = onCreateAccountClick,
                                onOpenCapital = onOpenCapital
                            )
                        DashboardSectionId.RECENT_OPERATIONS ->
                            OverviewRecentSection(
                                snapshot = snapshot,
                                categoryNames = categoryNames,
                                accountNames = accountNames,
                                accountCurrencies = accountCurrencies,
                                locale = locale,
                                showEmptyState = editingLayout,
                                onSeeAllTransactions = onSeeAllTransactions,
                                onEditTransaction = onEditTransaction
                            )
                    }
                }
                if (editingLayout) {
                    OverviewEditableSectionContainer(
                        sectionTitle = dashboardSectionTitle(sectionId),
                        isFirst = idx <= 0,
                        isLast = idx == layoutOrder.lastIndex,
                        onMoveUp = {
                            val next = DashboardLayoutOrder.moveBy(layoutOrder, idx, -1)
                            if (next != layoutOrder) onUpdateDashboardLayout(next, false)
                        },
                        onMoveDown = {
                            val next = DashboardLayoutOrder.moveBy(layoutOrder, idx, 1)
                            if (next != layoutOrder) onUpdateDashboardLayout(next, false)
                        },
                        modifier = Modifier.animateItem(),
                        content = sectionContent
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth().animateItem()) {
                        sectionContent()
                    }
                }
            }
        }
    }
}
