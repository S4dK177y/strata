package app.strata.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.strata.core.security.DatabaseKeyManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        AppMetaEntity::class,
        AccountEntity::class,
        SavingsRuleEntity::class,
        CategoryEntity::class,
        GoalEntity::class,
        GoalTransferEntity::class,
        RecurringPaymentEntity::class,
        RecurringPaymentMarkEntity::class,
        DebtEntity::class,
        TransactionEntity::class,
        TransactionSplitEntity::class,
        PendingMutationEntity::class,
        CachedProfileEntity::class,
        CachedFeatureFlagEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class StrataDatabase : RoomDatabase() {
    abstract fun appMetaDao(): AppMetaDao
    abstract fun accountDao(): AccountDao
    abstract fun savingsRuleDao(): SavingsRuleDao
    abstract fun categoryDao(): CategoryDao
    abstract fun goalDao(): GoalDao
    abstract fun goalTransferDao(): GoalTransferDao
    abstract fun recurringPaymentDao(): RecurringPaymentDao
    abstract fun recurringPaymentMarkDao(): RecurringPaymentMarkDao
    abstract fun debtDao(): DebtDao
    abstract fun transactionDao(): TransactionDao
    abstract fun transactionSplitDao(): TransactionSplitDao
    abstract fun pendingMutationDao(): PendingMutationDao
    abstract fun cachedProfileDao(): CachedProfileDao
    abstract fun cachedFeatureFlagDao(): CachedFeatureFlagDao
}

val MIGRATION_1_2: Migration =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            createCoreFinanceTables(db)
            createPlansAndLedgerTables(db)
            createSyncAndCacheTables(db)
        }
    }

val MIGRATION_2_3: Migration =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            createTransactionSplitsTable(db)
        }
    }

private fun createTransactionSplitsTable(db: SupportSQLiteDatabase) {
    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `transaction_splits` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `transaction_id` TEXT NOT NULL,
                    `category_id` TEXT,
                    `amount_minor` INTEGER NOT NULL,
                    `comment` TEXT NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_transaction_splits_transaction_id` " +
            "ON `transaction_splits` (`transaction_id`)"
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_transaction_splits_user_id_updated_at` " +
            "ON `transaction_splits` (`user_id`, `updated_at`)"
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_transaction_splits_category_id` " +
            "ON `transaction_splits` (`category_id`)"
    )
}

private fun createCoreFinanceTables(db: SupportSQLiteDatabase) {
    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `accounts` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `currency` TEXT NOT NULL,
                    `initial_balance_minor` INTEGER NOT NULL,
                    `credit_limit_minor` INTEGER NOT NULL,
                    `bank_name` TEXT,
                    `last4_digits` TEXT,
                    `is_active` INTEGER NOT NULL,
                    `is_default` INTEGER NOT NULL,
                    `credit_payment_due_day` INTEGER,
                    `credit_grace_end_date` TEXT,
                    `credit_min_payment_minor` INTEGER,
                    `sort_order` INTEGER NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_accounts_user_id_updated_at` ON `accounts` (`user_id`, `updated_at`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `savings_rules` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `account_id` TEXT NOT NULL,
                    `accrual_type` TEXT NOT NULL,
                    `base_rate` REAL NOT NULL,
                    `promo_rate` REAL NOT NULL,
                    `promo_end_date` TEXT,
                    `capitalization` INTEGER NOT NULL,
                    `min_balance_override_minor` INTEGER,
                    `auto_accrual` INTEGER NOT NULL,
                    `payout_day` INTEGER NOT NULL,
                    `auto_accrual_mode` TEXT NOT NULL,
                    `payout_account_id` TEXT,
                    `last_accrued_period` TEXT,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_rules_account_id` ON `savings_rules` (`account_id`)")
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_savings_rules_user_id_updated_at` " +
            "ON `savings_rules` (`user_id`, `updated_at`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `categories` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `kind` TEXT NOT NULL,
                    `is_passive` INTEGER NOT NULL,
                    `monthly_limit_minor` INTEGER,
                    `icon` TEXT,
                    `color` TEXT,
                    `hint` TEXT,
                    `sort_order` INTEGER NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_categories_user_id_updated_at` " +
            "ON `categories` (`user_id`, `updated_at`)"
    )
}

private fun createPlansAndLedgerTables(db: SupportSQLiteDatabase) {
    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `goals` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `priority` TEXT NOT NULL,
                    `target_amount_minor` INTEGER NOT NULL,
                    `initial_amount_minor` INTEGER NOT NULL,
                    `monthly_plan_minor` INTEGER NOT NULL,
                    `storage_account_id` TEXT,
                    `is_archived` INTEGER NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_goals_user_id_updated_at` ON `goals` (`user_id`, `updated_at`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `goal_transfers` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `from_goal_id` TEXT NOT NULL,
                    `to_goal_id` TEXT NOT NULL,
                    `amount_minor` INTEGER NOT NULL,
                    `occurred_at` TEXT NOT NULL,
                    `comment` TEXT NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_goal_transfers_user_id_updated_at` " +
            "ON `goal_transfers` (`user_id`, `updated_at`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `recurring_payments` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `category_id` TEXT,
                    `account_id` TEXT,
                    `amount_minor` INTEGER NOT NULL,
                    `day_of_month` INTEGER NOT NULL,
                    `cadence` TEXT NOT NULL,
                    `match_keyword` TEXT,
                    `is_active` INTEGER NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_recurring_payments_user_id_updated_at` " +
            "ON `recurring_payments` (`user_id`, `updated_at`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `recurring_payment_marks` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `recurring_payment_id` TEXT NOT NULL,
                    `period_key` TEXT NOT NULL,
                    `marked_at` TEXT NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_recurring_payment_marks_recurring_payment_id` " +
            "ON `recurring_payment_marks` (`recurring_payment_id`)"
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_recurring_payment_marks_user_id_updated_at` " +
            "ON `recurring_payment_marks` (`user_id`, `updated_at`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `debts` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `direction` TEXT NOT NULL,
                    `counterparty` TEXT NOT NULL,
                    `amount_minor` INTEGER NOT NULL,
                    `manual_repaid_minor` INTEGER NOT NULL,
                    `opened_at` TEXT NOT NULL,
                    `due_date` TEXT,
                    `comment` TEXT NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_debts_user_id_updated_at` ON `debts` (`user_id`, `updated_at`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `transactions` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `user_id` TEXT NOT NULL,
                    `occurred_at` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `amount_minor` INTEGER NOT NULL,
                    `category_id` TEXT,
                    `account_from_id` TEXT,
                    `account_to_id` TEXT,
                    `goal_id` TEXT,
                    `debt_id` TEXT,
                    `recurring_payment_id` TEXT,
                    `comment` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `source` TEXT NOT NULL,
                    `external_hash` TEXT,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    `deleted_at` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_transactions_user_id_occurred_at` " +
            "ON `transactions` (`user_id`, `occurred_at`)"
    )
    db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_transactions_user_id_updated_at` " +
            "ON `transactions` (`user_id`, `updated_at`)"
    )
}

private fun createSyncAndCacheTables(db: SupportSQLiteDatabase) {
    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `pending_mutations` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `entity` TEXT NOT NULL,
                    `entity_id` TEXT NOT NULL,
                    `operation` TEXT NOT NULL,
                    `payload_json` TEXT,
                    `updated_at` TEXT NOT NULL,
                    `created_at_ms` INTEGER NOT NULL,
                    `retry_count` INTEGER NOT NULL,
                    `last_error` TEXT
                )
        """.trimIndent()
    )
    db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_mutations_entity_entity_id` " +
            "ON `pending_mutations` (`entity`, `entity_id`)"
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `cached_profile` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `email` TEXT,
                    `role` TEXT NOT NULL,
                    `display_name` TEXT NOT NULL,
                    `locale` TEXT NOT NULL,
                    `base_currency` TEXT NOT NULL,
                    `theme` TEXT NOT NULL,
                    `accent` TEXT NOT NULL,
                    `privacy_blur_default` INTEGER NOT NULL,
                    `onboarding_completed` INTEGER NOT NULL,
                    `invite_redeemed_at` TEXT,
                    `tour_completed_at` TEXT,
                    `dashboard_layout_json` TEXT,
                    `wrapped_settings_json` TEXT NOT NULL,
                    `invite_required` INTEGER NOT NULL,
                    `aal` TEXT NOT NULL,
                    `mfa_enabled` INTEGER NOT NULL,
                    `mfa_required` INTEGER NOT NULL,
                    `created_at` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL
                )
        """.trimIndent()
    )

    db.execSQL(
        """
                CREATE TABLE IF NOT EXISTS `cached_feature_flags` (
                    `key` TEXT NOT NULL PRIMARY KEY,
                    `enabled` INTEGER NOT NULL,
                    `starts_at` TEXT,
                    `ends_at` TEXT,
                    `admin_preview` INTEGER NOT NULL,
                    `config_json` TEXT NOT NULL,
                    `updated_at` TEXT NOT NULL
                )
        """.trimIndent()
    )
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    private const val DATABASE_NAME = "strata.db"

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context, databaseKeyManager: DatabaseKeyManager): StrataDatabase {
        System.loadLibrary("sqlcipher")
        val rawHexKey = databaseKeyManager.getOrCreateRawKeyHex()
        val dbFile = context.getDatabasePath(DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        SqlCipherMigration.migratePlaintextToSqlCipherIfNeeded(dbFile, rawHexKey)
        val keyBytes =
            DatabaseKeyManager.toRawSqlCipherKeyLiteral(rawHexKey).toByteArray(Charsets.UTF_8)
        val factory = SupportOpenHelperFactory(keyBytes)
        return Room
            .databaseBuilder(context, StrataDatabase::class.java, DATABASE_NAME)
            .openHelperFactory(factory)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
    }

    @Provides
    fun provideAppMetaDao(db: StrataDatabase): AppMetaDao = db.appMetaDao()

    @Provides
    fun provideAccountDao(db: StrataDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideSavingsRuleDao(db: StrataDatabase): SavingsRuleDao = db.savingsRuleDao()

    @Provides
    fun provideCategoryDao(db: StrataDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun provideGoalDao(db: StrataDatabase): GoalDao = db.goalDao()

    @Provides
    fun provideGoalTransferDao(db: StrataDatabase): GoalTransferDao = db.goalTransferDao()

    @Provides
    fun provideRecurringPaymentDao(db: StrataDatabase): RecurringPaymentDao = db.recurringPaymentDao()

    @Provides
    fun provideRecurringPaymentMarkDao(db: StrataDatabase): RecurringPaymentMarkDao = db.recurringPaymentMarkDao()

    @Provides
    fun provideDebtDao(db: StrataDatabase): DebtDao = db.debtDao()

    @Provides
    fun provideTransactionDao(db: StrataDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideTransactionSplitDao(db: StrataDatabase): TransactionSplitDao = db.transactionSplitDao()

    @Provides
    fun providePendingMutationDao(db: StrataDatabase): PendingMutationDao = db.pendingMutationDao()

    @Provides
    fun provideCachedProfileDao(db: StrataDatabase): CachedProfileDao = db.cachedProfileDao()

    @Provides
    fun provideCachedFeatureFlagDao(db: StrataDatabase): CachedFeatureFlagDao = db.cachedFeatureFlagDao()
}
