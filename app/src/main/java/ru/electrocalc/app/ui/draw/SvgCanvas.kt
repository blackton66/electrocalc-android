package ru.electrocalc.app.ui.draw

import android.graphics.Picture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.caverock.androidsvg.SVG
import kotlin.math.min

/** Рендер SVG-снапшота (план/изометрия). interactive=true — pan/pinch. */
@Composable
fun SvgCanvas(svg: String, modifier: Modifier = Modifier, interactive: Boolean = false) {
    val doc = remember(svg) { runCatching { SVG.getFromString(svg) }.getOrNull() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    if (doc == null) { Box(modifier); return }
    val dw = doc.documentWidth
    val dh = doc.documentHeight

    Canvas(
        modifier
            .onSizeChanged { size = it }
            .then(
                if (interactive) Modifier.pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val ns = (scale * zoom).coerceIn(0.3f, 12f)
                        offset = centroid - (centroid - offset) * (ns / scale) + pan
                        scale = ns
                    }
                } else Modifier
            )
    ) {
        if (dw <= 0f || dh <= 0f || size.width == 0 || size.height == 0) return@Canvas
        val fit = min(size.width / dw, size.height / dh)
        val s = fit * scale
        val pw = (dw * s).toInt().coerceAtLeast(1)
        val ph = (dh * s).toInt().coerceAtLeast(1)
        val ox = (size.width - pw) / 2f + offset.x
        val oy = (size.height - ph) / 2f + offset.y
        val picture: Picture = doc.renderToPicture(pw, ph)
        drawIntoCanvas { c ->
            c.nativeCanvas.save()
            c.nativeCanvas.translate(ox, oy)
            c.nativeCanvas.drawPicture(picture)
            c.nativeCanvas.restore()
        }
    }
}