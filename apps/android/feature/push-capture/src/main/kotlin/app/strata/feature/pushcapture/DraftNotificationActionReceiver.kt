package app.strata.feature.pushcapture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DraftNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PushCaptureNotifier.ACTION_CONFIRM_DRAFT) return
        val txId = intent.getStringExtra(PushCaptureNotifier.EXTRA_TX_ID).orEmpty()
        val notificationId = intent.getIntExtra(PushCaptureNotifier.EXTRA_NOTIFICATION_ID, 0)
        if (txId.isBlank()) return

        val pendingResult = goAsync()
        val entryPoint =
            EntryPointAccessors.fromApplication(context.applicationContext, PushCaptureEntryPoint::class.java)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val confirmed = entryPoint.financeRepository().confirmDraftTransactionOffline(txId)
                if (confirmed) {
                    entryPoint.notifier().cancel(notificationId)
                    runCatching { entryPoint.widgetRefreshTrigger().refreshAll() }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
