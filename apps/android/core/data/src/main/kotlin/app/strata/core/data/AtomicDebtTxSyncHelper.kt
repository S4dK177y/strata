package app.strata.core.data

import app.strata.core.database.PendingMutationEntity
import app.strata.core.network.TransactionWithDebtCreateRequestDto
import app.strata.core.network.TransactionWithDebtDebtInputDto
import kotlinx.serialization.json.Json

internal data class AtomicDebtTxPair(
    val debtMutation: PendingMutationEntity,
    val txMutation: PendingMutationEntity,
    val request: TransactionWithDebtCreateRequestDto
)

internal data class PartitionedPushBatch(
    val beforeAtomic: List<PendingMutationEntity>,
    val atomicPairs: List<AtomicDebtTxPair>,
    val afterAtomic: List<PendingMutationEntity>
)

internal fun partitionBatchWithAtomicDebtPairs(
    sortedBatch: List<PendingMutationEntity>,
    json: Json
): PartitionedPushBatch {
    val debtUpsertsById = mutableMapOf<String, Pair<PendingMutationEntity, SyncDebtPayload>>()
    for (mutation in sortedBatch) {
        if (mutation.entity == "debts" && mutation.operation == "upsert" && !mutation.payloadJson.isNullOrBlank()) {
            val payload = runCatching { json.decodeFromString<SyncDebtPayload>(mutation.payloadJson!!) }.getOrNull()
            if (payload != null) {
                debtUpsertsById[mutation.entityId] = mutation to payload
            }
        }
    }

    if (debtUpsertsById.isEmpty()) {
        val before = sortedBatch.filter { it.entity != "transactions" }
        val after = sortedBatch.filter { it.entity == "transactions" }
        return PartitionedPushBatch(beforeAtomic = before, atomicPairs = emptyList(), afterAtomic = after)
    }

    val txByDebtId = mutableMapOf<String, MutableList<Pair<PendingMutationEntity, SyncTransactionPayload>>>()
    for (mutation in sortedBatch) {
        if (
            mutation.entity == "transactions" &&
            mutation.operation == "upsert" &&
            !mutation.payloadJson.isNullOrBlank()
        ) {
            val payload =
                runCatching { json.decodeFromString<SyncTransactionPayload>(mutation.payloadJson!!) }.getOrNull()
            val debtId = payload?.debtId
            if (payload != null && !debtId.isNullOrBlank()) {
                txByDebtId.getOrPut(debtId) { mutableListOf() }.add(mutation to payload)
            }
        }
    }

    val pairedDebtIds = mutableSetOf<String>()
    val pairedTxIds = mutableSetOf<String>()
    val pairs = mutableListOf<AtomicDebtTxPair>()

    for ((debtId, debtPair) in debtUpsertsById) {
        val (debtMutation, debtPayload) = debtPair
        val matchingTxs = txByDebtId[debtId] ?: continue
        if (matchingTxs.size != 1) continue
        val (txMutation, txPayload) = matchingTxs.single()

        val expectedDirection =
            when (txPayload.type) {
                "debt_given" -> "lent"
                "debt_borrowed" -> "borrowed"
                else -> null
            } ?: continue

        if (debtPayload.direction != expectedDirection) continue
        if (debtPayload.amountMinor != txPayload.amountMinor) continue
        if (debtPayload.createdAt != txPayload.createdAt) continue

        pairedDebtIds.add(debtMutation.id)
        pairedTxIds.add(txMutation.id)
        pairs.add(
            AtomicDebtTxPair(
                debtMutation = debtMutation,
                txMutation = txMutation,
                request =
                TransactionWithDebtCreateRequestDto(
                    transactionId = txMutation.entityId,
                    debtId = debtMutation.entityId,
                    occurredAt = txPayload.occurredAt,
                    type = txPayload.type,
                    amountMinor = txPayload.amountMinor,
                    categoryId = txPayload.categoryId,
                    accountFromId = txPayload.accountFromId,
                    goalId = txPayload.goalId,
                    recurringPaymentId = txPayload.recurringPaymentId,
                    comment = txPayload.comment,
                    status = txPayload.status,
                    source = txPayload.source,
                    externalHash = txPayload.externalHash,
                    debt =
                    TransactionWithDebtDebtInputDto(
                        counterparty = debtPayload.counterparty,
                        openedAt = debtPayload.openedAt,
                        dueDate = debtPayload.dueDate,
                        manualRepaidMinor = debtPayload.manualRepaidMinor,
                        comment = debtPayload.comment
                    )
                )
            )
        )
    }

    val beforeAtomic = sortedBatch.filter { it.entity != "transactions" && it.id !in pairedDebtIds }
    val afterAtomic = sortedBatch.filter { it.entity == "transactions" && it.id !in pairedTxIds }

    return PartitionedPushBatch(
        beforeAtomic = beforeAtomic,
        atomicPairs = pairs,
        afterAtomic = afterAtomic
    )
}
