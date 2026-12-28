package app.strata.core.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class UpdateCheckWorker
@AssistedInject
constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val updateRepository: AppUpdateRepository,
    private val preferencesStore: UpdatePreferencesStore
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val outcome = updateRepository.checkForUpdates().getOrElse {
            return if (runAttemptCount < BackgroundSyncPolicy.MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
        if (outcome is UpdateCheckOutcome.UpdateFound) {
            val prefs = preferencesStore.snapshot()
            if (prefs.lastNotifiedVersion != outcome.release.tagName) {
                showUpdateNotification(outcome.release.tagName)
                preferencesStore.markNotifiedVersion(outcome.release.tagName)
            }
        }
        return Result.success()
    }

    private fun showUpdateNotification(tagName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted =
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(appContext)
        val launchIntent =
            appContext.packageManager
                .getLaunchIntentForPackage(appContext.packageName)
                ?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_UPDATES, true)
                }
        val pendingIntent =
            launchIntent?.let {
                PendingIntent.getActivity(
                    appContext,
                    NOTIFICATION_ID,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

        val notification =
            NotificationCompat
                .Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Strata $tagName")
                .setContentText("New version available to download and install")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .build()

        val canNotify =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        if (canNotify) {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "strata_periodic_update_check"
        const val CHANNEL_ID = "strata_updates"
        const val EXTRA_OPEN_UPDATES = "open_updates"
        private const val NOTIFICATION_ID = 1001

        fun ensureChannel(context: Context) {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifications when a new Strata release is published on GitHub"
                }
            manager.createNotificationChannel(channel)
        }

        fun schedulePeriodic(context: Context, wifiOnly: Boolean = false) {
            val constraints = BackgroundSyncPolicy.buildPeriodicConstraints(wifiOnly)
            val request =
                PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                    BackgroundSyncPolicy.UPDATE_CHECK_INTERVAL_HOURS,
                    TimeUnit.HOURS,
                    2,
                    TimeUnit.HOURS
                )
                    .setConstraints(constraints)
                    .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
