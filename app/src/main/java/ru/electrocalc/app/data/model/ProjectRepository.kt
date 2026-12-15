package ru.electrocalc.app.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import ru.electrocalc.app.data.model.*
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

const val SITE_SCHEMA = "electrocalc.site.v1"

/** Облако ElectroCalc (Supabase). Publishable-ключ — публичный по дизайну Supabase.
 *  URL сверен с .env веб-приложения (история git, коммит 2d44f35): ref oaxznrwyvboyeuguwhla. */
object CloudConfig {
    const val URL = "https://oaxznrwyvboyeuguwhla.supabase.co"
    const val KEY = "sb_publishable_tpWvfm1z426h68dL9w0cUg_R9Xg4No6"

    /** Зеркало списка проектов на Home Assistant (HA отдаёт /local/ без авторизации). */
    const val RELAY_URL = "https://home-assistant.nakhimova21.keenetic.pro/local/electrocalc_projects.json"
}

@Singleton
class ProjectRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val dir: File
        get() = File(ctx.filesDir, "projects").also { it.mkdirs() }

    private val _list = MutableStateFlow<List<ProjectListItem>>(emptyList())
    val list: Flow<List<ProjectListItem>> = _list.asStateFlow()

    init { refreshList() }

    private fun refreshList() {
        val items = dir.listFiles { f -> f.extension == "json" }
            ?.mapNotNull { f ->
                runCatching {
                    val pkg = json.decodeFromString<SitePackage>(f.readText())
                    ProjectListItem(pkg.project.id, pkg.project.name, pkg.project.address,
                        pkg.project.objectType, pkg.project.updatedAt, f.name)
                }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
        _list.value = items
    }

    /** Импортирует JSON из URI (контент или файл). */
    suspend fun importFromUri(uri: Uri): Result<ImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = ctx.contentResolver.openInputStream(uri)
                ?: error("Не удалось открыть файл")
            val text = stream.use { it.bufferedReader().readText() }
            importFromJson(text)
        }
    }

    /**
     * Принимает ЛЮБОЙ из форматов:
     *  1) пакет electrocalc.site.v1 (колонка site в Supabase / зеркало HA);
     *  2) обычный экспорт проекта из веба (ProjectFile: {id,name,...,data:{rooms,points,...}});
     *  3) строка таблицы Supabase {id, data, site, ...} — колонки site/data строковые;
     *  4) массив строк Supabase (выгрузка таблицы / ответ REST / зеркало).
     * Внутри всё нормализуется до site.v1 и сохраняется как <id>.json.
     */
    suspend fun importFromJson(text: String): ImportSummary = withContext(Dispatchers.IO) {
        val root = runCatching { json.parseToJsonElement(text) }
            .getOrElse { error("Файл не является корректным JSON: ${it.message}") }
        val all = decodePackages(root)
        val packages = all.filter { it.project.id.isNotBlank() }
        if (packages.isEmpty()) error(
            "Не похоже на проект ElectroCalc: ожидается пакет site.v1, " +
                    "экспорт проекта из веб-приложения или выгрузка строки из Supabase."
        )
        val ids = packages.map { pkg ->
            dir.mkdirs()
            File(dir, "${pkg.project.id}.json")
                .writeText(json.encodeToString(SitePackage.serializer(), pkg))
            pkg.project.id
        }
        refreshList()
        ImportSummary(
            ids = ids,
            names = packages.map { it.project.name.ifBlank { it.project.id } },
            skipped = all.size - packages.size,
        )
    }

    /** Тянет все неудалённые проекты: Supabase напрямую → DoH/IP → зеркало HA. */
    suspend fun syncFromCloud(): Result<ImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = CloudConfig.URL +
                    "/rest/v1/projects?select=id,data,site,updated_at&deleted=eq.false&order=updated_at.desc"
            val body = CloudHttp.get(
                endpoint,
                mapOf("apikey" to CloudConfig.KEY),
                fallbackUrl = CloudConfig.RELAY_URL,
            )
            if (body.trim() == "[]") error(
                "В облаке нет доступных проектов. В веб-приложении: Синхронизация → «Загрузить все в облако»; " +
                        "в Supabase SQL Editor: политика чтения projects_read (select to anon, authenticated using (true))."
            )
            importFromJson(body)
        }
    }

    suspend fun load(id: String): SitePackage = withContext(Dispatchers.IO) {
        val file = File(dir, "$id.json")
        require(file.exists()) { "Проект $id не найден" }
        json.decodeFromString<SitePackage>(file.readText())
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        File(dir, "$id.json").delete()
        refreshList()
    }

    // ---------------- Разбор форматов ----------------

    private fun decodePackages(el: JsonElement): List<SitePackage> = when (el) {
        is JsonArray -> el.flatMap { decodePackages(it) }
        is JsonObject -> listOfNotNull(rowToPackage(el))
        else -> emptyList()
    }

    private fun rowToPackage(o: JsonObject): SitePackage? {
        // 1) Готовый пакет
        if (o.str("schema") == SITE_SCHEMA) {
            runCatching { json.decodeFromJsonElement<SitePackage>(o) }.getOrNull()?.let { return it }
        }
        // 3) Строка Supabase: site — JSON-строка пакета (богаче всего: там расчёты)
        o.str("site")?.takeIf { it.isNotBlank() }?.let { s ->
            runCatching { decodePackages(json.parseToJsonElement(s)).firstOrNull() }
                .getOrNull()?.let { return it }
        }
        // 2/3) ProjectFile или строка Supabase с колонкой data
        val data = when (val d = o["data"]) {
            is JsonObject -> d
            is JsonPrimitive -> d.contentOrNull
                ?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            else -> null
        }
        if (data != null) return projectFileToPackage(o, data)
        // 2') на случай, если прислали сам PlanData без обёртки
        if (o.containsKey("rooms") || o.containsKey("points")) return projectFileToPackage(o, o)
        return null
    }

    /** Конвертер сырого экспорта веб-проекта в пакет (без расчётных полей). */
    private fun projectFileToPackage(root: JsonObject, data: JsonObject): SitePackage {
        val settings = data["settings"].objOrEmpty()
        val estimate = data["estimate"].objOrEmpty()

        val rooms = data["rooms"].arrOrEmpty().mapNotNull { it.objOrNull() }.map { r ->
            val areaMm2 = if (r["areaMm2"] != null) r.lng("areaMm2") else r.lng("w") * r.lng("h")
            SiteRoom(
                id = r.str("id").orEmpty(), name = r.str("name").orEmpty(),
                kind = r.str("kind").orEmpty().ifBlank { "living" },
                kindLabel = roomKindLabel(r.str("kind").orEmpty()),
                areaM2 = Math.round(areaMm2 / 1_000_000.0 * 10) / 10.0,
                x = r.int("x"), y = r.int("y"), w = r.int("w"), h = r.int("h"),
                heightMm = r.int("heightMm"),
            )
        }

        val walls = data["walls"].arrOrEmpty().mapNotNull { it.objOrNull() }.map { w ->
            SiteWall(w.str("id").orEmpty(), w.str("name").orEmpty(), w.str("type").orEmpty(),
                w.int("thickness"), w.int("x1"), w.int("y1"), w.int("x2"), w.int("y2"))
        }

        val openings = data["openings"].arrOrEmpty().mapNotNull { it.objOrNull() }.map { o ->
            SiteOpening(o.str("id").orEmpty(), o.str("kind").orEmpty(), o.str("wallId").orEmpty(),
                o.int("along"), o.int("width"), o.int("sillMm"), o.int("headMm"))
        }

        val points = data["points"].arrOrEmpty().mapNotNull { it.objOrNull() }.map { p ->
            SitePoint(
                id = p.str("id").orEmpty(), name = p.str("name").orEmpty(),
                kind = p.str("kind").orEmpty(), kindLabel = pointKindLabel(p.str("kind").orEmpty()),
                x = p.int("x"), y = p.int("y"), heightMm = p.int("heightMm"), powerW = p.int("powerW"),
                roomId = p.str("roomId").orEmpty(), wallId = p.str("wallId").orEmpty(), along = p.int("along"),
                posts = p.int("posts").let { if (it == 0) 1 else it },
                postKinds = p["postKinds"].arrOrEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
                postKeys = p["postKeys"].arrOrEmpty().mapNotNull { it.jsonPrimitive.intOrNull },
                circuitId = p.str("circuitId").orEmpty(),
                switchId = p.str("switchId").orEmpty(), switchPost = p.int("switchPost"),
                key = p.int("key").let { if (it == 0) 1 else it },
            )
        }
        val roomName = { id: String -> rooms.firstOrNull { it.id == id }?.name.orEmpty() }
        val pointsNamed = points.map { it.copy(roomName = roomName(it.roomId)) }

        val circuits = data["circuits"].arrOrEmpty().mapNotNull { it.objOrNull() }.map { c ->
            SiteCircuit(
                id = c.str("id").orEmpty(), name = c.str("name").orEmpty(),
                type = c.str("type").orEmpty(), typeLabel = circuitTypeLabel(c.str("type").orEmpty()),
                cable = c.str("cableType").orEmpty(),
                breaker = c["breakerA"]?.jsonPrimitive?.intOrNull,
                rcd = c.bool("rcd"), ks = c.dbl("ks"),
                points = pointsNamed.count { it.circuitId == c.str("id") },
                totalW = pointsNamed.filter { it.circuitId == c.str("id") }.sumOf { it.powerW },
            )
        }
        val circName = { id: String -> circuits.firstOrNull { it.id == id }?.name.orEmpty() }
        val pointsFinal = pointsNamed.map { it.copy(circuitName = circName(it.circuitId)) }

        val routing = data["routing"].objOrNull()?.get("segments").arrOrEmpty()
            .mapNotNull { it.objOrNull() }.map { s ->
                SiteRoute(
                    id = s.str("id").orEmpty(), circuitId = s.str("circuitId").orEmpty(),
                    fromId = s.str("fromId").orEmpty(), toId = s.str("toId").orEmpty(),
                    path = s["path"].arrOrEmpty().mapNotNull { pt ->
                        pt.objOrNull()?.let { listOf(it.dbl("x"), it.dbl("y")) }
                            ?: (pt as? JsonArray)?.mapNotNull { it.jsonPrimitive.doubleOrNull }?.takeIf { l -> l.size == 2 }
                    },
                    lengthMm = s.int("lengthMm"), runMm = s.int("runMm"), dropMm = s.int("dropMm"),
                )
            }

        // Щит из конструктора: rails[].devices[]
        val devices = data["panel"].objOrNull()?.get("rails").arrOrEmpty()
            .mapNotNull { it.objOrNull() }
            .flatMap { r -> r["devices"].arrOrEmpty().mapNotNull { it.objOrNull() } }
        val panelRows = devices.filter { it.str("kind") != "space" }.map { d ->
            val kind = d.str("kind").orEmpty()
            val amps = d.int("amps")
            val poles = d.int("poles").let { if (it == 0) 1 else it }
            val ma = d.int("ma")
            SitePanelRow(
                tag = d.str("tag").orEmpty().ifBlank { d.str("name").orEmpty() },
                name = d.str("name").orEmpty(),
                cable = d.str("note").orEmpty().ifBlank { "—" },
                breaker = if (amps > 0) "$amps А, ${poles}P" else "—",
                rcd = if (kind == "rcd" || kind == "diff") "$amps А, $ma мА" else "—",
                modules = d.int("modules"),
            )
        }
        val modulesTotal = panelRows.sumOf { it.modules }
        val enclosure = listOf(12, 18, 24, 36, 54, 72).firstOrNull { it >= modulesTotal + 4 } ?: 72

        return SitePackage(
            project = SiteProject(
                id = root.str("id").orEmpty(),
                name = root.str("name").orEmpty().ifBlank { root.str("id").orEmpty() },
                address = root.str("address").orEmpty(),
                objectType = root.str("objectType").orEmpty(),
                updatedAt = root.lng("updatedAt"),
            ),
            settings = SiteSettings(
                ceilingMm = settings.int("ceilingMm").let { if (it == 0) 2700 else it },
                reservePercent = settings.int("reservePercent"),
                voltage = settings.int("voltage").let { if (it == 0) 230 else it },
                routeMode = settings.str("routeMode").orEmpty().ifBlank { "boxes" },
                wallOffsetMm = settings.int("wallOffsetMm").let { if (it == 0) 200 else it },
            ),
            plan = SitePlan(rooms, walls, openings, pointsFinal, circuits, routing),
            panel = SitePanel(
                source = if (panelRows.isNotEmpty()) "constructor" else "calc",
                rows = panelRows, modulesTotal = modulesTotal, enclosure = enclosure,
            ),
            estimate = SiteEstimate(
                manual = estimate.bool("manual", true),
                lines = emptyList(),
                totals = SiteTotals(),
                coefs = SiteCoefs(
                    markupPercent = estimate.int("markupPercent"),
                    laborK = estimate.dbl("laborK").let { if (it == 0.0) 1.0 else it },
                    vatPercent = estimate.int("vatPercent"),
                    roundQty = estimate.int("roundQty"),
                ),
            ),
        )
    }

    // ---------------- Мелкие хелперы JSON ----------------

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(k: String): Int = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.lng(k: String): Long = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun JsonObject.dbl(k: String): Double = (this[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0
    private fun JsonObject.bool(k: String, def: Boolean = false): Boolean =
        (this[k] as? JsonPrimitive)?.booleanOrNull ?: def
    private fun JsonElement?.objOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement?.objOrEmpty(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())
    private fun JsonElement?.arrOrEmpty(): List<JsonElement> = (this as? JsonArray)?.toList() ?: emptyList()
}

data class ImportSummary(val ids: List<String>, val names: List<String>, val skipped: Int)

data class ProjectListItem(
    val id: String,
    val name: String,
    val address: String,
    val objectType: String,
    val updatedAt: Long,
    val fileName: String,
)