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
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

/** Запись учёта работ. date — ISO yyyy-MM-dd; cloudId — id строки в Supabase.works
 *  (null = ещё не отправлена); tombstone = помечена на удаление в облаке. */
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
    val expense: Long = 0,
    val client: String = "",
    val note: String = "",
    val projectId: String? = null,
    val cloudId: String? = null,
    val updatedAt: Long = 0,
    val tombstone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface WorkDao {
    @Query("SELECT * FROM works WHERE tombstone = 0 ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<WorkEntry>>

    @Query("SELECT * FROM works")
    suspend fun allForSync(): List<WorkEntry>

    @Query("SELECT COUNT(*) FROM works")
    suspend fun countAll(): Int

    @Insert
    suspend fun insert(entry: WorkEntry): Long

    @Insert
    suspend fun insertAll(entries: List<WorkEntry>)

    @Update
    suspend fun update(entry: WorkEntry)

    @Query("UPDATE works SET cloudId = :cid, updatedAt = :ts, tombstone = 0 WHERE id = :id")
    suspend fun link(id: Long, cid: String, ts: Long)

    @Query("DELETE FROM works WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(entities = [WorkEntry::class], version = 2, exportSchema = false)
abstract class ElectroCalcDb : RoomDatabase() {
    abstract fun workDao(): WorkDao
}

/** v1→v2: поля облачной синхронизации и паритет с web (expense/client/note). */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE works ADD COLUMN expense INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE works ADD COLUMN client TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE works ADD COLUMN note TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE works ADD COLUMN cloudId TEXT")
        db.execSQL("ALTER TABLE works ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE works ADD COLUMN tombstone INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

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