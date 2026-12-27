package app.strata.core.data

import android.content.Context
import androidx.room.withTransaction
import app.strata.core.database.AccountEntity
import app.strata.core.database.DebtEntity
import app.strata.core.database.PendingMutationEntity
import app.strata.core.database.StrataDatabase
import app.strata.core.database.TransactionEntity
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
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val syncPayloadJson =
    Json {
        encodeDefaults = true
        explicitNulls = true
    }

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

@Serializable
internal data class SyncAccountPayload(
    val name: String,
    val type: String,
    val currency: String,
    @SerialName("initial_balance_minor") val initialBalanceMinor: Long,
    @SerialName("credit_limit_minor") val creditLimitMinor: Long,
    @SerialName("bank_name") val bankName: String?,
    @SerialName("last4_digits") val last4Digits: String?,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("is_default") val isDefault: Boolean,
    @SerialName("sort_order") val sortOrder: Int,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncDebtPayload(
    val direction: String,
    val counterparty: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("manual_repaid_minor") val manualRepaidMinor: Long,
    @SerialName("opened_at") val openedAt: String,
    @SerialName("due_date") val dueDate: String?,
    val comment: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
internal data class SyncTransactionPayload(
    @SerialName("occurred_at") val occurredAt: String,
    val type: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("category_id") val categoryId: String?,
    @SerialName("account_from_id") val accountFromId: String?,
    @SerialName("account_to_id") val accountToId: String?,
    @SerialName("goal_id") val goalId: String?,
    @SerialName("debt_id") val debtId: String?,
    @SerialName("recurring_payment_id") val recurringPaymentId: String?,
    val comment: String,
    val status: String,
    val source: String,
    @SerialName("external_hash") val externalHash: String?,
    @SerialName("created_at") val createdAt: String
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
    val createDebtDueDate: String? = null
)

@Singleton
class FinanceLocalRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val database: StrataDatabase
) {
    val accounts: Flow<List<FinanceAccount>> =
        database.accountDao().observeActive().map { list -> list.map { it.toFinance() } }

    val accountCurrencies: Flow<Map<String, String>> =
        database.accountDao().observeActive().map { list -> list.associate { it.id to it.currency } }

    val savingsRules: Flow<List<FinanceSavingsRule>> =
        database.savingsRuleDao().observeActive().map { list -> list.map { it.toFinance() } }

    val categories: Flow<List<FinanceCategory>> =
        database.categoryDao().observeActive().map { list -> list.map { it.toFinance() } }

    val categoryIcons: Flow<Map<String, String?>> =
        database.categoryDao().observeActive().map { list -> list.associate { it.id to it.icon } }

    val goals: Flow<List<FinanceGoal>> =
        database.goalDao().observeActive().map { list -> list.map { it.toFinance() } }

    val goalTransfers: Flow<List<FinanceGoalTransfer>> =
        database.goalTransferDao().observeActive().map { list -> list.map { it.toFinance() } }

    val recurringPayments: Flow<List<FinanceRecurringPayment>> =
        database.recurringPaymentDao().observeActive().map { list -> list.map { it.toFinance() } }

    val recurringPaymentMarks: Flow<List<FinanceRecurringPaymentMark>> =
        database.recurringPaymentMarkDao().observeActive().map { list -> list.map { it.toFinance() } }

    val debts: Flow<List<FinanceDebt>> =
        database.debtDao().observeActive().map { list -> list.map { it.toFinance() } }

    val transactions: Flow<List<FinanceTransaction>> =
        database.transactionDao().observeActive().map { list -> list.map { it.toFinance() } }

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
        val payload =
            syncPayloadJson.encodeToString(
                SyncAccountPayload(
                    name = entity.name,
                    type = entity.type,
                    currency = entity.currency,
                    initialBalanceMinor = entity.initialBalanceMinor,
                    creditLimitMinor = entity.creditLimitMinor,
                    bankName = entity.bankName,
                    last4Digits = entity.last4Digits,
                    isActive = entity.isActive,
                    isDefault = entity.isDefault,
                    sortOrder = entity.sortOrder,
                    createdAt = nowIso
                )
            )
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
                val counterparty = input.createDebtCounterparty!!.trim()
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

        val resolvedComment =
            input.comment.trim().ifBlank { debtEntity?.counterparty.orEmpty() }
        val txEntity =
            TransactionEntity(
                id = txId,
                userId = userId,
                occurredAt = input.occurredAt,
                type = input.type.wireName,
                amountMinor = input.amountMinor,
                categoryId = if (input.type.allowsCategory()) input.categoryId?.takeIf { it.isNotBlank() } else null,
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
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return txId
    }

    suspend fun updateTransactionOffline(userId: String, transactionId: String, input: TransactionDraftInput): Boolean {
        val existing = database.transactionDao().getById(transactionId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val updated =
            TransactionEntity(
                id = existing.id,
                userId = userId,
                occurredAt = input.occurredAt,
                type = input.type.wireName,
                amountMinor = input.amountMinor,
                categoryId = if (input.type.allowsCategory()) input.categoryId?.takeIf { it.isNotBlank() } else null,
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
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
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
        return true
    }

    suspend fun softDeleteTransactionOffline(transactionId: String): TransactionEntity? {
        val existing = database.transactionDao().getById(transactionId) ?: return null
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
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
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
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
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
    }

    private fun encodeTransactionPayload(entity: TransactionEntity): String = syncPayloadJson.encodeToString(
        SyncTransactionPayload(
            occurredAt = entity.occurredAt,
            type = entity.type,
            amountMinor = entity.amountMinor,
            categoryId = entity.categoryId,
            accountFromId = entity.accountFromId,
            accountToId = entity.accountToId,
            goalId = entity.goalId,
            debtId = entity.debtId,
            recurringPaymentId = entity.recurringPaymentId,
            comment = entity.comment,
            status = entity.status,
            source = entity.source,
            externalHash = entity.externalHash?.takeIf { it.isNotBlank() },
            createdAt = entity.createdAt
        )
    )

    private fun encodeDebtPayload(entity: DebtEntity): String = syncPayloadJson.encodeToString(
        SyncDebtPayload(
            direction = entity.direction,
            counterparty = entity.counterparty,
            amountMinor = entity.amountMinor,
            manualRepaidMinor = entity.manualRepaidMinor,
            openedAt = entity.openedAt,
            dueDate = entity.dueDate,
            comment = entity.comment,
            createdAt = entity.createdAt
        )
    )
}
