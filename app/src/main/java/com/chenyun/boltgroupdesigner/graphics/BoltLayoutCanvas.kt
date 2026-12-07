package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.Point
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.dimension
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.ui.components.format
import com.chenyun.boltgroupdesigner.ui.components.LocalPrecision
import com.chenyun.boltgroupdesigner.ui.theme.*

@Composable
fun BoltLayoutCanvas(
    points: List<Point>, edge: Double, modifier: Modifier = Modifier,
    forces: List<BoltForce>? = null, criticalNumbers: List<Int> = emptyList(),
    lengthUnit: Units = Units.Millimetre,
) {
    if (points.isEmpty()) {
        Text("输入有效几何参数后显示预览")
        return
    }
    val measurer = rememberTextMeasurer(cacheSize = 96)
    val centroid = BoltGroupCalculator.centroid(points)
    val maximum = forces?.maxOfOrNull { it.magnitude } ?: 0.0
    val precision = LocalPrecision.current
    fun length(value: Double) = format(value / lengthUnit.factor, precision)
    Canvas(modifier.fillMaxWidth().semantics {
        contentDescription = "螺栓组图，${points.size} 个螺栓，形心 X ${length(centroid.x)}，Y ${length(centroid.y)} ${lengthUnit.label}"
    }) {
        val minX = points.minOf { it.x } - edge
        val maxX = points.maxOf { it.x } + edge
        val minY = points.minOf { it.y } - edge
        val maxY = points.maxOf { it.y } + edge
        val w = maxX - minX
        val h = maxY - minY
        val padding = 28.dp.toPx()
        val scale = minOf(
            (size.width - 2 * padding).coerceAtLeast(1f) / w.coerceAtLeast(1.0),
            (size.height - 2 * padding).coerceAtLeast(1f) / h.coerceAtLeast(1.0),
        )
        fun screen(p: Point) = Offset(
            size.width / 2 + ((p.x - (minX + maxX) / 2) * scale).toFloat(),
            size.height / 2 - ((p.y - (minY + maxY) / 2) * scale).toFloat(),
        )
        val tl = screen(Point(minX, maxY))
        val br = screen(Point(maxX, minY))
        val plateSize = Size((br.x - tl.x).coerceAtLeast(1f), (br.y - tl.y).coerceAtLeast(1f))
        drawRect(Color(0xFFEAF1F8), tl, plateSize)
        drawRect(Blue, tl, plateSize, style = Stroke(1.dp.toPx()))
        val c = screen(centroid)
        val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))
        drawLine(Blue, Offset(4.dp.toPx(), c.y), Offset(size.width - 4.dp.toPx(), c.y), pathEffect = dash)
        drawLine(Blue, Offset(c.x, 5.dp.toPx()), Offset(c.x, size.height - 10.dp.toPx()), pathEffect = dash)
        label(measurer, "X", Offset(size.width - 13.dp.toPx(), c.y - 17.dp.toPx()))
        label(measurer, "Y", Offset(c.x + 4.dp.toPx(), 0f))
        val y = br.y + 6.dp.toPx()
        if (w > 0) dimension(Offset(tl.x, y), Offset(br.x, y), measurer,
            "${length(w)} ${lengthUnit.label}", Offset(tl.x, y + 2.dp.toPx()))
        if (h > 0) label(measurer, "${length(h)} ${lengthUnit.label}", Offset(0f, (tl.y - 18.dp.toPx()).coerceAtLeast(0f)))
        val radius = (if (points.size > 36) 3 else 6).dp.toPx()
        points.forEachIndexed { i, p ->
            val at = screen(p)
            val critical = i + 1 in criticalNumbers
            val color = if (critical) Danger else Navy
            drawCircle(Color.White, radius, at)
            drawCircle(color, radius, at, style = Stroke(1.5.dp.toPx()))
            if (points.size <= 36 || critical)
                label(measurer, "${i + 1}", at + Offset(radius, -14.dp.toPx()), color)
            if (forces != null && maximum > 0) {
                val v = forces[i].resultant
                val length = 26.dp.toPx()
                val end = at + Offset((v.x / maximum * length).toFloat(), (-v.y / maximum * length).toFloat())
                arrow(at, end, color)
            }
        }
        drawCircle(Warning, 3.dp.toPx(), c)
        label(measurer, "C", c + Offset(4.dp.toPx(), 2.dp.toPx()), Navy)
    }
}
