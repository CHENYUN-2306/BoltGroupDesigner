package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.SpatialResult
import com.chenyun.boltgroupdesigner.ui.components.number
import com.chenyun.boltgroupdesigner.domain.model.Vector3
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.ui.components.Choice
import com.chenyun.boltgroupdesigner.ui.theme.*
import kotlin.math.*

@Composable
fun SpatialDistributionCanvas(result: SpatialResult, plateEdge: Double, planar: Boolean = false,
                              selected: Int? = null, onSelect: (Int) -> Unit = {}) {
    var azimuth by rememberSaveable { mutableDoubleStateOf(if (planar) 0.0 else PI / 4) }
    var elevation by rememberSaveable { mutableDoubleStateOf(if (planar) PI / 2 else asin(1 / sqrt(3.0))) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var view by rememberSaveable { mutableIntStateOf(if (planar) 1 else 0) }
    var metricIndex by rememberSaveable { mutableIntStateOf(0) }
    val metric = ResultMetric.entries[metricIndex]
    fun preset(i: Int) {
        view = i
        when (i) {
            0 -> { azimuth = PI / 4; elevation = asin(1 / sqrt(3.0)) }
            1 -> { azimuth = 0.0; elevation = PI / 2 }
            2 -> { azimuth = 0.0; elevation = 0.0 }
            3 -> { azimuth = PI / 2; elevation = 0.0 }
        }
    }
    if (!planar) Choice("指标", ResultMetric.entries.map { it.label }, metricIndex, { metricIndex = it })
    Row {
        TextButton({ zoom = (zoom / 1.25f).coerceAtLeast(.65f) }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) { Text("−") }
        TextButton({ zoom = (zoom * 1.25f).coerceAtMost(5f) }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) { Text("+") }
        TextButton({ zoom = 1f; preset(if (planar) 1 else 0) }, Modifier.heightIn(min = 48.dp)) { Text("恢复默认") }
    }
    val geometry = result.trace.geometry
    val maxValue = result.bolts.mapNotNull(metric::value).maxOfOrNull(::abs) ?: 0.0
    val transformed = result.trace.transformation
    val minX = geometry.relative.minOf { it.x } - plateEdge
    val maxX = geometry.relative.maxOf { it.x } + plateEdge
    val minY = geometry.relative.minOf { it.y } - plateEdge
    val maxY = geometry.relative.maxOf { it.y } + plateEdge
    val e = transformed.offset
    val span = maxOf(abs(minX), abs(maxX), abs(minY), abs(maxY), 1.0,
        if (planar) 0.0 else maxOf(abs(e.x), abs(e.y), abs(e.z)))
    val measurer = rememberTextMeasurer(cacheSize = 96)
    val select by rememberUpdatedState(onSelect)
    fun project(p: Vector3, w: Float, h: Float): Offset {
        val x = p.x * cos(azimuth) - p.y * sin(azimuth)
        val y = p.x * sin(azimuth) + p.y * cos(azimuth)
        val scale = minOf(w, h) * .25 * zoom / span
        return Offset(w / 2 + (scale * x).toFloat(), h / 2 + (scale * (-y * sin(elevation) - p.z * cos(elevation))).toFloat())
    }
    Canvas(Modifier.fillMaxWidth().height(276.dp).clipToBounds()
        .semantics { contentDescription = "螺栓组空间受力示意，${result.bolts.size} 个螺栓。可通过视角菜单切换方向。" }
        .pointerInput(result, planar, span) {
            detectTapGestures { hit ->
                val nearest = geometry.relative.indices.minByOrNull { i ->
                    val p = geometry.relative[i]
                    (project(Vector3(p.x, p.y, 0.0), size.width.toFloat(), size.height.toFloat()) - hit).getDistance()
                }
                nearest?.let { i ->
                    val p = geometry.relative[i]
                    val distance = (project(Vector3(p.x, p.y, 0.0), size.width.toFloat(), size.height.toFloat()) - hit).getDistance()
                    if (distance <= 24.dp.toPx()) select(result.bolts[i].number)
                }
            }
        }
        .pointerInput(planar) {
            detectTransformGestures { _, pan, factor, _ ->
                zoom = (zoom * factor).coerceIn(.65f, 5f)
                if (!planar && factor == 1f && pan != Offset.Zero) {
                    view = 4
                    azimuth = (azimuth + pan.x * .009) % (2 * PI)
                    elevation = (elevation + pan.y * .009).coerceIn(0.0, PI / 2)
                }
            }
        }) {
        val center = Offset(size.width / 2, size.height / 2)
        val arrowScale = span * .38
        fun project(p: Vector3) = project(p, size.width, size.height)
        val outline = listOf(Vector3(minX, minY, 0.0), Vector3(maxX, minY, 0.0),
            Vector3(maxX, maxY, 0.0), Vector3(minX, maxY, 0.0)).map(::project)
        val plate = Path().apply {
            moveTo(outline[0].x, outline[0].y)
            outline.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(plate, Color(0xFFEAF1F8))
        drawPath(plate, Navy, style = Stroke(1.dp.toPx()))
        val reach = span * 1.18
        listOf("X" to Vector3(reach, 0.0, 0.0), "Y" to Vector3(0.0, reach, 0.0),
            "Z" to Vector3(0.0, 0.0, reach)).forEach { (name, axis) ->
            val end = project(axis)
            if ((end - center).getDistance() > 8.dp.toPx()) {
                arrow(center, end, SecondaryInk)
                label(measurer, name, end + Offset(3.dp.toPx(), -13.dp.toPx()))
            }
        }
        geometry.relative.indices.sortedBy { i ->
            val p = geometry.relative[i]
            p.x * sin(azimuth) + p.y * cos(azimuth)
        }.forEach { i ->
            val p = geometry.relative[i]
            val bolt = result.bolts[i]
            val anchor = Vector3(p.x, p.y, 0.0)
            val at = project(anchor)
            val color = metric.color(metric.value(bolt), maxValue)
            val head = project(Vector3(p.x, p.y, if (planar) 0.0 else span * .045))
            if (!planar) drawLine(Navy, at, head, 3.dp.toPx())
            if (selected == bolt.number) drawCircle(Navy.copy(alpha = .25f), 11.dp.toPx(), head)
            drawCircle(color, 6.dp.toPx(), head)
            drawCircle(Navy, 6.dp.toPx(), head, style = Stroke(1.dp.toPx()))
            if (geometry.relative.size <= 36 || selected == bolt.number ||
                (maxValue > 0 && metric.value(bolt) == maxValue))
                label(measurer, bolt.number.toString(), head + Offset(7.dp.toPx(), 0f), Navy)
            if (metric == ResultMetric.Shear && maxValue > 0) {
                val v = bolt.shear.resultant
                arrow(at, project(anchor + Vector3(v.x / maxValue * arrowScale, v.y / maxValue * arrowScale, 0.0)), color)
            }
            if (metric == ResultMetric.Axial && maxValue > 0 && bolt.axial.total != 0.0) {
                val z = bolt.axial.total / maxValue * arrowScale
                arrow(at, project(anchor + Vector3(0.0, 0.0, z)), color)
            }
        }
        if (!planar) {
            val point = project(e)
            if (transformed.input.reference != null) {
                drawLine(SecondaryInk, center, point, 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                drawCircle(Navy, 4.dp.toPx(), point)
                label(measurer, "P", point + Offset(6.dp.toPx(), -16.dp.toPx()), Navy)
            }
            val f = transformed.input.force
            val norm = hypot(hypot(f.x, f.y), f.z)
            if (norm > 0) arrow(point, project(e + Vector3(f.x / norm * arrowScale, f.y / norm * arrowScale, f.z / norm * arrowScale)), Blue)
            val m = transformed.centroidMoment
            val axes = listOf(m.x, m.y, m.z)
            axes.forEachIndexed { axis, moment ->
                if (moment != 0.0) {
                    val radius = span * (.19 + axis * .08)
                    val ring = (0..20).map { i ->
                        val t = (if (moment > 0) 1 else -1) * i * .23
                        val c = radius * cos(t)
                        val q = radius * sin(t)
                        project(when (axis) { 0 -> Vector3(0.0,c,q); 1 -> Vector3(q,0.0,c); else -> Vector3(c,q,0.0) })
                    }
                    ring.zipWithNext().forEach { (a,b) -> drawLine(Color(0xFF7546AA), a, b, 1.5.dp.toPx()) }
                    arrow(ring[17], ring.last(), Color(0xFF7546AA))
                }
            }
        }
        drawCircle(Warning, 3.dp.toPx(), center)
    }
    if (!planar) Choice("视角", listOf("等轴测", "俯视", "主视", "侧视", "自由旋转"), view, ::preset)
    Text("${metric.label}（${metric.unit}） · ${metric.legend}")
    Text(if (planar) "点按螺栓查看明细，双指缩放。" else "拖动旋转、双指缩放。蓝色长箭头为外力，紫色弧线为形心等效力矩方向。")
    if (!planar && transformed.input.reference != null)
        Text("P 相对形心（${number(e.x)}, ${number(e.y)}, ${number(e.z)}）mm")
}
