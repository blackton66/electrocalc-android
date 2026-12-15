package ru.electrocalc.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

/** Запись учёта работ (бухгалтерия). date — ISO yyyy-MM-dd (стартовая дата диапазона). */
@Entity(tableName = "works")
data class WorkEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val dateText: String = "",
    val address: String = "",
    val source: String = "",
    val works: String = "",
    val areaM2: Double? = null,
    val income: Long = 0,
    val projectId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface WorkDao {
    @Query("SELECT * FROM works ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<WorkEntry>>

    @Query("SELECT COUNT(*) FROM works")
    suspend fun count(): Int

    @Insert
    suspend fun insert(entry: WorkEntry): Long

    @Insert
    suspend fun insertAll(entries: List<WorkEntry>)

    @Query("DELETE FROM works WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [WorkEntry::class], version = 1, exportSchema = false)
abstract class ElectroCalcDb : RoomDatabase() {
    abstract fun workDao(): WorkDao
}

/**
 * Миграции схемы. При bump версии ОБЯЗАТЕльно добавлять Migration сюда:
 * без fallbackToDestructiveMigration Room не пересоздаёт таблицу и не теряет
 * добавленные вручную записи (при отсутствии migration сборка упадёт явно,
 * а не молча сотрёт данные).
 */
val MIGRATIONS: Array<Migration> = arrayOf(
    // пример будущего: Migration(1, 2) { db -> db.execSQL("ALTER TABLE works ADD COLUMN ...") }
)

@Module
@InstallIn(SingletonComponent::class)
object DbModule {
    @Provides
    @Singleton
    fun provideDb(@ApplicationContext ctx: Context): ElectroCalcDb =
        Room.databaseBuilder(ctx, ElectroCalcDb::class.java, "electrocalc.db")
            .addMigrations(*MIGRATIONS)
            .build()

    @Provides
    fun provideWorkDao(db: ElectroCalcDb): WorkDao = db.workDao()
}