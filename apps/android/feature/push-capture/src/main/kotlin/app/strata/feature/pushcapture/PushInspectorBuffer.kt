package app.strata.feature.pushcapture

import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class InspectorEntryStatus {
    PARSED_DRAFT,
    DUPLICATE,
    DECLINED,
    UNRECOGNIZED_BANK_PACKAGE,
    IGNORED_NON_TX
}

data class InspectedNotification(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long,
    val packageName: String,
    val title: String,
    val text: String,
    val detectedBank: BankSource?,
    val status: InspectorEntryStatus,
    val parsedSummary: String? = null,
    val externalHash: String? = null,
    val createdTxId: String? = null
)

/**
 * Strictly local, in-memory ring buffer (max 30 items) for diagnosing bank push/SMS parsing.
 * NEVER synced to Supabase and NEVER receives OTP messages.
 */
@Singleton
class PushInspectorBuffer
@Inject
constructor() {
    private val _entries = MutableStateFlow<List<InspectedNotification>>(emptyList())
    val entries: StateFlow<List<InspectedNotification>> = _entries.asStateFlow()

    fun record(entry: InspectedNotification) {
        if (OtpFilter.isOtp(entry.title, entry.text)) return
        _entries.update { current ->
            (listOf(entry) + current).take(MAX_ENTRIES)
        }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    companion object {
        const val MAX_ENTRIES = 30
    }
}
