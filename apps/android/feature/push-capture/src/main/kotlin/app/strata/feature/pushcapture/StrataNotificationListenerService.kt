package app.strata.feature.pushcapture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class StrataNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName.orEmpty()
        if (pkg.isBlank() || pkg == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val regularText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val text = bigText.ifBlank { regularText }
        if (title.isBlank() && text.isBlank()) return

        // Hard OTP barrier synchronously before launching coroutine or touching any buffer.
        if (OtpFilter.isOtp(title, text)) return

        val timestampMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val entryPoint =
            EntryPointAccessors.fromApplication(applicationContext, PushCaptureEntryPoint::class.java)

        serviceScope.launch {
            runCatching {
                entryPoint.processor().processIncomingNotification(
                    packageName = pkg,
                    title = title,
                    text = text,
                    timestampMs = timestampMs
                )
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
