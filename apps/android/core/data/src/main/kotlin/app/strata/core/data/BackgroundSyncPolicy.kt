package app.strata.core.data

import androidx.work.Constraints
import androidx.work.NetworkType
import app.strata.core.network.StrataApiException

enum class WorkFailureDecision {
    SUCCESS_SKIP,
    RETRY,
    FAILURE
}

object BackgroundSyncPolicy {
    val ALLOWED_INTERVAL_HOURS: List<Int> = listOf(6, 12, 24)
    const val DEFAULT_INTERVAL_HOURS: Int = 6
    const val UPDATE_CHECK_INTERVAL_HOURS: Long = 24L
    const val MAX_RETRY_ATTEMPTS: Int = 3

    fun normalizeIntervalHours(hours: Int): Int = if (hours in ALLOWED_INTERVAL_HOURS) hours else DEFAULT_INTERVAL_HOURS

    fun buildPeriodicConstraints(wifiOnly: Boolean): Constraints = Constraints
        .Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    fun classifySyncFailure(error: Throwable, runAttemptCount: Int): WorkFailureDecision {
        if (error is StrataApiException && (error.statusCode == 401 || error.statusCode == 403)) {
            return WorkFailureDecision.SUCCESS_SKIP
        }
        return if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
            WorkFailureDecision.RETRY
        } else {
            WorkFailureDecision.FAILURE
        }
    }
}
