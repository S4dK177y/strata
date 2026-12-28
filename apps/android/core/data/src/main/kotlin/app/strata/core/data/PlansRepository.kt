package app.strata.core.data

import android.content.Context
import androidx.room.withTransaction
import app.strata.core.database.DebtEntity
import app.strata.core.database.GoalEntity
import app.strata.core.database.GoalTransferEntity
import app.strata.core.database.RecurringPaymentEntity
import app.strata.core.database.RecurringPaymentMarkEntity
import app.strata.core.database.StrataDatabase
import app.strata.core.database.TransactionEntity
import app.strata.core.finance.DebtDirection
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class PlansRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val database: StrataDatabase
) {
    suspend fun saveRecurringPaymentOffline(
        userId: String,
        paymentId: String?,
        input: RecurringPaymentDraftInput
    ): String {
        val existing = paymentId?.let { database.recurringPaymentDao().getById(it) }
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val nowIso = nextMonotonicUpdatedAt(existing?.updatedAt)
        val entity =
            RecurringPaymentEntity(
                id = targetId,
                userId = userId,
                name = input.name.trim(),
                categoryId = input.categoryId?.takeIf { it.isNotBlank() },
                accountId = input.accountId?.takeIf { it.isNotBlank() },
                amountMinor = input.amountMinor,
                dayOfMonth = input.dayOfMonth.coerceIn(1, 31),
                cadence = input.cadence.wireName,
                matchKeyword = input.matchKeyword?.trim()?.takeIf { it.isNotBlank() },
                isActive = input.isActive,
                createdAt = existing?.createdAt ?: nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        database.withTransaction {
            database.recurringPaymentDao().upsert(entity)
            database.enqueueUpsertMutation(
                entity = "recurring_payments",
                entityId = entity.id,
                payloadJson = encodeRecurringPaymentPayload(entity),
                updatedAt = nowIso,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return targetId
    }

    suspend fun toggleRecurringActiveOffline(paymentId: String): Boolean {
        val existing = database.recurringPaymentDao().getById(paymentId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val updated = existing.copy(isActive = !existing.isActive, updatedAt = updatedAt)
        database.withTransaction {
            database.recurringPaymentDao().upsert(updated)
            database.enqueueUpsertMutation(
                entity = "recurring_payments",
                entityId = updated.id,
                payloadJson = encodeRecurringPaymentPayload(updated),
                updatedAt = updatedAt,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun softDeleteRecurringPaymentOffline(paymentId: String): Boolean {
        val existing = database.recurringPaymentDao().getById(paymentId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
        database.withTransaction {
            database.recurringPaymentDao().upsert(tombstone)
            database.enqueueDeleteMutation("recurring_payments", paymentId, updatedAt, System.currentTimeMillis())
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun markRecurringPaidOffline(userId: String, paymentId: String, periodKey: String): String {
        val existing = database.recurringPaymentMarkDao().getAnyByPaymentAndPeriod(paymentId, periodKey)
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val nowIso = nextMonotonicUpdatedAt(existing?.updatedAt)
        val entity =
            RecurringPaymentMarkEntity(
                id = targetId,
                userId = userId,
                recurringPaymentId = paymentId,
                periodKey = periodKey,
                markedAt = nowIso,
                createdAt = existing?.createdAt ?: nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        database.withTransaction {
            database.recurringPaymentMarkDao().upsert(entity)
            database.enqueueUpsertMutation(
                entity = "recurring_payment_marks",
                entityId = entity.id,
                payloadJson = encodeRecurringPaymentMarkPayload(entity),
                updatedAt = nowIso,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return targetId
    }

    suspend fun unmarkRecurringPaidOffline(paymentId: String, periodKey: String): Boolean {
        val existing = database.recurringPaymentMarkDao().getAnyByPaymentAndPeriod(paymentId, periodKey) ?: return false
        if (existing.deletedAt != null) return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
        database.withTransaction {
            database.recurringPaymentMarkDao().upsert(tombstone)
            database.enqueueDeleteMutation(
                "recurring_payment_marks",
                existing.id,
                updatedAt,
                System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun saveGoalOffline(userId: String, goalId: String?, input: GoalDraftInput): String {
        val existing = goalId?.let { database.goalDao().getById(it) }
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val nowIso = nextMonotonicUpdatedAt(existing?.updatedAt)
        val nextSortOrder =
            existing?.sortOrder ?: ((database.goalDao().getActive().maxOfOrNull { it.sortOrder } ?: -1) + 1)

        val entity =
            GoalEntity(
                id = targetId,
                userId = userId,
                name = input.name.trim(),
                priority = input.priority.wireName,
                targetAmountMinor = input.targetAmountMinor,
                initialAmountMinor = max(0L, input.initialAmountMinor),
                monthlyPlanMinor = max(0L, input.monthlyPlanMinor),
                storageAccountId = input.storageAccountId?.takeIf { it.isNotBlank() },
                isArchived = input.isArchived,
                sortOrder = nextSortOrder,
                createdAt = existing?.createdAt ?: nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        database.withTransaction {
            database.goalDao().upsert(entity)
            database.enqueueUpsertMutation(
                entity = "goals",
                entityId = entity.id,
                payloadJson = encodeGoalPayload(entity),
                updatedAt = nowIso,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return targetId
    }

    suspend fun toggleGoalArchiveOffline(goalId: String): Boolean {
        val existing = database.goalDao().getById(goalId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val updated = existing.copy(isArchived = !existing.isArchived, updatedAt = updatedAt)
        database.withTransaction {
            database.goalDao().upsert(updated)
            database.enqueueUpsertMutation(
                entity = "goals",
                entityId = updated.id,
                payloadJson = encodeGoalPayload(updated),
                updatedAt = updatedAt,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun softDeleteGoalOffline(goalId: String): Boolean {
        val existing = database.goalDao().getById(goalId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
        database.withTransaction {
            database.goalDao().upsert(tombstone)
            database.enqueueDeleteMutation("goals", goalId, updatedAt, System.currentTimeMillis())
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun createGoalTransferOffline(
        userId: String,
        fromGoalId: String,
        toGoalId: String,
        amountMinor: Long,
        occurredAt: String = Instant.now().toString(),
        comment: String = ""
    ): String? {
        if (fromGoalId == toGoalId || amountMinor <= 0L) return null
        val id = UUID.randomUUID().toString()
        val nowIso = Instant.now().toString()
        val entity =
            GoalTransferEntity(
                id = id,
                userId = userId,
                fromGoalId = fromGoalId,
                toGoalId = toGoalId,
                amountMinor = amountMinor,
                occurredAt = occurredAt,
                comment = comment.trim(),
                createdAt = nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        database.withTransaction {
            database.goalTransferDao().upsert(entity)
            database.enqueueUpsertMutation(
                entity = "goal_transfers",
                entityId = entity.id,
                payloadJson = encodeGoalTransferPayload(entity),
                updatedAt = nowIso,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return id
    }

    suspend fun saveDebtOffline(
        userId: String,
        debtId: String?,
        input: DebtDraftInput,
        linkedAccountId: String? = null
    ): String {
        val existing = debtId?.let { database.debtDao().getById(it) }
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val nowIso = nextMonotonicUpdatedAt(existing?.updatedAt)
        val baseMs = System.currentTimeMillis()
        val clampedManual = input.manualRepaidMinor.coerceIn(0L, input.amountMinor)
        val openedAtDate = input.openedAt.take(10)

        val debtEntity =
            DebtEntity(
                id = targetId,
                userId = userId,
                direction = input.direction.wireName,
                counterparty = input.counterparty.trim(),
                amountMinor = input.amountMinor,
                manualRepaidMinor = clampedManual,
                openedAt = openedAtDate,
                dueDate = input.dueDate?.takeIf { it.isNotBlank() },
                comment = input.comment.trim(),
                createdAt = existing?.createdAt ?: nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )

        val linkedTx =
            if (existing == null && !linkedAccountId.isNullOrBlank()) {
                val txType =
                    if (input.direction == DebtDirection.LENT) {
                        TransactionType.DEBT_GIVEN
                    } else {
                        TransactionType.DEBT_BORROWED
                    }
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    occurredAt = "${openedAtDate}T12:00:00Z",
                    type = txType.wireName,
                    amountMinor = input.amountMinor,
                    categoryId = null,
                    accountFromId = linkedAccountId,
                    accountToId = null,
                    goalId = null,
                    debtId = targetId,
                    recurringPaymentId = null,
                    comment = input.comment.trim().ifBlank { input.counterparty.trim() },
                    status = TransactionStatus.CONFIRMED.wireName,
                    source = "android",
                    externalHash = null,
                    createdAt = nowIso,
                    updatedAt = nowIso,
                    deletedAt = null
                )
            } else {
                null
            }

        database.withTransaction {
            database.debtDao().upsert(debtEntity)
            database.enqueueUpsertMutation(
                entity = "debts",
                entityId = debtEntity.id,
                payloadJson = encodeDebtPayload(debtEntity),
                updatedAt = nowIso,
                createdAtMs = baseMs
            )
            if (linkedTx != null) {
                database.transactionDao().upsert(linkedTx)
                database.enqueueUpsertMutation(
                    entity = "transactions",
                    entityId = linkedTx.id,
                    payloadJson = encodeTransactionPayload(linkedTx),
                    updatedAt = nowIso,
                    createdAtMs = baseMs + 1L
                )
            }
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return targetId
    }

    suspend fun closeDebtManuallyOffline(debtId: String, repaidFromTransactionsMinor: Long): Boolean {
        val existing = database.debtDao().getById(debtId) ?: return false
        val neededManual = max(0L, existing.amountMinor - max(0L, repaidFromTransactionsMinor))
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val updated = existing.copy(manualRepaidMinor = neededManual, updatedAt = updatedAt)
        database.withTransaction {
            database.debtDao().upsert(updated)
            database.enqueueUpsertMutation(
                entity = "debts",
                entityId = updated.id,
                payloadJson = encodeDebtPayload(updated),
                updatedAt = updatedAt,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun reopenDebtOffline(debtId: String): Boolean {
        val existing = database.debtDao().getById(debtId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val updated = existing.copy(manualRepaidMinor = 0L, updatedAt = updatedAt)
        database.withTransaction {
            database.debtDao().upsert(updated)
            database.enqueueUpsertMutation(
                entity = "debts",
                entityId = updated.id,
                payloadJson = encodeDebtPayload(updated),
                updatedAt = updatedAt,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun promoteTransactionToDebtOffline(
        userId: String,
        sourceTransactionId: String,
        direction: DebtDirection,
        counterparty: String,
        amountMinor: Long,
        openedAt: String,
        comment: String
    ): String? {
        val sourceTx = database.transactionDao().getById(sourceTransactionId) ?: return null
        val debtId = UUID.randomUUID().toString()
        val nowIso = Instant.now().toString()
        val txUpdatedAt = nextMonotonicUpdatedAt(sourceTx.updatedAt)
        val baseMs = System.currentTimeMillis()
        val debtEntity =
            DebtEntity(
                id = debtId,
                userId = userId,
                direction = direction.wireName,
                counterparty = counterparty.trim(),
                amountMinor = amountMinor,
                manualRepaidMinor = 0L,
                openedAt = openedAt.take(10),
                dueDate = null,
                comment = comment.trim(),
                createdAt = nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        val linkedTx = sourceTx.copy(debtId = debtId, updatedAt = txUpdatedAt)
        database.withTransaction {
            database.debtDao().upsert(debtEntity)
            database.enqueueUpsertMutation(
                entity = "debts",
                entityId = debtEntity.id,
                payloadJson = encodeDebtPayload(debtEntity),
                updatedAt = nowIso,
                createdAtMs = baseMs
            )
            database.transactionDao().upsert(linkedTx)
            database.enqueueUpsertMutation(
                entity = "transactions",
                entityId = linkedTx.id,
                payloadJson = encodeTransactionPayload(linkedTx),
                updatedAt = txUpdatedAt,
                createdAtMs = baseMs + 1L
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return debtId
    }

    suspend fun softDeleteDebtOffline(debtId: String): Boolean {
        val existing = database.debtDao().getById(debtId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
        database.withTransaction {
            database.debtDao().upsert(tombstone)
            database.enqueueDeleteMutation("debts", debtId, updatedAt, System.currentTimeMillis())
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }
}
