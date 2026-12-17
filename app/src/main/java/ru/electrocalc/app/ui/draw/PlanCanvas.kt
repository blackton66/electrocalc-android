package ru.electrocalc.app.ui.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.electrocalc.app.data.model.SitePackage
import ru.electrocalc.app.data.model.SitePoint
import ru.electrocalc.app.data.model.pointKindLabel
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

val CIRCUIT_COLORS = listOf(
    Color(0xFF1F6FB2), Color(0xFFC2622C), Color(0xFF0C6E5F), Color(0xFF8E44AD),
    Color(0xFFC0392B), Color(0xFF16A085), Color(0xFFD35400), Color(0xFF2C3E50),
    Color(0xFF27AE60), Color(0xFF7F8C8D),
)

fun circuitColor(index: Int): Color =
    if (index < 0) Color(0xFF7B8794) else CIRCUIT_COLORS[index % CIRCUIT_COLORS.size]

fun kindColor(kind: String): Color = when (kind) {
    "socket" -> Color(0xFF1F6FB2)
    "switch" -> Color(0xFFC2622C)
    "light", "bra" -> Color(0xFFF5B83D)
    "panel" -> Color(0xFF55636F)
    "junction" -> Color(0xFF0C6E5F)
    "weak" -> Color(0xFF8E44AD)
    else -> Color(0xFF7B8794)
}

private fun DrawScope.symbol(kind: String, c: Offset, r: Float, fill: Color, ring: Color) {
    drawCircle(ring, radius = r + 2f, center = c, style = Stroke(1.6f))
    when (kind) {
        "panel" -> drawRect(fill, topLeft = Offset(c.x - r, c.y - r * 0.7f), size = Size(r * 2, r * 1.4f))
        "junction" -> {
            val p = Path().apply {
                moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close()
            }
            drawPath(p, fill)
        }
        "weak" -> drawRect(fill, topLeft = Offset(c.x - r * 0.8f, c.y - r * 0.8f), size = Size(r * 1.6f, r * 1.6f))
        else -> {
            drawCircle(fill, radius = r, center = c)
            val ink = Color(0xFF101418)
            when (kind) {
                "switch" -> drawLine(ink, c, Offset(c.x + r * 0.9f, c.y - r * 0.9f), 1.6f)
                "light", "bra" -> {
                    drawLine(ink, Offset(c.x - r * 0.6f, c.y - r * 0.6f), Offset(c.x + r * 0.6f, c.y + r * 0.6f), 1.4f)
                    drawLine(ink, Offset(c.x - r * 0.6f, c.y + r * 0.6f), Offset(c.x + r * 0.6f, c.y - r * 0.6f), 1.4f)
                }
                "socket" -> {
                    drawLine(ink, Offset(c.x - r * 0.4f, c.y - r * 0.5f), Offset(c.x - r * 0.4f, c.y + r * 0.5f), 1.4f)
                    drawLine(ink, Offset(c.x + r * 0.4f, c.y - r * 0.5f), Offset(c.x + r * 0.4f, c.y + r * 0.5f), 1.4f)
                }
            }
        }
    }
}

/** Интерактивный план: pan/pinch, слои, скрытие линий, тап по точке. */
@Composable
fun PlanCanvas(pkg: SitePackage, modifier: Modifier = Modifier) {
    val plan = pkg.plan
    val measurer = rememberTextMeasurer()
    var size by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableStateOf(0f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var fitScale by remember { mutableStateOf(0.01f) }
    var showRoutes by remember { mutableStateOf(true) }
    var showLabels by remember { mutableStateOf(true) }
    var showHeights by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    var selected by remember { mutableStateOf<SitePoint?>(null) }

    val ci = { id: String -> plan.circuits.indexOfFirst { it.id == id } }
    val bg = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface

    fun fit() {
        if (size.width == 0 || size.height == 0) return
        var x1 = Float.MAX_VALUE; var y1 = Float.MAX_VALUE
        var x2 = -Float.MAX_VALUE; var y2 = -Float.MAX_VALUE
        fun eat(x: Float, y: Float) { x1 = min(x1, x); y1 = min(y1, y); x2 = max(x2, x); y2 = max(y2, y) }
        plan.walls.forEach { eat(it.x1.toFloat(), it.y1.toFloat()); eat(it.x2.toFloat(), it.y2.toFloat()) }
        plan.rooms.forEach { eat(it.x.toFloat(), it.y.toFloat()); eat((it.x + it.w).toFloat(), (it.y + it.h).toFloat()) }
        plan.points.forEach { eat(it.x.toFloat(), it.y.toFloat()) }
        if (x1 > x2) { scale = 0.05f; offset = Offset(size.width / 2f, size.height / 2f); fitScale = scale; return }
        val pad = 600f
        x1 -= pad; y1 -= pad; x2 += pad; y2 += pad
        val s = min(size.width / (x2 - x1), size.height / (y2 - y1))
        fitScale = s
        scale = s
        offset = Offset((size.width - (x2 - x1) * s) / 2 - x1 * s, (size.height - (y2 - y1) * s) / 2 - y1 * s)
    }

    LaunchedEffect(size, pkg) { fit() }

    if (plan.walls.isEmpty() && plan.points.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("В проекте нет геометрии плана", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    Box(modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .background(bg)
                .onSizeChanged { size = it }
                .pointerInput(scale, offset, plan) {
                    detectTapGestures { tap ->
                        if (scale <= 0f) return@detectTapGestures
                        val wx = (tap.x - offset.x) / scale
                        val wy = (tap.y - offset.y) / scale
                        val thr = 18.dp.toPx() / scale
                        selected = plan.points
                            .filter { it.id !in hidden && !(it.circuitId in hidden) }
                            .minByOrNull { hypot((it.x - wx).toDouble(), (it.y - wy).toDouble()) }
                            ?.takeIf { hypot((it.x - wx).toDouble(), (it.y - wy).toDouble()) <= thr }
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (scale <= 0f) return@detectTransformGestures
                        val ns = (scale * zoom).coerceIn(fitScale * 0.2f, fitScale * 60f)
                        offset = centroid - (centroid - offset) * (ns / scale) + pan
                        scale = ns
                    }
                }
        ) {
            if (scale <= 0f) return@Canvas
            fun sx(x: Int) = x * scale + offset.x
            fun sy(y: Int) = y * scale + offset.y

            // комнаты
            plan.rooms.forEach { r ->
                drawRect(
                    kindColor("room").copy(alpha = 0.05f),
                    topLeft = Offset(sx(r.x), sy(r.y)),
                    size = Size(r.w * scale, r.h * scale),
                )
                val label = measurer.measure(r.name, TextStyle(fontSize = 11.sp, color = ink.copy(alpha = 0.5f)))
                drawText(label, topLeft = Offset(sx(r.x) + r.w * scale / 2 - label.size.width / 2, sy(r.y) + r.h * scale / 2 - label.size.height / 2))
            }
            // стены
            plan.walls.forEach { w ->
                drawLine(
                    ink.copy(alpha = 0.85f),
                    Offset(sx(w.x1), sy(w.y1)), Offset(sx(w.x2), sy(w.y2)),
                    strokeWidth = max(2f, w.thickness * scale),
                )
            }
            // проёмы (вырез + тонкая линия)
            plan.openings.forEach { o ->
                val w = plan.walls.firstOrNull { it.id == o.wallId } ?: return@forEach
                val L = hypot((w.x2 - w.x1).toDouble(), (w.y2 - w.y1).toDouble()).toFloat().coerceAtLeast(1f)
                val ux = (w.x2 - w.x1) / L; val uy = (w.y2 - w.y1) / L
                val a = o.along.toFloat(); val b = (o.along + o.width).toFloat()
                val A = Offset(sx((w.x1 + ux * a).toInt()), sy((w.y1 + uy * a).toInt()))
                val B = Offset(sx((w.x1 + ux * b).toInt()), sy((w.y1 + uy * b).toInt()))
                drawLine(bg, A, B, strokeWidth = max(2f, w.thickness * scale) + 1f)
                drawLine(Color(0xFF9AA7B4), A, B, strokeWidth = 1.5f)
            }
            // трассы
            if (showRoutes) plan.routing.forEach { s ->
                if (s.circuitId in hidden || s.path.size < 2) return@forEach
                val col = circuitColor(ci(s.circuitId))
                val p = Path().apply {
                    moveTo(sx(s.path[0][0].toInt()), sy(s.path[0][1].toInt()))
                    for (i in 1 until s.path.size) lineTo(sx(s.path[i][0].toInt()), sy(s.path[i][1].toInt()))
                }
                drawPath(p, col, style = Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            // точки
            val r = 7.dp.toPx()
            plan.points.forEach { pt ->
                if (pt.kind in hidden || pt.circuitId in hidden) return@forEach
                val c = Offset(sx(pt.x), sy(pt.y))
                symbol(pt.kind, c, r, kindColor(pt.kind), circuitColor(ci(pt.circuitId)))
                if (showLabels) {
                    val t = measurer.measure(pt.name, TextStyle(fontSize = 9.sp, color = ink.copy(alpha = 0.8f)))
                    drawText(t, topLeft = Offset(c.x + r + 3, c.y - t.size.height / 2))
                }
                if (showHeights && pt.kind != "light") {
                    val t = measurer.measure("h${pt.heightMm}", TextStyle(fontSize = 8.sp, color = Color(0xFF7B8794)))
                    drawText(t, topLeft = Offset(c.x + r + 3, c.y + r))
                }
            }
        }

        // контролы зума
        Column(
            Modifier.align(Alignment.TopEnd).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilledIconButton(onClick = { val ns = (scale * 1.25f).coerceAtMost(fitScale * 60f); offset = Offset(size.width / 2f, size.height / 2f) - (Offset(size.width / 2f, size.height / 2f) - offset) * (ns / scale); scale = ns }) { Icon(Icons.Default.Add, "Приблизить") }
            FilledIconButton(onClick = { val ns = (scale * 0.8f).coerceAtLeast(fitScale * 0.2f); offset = Offset(size.width / 2f, size.height / 2f) - (Offset(size.width / 2f, size.height / 2f) - offset) * (ns / scale); scale = ns }) { Icon(Icons.Default.Remove, "Отдалить") }
            FilledIconButton(onClick = { fit() }) { Icon(Icons.Default.CenterFocusStrong, "Вписать") }
        }

        // слои + линии
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(bg.copy(alpha = 0.9f)).padding(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(showRoutes, { showRoutes = !showRoutes }, { Text("Трассы") })
                FilterChip(showLabels, { showLabels = !showLabels }, { Text("Подписи") })
                FilterChip(showHeights, { showHeights = !showHeights }, { Text("Высоты") })
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.circuits.forEachIndexed { i, c ->
                    val off = c.id in hidden
                    FilterChip(
                        selected = !off,
                        onClick = { hidden = if (off) hidden - c.id else hidden + c.id },
                        label = { Text(c.name) },
                        leadingIcon = { Canvas(Modifier.size(10.dp)) { drawCircle(circuitColor(i)) } },
                    )
                }
            }
        }
    }

    selected?.let { pt ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(pt.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Тип: ${pt.kindLabel.ifBlank { pointKindLabel(pt.kind) }}")
                    Text("Высота: ${pt.heightMm} мм")
                    if (pt.powerW > 0) Text("Мощность: ${pt.powerW} Вт")
                    if (pt.roomName.isNotBlank()) Text("Комната: ${pt.roomName}")
                    if (pt.circuitName.isNotBlank()) Text("Линия: ${pt.circuitName}")
                    Text("Координаты: ${pt.x}, ${pt.y} мм")
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Закрыть") } },
        )
    }
}