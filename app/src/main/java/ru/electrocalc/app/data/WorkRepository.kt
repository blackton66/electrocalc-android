package ru.electrocalc.app.data

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.electrocalc.app.data.db.WorkDao
import ru.electrocalc.app.data.db.WorkEntry
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class SeedRow(
    val d: String,
    val t: String = "",
    val a: String = "",
    val s: String = "",
    val w: String = "",
    val m: Double? = null,
    val i: Long = 0,
)

@Singleton
class WorkRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val dao: WorkDao,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val list: Flow<List<WorkEntry>> = dao.observeAll()

    init {
        scope.launch { seedIfNeeded() }
    }

    /** Перенос Книги1 при первом запуске (таблица пуста). Ошибка seed не роняет приложение. */
    private suspend fun seedIfNeeded() {
        runCatching {
            if (dao.count() > 0) return
            val text = ctx.assets.open("works_seed.json").bufferedReader().use { it.readText() }
            val rows = json.decodeFromString<List<SeedRow>>(text)
            dao.insertAll(rows.map {
                WorkEntry(date = it.d, dateText = it.t, address = it.a, source = it.s,
                    works = it.w, areaM2 = it.m, income = it.i)
            })
        }.onFailure { Log.e("WorkRepository", "seed не выполнен: ${it.message}") }
    }

    suspend fun add(entry: WorkEntry): Long = dao.insert(entry)

    suspend fun delete(id: Long) = dao.delete(id)
}