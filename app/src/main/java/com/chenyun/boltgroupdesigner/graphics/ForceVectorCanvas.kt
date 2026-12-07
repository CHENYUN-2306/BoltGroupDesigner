package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.ui.theme.*
import kotlin.math.*

internal fun DrawScope.arrow(start: Offset, end: Offset, color: Color) {
    val delta = end - start
    if (delta.getDistance() < 1f) return
    val angle = atan2(delta.y, delta.x)
    val head = minOf(6.dp.toPx(), delta.getDistance() * .45f)
    drawLine(color, start, end, 2.dp.toPx())
    for (side in listOf(-1, 1)) {
        val a = angle + side * .55f
        drawLine(color, end, end - Offset(cos(a) * head, sin(a) * head), 2.dp.toPx())
    }
}

@Composable
fun ForceVectorCanvas() {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(114.dp).semantics {
        contentDescription = "三维坐标示意，正力沿正轴，正力矩遵循右手定则"
    }) {
        val origin = Offset(size.width * .48f, size.height * .62f)
        val endpoints = listOf(
            Offset(size.width * .72f, size.height * .75f),
            Offset(size.width * .26f, size.height * .84f),
            Offset(size.width * .48f, size.height * .16f),
        )
        val colors = listOf(Blue, Navy, Color(0xFFAA5800))
        listOf("X · Fx / Mx", "Y · Fy / My", "Z · Fz / Mz").forEachIndexed { i, axis ->
            arrow(origin, endpoints[i], colors[i])
            val shift = if (i == 1) Offset(-62.dp.toPx(), -14.dp.toPx()) else Offset(4.dp.toPx(), -12.dp.toPx())
            label(measurer, axis, endpoints[i] + shift, colors[i])
        }
        drawCircle(Navy, 3.dp.toPx(), origin)
    }
}
