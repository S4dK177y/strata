package app.strata.core.data

import androidx.work.NetworkType
import app.strata.core.network.StrataApiException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundSyncPolicyTest {
    @Test
    fun `normalizeIntervalHours accepts 6, 12, 24 and falls back to 6`() {
        assertEquals(6, BackgroundSyncPolicy.normalizeIntervalHours(6))
        assertEquals(12, BackgroundSyncPolicy.normalizeIntervalHours(12))
        assertEquals(24, BackgroundSyncPolicy.normalizeIntervalHours(24))
        assertEquals(6, BackgroundSyncPolicy.normalizeIntervalHours(0))
        assertEquals(6, BackgroundSyncPolicy.normalizeIntervalHours(1))
        assertEquals(6, BackgroundSyncPolicy.normalizeIntervalHours(99))
    }

    @Test
    fun `buildPeriodicConstraints respects wifiOnly and always requires battery not low`() {
        val anyNetwork = BackgroundSyncPolicy.buildPeriodicConstraints(wifiOnly = false)
        assertEquals(NetworkType.CONNECTED, anyNetwork.requiredNetworkType)
        assertTrue(anyNetwork.requiresBatteryNotLow())

        val wifiOnly = BackgroundSyncPolicy.buildPeriodicConstraints(wifiOnly = true)
        assertEquals(NetworkType.UNMETERED, wifiOnly.requiredNetworkType)
        assertTrue(wifiOnly.requiresBatteryNotLow())
    }

    @Test
    fun `classifySyncFailure skips auth errors and caps transient retries`() {
        assertEquals(
            WorkFailureDecision.SUCCESS_SKIP,
            BackgroundSyncPolicy.classifySyncFailure(StrataApiException(401, "UNAUTHORIZED", "expired"), 0)
        )
        assertEquals(
            WorkFailureDecision.SUCCESS_SKIP,
            BackgroundSyncPolicy.classifySyncFailure(StrataApiException(403, "FORBIDDEN", "denied"), 0)
        )
        assertEquals(
            WorkFailureDecision.RETRY,
            BackgroundSyncPolicy.classifySyncFailure(IOException("offline"), 0)
        )
        assertEquals(
            WorkFailureDecision.RETRY,
            BackgroundSyncPolicy.classifySyncFailure(IOException("offline"), 2)
        )
        assertEquals(
            WorkFailureDecision.FAILURE,
            BackgroundSyncPolicy.classifySyncFailure(IOException("offline"), 3)
        )
        assertEquals(
            WorkFailureDecision.RETRY,
            BackgroundSyncPolicy.classifySyncFailure(StrataApiException(500, "SERVER_ERROR", "boom"), 1)
        )
    }
}
