package app.strata.core.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.strata.core.network.AuthSessionCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class DeltaSyncWorker
@AssistedInject
constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val syncEngine: DeltaSyncEngine,
    private val preferencesStore: UpdatePreferencesStore,
    private val sessionCoordinator: AuthSessionCoordinator,
    private val widgetRefreshTrigger: WidgetRefreshTrigger
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val isImmediate = inputData.getBoolean(KEY_IS_IMMEDIATE, false)
        if (sessionCoordinator.getCurrentSession() == null) {
            cancelPeriodic(applicationContext)
            return Result.success()
        }
        if (!isImmediate && !preferencesStore.snapshot().backgroundSyncEnabled) {
            cancelPeriodic(applicationContext)
            return Result.success()
        }

        return syncEngine.syncNow(triggerAccrual = true).fold(
            onSuccess = {
                runCatching { widgetRefreshTrigger.refreshAll() }
                Result.success()
            },
            onFailure = { error ->
                when (BackgroundSyncPolicy.classifySyncFailure(error, runAttemptCount)) {
                    WorkFailureDecision.SUCCESS_SKIP -> Result.success()
                    WorkFailureDecision.RETRY -> Result.retry()
                    WorkFailureDecision.FAILURE -> Result.failure()
                }
            }
        )
    }

    companion object {
        const val PERIODIC_WORK_NAME = "strata_periodic_delta_sync"
        const val IMMEDIATE_WORK_NAME = "strata_immediate_delta_sync"
        private const val KEY_IS_IMMEDIATE = "is_immediate"

        fun schedulePeriodic(
            context: Context,
            enabled: Boolean = true,
            wifiOnly: Boolean = false,
            intervalHours: Int = BackgroundSyncPolicy.DEFAULT_INTERVAL_HOURS
        ) {
            if (!enabled) {
                cancelPeriodic(context)
                return
            }
            val safeHours = BackgroundSyncPolicy.normalizeIntervalHours(intervalHours).toLong()
            val constraints = BackgroundSyncPolicy.buildPeriodicConstraints(wifiOnly)
            val request =
                PeriodicWorkRequestBuilder<DeltaSyncWorker>(safeHours, TimeUnit.HOURS, 1, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueImmediate(context: Context) {
            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            val request =
                OneTimeWorkRequestBuilder<DeltaSyncWorker>()
                    .setInputData(workDataOf(KEY_IS_IMMEDIATE to true))
                    .setConstraints(constraints)
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
        }

        fun cancelAll(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }
    }
}
