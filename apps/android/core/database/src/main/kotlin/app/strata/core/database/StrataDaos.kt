package app.strata.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppMetaDao {
    @Query("SELECT value FROM app_meta WHERE `key` = :key LIMIT 1")
    suspend fun getValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: AppMetaEntity)

    @Query("DELETE FROM app_meta WHERE `key` = :key")
    suspend fun delete(key: String)
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE deleted_at IS NULL")
    suspend fun getActive(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AccountEntity>)

    @Query("DELETE FROM accounts")
    suspend fun clearAll()
}

@Dao
interface SavingsRuleDao {
    @Query("SELECT * FROM savings_rules WHERE deleted_at IS NULL")
    fun observeActive(): Flow<List<SavingsRuleEntity>>

    @Query("SELECT * FROM savings_rules WHERE deleted_at IS NULL")
    suspend fun getActive(): List<SavingsRuleEntity>

    @Query("SELECT * FROM savings_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavingsRuleEntity?

    @Query("SELECT * FROM savings_rules WHERE account_id = :accountId LIMIT 1")
    suspend fun getAnyByAccountId(accountId: String): SavingsRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavingsRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SavingsRuleEntity>)

    @Query("DELETE FROM savings_rules")
    suspend fun clearAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE deleted_at IS NULL ORDER BY sort_order ASC, name ASC")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE deleted_at IS NULL ORDER BY sort_order ASC, name ASC")
    suspend fun getActive(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CategoryEntity>)

    @Query("DELETE FROM categories")
    suspend fun clearAll()
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals WHERE deleted_at IS NULL ORDER BY sort_order ASC, name ASC")
    fun observeActive(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE deleted_at IS NULL ORDER BY sort_order ASC, name ASC")
    suspend fun getActive(): List<GoalEntity>

    @Query("SELECT * FROM goals WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: GoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<GoalEntity>)

    @Query("DELETE FROM goals")
    suspend fun clearAll()
}

@Dao
interface GoalTransferDao {
    @Query("SELECT * FROM goal_transfers WHERE deleted_at IS NULL ORDER BY occurred_at DESC")
    fun observeActive(): Flow<List<GoalTransferEntity>>

    @Query("SELECT * FROM goal_transfers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GoalTransferEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: GoalTransferEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<GoalTransferEntity>)

    @Query("DELETE FROM goal_transfers")
    suspend fun clearAll()
}

@Dao
interface RecurringPaymentDao {
    @Query("SELECT * FROM recurring_payments WHERE deleted_at IS NULL ORDER BY day_of_month ASC, name ASC")
    fun observeActive(): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments WHERE deleted_at IS NULL ORDER BY day_of_month ASC, name ASC")
    suspend fun getActive(): List<RecurringPaymentEntity>

    @Query("SELECT * FROM recurring_payments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecurringPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecurringPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RecurringPaymentEntity>)

    @Query("DELETE FROM recurring_payments")
    suspend fun clearAll()
}

@Dao
interface RecurringPaymentMarkDao {
    @Query("SELECT * FROM recurring_payment_marks WHERE deleted_at IS NULL")
    fun observeActive(): Flow<List<RecurringPaymentMarkEntity>>

    @Query("SELECT * FROM recurring_payment_marks WHERE deleted_at IS NULL")
    suspend fun getActive(): List<RecurringPaymentMarkEntity>

    @Query("SELECT * FROM recurring_payment_marks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecurringPaymentMarkEntity?

    @Query(
        "SELECT * FROM recurring_payment_marks " +
            "WHERE recurring_payment_id = :paymentId AND period_key = :periodKey LIMIT 1"
    )
    suspend fun getAnyByPaymentAndPeriod(paymentId: String, periodKey: String): RecurringPaymentMarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecurringPaymentMarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RecurringPaymentMarkEntity>)

    @Query("DELETE FROM recurring_payment_marks")
    suspend fun clearAll()
}

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts WHERE deleted_at IS NULL ORDER BY opened_at ASC")
    fun observeActive(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE deleted_at IS NULL ORDER BY opened_at ASC")
    suspend fun getActive(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DebtEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DebtEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DebtEntity>)

    @Query("DELETE FROM debts")
    suspend fun clearAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE deleted_at IS NULL ORDER BY occurred_at DESC, created_at DESC")
    fun observeActive(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deleted_at IS NULL ORDER BY occurred_at DESC, created_at DESC")
    suspend fun getActive(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE external_hash = :externalHash LIMIT 1")
    suspend fun getByExternalHash(externalHash: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TransactionEntity>)

    @Query("DELETE FROM transactions")
    suspend fun clearAll()
}

@Dao
interface TransactionSplitDao {
    @Query("SELECT * FROM transaction_splits WHERE deleted_at IS NULL ORDER BY created_at ASC, id ASC")
    fun observeActive(): Flow<List<TransactionSplitEntity>>

    @Query(
        "SELECT * FROM transaction_splits WHERE transaction_id = :transactionId AND deleted_at IS NULL " +
            "ORDER BY created_at ASC, id ASC"
    )
    suspend fun getActiveForTransaction(transactionId: String): List<TransactionSplitEntity>

    @Query(
        "SELECT * FROM transaction_splits WHERE transaction_id IN (:transactionIds) AND deleted_at IS NULL " +
            "ORDER BY created_at ASC, id ASC"
    )
    suspend fun getActiveForTransactions(transactionIds: List<String>): List<TransactionSplitEntity>

    @Query("SELECT * FROM transaction_splits WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionSplitEntity?

    @Query("SELECT * FROM transaction_splits WHERE transaction_id = :transactionId AND deleted_at = :deletedAt")
    suspend fun getByTransactionAndDeletedAt(transactionId: String, deletedAt: String): List<TransactionSplitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransactionSplitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TransactionSplitEntity>)

    @Query("DELETE FROM transaction_splits")
    suspend fun clearAll()
}

@Dao
interface PendingMutationDao {
    @Query("SELECT COUNT(*) FROM pending_mutations")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM pending_mutations ORDER BY created_at_ms ASC LIMIT :limit")
    suspend fun getBatch(limit: Int = 500): List<PendingMutationEntity>

    @Query("SELECT entity || ':' || entity_id FROM pending_mutations")
    suspend fun getAllPendingKeys(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mutation: PendingMutationEntity)

    @Query("DELETE FROM pending_mutations WHERE entity = :entity AND entity_id = :entityId")
    suspend fun deleteByEntityAndId(entity: String, entityId: String)

    @Query(
        "UPDATE pending_mutations SET retry_count = retry_count + 1, last_error = :error " +
            "WHERE entity = :entity AND entity_id = :entityId"
    )
    suspend fun markFailed(entity: String, entityId: String, error: String)

    @Query("DELETE FROM pending_mutations")
    suspend fun clearAll()
}

@Dao
interface CachedProfileDao {
    @Query("SELECT * FROM cached_profile LIMIT 1")
    fun observe(): Flow<CachedProfileEntity?>

    @Query("SELECT * FROM cached_profile LIMIT 1")
    suspend fun get(): CachedProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: CachedProfileEntity)

    @Query("DELETE FROM cached_profile")
    suspend fun clearAll()
}

@Dao
interface CachedFeatureFlagDao {
    @Query("SELECT * FROM cached_feature_flags")
    fun observeAll(): Flow<List<CachedFeatureFlagEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(flags: List<CachedFeatureFlagEntity>)

    @Query("DELETE FROM cached_feature_flags")
    suspend fun clearAll()
}
