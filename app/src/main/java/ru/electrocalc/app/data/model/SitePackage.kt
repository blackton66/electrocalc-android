package ru.electrocalc.app.data.model

import kotlinx.serialization.Serializable

/** SVG-снапшоты из веба (опционально; старые пакеты без них читаются). */
@Serializable
data class SiteSheets(
    val plan: String = "",
    val iso: String = "",
    val generatedAt: Long = 0,
)

@Serializable
data class SitePackage(
    val schema: String = "electrocalc.site.v1",
    val app: String = "electrocalc",
    val exportedAt: String = "",
    val project: SiteProject = SiteProject(),
    val settings: SiteSettings = SiteSettings(),
    val plan: SitePlan = SitePlan(),
    val panel: SitePanel = SitePanel(),
    val estimate: SiteEstimate = SiteEstimate(),
    val elevations: List<SiteElevation> = emptyList(),
    val dims: List<SiteDim> = emptyList(),
    val sheets: SiteSheets? = null,
)

@Serializable
data class SiteProject(
    val id: String = "",
    val name: String = "",
    val address: String = "",
    val objectType: String = "",
    val updatedAt: Long = 0,
)

@Serializable
data class SiteSettings(
    val ceilingMm: Int = 2700,
    val reservePercent: Int = 10,
    val voltage: Int = 230,
    val routeMode: String = "boxes",
    val wallOffsetMm: Int = 200,
)

@Serializable
data class SitePlan(
    val rooms: List<SiteRoom> = emptyList(),
    val walls: List<SiteWall> = emptyList(),
    val openings: List<SiteOpening> = emptyList(),
    val points: List<SitePoint> = emptyList(),
    val circuits: List<SiteCircuit> = emptyList(),
    val routing: List<SiteRoute> = emptyList(),
)

@Serializable
data class SiteRoom(
    val id: String = "",
    val name: String = "",
    val kind: String = "living",
    val kindLabel: String = "",
    val areaM2: Double = 0.0,
    val x: Int = 0, val y: Int = 0, val w: Int = 0, val h: Int = 0,
    val heightMm: Int = 0,
)

@Serializable
data class SiteWall(
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val thickness: Int = 0,
    val x1: Int = 0, val y1: Int = 0, val x2: Int = 0, val y2: Int = 0,
)

@Serializable
data class SiteOpening(
    val id: String = "",
    val kind: String = "",
    val wallId: String = "",
    val along: Int = 0,
    val width: Int = 0,
    val sillMm: Int = 0,
    val headMm: Int = 0,
)

@Serializable
data class SitePoint(
    val id: String = "",
    val name: String = "",
    val kind: String = "",
    val kindLabel: String = "",
    val x: Int = 0, val y: Int = 0,
    val heightMm: Int = 0,
    val powerW: Int = 0,
    val roomId: String = "",
    val roomName: String = "",
    val wallId: String = "",
    val along: Int = 0,
    val posts: Int = 1,
    val postKinds: List<String> = emptyList(),
    val postKeys: List<Int> = emptyList(),
    val circuitId: String = "",
    val circuitName: String = "",
    val switchId: String = "",
    val switchPost: Int = 0,
    val key: Int = 1,
)

@Serializable
data class SiteCircuit(
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val typeLabel: String = "",
    val cable: String = "",
    val breaker: Int? = null,
    val rcd: Boolean = false,
    val rcdMa: Int = 0,
    val ks: Double = 0.0,
    val points: Int = 0,
    val totalW: Int = 0,
    val currentA: Double = 0.0,
    val allowA: Int = 0,
    val planM: Double = 0.0,
    val dropM: Double = 0.0,
    val commM: Double = 0.0,
    val chaseM: Double = 0.0,
    val jumpM: Double = 0.0,
    val meters: Double = 0.0,
    val boxes: Int = 0,
)

@Serializable
data class SiteRoute(
    val id: String = "",
    val circuitId: String = "",
    val fromId: String = "",
    val toId: String = "",
    val path: List<List<Double>> = emptyList(),
    val lengthMm: Int = 0,
    val runMm: Int = 0,
    val dropMm: Int = 0,
)

@Serializable
data class SitePanel(
    val source: String = "calc",
    val rows: List<SitePanelRow> = emptyList(),
    val modulesTotal: Int = 0,
    val enclosure: Int = 0,
)

@Serializable
data class SitePanelRow(
    val tag: String = "",
    val name: String = "",
    val cable: String = "",
    val breaker: String = "",
    val rcd: String = "",
    val modules: Int = 0,
)

@Serializable
data class SiteEstimate(
    val manual: Boolean = false,
    val lines: List<SiteEstimateLine> = emptyList(),
    val totals: SiteTotals = SiteTotals(),
    val coefs: SiteCoefs = SiteCoefs(),
)

@Serializable
data class SiteEstimateLine(
    val section: String = "",
    val key: String = "",
    val name: String = "",
    val unit: String = "",
    val calcQty: Double = 0.0,
    val qty: Double = 0.0,
    val price: Double = 0.0,
    val sum: Double = 0.0,
)

@Serializable
data class SiteTotals(
    val mat: Int = 0,
    val work: Int = 0,
    val other: Int = 0,
    val markup: Int = 0,
    val laborAdj: Int = 0,
    val vat: Int = 0,
    val total: Int = 0,
)

@Serializable
data class SiteCoefs(
    val markupPercent: Int = 0,
    val laborK: Double = 1.0,
    val vatPercent: Int = 0,
    val roundQty: Int = 0,
)

@Serializable
data class SiteElevation(
    val key: String = "",
    val title: String = "",
    val roomId: String? = null,
    val roomName: String = "",
    val span: Int = 0,
    val H: Int = 0,
    val pts: List<SiteElevPoint> = emptyList(),
    val ops: List<SiteElevOp> = emptyList(),
)

@Serializable
data class SiteElevPoint(
    val id: String = "",
    val name: String = "",
    val kind: String = "",
    val kindLabel: String = "",
    val along: Int = 0,
    val heightMm: Int = 0,
    val circuitId: String = "",
)

@Serializable
data class SiteElevOp(
    val id: String = "",
    val kind: String = "",
    val along: Int = 0,
    val width: Int = 0,
    val sill: Int = 0,
    val head: Int = 0,
)

@Serializable
data class SiteDim(
    val id: String = "",
    val name: String = "",
    val onWall: Boolean = false,
    val wallName: String = "",
    val c1: Int = 0,
    val c2: Int = 0,
    val heightMm: Int = 0,
)

fun roomKindLabel(k: String): String = when (k) {
    "living" -> "Жилая"; "kitchen" -> "Кухня"; "corridor" -> "Коридор"; "bath" -> "Ванная"
    "wc" -> "Туалет"; "storage" -> "Кладовая"; "balcony" -> "Балкон/лоджия"; "office" -> "Кабинет"
    else -> "Другое"
}

fun pointKindLabel(k: String): String = when (k) {
    "socket" -> "Розетка"; "switch" -> "Выключатель"; "light" -> "Свет"; "bra" -> "Бра"
    "panel" -> "Щит"; "junction" -> "Распред. коробка"; "weak" -> "Слаботочка"
    else -> k
}

fun circuitTypeLabel(t: String): String = when (t) {
    "light" -> "Освещение"; "socket" -> "Розетки"; "dedicated" -> "Выделенная"; "weak" -> "Слаботочные"
    else -> t
}