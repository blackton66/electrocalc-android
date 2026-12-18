package ru.electrocalc.app.data

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.electrocalc.app.data.db.WorkDao
import ru.electrocalc.app.data.db.WorkEntry
import java.time.Instant
import java.time.OffsetDateTime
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

data class SyncStats(val pulled: Int, val pushed: Int, val linked: Int, val removed: Int)

@Singleton
class WorkRepository @Inject constructor(
    @param:ApplicationContext private val ctx: Context,
    private val dao: WorkDao,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val list: Flow<List<WorkEntry>> = dao.observeAll()

    init {
        scope.launch { seedIfNeeded() }
    }

    /** Перенос Книги1 при пустой таблице; id совпадают с веб-импортом (book-NNN) — без дублей. */
    private suspend fun seedIfNeeded() {
        runCatching {
            if (dao.countAll() > 0) return
            val text = ctx.assets.open("works_seed.json").bufferedReader().use { it.readText() }
            val rows = json.decodeFromString<List<SeedRow>>(text)
            dao.insertAll(rows.mapIndexed { idx, r ->
                WorkEntry(
                    date = r.d, dateText = r.t, address = r.a, source = r.s, works = r.w,
                    areaM2 = r.m, income = r.i,
                    cloudId = "book-%03d".format(idx + 1),
                    updatedAt = 0,
                )
            })
        }.onFailure { Log.e("WorkRepository", "seed не выполнен: ${it.message}") }
    }

    suspend fun add(entry: WorkEntry): Long =
        dao.insert(entry.copy(updatedAt = System.currentTimeMillis()))

    /** Удаление: строку с cloudId помечаем tombstone (удалится в облаке при синхронизации). */
    suspend fun delete(id: Long) {
        val e = dao.allForSync().firstOrNull { it.id == id } ?: return
        if (e.cloudId != null) dao.update(e.copy(tombstone = true, updatedAt = System.currentTimeMillis()))
        else dao.deleteById(id)
    }

    /** Двусторонняя синхронизация с Supabase.works: pull → link → push → tombstone. */
    suspend fun syncWorks(): Result<SyncStats> = withContext(Dispatchers.IO) {
        runCatching {
            val remote = WorksCloud.list(ctx)
            val remoteById = remote.associateBy { it.id }
            val remoteByKey = remote.associateBy { rowKey(it.date, it.address, it.income) }

            var pulled = 0; var pushed = 0; var linked = 0; var removed = 0

            val locals = dao.allForSync()
            val localByCloud = locals.filter { it.cloudId != null }.associateBy { it.cloudId!! }

            // 1) pull: новые из облака + обновление более свежих
            for (r in remote) {
                val rts = parseTs(r.updatedAt)
                val local = localByCloud[r.id]
                if (local == null) {
                    val byKey = locals.firstOrNull {
                        it.cloudId == null && !it.tombstone &&
                                rowKey(it.date, it.address, it.income) == rowKey(r.date, r.address, r.income)
                    }
                    if (byKey != null) {
                        dao.link(byKey.id, r.id, rts); linked++
                    } else {
                        dao.insert(fromRemote(r)); pulled++
                    }
                } else if (rts > local.updatedAt && !local.tombstone) {
                    dao.update(local.fromRemote(r)); pulled++
                }
            }

            // 2) push: tombstone → delete; новые → upsert с новым id; изменённые → upsert
            for (l in dao.allForSync()) {
                if (l.tombstone) {
                    l.cloudId?.let { runCatching { WorksCloud.remove(ctx, it) } }
                    dao.deleteById(l.id)
                    removed++
                    continue
                }
                val ts = if (l.updatedAt > 0) l.updatedAt else System.currentTimeMillis()
                val r = l.cloudId?.let { remoteById[it] }
                val rts = r?.let { parseTs(it.updatedAt) } ?: 0L
                if (l.cloudId == null) {
                    val match = remoteByKey[rowKey(l.date, l.address, l.income)]
                    if (match != null) {
                        dao.link(l.id, match.id, parseTs(match.updatedAt)); linked++
                    } else {
                        val nid = makeCloudId()
                        WorksCloud.upsert(ctx, listOf(toRow(l, nid, ts)))
                        dao.link(l.id, nid, ts)
                        pushed++
                    }
                } else if (r == null || ts > rts) {
                    WorksCloud.upsert(ctx, listOf(toRow(l, l.cloudId, ts)))
                    pushed++
                }
            }

            SyncStats(pulled, pushed, linked, removed)
        }
    }

    // ---------------- вспомогательные ----------------

    private fun rowKey(date: String, address: String, income: Long) =
        "$date|${address.lowercase().trim()}|$income"

    private fun makeCloudId() =
        "w-" + System.currentTimeMillis().toString(36) + "-" +
                (0 until 6).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")

    internal fun parseTs(s: String?): Long {
        if (s.isNullOrBlank()) return 0L
        return runCatching { OffsetDateTime.parse(s).toEpochSecond() * 1000 }
            .recoverCatching { Instant.parse(s).toEpochMilli() }
            .getOrDefault(0L)
    }

    private fun isoTs(ts: Long): String = Instant.ofEpochMilli(ts).toString()

    private fun fromRemote(r: WorkRow) = WorkEntry(
        date = r.date, dateText = r.dateText, address = r.address, source = r.source,
        works = r.works, areaM2 = r.areaM2, income = r.income, expense = r.expense,
        client = r.client, note = r.note, projectId = r.projectId,
        cloudId = r.id, updatedAt = parseTs(r.updatedAt),
    )

    private fun WorkEntry.fromRemote(r: WorkRow) = copy(
        date = r.date, dateText = r.dateText, address = r.address, source = r.source,
        works = r.works, areaM2 = r.areaM2, income = r.income, expense = r.expense,
        client = r.client, note = r.note, projectId = r.projectId,
        updatedAt = parseTs(r.updatedAt), tombstone = false,
    )

    private fun toRow(l: WorkEntry, id: String, ts: Long) = WorkRow(
        id = id, date = l.date, dateText = l.dateText, address = l.address, source = l.source,
        works = l.works, areaM2 = l.areaM2, income = l.income, expense = l.expense,
        client = l.client, projectId = l.projectId, note = l.note, updatedAt = isoTs(ts),
    )
}