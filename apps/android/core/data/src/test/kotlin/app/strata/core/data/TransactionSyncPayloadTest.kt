package app.strata.core.data

import app.strata.core.database.PendingMutationEntity
import app.strata.core.network.NetworkModule
import app.strata.core.network.SyncMutationDto
import java.time.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionSyncPayloadTest {
    @Test
    fun transactionPayloadEncodesExplicitNullsForClearedForeignKeys() {
        val raw =
            syncPayloadJson.encodeToString(
                SyncTransactionPayload(
                    occurredAt = "2026-12-28T10:00:00Z",
                    type = "expense",
                    amountMinor = 69_000L,
                    categoryId = null,
                    accountFromId = "11111111-1111-1111-1111-111111111111",
                    accountToId = null,
                    goalId = null,
                    debtId = null,
                    recurringPaymentId = null,
                    comment = "Coffee",
                    status = "confirmed",
                    source = "android",
                    externalHash = null,
                    createdAt = "2026-12-28T10:00:00Z"
                )
            )
        val wireJson = NetworkModule.provideJson()
        val parsed = wireJson.parseToJsonElement(raw).jsonObject
        assertEquals(JsonNull, parsed["category_id"])
        assertEquals(JsonNull, parsed["account_to_id"])
        assertEquals(JsonNull, parsed["goal_id"])
        assertEquals(JsonNull, parsed["debt_id"])
        assertEquals(JsonNull, parsed["recurring_payment_id"])
        assertEquals(JsonNull, parsed["external_hash"])

        val dto =
            SyncMutationDto(
                entity = "transactions",
                operation = "upsert",
                id = "22222222-2222-2222-2222-222222222222",
                updatedAt = "2026-12-28T10:05:00Z",
                payload = parsed
            )
        val encodedDto = wireJson.encodeToString(dto)
        assertTrue(encodedDto.contains("\"category_id\":null"))
        assertTrue(encodedDto.contains("\"external_hash\":null"))
    }

    @Test
    fun transactionPayloadPreservesNonNullExternalHash() {
        val raw =
            syncPayloadJson.encodeToString(
                SyncTransactionPayload(
                    occurredAt = "2026-12-28T10:00:00Z",
                    type = "passive_income",
                    amountMinor = 12_345L,
                    categoryId = null,
                    accountFromId = "11111111-1111-1111-1111-111111111111",
                    accountToId = null,
                    goalId = null,
                    debtId = null,
                    recurringPaymentId = null,
                    comment = "Interest",
                    status = "confirmed",
                    source = "web",
                    externalHash = "accrue:rule1:2026-12",
                    createdAt = "2026-12-28T10:00:00Z"
                )
            )
        assertTrue(raw.contains("\"external_hash\":\"accrue:rule1:2026-12\""))
    }

    @Test
    fun deleteMutationOmitsPayloadFieldOnWire() {
        val wireJson = NetworkModule.provideJson()
        val deleteDto =
            SyncMutationDto(
                entity = "transactions",
                operation = "delete",
                id = "22222222-2222-2222-2222-222222222222",
                updatedAt = "2026-12-28T10:10:00Z",
                payload = null
            )
        val encoded = wireJson.encodeToString(deleteDto)
        assertFalse(encoded.contains("\"payload\""))
    }

    @Test
    fun nextMonotonicUpdatedAtAdvancesPastClockSkew() {
        val serverFuture = "2026-12-28T12:00:00.500Z"
        val laggingClock = Instant.parse("2026-12-28T11:59:59.000Z")
        assertEquals("2026-12-28T12:00:00.501Z", nextMonotonicUpdatedAt(serverFuture, laggingClock))

        val normalClock = Instant.parse("2026-12-28T12:00:01.000Z")
        assertEquals("2026-12-28T12:00:01Z", nextMonotonicUpdatedAt(serverFuture, normalClock))

        val equalClock = Instant.parse("2026-12-28T12:00:00.500Z")
        assertEquals("2026-12-28T12:00:00.501Z", nextMonotonicUpdatedAt(serverFuture, equalClock))
    }

    @Test
    fun debtsSortBeforeTransactionsForSyncPush() {
        val mutations =
            listOf(
                PendingMutationEntity("tx-1", "transactions", "tx-1", "upsert", "{}", "2026-12-28T10:00:00Z", 1L),
                PendingMutationEntity("debt-1", "debts", "debt-1", "upsert", "{}", "2026-12-28T10:00:00Z", 2L)
            )
        assertEquals(listOf("debts", "transactions"), sortMutationsForPush(mutations).map { it.entity })
    }
}
