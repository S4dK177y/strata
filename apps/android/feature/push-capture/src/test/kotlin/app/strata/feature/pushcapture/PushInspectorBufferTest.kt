package app.strata.feature.pushcapture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PushInspectorBufferTest {
    @Test
    fun keepsAtMost30ItemsAndBlocksOtpAndClears() {
        val buffer = PushInspectorBuffer()
        repeat(35) { idx ->
            buffer.record(
                InspectedNotification(
                    timestampMs = idx.toLong(),
                    packageName = "ru.sberbankmobile",
                    title = "900",
                    text = "Покупка ${idx + 100}р Магазин $idx",
                    detectedBank = BankSource.SBER,
                    status = InspectorEntryStatus.PARSED_DRAFT
                )
            )
        }
        assertEquals(PushInspectorBuffer.MAX_ENTRIES, buffer.entries.value.size)
        assertEquals(34L, buffer.entries.value.first().timestampMs)

        // Attempt to record OTP — must be silently dropped
        buffer.record(
            InspectedNotification(
                timestampMs = 999L,
                packageName = "ru.sberbankmobile",
                title = "900",
                text = "Никому не сообщайте код 123456 для входа",
                detectedBank = BankSource.SBER,
                status = InspectorEntryStatus.IGNORED_NON_TX
            )
        )
        assertEquals(34L, buffer.entries.value.first().timestampMs)

        buffer.clear()
        assertTrue(buffer.entries.value.isEmpty())
    }
}
