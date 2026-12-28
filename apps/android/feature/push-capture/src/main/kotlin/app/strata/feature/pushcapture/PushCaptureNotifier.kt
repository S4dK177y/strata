package app.strata.feature.pushcapture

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
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.finance.TransactionType
import app.strata.core.model.AppLocale
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PushCaptureNotifier
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.push_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.push_channel_desc)
                enableVibration(true)
            }
        manager.createNotificationChannel(channel)
    }

    fun showDraftNotification(
        txId: String,
        bank: BankSource,
        type: TransactionType,
        amountMinor: Long,
        currency: String,
        merchant: String,
        accountLabel: String?,
        categoryName: String?,
        privacyBlur: Boolean
    ) {
        if (!canPostNotifications()) return
        ensureChannel()

        val notificationId = notificationIdFor(txId)
        val isRu = Locale.getDefault().language.startsWith("ru")
        val bankLabel = if (isRu) bank.displayNameRu else bank.displayNameEn

        val sign =
            when (type) {
                TransactionType.EXPENSE -> "−"
                TransactionType.INCOME, TransactionType.PASSIVE_INCOME -> "+"
                else -> ""
            }
        val titleText =
            if (privacyBlur) {
                context.getString(R.string.push_notif_title_hidden, bankLabel)
            } else {
                val appLocale = if (isRu) AppLocale.RU else AppLocale.EN
                val formatted = MoneyFormatter.formatMinor(amountMinor, currency, appLocale, showSign = false)
                context.getString(R.string.push_notif_title_amount, "$sign$formatted")
            }

        val bodyText =
            if (privacyBlur) {
                context.getString(R.string.push_notif_body_hidden)
            } else {
                buildList {
                    if (merchant.isNotBlank()) add(merchant)
                    if (!accountLabel.isNullOrBlank()) add(accountLabel)
                    if (!categoryName.isNullOrBlank()) add(categoryName)
                }.ifEmpty { listOf(bankLabel) }.joinToString(" · ")
            }

        val confirmIntent =
            Intent(context, DraftNotificationActionReceiver::class.java).apply {
                action = ACTION_CONFIRM_DRAFT
                putExtra(EXTRA_TX_ID, txId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
        val confirmPending =
            PendingIntent.getBroadcast(
                context,
                notificationId,
                confirmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        val editIntent =
            Intent(ACTION_EDIT_DRAFT).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_EDIT_TX_ID, txId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        val editPending =
            PendingIntent.getActivity(
                context,
                notificationId + 1,
                editIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        val notification =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setContentTitle(titleText)
                .setContentText(bodyText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setContentIntent(editPending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(
                    if (privacyBlur) {
                        NotificationCompat.VISIBILITY_PRIVATE
                    } else {
                        NotificationCompat.VISIBILITY_PUBLIC
                    }
                )
                .addAction(
                    0,
                    context.getString(R.string.push_action_confirm),
                    confirmPending
                )
                .addAction(
                    0,
                    context.getString(R.string.push_action_edit),
                    editPending
                )
                .build()

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    fun cancel(notificationId: Int) {
        if (notificationId == 0) return
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    fun cancelForTx(txId: String) {
        cancel(notificationIdFor(txId))
    }

    private fun canPostNotifications(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private fun notificationIdFor(txId: String): Int = (txId.hashCode() and 0x0FFFFFFF).coerceAtLeast(1000)

    companion object {
        const val CHANNEL_ID = "strata_push_drafts"
        const val ACTION_CONFIRM_DRAFT = "app.strata.feature.pushcapture.ACTION_CONFIRM_DRAFT"
        const val ACTION_EDIT_DRAFT = "app.strata.finance.action.EDIT_DRAFT"
        const val EXTRA_TX_ID = "extra_tx_id"
        const val EXTRA_EDIT_TX_ID = "extra_edit_tx_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
