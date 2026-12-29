package app.strata.core.data

import android.content.Context
import androidx.room.withTransaction
import app.strata.core.database.AccountEntity
import app.strata.core.database.CachedProfileEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.database.DebtEntity
import app.strata.core.database.GoalTransferEntity
import app.strata.core.database.PendingMutationEntity
import app.strata.core.database.StrataDatabase
import app.strata.core.database.TransactionEntity
import app.strata.core.database.TransactionSplitEntity
import app.strata.core.finance.FinanceAccount
import app.strata.core.finance.FinanceCategory
import app.strata.core.finance.FinanceDebt
import app.strata.core.finance.FinanceGoal
import app.strata.core.finance.FinanceGoalTransfer
import app.strata.core.finance.FinanceRecurringPayment
import app.strata.core.finance.FinanceRecurringPaymentMark
import app.strata.core.finance.FinanceSavingsRule
import app.strata.core.finance.FinanceTransaction
import app.strata.core.finance.TransactionStatus
import app.strata.core.finance.TransactionType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal fun nextMonotonicUpdatedAt(previousUpdatedAt: String?, now: Instant = Instant.now()): String {
    val prev = previousUpdatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
    return if (prev != null && !now.isAfter(prev)) {
        prev.plusMillis(1).toString()
    } else {
        now.toString()
    }
}

private fun TransactionType.allowsCategory(): Boolean = this == TransactionType.EXPENSE ||
    this == TransactionType.COMPENSATION ||
    this == TransactionType.INCOME ||
    this == TransactionType.PASSIVE_INCOME

private fun TransactionType.isDebtType(): Boolean = this == TransactionType.DEBT_GIVEN ||
    this == TransactionType.DEBT_RECEIVED_BACK ||
    this == TransactionType.DEBT_BORROWED ||
    this == TransactionType.DEBT_PAID_BACK

data class TransactionSplitDraftInput(
    val id: String? = null,
    val categoryId: String? = null,
    val amountMinor: Long,
    val comment: String = ""
)

data class TransactionDraftInput(
    val occurredAt: String,
    val type: TransactionType,
    val amountMinor: Long,
    val categoryId: String? = null,
    val accountFromId: String? = null,
    val accountToId: String? = null,
    val goalId: String? = null,
    val debtId: String? = null,
    val recurringPaymentId: String? = null,
    val comment: String = "",
    val status: TransactionStatus = TransactionStatus.CONFIRMED,
    val createDebtCounterparty: String? = null,
    val createDebtDueDate: String? = null,
    val splits: List<TransactionSplitDraftInput>? = null
)

@Singleton
class FinanceLocalRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val database: StrataDatabase,
    private val widgetRefreshTrigger: WidgetRefreshTrigger = WidgetRefreshTrigger {}
) {
    val accountEntities: Flow<List<AccountEntity>> = database.accountDao().observeActive()

    val accounts: Flow<List<FinanceAccount>> =
        accountEntities.map { list -> list.map { it.toFinance() } }

    val accountCurrencies: Flow<Map<String, String>> =
        accountEntities.map { list -> list.associate { it.id to it.currency } }

    val savingsRules: Flow<List<FinanceSavingsRule>> =
        database.savingsRuleDao().observeActive().map { list -> list.map { it.toFinance() } }

    val categoryEntities: Flow<List<CategoryEntity>> = database.categoryDao().observeActive()

    val categories: Flow<List<FinanceCategory>> =
        categoryEntities.map { list -> list.map { it.toFinance() } }

    val categoryIcons: Flow<Map<String, String?>> =
        categoryEntities.map { list -> list.associate { it.id to it.icon } }

    val goals: Flow<List<FinanceGoal>> =
        database.goalDao().observeActive().map { list -> list.map { it.toFinance() } }

    val goalTransferEntities: Flow<List<GoalTransferEntity>> = database.goalTransferDao().observeActive()

    val goalTransfers: Flow<List<FinanceGoalTransfer>> =
        goalTransferEntities.map { list -> list.map { it.toFinance() } }

    val cachedProfile: Flow<CachedProfileEntity?> = database.cachedProfileDao().observe()

    val cachedFeatureFlags: Flow<List<app.strata.core.database.CachedFeatureFlagEntity>> =
        database.cachedFeatureFlagDao().observeAll()

    val recurringPayments: Flow<List<FinanceRecurringPayment>> =
        database.recurringPaymentDao().observeActive().map { list -> list.map { it.toFinance() } }

    val recurringPaymentMarks: Flow<List<FinanceRecurringPaymentMark>> =
        database.recurringPaymentMarkDao().observeActive().map { list -> list.map { it.toFinance() } }

    val debts: Flow<List<FinanceDebt>> =
        database.debtDao().observeActive().map { list -> list.map { it.toFinance() } }

    val transactions: Flow<List<FinanceTransaction>> =
        combine(
            database.transactionDao().observeActive(),
            database.transactionSplitDao().observeActive()
        ) { txs, splits ->
            val byTx = splits.groupBy { it.transactionId }
            txs.map { tx ->
                tx.toFinance(splits = byTx[tx.id].orEmpty().map { it.toFinance() })
            }
        }

    val pendingMutationsCount: Flow<Int> = database.pendingMutationDao().observeCount()

    suspend fun createAccountOffline(
        userId: String,
        name: String,
        type: String,
        currency: String,
        initialBalanceMinor: Long
    ): String {
        val nowIso = Instant.now().toString()
        val id = UUID.randomUUID().toString()
        val entity =
            AccountEntity(
                id = id,
                userId = userId,
                name = name.trim(),
                type = type,
                currency = currency,
                initialBalanceMinor = initialBalanceMinor,
                creditLimitMinor = 0L,
                bankName = null,
                last4Digits = null,
                isActive = true,
                isDefault = false,
                creditPaymentDueDay = null,
                creditGraceEndDate = null,
                creditMinPaymentMinor = null,
                sortOrder = 99,
                createdAt = nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        val payload = encodeAccountPayload(entity)
        database.withTransaction {
            database.accountDao().upsert(entity)
            database.pendingMutationDao().upsert(
                PendingMutationEntity(
                    id = "accounts:$id",
                    entity = "accounts",
                    entityId = id,
                    operation = "upsert",
                    payloadJson = payload,
                    updatedAt = nowIso,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
        return id
    }

    suspend fun createTransactionOffline(
        userId: String,
        type: String,
        amountMinor: Long,
        accountFromId: String?,
        categoryId: String?,
        comment: String
    ): String = createTransactionFullOffline(
        userId = userId,
        input =
        TransactionDraftInput(
            occurredAt = Instant.now().toString(),
            type = TransactionType.fromWireName(type),
            amountMinor = amountMinor,
            categoryId = categoryId,
            accountFromId = accountFromId,
            comment = comment,
            status = TransactionStatus.CONFIRMED
        )
    )

    suspend fun createTransactionFullOffline(userId: String, input: TransactionDraftInput): String {
        val nowIso = Instant.now().toString()
        val txId = UUID.randomUUID().toString()
        val createdAtMs = System.currentTimeMillis()

        val shouldCreateDebt =
            (input.type == TransactionType.DEBT_GIVEN || input.type == TransactionType.DEBT_BORROWED) &&
                input.debtId.isNullOrBlank() &&
                !input.createDebtCounterparty.isNullOrBlank()

        val debtEntity =
            if (shouldCreateDebt) {
                val counterparty = input.createDebtCounterparty.trim()
                DebtEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    direction = if (input.type == TransactionType.DEBT_GIVEN) "lent" else "borrowed",
                    counterparty = counterparty,
                    amountMinor = input.amountMinor,
                    manualRepaidMinor = 0L,
                    openedAt = input.occurredAt.take(10),
                    dueDate = input.createDebtDueDate?.takeIf { it.isNotBlank() },
                    comment = input.comment.trim(),
                    createdAt = nowIso,
                    updatedAt = nowIso,
                    deletedAt = null
                )
            } else {
                null
            }

        val incomingSplits =
            input.splits?.takeIf { it.size >= 2 && input.type.allowsCategory() }
        val resolvedComment =
            input.comment.trim().ifBlank { debtEntity?.counterparty.orEmpty() }
        val txEntity =
            TransactionEntity(
                id = txId,
                userId = userId,
                occurredAt = input.occurredAt,
                type = input.type.wireName,
                amountMinor = input.amountMinor,
                categoryId =
                if (incomingSplits != null) {
                    null
                } else if (input.type.allowsCategory()) {
                    input.categoryId?.takeIf { it.isNotBlank() }
                } else {
                    null
                },
                accountFromId = input.accountFromId?.takeIf { it.isNotBlank() },
                accountToId =
                if (input.type == TransactionType.TRANSFER) {
                    input.accountToId?.takeIf { it.isNotBlank() }
                } else {
                    null
                },
                goalId = input.goalId?.takeIf { it.isNotBlank() },
                debtId =
                if (input.type.isDebtType()) {
                    debtEntity?.id ?: input.debtId?.takeIf { it.isNotBlank() }
                } else {
                    null
                },
                recurringPaymentId = input.recurringPaymentId?.takeIf { it.isNotBlank() },
                comment = resolvedComment,
                status = input.status.wireName,
                source = "android",
                externalHash = null,
                createdAt = nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )

        val txPayload = encodeTransactionPayload(txEntity)
        val debtPayload = debtEntity?.let { encodeDebtPayload(it) }

        database.withTransaction {
            if (debtEntity != null && debtPayload != null) {
                database.debtDao().upsert(debtEntity)
                database.pendingMutationDao().upsert(
                    PendingMutationEntity(
                        id = "debts:${debtEntity.id}",
                        entity = "debts",
                        entityId = debtEntity.id,
                        operation = "upsert",
                        payloadJson = debtPayload,
                        updatedAt = nowIso,
                        createdAtMs = createdAtMs
                    )
                )
            }
            database.transactionDao().upsert(txEntity)
            database.pendingMutationDao().upsert(
                PendingMutationEntity(
                    id = "transactions:$txId",
                    entity = "transactions",
                    entityId = txId,
                    operation = "upsert",
                    payloadJson = txPayload,
                    updatedAt = nowIso,
                    createdAtMs = createdAtMs + if (debtEntity != null) 1L else 0L
                )
            )
            incomingSplits?.forEachIndexed { idx, sp ->
                val splitId = sp.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                val splitEntity =
                    TransactionSplitEntity(
                        id = splitId,
                        userId = userId,
                        transactionId = txId,
                        categoryId = sp.categoryId?.takeIf { it.isNotBlank() },
                        amountMinor = sp.amountMinor,
                        comment = sp.comment.trim(),
                        createdAt = nowIso,
                        updatedAt = nowIso,
                        deletedAt = null
                    )
                database.transactionSplitDao().upsert(splitEntity)
                database.pendingMutationDao().upsert(
                    PendingMutationEntity(
                        id = "transaction_splits:$splitId",
                        entity = "transaction_splits",
                        entityId = splitId,
                        operation = "upsert",
                        payloadJson = encodeTransactionSplitPayload(splitEntity),
                        updatedAt = nowIso,
                        createdAtMs = createdAtMs + 10L + idx
                    )
                )
            }
        }
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
        return txId
    }

    suspend fun getTransactionEntityById(id: String): TransactionEntity? = database.transactionDao().getById(id)

    suspend fun existsByExternalHash(hash: String): Boolean = database.transactionDao().getByExternalHash(hash) != null

    suspend fun createPushDraftOffline(
        userId: String,
        occurredAt: String,
        type: TransactionType,
        amountMinor: Long,
        accountFromId: String?,
        categoryId: String?,
        comment: String,
        externalHash: String
    ): String? {
        if (amountMinor <= 0L || externalHash.isBlank()) return null
        val nowIso = Instant.now().toString()
        val txId = UUID.randomUUID().toString()
        val createdAtMs = System.currentTimeMillis()
        val inserted =
            database.withTransaction {
                if (database.transactionDao().getByExternalHash(externalHash) != null) {
                    return@withTransaction false
                }
                val txEntity =
                    TransactionEntity(
                        id = txId,
                        userId = userId,
                        occurredAt = occurredAt,
                        type = type.wireName,
                        amountMinor = amountMinor,
                        categoryId = if (type.allowsCategory()) categoryId?.takeIf { it.isNotBlank() } else null,
                        accountFromId = accountFromId?.takeIf { it.isNotBlank() },
                        accountToId = null,
                        goalId = null,
                        debtId = null,
                        recurringPaymentId = null,
                        comment = comment.trim(),
                        status = TransactionStatus.DRAFT.wireName,
                        source = "android_push",
                        externalHash = externalHash,
                        createdAt = nowIso,
                        updatedAt = nowIso,
                        deletedAt = null
                    )
                val payload = encodeTransactionPayload(txEntity)
                database.transactionDao().upsert(txEntity)
                database.pendingMutationDao().upsert(
                    PendingMutationEntity(
                        id = "transactions:$txId",
                        entity = "transactions",
                        entityId = txId,
                        operation = "upsert",
                        payloadJson = payload,
                        updatedAt = nowIso,
                        createdAtMs = createdAtMs
                    )
                )
                true
            }
        if (!inserted) return null
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
        return txId
    }

    suspend fun updateTransactionOffline(userId: String, transactionId: String, input: TransactionDraftInput): Boolean {
        val existing = database.transactionDao().getById(transactionId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val incomingSplits = input.splits?.takeIf { it.size >= 2 && input.type.allowsCategory() }
        val updated =
            TransactionEntity(
                id = existing.id,
                userId = userId,
                occurredAt = input.occurredAt,
                type = input.type.wireName,
                amountMinor = input.amountMinor,
                categoryId =
                if (incomingSplits != null) {
                    null
                } else if (input.type.allowsCategory()) {
                    input.categoryId?.takeIf { it.isNotBlank() }
                } else {
                    null
                },
                accountFromId = input.accountFromId?.takeIf { it.isNotBlank() },
                accountToId =
                if (input.type == TransactionType.TRANSFER) {
                    input.accountToId?.takeIf { it.isNotBlank() }
                } else {
                    null
                },
                goalId = input.goalId?.takeIf { it.isNotBlank() },
                debtId = if (input.type.isDebtType()) input.debtId?.takeIf { it.isNotBlank() } else null,
                recurringPaymentId =
                input.recurringPaymentId?.takeIf { it.isNotBlank() } ?: existing.recurringPaymentId,
                comment = input.comment.trim(),
                status = input.status.wireName,
                source = existing.source,
                externalHash = existing.externalHash?.takeIf { it.isNotBlank() },
                createdAt = existing.createdAt,
                updatedAt = updatedAt,
                deletedAt = null
            )
        val payload = encodeTransactionPayload(updated)
        val nowMs = System.currentTimeMillis()
        database.withTransaction {
            database.transactionDao().upsert(updated)
            database.pendingMutationDao().upsert(
                PendingMutationEntity(
                    id = "transactions:${updated.id}",
                    entity = "transactions",
                    entityId = updated.id,
                    operation = "upsert",
                    payloadJson = payload,
                    updatedAt = updatedAt,
                    createdAtMs = nowMs
                )
            )
            if (input.splits != null) {
                val oldSplits = database.transactionSplitDao().getActiveForTransaction(updated.id)
                oldSplits.forEachIndexed { idx, old ->
                    val delAt = nextMonotonicUpdatedAt(old.updatedAt)
                    database.transactionSplitDao().upsert(old.copy(deletedAt = delAt, updatedAt = delAt))
                    database.pendingMutationDao().upsert(
                        PendingMutationEntity(
                            id = "transaction_splits:${old.id}",
                            entity = "transaction_splits",
                            entityId = old.id,
                            operation = "delete",
                            payloadJson = null,
                            updatedAt = delAt,
                            createdAtMs = nowMs + 1L + idx
                        )
                    )
                }
                incomingSplits?.forEachIndexed { idx, sp ->
                    val spId = UUID.randomUUID().toString()
                    val spEntity =
                        TransactionSplitEntity(
                            id = spId,
                            userId = userId,
                            transactionId = updated.id,
                            categoryId = sp.categoryId?.takeIf { it.isNotBlank() },
                            amountMinor = sp.amountMinor,
                            comment = sp.comment.trim(),
                            createdAt = updatedAt,
                            updatedAt = updatedAt,
                            deletedAt = null
                        )
                    database.transactionSplitDao().upsert(spEntity)
                    database.pendingMutationDao().upsert(
                        PendingMutationEntity(
                            id = "transaction_splits:$spId",
                            entity = "transaction_splits",
                            entityId = spId,
                            operation = "upsert",
                            payloadJson = encodeTransactionSplitPayload(spEntity),
                            updatedAt = updatedAt,
                            createdAtMs = nowMs + 50L + idx
                        )
                    )
                }
            }
        }
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
        return true
    }

    suspend fun confirmDraftTransactionOffline(transactionId: String): Boolean {
        val existing = database.transactionDao().getById(transactionId) ?: return false
        if (existing.amountMinor <= 0L) return false
        val isTransfer = existing.type == TransactionType.TRANSFER.wireName
        val hasRequiredAccounts =
            if (isTransfer) {
                !existing.accountFromId.isNullOrBlank() &&
                    !existing.accountToId.isNullOrBlank() &&
                    existing.accountFromId != existing.accountToId
            } else {
                !existing.accountFromId.isNullOrBlank()
            }
        if (!hasRequiredAccounts) return false

        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val confirmed =
            existing.copy(
                status = TransactionStatus.CONFIRMED.wireName,
                externalHash = existing.externalHash?.takeIf { it.isNotBlank() },
                updatedAt = updatedAt,
                deletedAt = null
            )
        val payload = encodeTransactionPayload(confirmed)
        database.withTransaction {
            database.transactionDao().upsert(confirmed)
            database.pendingMutationDao().upsert(
                PendingMutationEntity(
                    id = "transactions:${confirmed.id}",
                    entity = "transactions",
                    entityId = confirmed.id,
                    operation = "upsert",
                    payloadJson = payload,
                    updatedAt = updatedAt,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
        return true
    }

    suspend fun softDeleteTransactionOffline(transactionId: String): TransactionEntity? {
        val existing = database.transactionDao().getById(transactionId) ?: return null
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
        val nowMs = System.currentTimeMillis()
        database.withTransaction {
            database.transactionDao().upsert(tombstone)
            database.pendingMutationDao().upsert(
                PendingMutationEntity(
                    id = "transactions:$transactionId",
                    entity = "transactions",
                    entityId = transactionId,
                    operation = "delete",
                    payloadJson = null,
                    updatedAt = updatedAt,
                    createdAtMs = nowMs
                )
            )
            val activeSplits = database.transactionSplitDao().getActiveForTransaction(transactionId)
            activeSplits.forEachIndexed { idx, sp ->
                val spUpdatedAt = nextMonotonicUpdatedAt(sp.updatedAt)
                database.transactionSplitDao().upsert(sp.copy(deletedAt = updatedAt, updatedAt = spUpdatedAt))
                database.pendingMutationDao().upsert(
                    PendingMutationEntity(
                        id = "transaction_splits:${sp.id}",
                        entity = "transaction_splits",
                        entityId = sp.id,
                        operation = "delete",
                        payloadJson = null,
                        updatedAt = spUpdatedAt,
                        createdAtMs = nowMs + 1L + idx
                    )
                )
            }
        }
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
        return existing
    }

    suspend fun restoreSoftDeletedTransactionOffline(snapshot: TransactionEntity) {
        val current = database.transactionDao().getById(snapshot.id)
        val updatedAt = nextMonotonicUpdatedAt(current?.updatedAt ?: snapshot.updatedAt)
        val restored =
            snapshot.copy(
                externalHash = snapshot.externalHash?.takeIf { it.isNotBlank() },
                deletedAt = null,
                updatedAt = updatedAt
            )
        val payload = encodeTransactionPayload(restored)
        val nowMs = System.currentTimeMillis()
        val deletedStamp = current?.deletedAt
        database.withTransaction {
            database.transactionDao().upsert(restored)
            database.pendingMutationDao().upsert(
                PendingMutationEntity(
                    id = "transactions:${restored.id}",
                    entity = "transactions",
                    entityId = restored.id,
                    operation = "upsert",
                    payloadJson = payload,
                    updatedAt = updatedAt,
                    createdAtMs = nowMs
                )
            )
            if (!deletedStamp.isNullOrBlank()) {
                val matchingSplits =
                    database.transactionSplitDao().getByTransactionAndDeletedAt(restored.id, deletedStamp)
                matchingSplits.forEachIndexed { idx, sp ->
                    val spUpdatedAt = nextMonotonicUpdatedAt(sp.updatedAt)
                    val restoredSp = sp.copy(deletedAt = null, updatedAt = spUpdatedAt)
                    database.transactionSplitDao().upsert(restoredSp)
                    database.pendingMutationDao().upsert(
                        PendingMutationEntity(
                            id = "transaction_splits:${restoredSp.id}",
                            entity = "transaction_splits",
                            entityId = restoredSp.id,
                            operation = "upsert",
                            payloadJson = encodeTransactionSplitPayload(restoredSp),
                            updatedAt = spUpdatedAt,
                            createdAtMs = nowMs + 1L + idx
                        )
                    )
                }
            }
        }
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
    }

    suspend fun bulkUpdateTransactionsOffline(ids: Set<String>, spec: BulkUpdateSpec): BulkActionResult {
        val result = TransactionBulkHelper.bulkUpdate(database, ids, spec)
        if (result.affectedCount > 0) {
            DeltaSyncWorker.enqueueImmediate(context)
            runCatching { widgetRefreshTrigger.refreshAll() }
        }
        return result
    }

    suspend fun bulkSoftDeleteTransactionsOffline(ids: Set<String>): BulkActionResult {
        val result = TransactionBulkHelper.bulkSoftDelete(database, ids)
        if (result.affectedCount > 0) {
            DeltaSyncWorker.enqueueImmediate(context)
            runCatching { widgetRefreshTrigger.refreshAll() }
        }
        return result
    }

    suspend fun restoreBulkSnapshotOffline(snapshot: BulkUndoSnapshot) {
        TransactionBulkHelper.restoreSnapshot(database, snapshot)
        DeltaSyncWorker.enqueueImmediate(context)
        runCatching { widgetRefreshTrigger.refreshAll() }
    }
}
