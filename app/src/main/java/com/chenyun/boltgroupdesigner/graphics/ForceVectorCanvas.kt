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
import com.chenyun.boltgroupdesigner.domain.validation.Field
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
fun ForceVectorCanvas(active: Field? = null, value: Double = 0.0) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(114.dp).semantics {
        contentDescription = "三维坐标示意，正力沿正轴，正力矩遵循右手定则" + (active?.let { "，高亮 ${it.name}" } ?: "")
    }) {
        val origin = Offset(size.width * .48f, size.height * .62f)
        val endpoints = listOf(
            Offset(size.width * .72f, size.height * .75f),
            Offset(size.width * .26f, size.height * .84f),
            Offset(size.width * .48f, size.height * .16f),
        )
        val selected = when (active) {
            Field.Fx, Field.Mx -> 0
            Field.Fy, Field.My -> 1
            Field.Fz, Field.Mz -> 2
            else -> -1
        }
        val colors = if (selected == -1) listOf(Blue, Navy, Color(0xFFAA5800))
            else List(3) { if (it == selected) Blue else Divider }
        listOf("X · Fx / Mx", "Y · Fy / My", "Z · Fz / Mz").forEachIndexed { i, axis ->
            drawLine(Divider, origin, endpoints[i], 1.dp.toPx())
            if (i == selected && value != 0.0) {
                val sign = if (value > 0) 1f else -1f
                val edge = origin + (endpoints[i] - origin) * (.68f * sign)
                if (active in listOf(Field.Mx, Field.My, Field.Mz)) {
                    val first = (endpoints[(i + 1) % 3] - origin) * .34f
                    val second = (endpoints[(i + 2) % 3] - origin) * .34f
                    val pivot = origin + (endpoints[i] - origin) * .52f
                    val path = (0..22).map { step ->
                        val t = sign * step * .23
                        pivot + first * cos(t).toFloat() + second * sin(t).toFloat()
                    }
                    path.zipWithNext().forEach { (a, b) -> drawLine(Blue, a, b, 2.dp.toPx()) }
                    arrow(path[path.lastIndex - 3], path.last(), Blue)
                } else arrow(origin, edge, Blue)
            }
            val shift = if (i == 1) Offset(-62.dp.toPx(), -14.dp.toPx()) else Offset(4.dp.toPx(), -12.dp.toPx())
            label(measurer, axis, endpoints[i] + shift, colors[i])
        }
        drawCircle(Navy, 3.dp.toPx(), origin)
    }
}
