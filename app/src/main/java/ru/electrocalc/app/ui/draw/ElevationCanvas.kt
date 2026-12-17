package ru.electrocalc.app.ui.draw

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.electrocalc.app.data.model.SiteCircuit
import ru.electrocalc.app.data.model.SiteElevation
import ru.electrocalc.app.data.model.SitePackage
import kotlin.math.max
import kotlin.math.min

private val DIM = Color(0xFF0C6E5F)

/** Развёртка одной грани: проёмы, точки с опусками, линейки см. Цвет точки = цвет её линии. */
@Composable
fun ElevationCanvas(
    face: SiteElevation,
    circuits: List<SiteCircuit>,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(240.dp)) {
        val mL = 44f; val mR = 16f; val mT = 16f; val mB = 40f
        val availW = size.width - mL - mR
        val availH = size.height - mT - mB
        if (availW <= 0f || availH <= 0f) return@Canvas
        val span = face.span.coerceAtLeast(1)
        val hMax = face.H.coerceAtLeast(1)
        val s = min(availW / span, availH / hMax).coerceAtLeast(0.0001f)
        if (!s.isFinite()) return@Canvas
        val w = span * s
        val hh = hMax * s
        fun x(a: Int) = mL + a * s
        fun y(h: Int) = mT + hh - h * s

        runCatching {
            // полотно стены
            drawRect(Color(0xFFFBF8F1), topLeft = Offset(mL, mT), size = Size(w, hh))
            drawRect(ink, topLeft = Offset(mL, mT), size = Size(w, hh), style = Stroke(1.3f))
            // пол + штриховка
            drawLine(ink, Offset(mL - 6, mT + hh), Offset(mL + w + 6, mT + hh), 2.2f)
            var hx = mL
            while (hx < mL + w) {
                drawLine(ink.copy(alpha = 0.5f), Offset(hx, mT + hh), Offset(hx - 5, mT + hh + 6), 1f)
                hx += 9
            }
            // потолок
            drawLine(ink.copy(alpha = 0.7f), Offset(mL, mT), Offset(mL + w, mT), 1.1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 4f)))
            // проёмы (нормализованные диапазоны)
            face.ops.forEach { o ->
                val a = o.along.coerceIn(0, span)
                val b = max(a, (o.along + o.width).coerceIn(0, span))
                val lo = min(o.sill, o.head).coerceIn(0, hMax)
                val hi = max(o.sill, o.head).coerceIn(0, hMax)
                drawRect(Color.White, topLeft = Offset(x(a), y(hi)), size = Size((b - a) * s, (hi - lo) * s))
                drawRect(ink, topLeft = Offset(x(a), y(hi)), size = Size((b - a) * s, (hi - lo) * s), style = Stroke(1.1f))
                drawLine(ink.copy(alpha = 0.5f), Offset(x(a), y(hi)), Offset(x(b), y(lo)), 0.7f)
            }
            // точки + опуски (цвет по линии)
            face.pts.forEach { p ->
                val a = p.along.coerceIn(0, span); val h = p.heightMm.coerceIn(0, hMax)
                val col = circuitColor(circuits.indexOfFirst { it.id == p.circuitId })
                drawLine(col.copy(alpha = 0.7f), Offset(x(a), mT + hh), Offset(x(a), y(h)), 0.9f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f)))
                drawCircle(kindColor(p.kind), radius = 5f, center = Offset(x(a), y(h)))
                drawCircle(ink, radius = 5f, center = Offset(x(a), y(h)), style = Stroke(1.2f))
                val t = measurer.measure("${p.name} · h${h / 10}", TextStyle(fontSize = 8.sp, color = ink))
                drawText(t, topLeft = Offset(x(a) + 7, y(h) - t.size.height - 2))
            }
            // линейка см (горизонталь)
            val aTicks = (listOf(0, span) + face.pts.map { it.along.coerceIn(0, span) } + face.ops.flatMap { listOf(it.along.coerceIn(0, span), (it.along + it.width).coerceIn(0, span)) }).distinct().sorted()
            drawLine(DIM, Offset(x(0), mT + hh + 20), Offset(x(span), mT + hh + 20), 1.1f)
            aTicks.forEach { a ->
                drawLine(DIM, Offset(x(a), mT + hh + 16), Offset(x(a), mT + hh + 24), 1.3f)
                val t = measurer.measure("${a / 10}", TextStyle(fontSize = 8.sp, color = DIM))
                drawText(t, topLeft = Offset(x(a) - t.size.width / 2, mT + hh + 26))
            }
            // линейка см (вертикаль)
            val hTicks = (listOf(0, hMax) + face.pts.map { it.heightMm.coerceIn(0, hMax) } + face.ops.flatMap { listOf(min(it.sill, it.head).coerceIn(0, hMax), max(it.sill, it.head).coerceIn(0, hMax)) }).distinct().sorted()
            drawLine(DIM, Offset(mL - 20, y(0)), Offset(mL - 20, y(hMax)), 1.1f)
            hTicks.forEach { h ->
                drawLine(DIM, Offset(mL - 24, y(h)), Offset(mL - 16, y(h)), 1.3f)
                val t = measurer.measure("${h / 10}", TextStyle(fontSize = 8.sp, color = DIM))
                drawText(t, topLeft = Offset(mL - 28 - t.size.width, y(h) - t.size.height / 2))
            }
        }.onFailure { Log.e("ElevationCanvas", "ошибка рисования грани ${face.key}: ${it.message}") }
    }
}

/** Список развёрток проекта + размеры точек. Ключи уникальны (index+key). */
@Composable
fun ElevationsList(pkg: SitePackage, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (pkg.elevations.isEmpty()) item {
            Text("Развёртки приходят в пакете site.v1 (облако).", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        itemsIndexed(pkg.elevations, key = { i, f -> "$i-${f.key}" }) { _, f ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(f.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${f.pts.size} точек · ${f.ops.size} проём. · ${f.roomName} · ${f.span}×${f.H} мм",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    ElevationCanvas(f, pkg.plan.circuits)
                }
            }
        }
        if (pkg.dims.isNotEmpty()) item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Размеры (${pkg.dims.size})", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    pkg.dims.forEach { d ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text(
                                d.name + (if (d.onWall) " · ${d.wallName}" else ""),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("${d.c1} / ${d.c2} см · выс ${d.heightMm}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}