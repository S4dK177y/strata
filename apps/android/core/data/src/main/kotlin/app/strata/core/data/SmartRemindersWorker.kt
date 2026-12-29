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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.strata.core.finance.BalancesEngine
import app.strata.core.network.AuthSessionCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

@HiltWorker
class SmartRemindersWorker
@AssistedInject
constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val financeRepository: FinanceLocalRepository,
    private val preferencesStore: UpdatePreferencesStore,
    private val sessionCoordinator: AuthSessionCoordinator
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (sessionCoordinator.getCurrentSession() == null) {
            cancelAll(appContext)
            return Result.success()
        }
        val prefs = preferencesStore.snapshot()
        val settings = prefs.smartReminders
        if (!settings.enabled) {
            cancelPeriodic(appContext)
            return Result.success()
        }
        val ignoreQuiet = inputData.getBoolean(KEY_IGNORE_QUIET_HOURS, false)
        if (!ignoreQuiet && SmartRemindersPlanner.isInQuietHours(LocalTime.now().hour, settings)) {
            return Result.success()
        }
        if (!hasNotificationPermission(appContext)) {
            return Result.success()
        }

        val accounts = financeRepository.accounts.first()
        val transactions = financeRepository.transactions.first()
        val recurringPayments = financeRepository.recurringPayments.first()
        val recurringMarks = financeRepository.recurringPaymentMarks.first()
        val savingsRules = financeRepository.savingsRules.first()
        val balances = BalancesEngine.computeAllAccountBalances(accounts, transactions)

        val reminders =
            SmartRemindersPlanner.planReminders(
                SmartRemindersInput(
                    today = LocalDate.now(),
                    accounts = accounts,
                    balances = balances,
                    recurringPayments = recurringPayments,
                    recurringMarks = recurringMarks,
                    transactions = transactions,
                    savingsRules = savingsRules,
                    settings = settings,
                    alreadySentKeys = prefs.sentReminderKeys
                )
            )
        if (reminders.isEmpty()) return Result.success()

        ensureChannel(appContext)
        val isRu = Locale.getDefault().language.equals("ru", ignoreCase = true)
        reminders.forEach { reminder ->
            postReminderNotification(reminder, isRu, prefs.privacyBlur)
        }
        preferencesStore.recordSentReminderKeys(reminders.map { it.dedupKey }.toSet())
        return Result.success()
    }

    private fun postReminderNotification(reminder: PlannedReminder, isRu: Boolean, privacyBlur: Boolean) {
        if (!hasNotificationPermission(appContext)) return
        val (title, body) = formatCopy(reminder, isRu, privacyBlur)
        val notifId = BASE_NOTIFICATION_ID + (reminder.dedupKey.hashCode() and 0x7FFF)
        val targetTab =
            when (reminder.kind) {
                SmartReminderKind.RECURRING_DUE -> "plans"
                SmartReminderKind.CREDIT_PAYMENT_DUE,
                SmartReminderKind.CREDIT_GRACE_END,
                SmartReminderKind.PROMO_RATE_EXPIRING -> "capital"
            }
        val launchIntent =
            appContext.packageManager
                .getLaunchIntentForPackage(appContext.packageName)
                ?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_TAB, targetTab)
                }
        val pendingIntent =
            launchIntent?.let {
                PendingIntent.getActivity(
                    appContext,
                    notifId,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
        val notification =
            NotificationCompat
                .Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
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
            NotificationManagerCompat.from(appContext).notify(notifId, notification)
        }
    }

    private fun formatCopy(reminder: PlannedReminder, isRu: Boolean, privacyBlur: Boolean): Pair<String, String> {
        val whenLabel =
            when (reminder.daysLeft) {
                0 -> if (isRu) "сегодня" else "today"
                1 -> if (isRu) "завтра" else "tomorrow"
                else -> if (isRu) "через ${reminder.daysLeft} дн." else "in ${reminder.daysLeft} days"
            }
        val amountText =
            reminder.amountMinor?.let {
                SmartRemindersPlanner.formatAmountOrMask(it, reminder.currency ?: "RUB", privacyBlur)
            }
        return when (reminder.kind) {
            SmartReminderKind.RECURRING_DUE -> {
                val title = if (isRu) "Платёж: ${reminder.targetName}" else "Upcoming bill: ${reminder.targetName}"
                val amt = amountText?.let { " · $it" }.orEmpty()
                val body =
                    if (isRu) {
                        "Срок $whenLabel (${reminder.dueDate})$amt"
                    } else {
                        "Due $whenLabel (${reminder.dueDate})$amt"
                    }
                title to body
            }
            SmartReminderKind.CREDIT_PAYMENT_DUE -> {
                val title = if (isRu) "Кредитка: ${reminder.targetName}" else "Credit card: ${reminder.targetName}"
                val amt = amountText?.let { " · $it" }.orEmpty()
                val body =
                    if (isRu) {
                        "Платёж $whenLabel (${reminder.dueDate})$amt"
                    } else {
                        "Payment due $whenLabel (${reminder.dueDate})$amt"
                    }
                title to body
            }
            SmartReminderKind.CREDIT_GRACE_END -> {
                val title = if (isRu) "Грейс-период: ${reminder.targetName}" else "Grace period: ${reminder.targetName}"
                val amt = amountText?.let { " · $it" }.orEmpty()
                val body =
                    if (isRu) {
                        "Заканчивается $whenLabel (${reminder.dueDate})$amt"
                    } else {
                        "Ends $whenLabel (${reminder.dueDate})$amt"
                    }
                title to body
            }
            SmartReminderKind.PROMO_RATE_EXPIRING -> {
                val title = if (isRu) "Промо-ставка: ${reminder.targetName}" else "Promo rate: ${reminder.targetName}"
                val rateStr = reminder.ratePercent?.let { String.format(Locale.US, "%.1f%%", it) }.orEmpty()
                val body =
                    if (isRu) {
                        "Ставка $rateStr истекает $whenLabel (${reminder.dueDate})"
                    } else {
                        "Rate $rateStr expires $whenLabel (${reminder.dueDate})"
                    }
                title to body
            }
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "strata_smart_reminders_periodic"
        const val IMMEDIATE_WORK_NAME = "strata_smart_reminders_now"
        const val CHANNEL_ID = "strata_smart_reminders"
        const val EXTRA_OPEN_TAB = "open_tab"
        private const val KEY_IGNORE_QUIET_HOURS = "ignore_quiet_hours"
        private const val BASE_NOTIFICATION_ID = 2100

        private fun hasNotificationPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

        fun ensureChannel(context: Context) {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    "Smart Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Local reminders for bills, credit due dates, and promo rates (0 GMS)"
                }
            manager.createNotificationChannel(channel)
        }

        fun schedulePeriodic(context: Context, enabled: Boolean) {
            if (!enabled) {
                cancelPeriodic(context)
                return
            }
            val constraints =
                Constraints
                    .Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
            val request =
                PeriodicWorkRequestBuilder<SmartRemindersWorker>(
                    SmartRemindersPlanner.PERIODIC_INTERVAL_HOURS,
                    TimeUnit.HOURS,
                    1,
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

        fun enqueueImmediateCheck(context: Context, ignoreQuietHours: Boolean = true) {
            val request =
                OneTimeWorkRequestBuilder<SmartRemindersWorker>()
                    .setInputData(workDataOf(KEY_IGNORE_QUIET_HOURS to ignoreQuietHours))
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        fun cancelAll(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            wm.cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }
    }
}
