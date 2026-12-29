package app.strata.finance

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.strata.core.data.DeltaSyncWorker
import app.strata.core.data.SmartRemindersWorker
import app.strata.core.data.UpdateCheckWorker
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.network.AuthSessionCoordinator
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class StrataApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var preferencesStore: UpdatePreferencesStore

    @Inject
    lateinit var sessionCoordinator: AuthSessionCoordinator

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        UpdateCheckWorker.ensureChannel(this)
        SmartRemindersWorker.ensureChannel(this)
        appScope.launch {
            val prefs = preferencesStore.snapshot()
            UpdateCheckWorker.schedulePeriodic(this@StrataApplication, wifiOnly = prefs.backgroundSyncWifiOnly)
            if (sessionCoordinator.getCurrentSession() != null && prefs.backgroundSyncEnabled) {
                DeltaSyncWorker.schedulePeriodic(
                    context = this@StrataApplication,
                    enabled = true,
                    wifiOnly = prefs.backgroundSyncWifiOnly,
                    intervalHours = prefs.backgroundSyncIntervalHours
                )
            } else {
                DeltaSyncWorker.cancelAll(this@StrataApplication)
            }
            if (sessionCoordinator.getCurrentSession() != null && prefs.smartReminders.enabled) {
                SmartRemindersWorker.schedulePeriodic(this@StrataApplication, enabled = true)
            } else {
                SmartRemindersWorker.cancelAll(this@StrataApplication)
            }
        }
    }
}
