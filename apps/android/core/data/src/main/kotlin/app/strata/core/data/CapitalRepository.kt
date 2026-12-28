package app.strata.core.data

import android.content.Context
import androidx.room.withTransaction
import app.strata.core.database.AccountEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.database.SavingsRuleEntity
import app.strata.core.database.StrataDatabase
import app.strata.core.finance.AccountType
import app.strata.core.finance.SavingsAccrualType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class CapitalRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val database: StrataDatabase
) {
    suspend fun saveAccountOffline(userId: String, accountId: String?, input: AccountDraftInput): String {
        val existing = accountId?.let { database.accountDao().getById(it) }
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val nowIso = nextMonotonicUpdatedAt(existing?.updatedAt)
        val isCredit = input.type == AccountType.CREDIT
        val effectiveDefault = input.isDefault && input.isActive
        val createdAtMs = System.currentTimeMillis()
        val nextSortOrder =
            existing?.sortOrder ?: ((database.accountDao().getActive().maxOfOrNull { it.sortOrder } ?: -1) + 1)

        val entity =
            AccountEntity(
                id = targetId,
                userId = userId,
                name = input.name.trim(),
                type = input.type.wireName,
                currency = input.currency,
                initialBalanceMinor = input.initialBalanceMinor,
                creditLimitMinor = if (isCredit) max(0L, input.creditLimitMinor) else 0L,
                bankName = input.bankName?.trim()?.takeIf { it.isNotBlank() },
                last4Digits = input.last4Digits?.filter { it.isDigit() }?.takeIf { it.length == 4 },
                isActive = input.isActive,
                isDefault = effectiveDefault,
                creditPaymentDueDay = if (isCredit) input.creditPaymentDueDay?.coerceIn(1, 31) else null,
                creditGraceEndDate = if (isCredit) input.creditGraceEndDate?.takeIf { it.isNotBlank() } else null,
                creditMinPaymentMinor = if (isCredit) input.creditMinPaymentMinor?.let { max(0L, it) } else null,
                sortOrder = nextSortOrder,
                createdAt = existing?.createdAt ?: nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )

        database.withTransaction {
            var offsetMs = 0L
            if (effectiveDefault) {
                val others = database.accountDao().getActive().filter { it.isDefault && it.id != targetId }
                for (other in others) {
                    val clearedAt = nextMonotonicUpdatedAt(other.updatedAt)
                    val cleared = other.copy(isDefault = false, updatedAt = clearedAt)
                    database.accountDao().upsert(cleared)
                    database.enqueueUpsertMutation(
                        entity = "accounts",
                        entityId = cleared.id,
                        payloadJson = encodeAccountPayload(cleared),
                        updatedAt = clearedAt,
                        createdAtMs = createdAtMs + offsetMs
                    )
                    offsetMs += 1L
                }
            }
            database.accountDao().upsert(entity)
            database.enqueueUpsertMutation(
                entity = "accounts",
                entityId = entity.id,
                payloadJson = encodeAccountPayload(entity),
                updatedAt = nowIso,
                createdAtMs = createdAtMs + offsetMs
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return targetId
    }

    suspend fun setDefaultAccountOffline(userId: String, accountId: String): Boolean {
        val target = database.accountDao().getById(accountId) ?: return false
        if (!target.isActive || target.deletedAt != null) return false
        val createdAtMs = System.currentTimeMillis()
        database.withTransaction {
            var offsetMs = 0L
            val others = database.accountDao().getActive().filter { it.isDefault && it.id != accountId }
            for (other in others) {
                val clearedAt = nextMonotonicUpdatedAt(other.updatedAt)
                val cleared = other.copy(isDefault = false, updatedAt = clearedAt)
                database.accountDao().upsert(cleared)
                database.enqueueUpsertMutation(
                    entity = "accounts",
                    entityId = cleared.id,
                    payloadJson = encodeAccountPayload(cleared),
                    updatedAt = clearedAt,
                    createdAtMs = createdAtMs + offsetMs
                )
                offsetMs += 1L
            }
            val updatedAt = nextMonotonicUpdatedAt(target.updatedAt)
            val updated = target.copy(userId = userId, isDefault = true, updatedAt = updatedAt)
            database.accountDao().upsert(updated)
            database.enqueueUpsertMutation(
                entity = "accounts",
                entityId = updated.id,
                payloadJson = encodeAccountPayload(updated),
                updatedAt = updatedAt,
                createdAtMs = createdAtMs + offsetMs
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun toggleArchiveAccountOffline(accountId: String): Boolean {
        val existing = database.accountDao().getById(accountId) ?: return false
        val nextActive = !existing.isActive
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val updated =
            existing.copy(
                isActive = nextActive,
                isDefault = if (nextActive) existing.isDefault else false,
                updatedAt = updatedAt
            )
        database.withTransaction {
            database.accountDao().upsert(updated)
            database.enqueueUpsertMutation(
                entity = "accounts",
                entityId = updated.id,
                payloadJson = encodeAccountPayload(updated),
                updatedAt = updatedAt,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun reorderAccountsOffline(orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        val baseMs = System.currentTimeMillis()
        var anyChanged = false
        database.withTransaction {
            val activeById = database.accountDao().getActive().associateBy { it.id }
            orderedIds.forEachIndexed { idx, id ->
                val acc = activeById[id] ?: return@forEachIndexed
                if (acc.sortOrder != idx) {
                    val updatedAt = nextMonotonicUpdatedAt(acc.updatedAt)
                    val updated = acc.copy(sortOrder = idx, updatedAt = updatedAt)
                    database.accountDao().upsert(updated)
                    database.enqueueUpsertMutation(
                        entity = "accounts",
                        entityId = updated.id,
                        payloadJson = encodeAccountPayload(updated),
                        updatedAt = updatedAt,
                        createdAtMs = baseMs + idx
                    )
                    anyChanged = true
                }
            }
        }
        if (anyChanged) DeltaSyncWorker.enqueueImmediate(context)
    }

    suspend fun softDeleteAccountOffline(accountId: String): Boolean {
        val existing = database.accountDao().getById(accountId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone =
            existing.copy(
                isActive = false,
                isDefault = false,
                deletedAt = updatedAt,
                updatedAt = updatedAt
            )
        database.withTransaction {
            database.accountDao().upsert(tombstone)
            database.enqueueDeleteMutation("accounts", accountId, updatedAt, System.currentTimeMillis())
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun saveCategoryOffline(userId: String, categoryId: String?, input: CategoryDraftInput): String {
        val existing = categoryId?.let { database.categoryDao().getById(it) }
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val nowIso = nextMonotonicUpdatedAt(existing?.updatedAt)
        val isExpense = input.kind == "expense"
        val nextSortOrder =
            existing?.sortOrder ?: ((database.categoryDao().getActive().maxOfOrNull { it.sortOrder } ?: -1) + 1)

        val entity =
            CategoryEntity(
                id = targetId,
                userId = userId,
                name = input.name.trim(),
                kind = if (isExpense) "expense" else "income",
                isPassive = if (isExpense) false else input.isPassive,
                monthlyLimitMinor = if (isExpense) input.monthlyLimitMinor?.takeIf { it > 0L } else null,
                icon = input.icon?.trim()?.takeIf { it.isNotBlank() },
                color = input.color?.trim()?.takeIf { it.isNotBlank() },
                hint = input.hint?.trim()?.takeIf { it.isNotBlank() },
                sortOrder = nextSortOrder,
                createdAt = existing?.createdAt ?: nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        database.withTransaction {
            database.categoryDao().upsert(entity)
            database.enqueueUpsertMutation(
                entity = "categories",
                entityId = entity.id,
                payloadJson = encodeCategoryPayload(entity),
                updatedAt = nowIso,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return targetId
    }

    suspend fun updateCategoryIconOffline(categoryId: String, iconKey: String?): Boolean {
        val existing = database.categoryDao().getById(categoryId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val updated = existing.copy(icon = iconKey?.takeIf { it.isNotBlank() }, updatedAt = updatedAt)
        database.withTransaction {
            database.categoryDao().upsert(updated)
            database.enqueueUpsertMutation(
                entity = "categories",
                entityId = updated.id,
                payloadJson = encodeCategoryPayload(updated),
                updatedAt = updatedAt,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun softDeleteCategoryOffline(categoryId: String): Boolean {
        val existing = database.categoryDao().getById(categoryId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
        database.withTransaction {
            database.categoryDao().upsert(tombstone)
            database.enqueueDeleteMutation("categories", categoryId, updatedAt, System.currentTimeMillis())
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }

    suspend fun saveSavingsRuleOffline(userId: String, ruleId: String?, input: SavingsRuleDraftInput): String {
        val existing =
            ruleId?.let { database.savingsRuleDao().getById(it) }
                ?: database.savingsRuleDao().getAnyByAccountId(input.accountId)
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val nowIso = nextMonotonicUpdatedAt(existing?.updatedAt)
        val payoutAccount = input.payoutAccountId?.takeIf { it.isNotBlank() && it != input.accountId }
        val minOverride =
            if (input.accrualType == SavingsAccrualType.MIN_BALANCE) {
                input.minBalanceOverrideMinor?.takeIf { it >= 0L }
            } else {
                null
            }

        val entity =
            SavingsRuleEntity(
                id = targetId,
                userId = userId,
                accountId = input.accountId,
                accrualType = input.accrualType.wireName,
                baseRate = input.baseRate.coerceIn(0.0, 1.0),
                promoRate = input.promoRate.coerceIn(0.0, 1.0),
                promoEndDate = input.promoEndDate?.takeIf { it.isNotBlank() },
                capitalization = input.capitalization,
                minBalanceOverrideMinor = minOverride,
                autoAccrual = input.autoAccrual,
                payoutDay = input.payoutDay.coerceIn(1, 31),
                autoAccrualMode = input.autoAccrualMode.wireName,
                payoutAccountId = payoutAccount,
                lastAccruedPeriod = existing?.lastAccruedPeriod,
                createdAt = existing?.createdAt ?: nowIso,
                updatedAt = nowIso,
                deletedAt = null
            )
        database.withTransaction {
            database.savingsRuleDao().upsert(entity)
            database.enqueueUpsertMutation(
                entity = "savings_rules",
                entityId = entity.id,
                payloadJson = encodeSavingsRulePayload(entity),
                updatedAt = nowIso,
                createdAtMs = System.currentTimeMillis()
            )
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return targetId
    }

    suspend fun softDeleteSavingsRuleOffline(ruleId: String): Boolean {
        val existing = database.savingsRuleDao().getById(ruleId) ?: return false
        val updatedAt = nextMonotonicUpdatedAt(existing.updatedAt)
        val tombstone = existing.copy(deletedAt = updatedAt, updatedAt = updatedAt)
        database.withTransaction {
            database.savingsRuleDao().upsert(tombstone)
            database.enqueueDeleteMutation("savings_rules", ruleId, updatedAt, System.currentTimeMillis())
        }
        DeltaSyncWorker.enqueueImmediate(context)
        return true
    }
}
