package app.strata.core.data

import androidx.room.withTransaction
import app.strata.core.database.PendingMutationEntity
import app.strata.core.database.StrataDatabase
import app.strata.core.database.TransactionEntity
import app.strata.core.database.TransactionSplitEntity
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.FinanceTransactionSplit
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import app.strata.core.network.TransactionSplitDto

fun TransactionSplitDto.toEntity() = TransactionSplitEntity(
    id = id,
    userId = userId,
    transactionId = transactionId,
    categoryId = categoryId,
    amountMinor = amountMinor,
    comment = comment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt
)

fun TransactionSplitEntity.toFinance() = FinanceTransactionSplit(
    id = id,
    transactionId = transactionId,
    categoryId = categoryId,
    amountMinor = amountMinor,
    comment = comment,
    deletedAt = deletedAt
)

data class BulkUndoSnapshot(val transactions: List<TransactionEntity>, val splits: List<TransactionSplitEntity>)

data class BulkActionResult(val affectedCount: Int, val skippedCount: Int, val undoSnapshot: BulkUndoSnapshot? = null)

data class BulkUpdateSpec(
    val updateCategory: Boolean = false,
    val categoryId: String? = null,
    val accountFromId: String? = null,
    val status: TransactionStatus? = null
)

internal object TransactionBulkHelper {
    suspend fun bulkUpdate(database: StrataDatabase, ids: Set<String>, spec: BulkUpdateSpec): BulkActionResult {
        if (ids.isEmpty()) return BulkActionResult(0, 0)
        val nowMs = System.currentTimeMillis()
        var updated = 0
        var skipped = 0

        database.withTransaction {
            val txDao = database.transactionDao()
            val splitDao = database.transactionSplitDao()
            val mutDao = database.pendingMutationDao()

            for (id in ids) {
                val existing = txDao.getById(id) ?: continue
                if (existing.deletedAt != null) {
                    skipped++
                    continue
                }
                val type = TransactionType.fromWireName(existing.type)
                val nextStatus = spec.status ?: TransactionStatus.fromWireName(existing.status)
                val nextFrom = spec.accountFromId?.takeIf { it.isNotBlank() } ?: existing.accountFromId

                if (!isValidMergedTx(type, nextStatus, nextFrom, existing.accountToId)) {
                    skipped++
                    continue
                }
                if (spec.updateCategory &&
                    spec.categoryId != null &&
                    type !in BalancesEngine.SPLITTABLE_TRANSACTION_TYPES
                ) {
                    skipped++
                    continue
                }

                val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
                val nextTx =
                    existing.copy(
                        categoryId = if (spec.updateCategory) {
                            spec.categoryId?.takeIf {
                                it.isNotBlank()
                            }
                        } else {
                            existing.categoryId
                        },
                        accountFromId = nextFrom,
                        status = nextStatus.wireName,
                        externalHash = existing.externalHash?.takeIf { it.isNotBlank() },
                        updatedAt = updatedAt
                    )
                txDao.upsert(nextTx)
                mutDao.upsert(
                    PendingMutationEntity(
                        id = "transactions:${nextTx.id}",
                        entity = "transactions",
                        entityId = nextTx.id,
                        operation = "upsert",
                        payloadJson = encodeTransactionPayload(nextTx),
                        updatedAt = updatedAt,
                        createdAtMs = nowMs + updated
                    )
                )

                if (spec.updateCategory) {
                    val existingSplits = splitDao.getActiveForTransaction(nextTx.id)
                    existingSplits.forEachIndexed { idx, sp ->
                        val spUpdatedAt = nextMonotonicUpdatedAt(sp.updatedAt)
                        splitDao.upsert(sp.copy(deletedAt = spUpdatedAt, updatedAt = spUpdatedAt))
                        mutDao.upsert(
                            PendingMutationEntity(
                                id = "transaction_splits:${sp.id}",
                                entity = "transaction_splits",
                                entityId = sp.id,
                                operation = "delete",
                                payloadJson = null,
                                updatedAt = spUpdatedAt,
                                createdAtMs = nowMs + updated + idx + 1L
                            )
                        )
                    }
                }
                updated++
            }
        }
        return BulkActionResult(affectedCount = updated, skippedCount = skipped)
    }

    suspend fun bulkSoftDelete(database: StrataDatabase, ids: Set<String>): BulkActionResult {
        if (ids.isEmpty()) return BulkActionResult(0, 0)
        val snapTxs = mutableListOf<TransactionEntity>()
        val snapSplits = mutableListOf<TransactionSplitEntity>()
        val nowMs = System.currentTimeMillis()

        database.withTransaction {
            val txDao = database.transactionDao()
            val splitDao = database.transactionSplitDao()
            val mutDao = database.pendingMutationDao()

            for (id in ids) {
                val existing = txDao.getById(id) ?: continue
                if (existing.deletedAt != null) continue
                snapTxs.add(existing)
                val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
                txDao.upsert(existing.copy(deletedAt = updatedAt, updatedAt = updatedAt))
                mutDao.upsert(
                    PendingMutationEntity(
                        id = "transactions:$id",
                        entity = "transactions",
                        entityId = id,
                        operation = "delete",
                        payloadJson = null,
                        updatedAt = updatedAt,
                        createdAtMs = nowMs + snapTxs.size
                    )
                )
                val activeSplits = splitDao.getActiveForTransaction(id)
                for (sp in activeSplits) {
                    snapSplits.add(sp)
                    val spUpdatedAt = nextMonotonicUpdatedAt(sp.updatedAt)
                    splitDao.upsert(sp.copy(deletedAt = spUpdatedAt, updatedAt = spUpdatedAt))
                    mutDao.upsert(
                        PendingMutationEntity(
                            id = "transaction_splits:${sp.id}",
                            entity = "transaction_splits",
                            entityId = sp.id,
                            operation = "delete",
                            payloadJson = null,
                            updatedAt = spUpdatedAt,
                            createdAtMs = nowMs + 100L + snapSplits.size
                        )
                    )
                }
            }
        }
        return BulkActionResult(
            affectedCount = snapTxs.size,
            skippedCount = ids.size - snapTxs.size,
            undoSnapshot = BulkUndoSnapshot(transactions = snapTxs, splits = snapSplits)
        )
    }

    suspend fun restoreSnapshot(database: StrataDatabase, snapshot: BulkUndoSnapshot) {
        val nowMs = System.currentTimeMillis()
        database.withTransaction {
            val txDao = database.transactionDao()
            val splitDao = database.transactionSplitDao()
            val mutDao = database.pendingMutationDao()

            snapshot.transactions.forEachIndexed { idx, tx ->
                val current = txDao.getById(tx.id)
                val updatedAt = nextMonotonicUpdatedAt(current?.updatedAt ?: tx.updatedAt)
                val restored =
                    tx.copy(
                        externalHash = tx.externalHash?.takeIf { it.isNotBlank() },
                        deletedAt = null,
                        updatedAt = updatedAt
                    )
                txDao.upsert(restored)
                mutDao.upsert(
                    PendingMutationEntity(
                        id = "transactions:${restored.id}",
                        entity = "transactions",
                        entityId = restored.id,
                        operation = "upsert",
                        payloadJson = encodeTransactionPayload(restored),
                        updatedAt = updatedAt,
                        createdAtMs = nowMs + idx
                    )
                )
            }

            snapshot.splits.forEachIndexed { idx, sp ->
                val current = splitDao.getById(sp.id)
                val updatedAt = nextMonotonicUpdatedAt(current?.updatedAt ?: sp.updatedAt)
                val restored = sp.copy(deletedAt = null, updatedAt = updatedAt)
                splitDao.upsert(restored)
                mutDao.upsert(
                    PendingMutationEntity(
                        id = "transaction_splits:${restored.id}",
                        entity = "transaction_splits",
                        entityId = restored.id,
                        operation = "upsert",
                        payloadJson = encodeTransactionSplitPayload(restored),
                        updatedAt = updatedAt,
                        createdAtMs = nowMs + 1_000L + idx
                    )
                )
            }
        }
    }

    private fun isValidMergedTx(
        type: TransactionType,
        status: TransactionStatus,
        accountFromId: String?,
        accountToId: String?
    ): Boolean {
        if (status != TransactionStatus.CONFIRMED) return true
        return if (type == TransactionType.TRANSFER) {
            !accountFromId.isNullOrBlank() &&
                !accountToId.isNullOrBlank() &&
                accountFromId != accountToId
        } else {
            !accountFromId.isNullOrBlank()
        }
    }
}
