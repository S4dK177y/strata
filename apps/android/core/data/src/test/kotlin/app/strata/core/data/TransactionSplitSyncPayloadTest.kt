package app.strata.core.data

import app.strata.core.database.TransactionSplitEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionSplitSyncPayloadTest {
    @Test
    fun encodesTransactionSplitPayloadWithStrictMinorUnits() {
        val entity =
            TransactionSplitEntity(
                id = "sp-1",
                userId = "user-1",
                transactionId = "tx-1",
                categoryId = "cat-1",
                amountMinor = 35_000L,
                comment = "Apples",
                createdAt = "2026-12-29T10:00:00Z",
                updatedAt = "2026-12-29T10:00:00Z",
                deletedAt = null
            )
        val obj = Json.parseToJsonElement(encodeTransactionSplitPayload(entity)).jsonObject
        assertEquals("tx-1", obj["transaction_id"]!!.jsonPrimitive.content)
        assertEquals("cat-1", obj["category_id"]!!.jsonPrimitive.content)
        assertEquals(35_000L, obj["amount_minor"]!!.jsonPrimitive.long)
        assertEquals("Apples", obj["comment"]!!.jsonPrimitive.content)
        assertNull(obj["deleted_at"])
    }
}
