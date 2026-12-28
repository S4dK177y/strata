package app.strata.core.data

import app.strata.core.database.PendingMutationEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AtomicDebtSyncTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = true
        }

    private fun debtMutation(
        id: String,
        direction: String = "lent",
        amountMinor: Long = 50000L,
        createdAt: String = "2026-12-28T10:00:00Z",
        operation: String = "upsert",
        counterparty: String = "Алексей"
    ): PendingMutationEntity {
        val payload =
            if (operation == "upsert") {
                json.encodeToString(
                    SyncDebtPayload(
                        direction = direction,
                        counterparty = counterparty,
                        amountMinor = amountMinor,
                        manualRepaidMinor = 0L,
                        openedAt = "2026-12-28",
                        dueDate = "2027-01-15",
                        comment = "",
                        createdAt = createdAt
                    )
                )
            } else {
                null
            }
        return PendingMutationEntity(
            id = "debts:$id",
            entity = "debts",
            entityId = id,
            operation = operation,
            payloadJson = payload,
            updatedAt = createdAt,
            createdAtMs = 100L
        )
    }

    private fun txMutation(
        id: String,
        debtId: String?,
        type: String = "debt_given",
        amountMinor: Long = 50000L,
        createdAt: String = "2026-12-28T10:00:00Z",
        accountFromId: String = "acc-1"
    ): PendingMutationEntity = PendingMutationEntity(
        id = "transactions:$id",
        entity = "transactions",
        entityId = id,
        operation = "upsert",
        payloadJson =
        json.encodeToString(
            SyncTransactionPayload(
                occurredAt = createdAt,
                type = type,
                amountMinor = amountMinor,
                categoryId = null,
                accountFromId = accountFromId,
                accountToId = null,
                goalId = null,
                debtId = debtId,
                recurringPaymentId = null,
                comment = "Заём",
                status = "confirmed",
                source = "android",
                externalHash = null,
                createdAt = createdAt
            )
        ),
        updatedAt = createdAt,
        createdAtMs = 101L
    )

    @Test
    fun `pairs lent and borrowed offline creations and preserves account ordering`() {
        val accMutation =
            PendingMutationEntity(
                id = "accounts:acc-1",
                entity = "accounts",
                entityId = "acc-1",
                operation = "upsert",
                payloadJson = "{}",
                updatedAt = "2026-12-28T09:59:00Z",
                createdAtMs = 1L
            )
        val unrelatedTx = txMutation(id = "tx-other", debtId = null, type = "expense", amountMinor = 1500L)
        val batch =
            sortMutationsForPush(
                listOf(
                    accMutation,
                    debtMutation(id = "d-lent", direction = "lent", amountMinor = 50000L),
                    debtMutation(id = "d-bor", direction = "borrowed", amountMinor = 90000L),
                    txMutation(id = "tx-lent", debtId = "d-lent", type = "debt_given", amountMinor = 50000L),
                    txMutation(id = "tx-bor", debtId = "d-bor", type = "debt_borrowed", amountMinor = 90000L),
                    unrelatedTx
                )
            )

        val partitioned = partitionBatchWithAtomicDebtPairs(batch, json)
        assertEquals(listOf("accounts:acc-1"), partitioned.beforeAtomic.map { it.id })
        assertEquals(listOf("transactions:tx-other"), partitioned.afterAtomic.map { it.id })
        assertEquals(2, partitioned.atomicPairs.size)
        assertEquals("debt_given", partitioned.atomicPairs[0].request.type)
        assertEquals("d-lent", partitioned.atomicPairs[0].request.debtId)
        assertEquals("debt_borrowed", partitioned.atomicPairs[1].request.type)
        assertEquals("d-bor", partitioned.atomicPairs[1].request.debtId)
    }

    @Test
    fun `does not pair repayments edited debts deleted debts mismatched amounts or multiple txs`() {
        val batch =
            sortMutationsForPush(
                listOf(
                    // Repayment type
                    debtMutation(id = "d-repay", direction = "lent", amountMinor = 5000L),
                    txMutation(id = "tx-repay", debtId = "d-repay", type = "debt_received_back", amountMinor = 5000L),
                    // Different createdAt (edited existing debt)
                    debtMutation(id = "d-old", createdAt = "2026-12-01T10:00:00Z"),
                    txMutation(id = "tx-old", debtId = "d-old", createdAt = "2026-12-28T10:00:00Z"),
                    // Deleted debt
                    debtMutation(id = "d-del", operation = "delete"),
                    txMutation(id = "tx-del", debtId = "d-del"),
                    // Amount mismatch
                    debtMutation(id = "d-amt", amountMinor = 10000L),
                    txMutation(id = "tx-amt", debtId = "d-amt", amountMinor = 9000L),
                    // Multiple transactions linked to same debt
                    debtMutation(id = "d-multi", amountMinor = 7000L),
                    txMutation(id = "tx-m1", debtId = "d-multi", amountMinor = 7000L),
                    txMutation(id = "tx-m2", debtId = "d-multi", amountMinor = 7000L)
                )
            )

        val partitioned = partitionBatchWithAtomicDebtPairs(batch, json)
        assertTrue(partitioned.atomicPairs.isEmpty())
        assertEquals(5, partitioned.beforeAtomic.size)
        assertEquals(6, partitioned.afterAtomic.size)
    }
}
