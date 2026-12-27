package app.strata.core.data

import android.content.Context
import androidx.room.withTransaction
import app.strata.core.database.AccountEntity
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

@Serializable
private data class SyncAccountPayload(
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
private data class SyncTransactionPayload(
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
    @SerialName("created_at") val createdAt: String
)

@Singleton
class FinanceLocalRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val database: StrataDatabase,
    private val json: Json
) {
    val accounts: Flow<List<FinanceAccount>> =
        database.accountDao().observeActive().map { list -> list.map { it.toFinance() } }

    val savingsRules: Flow<List<FinanceSavingsRule>> =
        database.savingsRuleDao().observeActive().map { list -> list.map { it.toFinance() } }

    val categories: Flow<List<FinanceCategory>> =
        database.categoryDao().observeActive().map { list -> list.map { it.toFinance() } }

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
            json.encodeToString(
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
    ): String {
        val nowIso = Instant.now().toString()
        val id = UUID.randomUUID().toString()
        val entity =
            TransactionEntity(
                id = id,
                userId = userId,
                occurredAt = nowIso,
                type = type,
                amountMinor = amountMinor,
                categoryId = categoryId,
                accountFromId = accountFromId,
                accountToId = null,
                goalId = null,
                debtId = null,
                recurringPaymentId = null,
                comment = comment.trim(),
                status = "confirmed",
                source = "android",
                externalHash = null,
                createdAt = nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        val payload =
            json.encodeToString(
                SyncTransactionPayload(
                    occurredAt = nowIso,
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
                    createdAt = nowIso
                )
            )
        database.withTransaction {
            database.transactionDao().upsert(entity)
            database.pendingMutationDao().upsert(
                PendingMutationEntity(
                    id = "transactions:$id",
                    entity = "transactions",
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
}
