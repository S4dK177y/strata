package app.strata.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Entity(tableName = "app_meta")
data class AppMetaEntity(@PrimaryKey val key: String, val value: String, val updatedAtMs: Long)

@Dao
interface AppMetaDao {
    @Query("SELECT value FROM app_meta WHERE `key` = :key LIMIT 1")
    suspend fun getValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: AppMetaEntity)
}

@Database(
    entities = [AppMetaEntity::class],
    version = 1,
    exportSchema = true
)
abstract class StrataDatabase : RoomDatabase() {
    abstract fun appMetaDao(): AppMetaDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): StrataDatabase = Room
        .databaseBuilder(context, StrataDatabase::class.java, "strata.db")
        .build()

    @Provides
    fun provideAppMetaDao(database: StrataDatabase): AppMetaDao = database.appMetaDao()
}
