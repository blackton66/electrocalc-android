package ru.electrocalc.app.ui.draw

import android.graphics.Picture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.caverock.androidsvg.SVG
import kotlin.math.min

/** Статичный рендер SVG-снапшота плана (миниатюра в карточке). Вписать по центру. */
@Composable
fun SvgCanvas(svg: String, modifier: Modifier = Modifier) {
    val doc = remember(svg) { runCatching { SVG.getFromString(svg) }.getOrNull() }
    var size by remember { mutableStateOf(IntSize.Zero) }

    if (doc == null) { Box(modifier); return }
    val dw = doc.documentWidth
    val dh = doc.documentHeight

    Canvas(modifier.onSizeChanged { size = it }) {
        if (dw <= 0f || dh <= 0f || size.width == 0 || size.height == 0) return@Canvas
        val fit = min(size.width / dw, size.height / dh)
        val pw = (dw * fit).toInt().coerceAtLeast(1)
        val ph = (dh * fit).toInt().coerceAtLeast(1)
        val ox = (size.width - pw) / 2f
        val oy = (size.height - ph) / 2f
        val picture: Picture = doc.renderToPicture(pw, ph)
        drawIntoCanvas { c ->
            c.nativeCanvas.save()
            c.nativeCanvas.translate(ox, oy)
            c.nativeCanvas.drawPicture(picture)
            c.nativeCanvas.restore()
        }
    }
}