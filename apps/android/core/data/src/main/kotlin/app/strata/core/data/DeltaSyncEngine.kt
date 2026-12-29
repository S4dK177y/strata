package app.strata.core.data

import androidx.room.withTransaction
import app.strata.core.database.AppMetaDao
import app.strata.core.database.AppMetaEntity
import app.strata.core.database.CachedFeatureFlagDao
import app.strata.core.database.CachedProfileDao
import app.strata.core.database.PendingMutationDao
import app.strata.core.database.PendingMutationEntity
import app.strata.core.database.StrataDatabase
import app.strata.core.network.SavingsAccrualRunResponseDto
import app.strata.core.network.StrataApiClient
import app.strata.core.network.StrataApiException
import app.strata.core.network.SyncMutationDto
import app.strata.core.network.SyncPullResponseDto
import app.strata.core.network.SyncPushRequestDto
import app.strata.core.network.suspendRunCatching
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

val SYNC_ENTITY_ORDER: List<String> =
    listOf(
        "accounts",
        "savings_rules",
        "categories",
        "goals",
        "debts",
        "recurring_payments",
        "goal_transfers",
        "recurring_payment_marks",
        "transactions",
        "transaction_splits"
    )

private val SYNC_ORDER_MAP: Map<String, Int> = SYNC_ENTITY_ORDER.withIndex().associate { it.value to it.index }

fun sortMutationsForPush(mutations: List<PendingMutationEntity>): List<PendingMutationEntity> = mutations.sortedWith(
    compareBy<PendingMutationEntity>({ SYNC_ORDER_MAP[it.entity] ?: 99 }, { it.createdAtMs })
)

sealed interface SyncRunState {
    data object Idle : SyncRunState

    data object Syncing : SyncRunState

    data class Succeeded(val pushedCount: Int, val pulledCount: Int, val atMs: Long) : SyncRunState

    data class Failed(val message: String) : SyncRunState
}

@Singleton
class DeltaSyncEngine
@Inject
constructor(
    private val database: StrataDatabase,
    private val apiClient: StrataApiClient,
    private val pendingMutationDao: PendingMutationDao,
    private val appMetaDao: AppMetaDao,
    private val cachedFeatureFlagDao: CachedFeatureFlagDao,
    private val cachedProfileDao: CachedProfileDao,
    private val json: Json,
    private val widgetRefreshTrigger: WidgetRefreshTrigger = WidgetRefreshTrigger {}
) {
    private val syncMutex = Mutex()
    private val _syncState = MutableStateFlow<SyncRunState>(SyncRunState.Idle)
    val syncState: StateFlow<SyncRunState> = _syncState.asStateFlow()

    suspend fun syncNow(triggerAccrual: Boolean = true): Result<SyncRunState.Succeeded> = syncMutex.withLock {
        _syncState.value = SyncRunState.Syncing
        try {
            val pushed = pushPendingMutations()
            var pulled = pullDeltaLoop()

            if (triggerAccrual) {
                val todayUtc = LocalDate.now(ZoneOffset.UTC).toString()
                val lastAccrualDate = appMetaDao.getValue(META_LAST_ACCRUAL_DATE)
                if (lastAccrualDate != todayUtc) {
                    val accrualCreated =
                        suspendRunCatching { apiClient.runSavingsAccrual().created.size }.getOrDefault(0)
                    appMetaDao.put(AppMetaEntity(META_LAST_ACCRUAL_DATE, todayUtc, System.currentTimeMillis()))
                    if (accrualCreated > 0) {
                        pulled += pullDeltaLoop()
                    }
                }
            }

            suspendRunCatching {
                val flags = apiClient.getFeatureFlags().flags
                cachedFeatureFlagDao.upsertAll(flags.map { it.toEntity() })
            }

            val nowMs = System.currentTimeMillis()
            appMetaDao.put(AppMetaEntity(META_LAST_SYNC_MS, nowMs.toString(), nowMs))
            suspendRunCatching { widgetRefreshTrigger.refreshAll() }
            val ok = SyncRunState.Succeeded(pushedCount = pushed, pulledCount = pulled, atMs = nowMs)
            _syncState.value = ok
            Result.success(ok)
        } catch (e: StrataApiException) {
            val msg = e.message
            _syncState.value = SyncRunState.Failed(msg)
            Result.failure(e)
        } catch (e: IOException) {
            val msg = e.message ?: "Offline — changes saved locally"
            _syncState.value = SyncRunState.Failed(msg)
            Result.failure(e)
        }
    }

    suspend fun runSavingsAccrualNow(ruleId: String? = null): Result<SavingsAccrualRunResponseDto> =
        syncMutex.withLock {
            _syncState.value = SyncRunState.Syncing
            try {
                val pushed = pushPendingMutations()
                val response = apiClient.runSavingsAccrual(ruleId = ruleId)
                val pulled = pullDeltaLoop()
                val nowMs = System.currentTimeMillis()
                if (ruleId == null) {
                    val todayUtc = LocalDate.now(ZoneOffset.UTC).toString()
                    appMetaDao.put(AppMetaEntity(META_LAST_ACCRUAL_DATE, todayUtc, nowMs))
                }
                appMetaDao.put(AppMetaEntity(META_LAST_SYNC_MS, nowMs.toString(), nowMs))
                runCatching { widgetRefreshTrigger.refreshAll() }
                _syncState.value = SyncRunState.Succeeded(pushedCount = pushed, pulledCount = pulled, atMs = nowMs)
                Result.success(response)
            } catch (e: StrataApiException) {
                _syncState.value = SyncRunState.Failed(e.message)
                Result.failure(e)
            } catch (e: IOException) {
                _syncState.value = SyncRunState.Failed(e.message ?: "Offline")
                Result.failure(e)
            }
        }

    private suspend fun pushPendingMutations(): Int {
        var totalApplied = 0
        while (true) {
            val batch = sortMutationsForPush(pendingMutationDao.getBatch(PUSH_BATCH_SIZE))
            if (batch.isEmpty()) break

            val partitioned = partitionBatchWithAtomicDebtPairs(batch, json)
            var anyProgress = false

            if (partitioned.beforeAtomic.isNotEmpty()) {
                val (applied, progressed) = pushSyncBatch(partitioned.beforeAtomic)
                totalApplied += applied
                anyProgress = anyProgress || progressed
            }

            for (pair in partitioned.atomicPairs) {
                try {
                    val response = apiClient.createTransactionWithDebt(pair.request)
                    val debtEntity = response.debt.toEntity()
                    val txEntity = response.transaction.toEntity()
                    database.withTransaction {
                        database.debtDao().upsert(debtEntity)
                        database.transactionDao().upsert(txEntity)
                        pendingMutationDao.deleteByEntityAndId("debts", pair.debtMutation.entityId)
                        pendingMutationDao.deleteByEntityAndId("transactions", pair.txMutation.entityId)
                    }
                    totalApplied += 2
                    anyProgress = true
                } catch (e: StrataApiException) {
                    if (e.statusCode == 401 || e.statusCode == 403) {
                        throw e
                    }
                    pendingMutationDao.markFailed("debts", pair.debtMutation.entityId, e.message)
                    pendingMutationDao.markFailed("transactions", pair.txMutation.entityId, e.message)
                }
            }

            if (partitioned.afterAtomic.isNotEmpty()) {
                val (applied, progressed) = pushSyncBatch(partitioned.afterAtomic)
                totalApplied += applied
                anyProgress = anyProgress || progressed
            }

            if (!anyProgress || batch.size < PUSH_BATCH_SIZE) break
        }
        return totalApplied
    }

    private suspend fun pushSyncBatch(mutations: List<PendingMutationEntity>): Pair<Int, Boolean> {
        val dtos =
            mutations.map { m ->
                val rawPayload = m.payloadJson
                val payloadEl =
                    if (m.operation == "upsert" && !rawPayload.isNullOrBlank()) {
                        json.parseToJsonElement(rawPayload)
                    } else {
                        null
                    }
                SyncMutationDto(
                    entity = m.entity,
                    operation = m.operation,
                    id = m.entityId,
                    updatedAt = m.updatedAt,
                    payload = payloadEl
                )
            }

        val response = apiClient.syncPush(SyncPushRequestDto(mutations = dtos))
        var applied = 0
        var anyProgress = false
        for (res in response.results) {
            when (res.status) {
                "applied", "conflict_server_wins" -> {
                    pendingMutationDao.deleteByEntityAndId(res.entity, res.id)
                    applied++
                    anyProgress = true
                }
                else -> {
                    pendingMutationDao.markFailed(
                        entity = res.entity,
                        entityId = res.id,
                        error = res.reason ?: res.status
                    )
                }
            }
        }
        return applied to anyProgress
    }

    private suspend fun pullDeltaLoop(): Int {
        var cursor = appMetaDao.getValue(META_SYNC_CURSOR)
        var totalRows = 0
        var pages = 0

        while (pages < MAX_PULL_PAGES) {
            pages++
            val response = apiClient.syncPull(since = cursor, limit = PULL_PAGE_SIZE)
            val pendingKeys = pendingMutationDao.getAllPendingKeys().toSet()
            val count = applyPullBundle(response, pendingKeys)
            totalRows += count

            val nextCursor = response.nextSince ?: response.serverTime
            appMetaDao.put(AppMetaEntity(META_SYNC_CURSOR, nextCursor, System.currentTimeMillis()))
            if (!response.hasMore || nextCursor == cursor) break
            cursor = nextCursor
        }
        return totalRows
    }

    private suspend fun applyPullBundle(response: SyncPullResponseDto, pendingKeys: Set<String>): Int {
        val c = response.changes
        val accRows = c.accounts.filter { "accounts:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val srRows = c.savingsRules.filter { "savings_rules:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val catRows = c.categories.filter { "categories:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val goalRows = c.goals.filter { "goals:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val gtRows = c.goalTransfers.filter { "goal_transfers:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val recRows = c.recurringPayments.filter { "recurring_payments:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val rpmRows =
            c.recurringPaymentMarks
                .filter { "recurring_payment_marks:${it.id}" !in pendingKeys }
                .map { it.toEntity() }
        val debtRows = c.debts.filter { "debts:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val txRows = c.transactions.filter { "transactions:${it.id}" !in pendingKeys }.map { it.toEntity() }
        val splitRows =
            c.transactionSplits
                .filter { "transaction_splits:${it.id}" !in pendingKeys }
                .map { it.toEntity() }

        database.withTransaction {
            if (accRows.isNotEmpty()) database.accountDao().upsertAll(accRows)
            if (srRows.isNotEmpty()) database.savingsRuleDao().upsertAll(srRows)
            if (catRows.isNotEmpty()) database.categoryDao().upsertAll(catRows)
            if (goalRows.isNotEmpty()) database.goalDao().upsertAll(goalRows)
            if (gtRows.isNotEmpty()) database.goalTransferDao().upsertAll(gtRows)
            if (recRows.isNotEmpty()) database.recurringPaymentDao().upsertAll(recRows)
            if (rpmRows.isNotEmpty()) database.recurringPaymentMarkDao().upsertAll(rpmRows)
            if (debtRows.isNotEmpty()) database.debtDao().upsertAll(debtRows)
            if (txRows.isNotEmpty()) database.transactionDao().upsertAll(txRows)
            if (splitRows.isNotEmpty()) database.transactionSplitDao().upsertAll(splitRows)
        }

        return accRows.size + srRows.size + catRows.size + goalRows.size + gtRows.size +
            recRows.size + rpmRows.size + debtRows.size + txRows.size + splitRows.size
    }

    suspend fun clearAllUserLocalData() {
        database.withTransaction {
            database.accountDao().clearAll()
            database.savingsRuleDao().clearAll()
            database.categoryDao().clearAll()
            database.goalDao().clearAll()
            database.goalTransferDao().clearAll()
            database.recurringPaymentDao().clearAll()
            database.recurringPaymentMarkDao().clearAll()
            database.debtDao().clearAll()
            database.transactionDao().clearAll()
            database.transactionSplitDao().clearAll()
            pendingMutationDao.clearAll()
            cachedProfileDao.clearAll()
            cachedFeatureFlagDao.clearAll()
            appMetaDao.delete(META_SYNC_CURSOR)
            appMetaDao.delete(META_LAST_SYNC_MS)
            appMetaDao.delete(META_LAST_ACCRUAL_DATE)
        }
        _syncState.value = SyncRunState.Idle
    }

    companion object {
        const val META_SYNC_CURSOR = "sync_cursor"
        const val META_LAST_SYNC_MS = "last_sync_ms"
        const val META_LAST_ACCRUAL_DATE = "last_accrual_check_date"
        private const val PUSH_BATCH_SIZE = 500
        private const val PULL_PAGE_SIZE = 500
        private const val MAX_PULL_PAGES = 50
    }
}
