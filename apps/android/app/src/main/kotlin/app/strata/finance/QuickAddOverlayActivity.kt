package app.strata.finance

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.data.AuthGateState
import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.toFinance
import app.strata.core.designsystem.StrataTheme
import app.strata.core.finance.FinanceTransaction
import app.strata.core.model.AppLocale
import app.strata.core.model.QuickAddPreset
import app.strata.core.security.PrivacyFlagHelper
import app.strata.feature.auth.AppLockScreen
import app.strata.feature.operations.OperationsViewModel
import app.strata.feature.operations.R as OpsR
import app.strata.feature.operations.ReceiptQuickAddSheet
import app.strata.feature.pushcapture.PushCaptureNotifier
import app.strata.feature.widgets.StrataWidgetIntents
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Lightweight translucent overlay Activity launched by Widgets, Quick Settings Tile, App Shortcuts,
 * and interactive push notification "[Edit]" action for instant (<0.5s) transaction entry.
 */
@AndroidEntryPoint
class QuickAddOverlayActivity : AppCompatActivity() {
    @Inject lateinit var financeRepository: FinanceLocalRepository

    @Inject lateinit var pushNotifier: PushCaptureNotifier

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        mainViewModel.bootstrap()

        val editTxId = intent?.getStringExtra(PushCaptureNotifier.EXTRA_EDIT_TX_ID)?.takeIf { it.isNotBlank() }
        val notifId = intent?.getIntExtra(PushCaptureNotifier.EXTRA_NOTIFICATION_ID, 0) ?: 0
        val presetTypeWire = intent?.getStringExtra(StrataWidgetIntents.EXTRA_PRESET_TYPE)?.takeIf { it.isNotBlank() }
        val preset =
            if (editTxId == null && presetTypeWire != null) {
                QuickAddPreset(typeWireName = presetTypeWire)
            } else {
                null
            }

        setContent {
            val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
            val gateState by mainViewModel.gateState.collectAsStateWithLifecycle()
            val isLocked by mainViewModel.isLocked.collectAsStateWithLifecycle()
            val opsViewModel: OperationsViewModel = hiltViewModel()
            val opsState by opsViewModel.uiState.collectAsStateWithLifecycle()

            var editingTx by remember(editTxId) { mutableStateOf<FinanceTransaction?>(null) }
            var loadedInitialData by remember(editTxId) { mutableStateOf(false) }

            LaunchedEffect(editTxId) {
                financeRepository.accounts.first()
                if (editTxId != null) {
                    editingTx = financeRepository.getTransactionEntityById(editTxId)?.toFinance()
                }
                loadedInitialData = true
            }

            LaunchedEffect(prefs.privacyBlur, isLocked) {
                PrivacyFlagHelper.applyFlagSecure(window, prefs.privacyBlur || isLocked)
            }

            val locale =
                remember {
                    val tag = resources.configuration.locales[0]?.language
                    AppLocale.fromWireName(tag)
                }
            val savedToast = stringResource(OpsR.string.ops_saved_toast)
            val updatedToast = stringResource(OpsR.string.ops_updated_toast)
            val deletedToast = stringResource(OpsR.string.ops_deleted_toast)

            StrataTheme(
                themeMode = prefs.themeMode,
                accent = prefs.accentPalette,
                privacyBlur = prefs.privacyBlur
            ) {
                Box(
                    modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finish() }
                ) {
                    when {
                        isLocked && gateState !is AuthGateState.Unauthenticated -> {
                            AppLockScreen()
                        }

                        gateState is AuthGateState.Unauthenticated ||
                            gateState is AuthGateState.NeedsInvite ||
                            gateState is AuthGateState.NeedsMfa ||
                            gateState is AuthGateState.NeedsOnboarding -> {
                            LaunchedEffect(Unit) {
                                Toast.makeText(
                                    this@QuickAddOverlayActivity,
                                    getString(R.string.overlay_sign_in_required),
                                    Toast.LENGTH_SHORT
                                ).show()
                                startActivity(StrataWidgetIntents.openAppIntent(this@QuickAddOverlayActivity))
                                finish()
                            }
                        }

                        gateState is AuthGateState.Authenticated &&
                            loadedInitialData &&
                            (opsState.accounts.isNotEmpty() || editingTx != null) -> {
                            val userId = (gateState as AuthGateState.Authenticated).profile.id
                            val baseCurrency = (gateState as AuthGateState.Authenticated).profile.baseCurrency
                            ReceiptQuickAddSheet(
                                accounts = opsState.accounts,
                                accountBalances = opsState.accountBalances,
                                accountCurrencies = opsState.accountCurrencies,
                                categories = opsState.categories,
                                categoryIcons = opsState.categoryIcons,
                                goals = opsState.goals,
                                debts = opsState.debts,
                                baseCurrency = baseCurrency,
                                locale = locale,
                                editingTx = editingTx,
                                preset = preset,
                                onDismiss = { finish() },
                                onSubmit = { id, input ->
                                    opsViewModel.saveTransaction(userId, id, input) {
                                        if (notifId != 0) pushNotifier.cancel(notifId)
                                        if (id != null) pushNotifier.cancelForTx(id)
                                        Toast.makeText(
                                            this@QuickAddOverlayActivity,
                                            if (id != null) updatedToast else savedToast,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        finish()
                                    }
                                },
                                onDelete = { tx ->
                                    opsViewModel.softDelete(tx.id) {
                                        if (notifId != 0) pushNotifier.cancel(notifId)
                                        pushNotifier.cancelForTx(tx.id)
                                        Toast.makeText(
                                            this@QuickAddOverlayActivity,
                                            deletedToast,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        finish()
                                    }
                                },
                                onRequestCreateAccount = {
                                    startActivity(StrataWidgetIntents.openAppIntent(this@QuickAddOverlayActivity))
                                    finish()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
