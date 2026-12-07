package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
import com.chenyun.boltgroupdesigner.domain.model.Vector3
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.ui.components.Choice
import com.chenyun.boltgroupdesigner.ui.theme.*
import kotlin.math.*

@Composable
fun SpatialDistributionCanvas(result: SpatialResult, plateEdge: Double) {
    var azimuth by rememberSaveable { mutableDoubleStateOf(0.60) }
    var elevation by rememberSaveable { mutableDoubleStateOf(0.56) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    Choice("视角", listOf("斜视", "俯视", "侧视", "自由旋转"), view, {
        view = it
        when (it) {
            0 -> { azimuth = .60; elevation = .56 }
            1 -> { azimuth = 0.0; elevation = PI / 2 }
            2 -> { azimuth = .60; elevation = 0.0 }
        }
    })
    val geometry = result.trace.geometry
    val maxShear = result.bolts.maxOf { it.shear.magnitude }
    val maxAxial = result.bolts.maxOf { abs(it.axial.total) }
    val shearColor = Blue
    val tensionColor = Color(0xFFB42318)
    val compressionColor = Color(0xFF985000)
    val measurer = rememberTextMeasurer(cacheSize = 96)
    Canvas(Modifier.fillMaxWidth().height(276.dp)
        .semantics { contentDescription = "螺栓组空间受力示意，${result.bolts.size} 个螺栓。可通过视角菜单切换方向。" }
        .pointerInput(Unit) {
            detectDragGestures { change, drag ->
                change.consume()
                view = 3
                azimuth = (azimuth + drag.x * .009) % (2 * PI)
                elevation = (elevation + drag.y * .009).coerceIn(0.0, PI / 2)
            }
        }) {
        val minX = geometry.relative.minOf { it.x } - plateEdge
        val maxX = geometry.relative.maxOf { it.x } + plateEdge
        val minY = geometry.relative.minOf { it.y } - plateEdge
        val maxY = geometry.relative.maxOf { it.y } + plateEdge
        val span = maxOf(abs(minX), abs(maxX), abs(minY), abs(maxY), 1.0)
        val scale = size.minDimension * .25 / span
        val arrowScale = span * .50
        val center = Offset(size.width / 2, size.height / 2)
        fun project(p: Vector3): Offset {
            val x = p.x * cos(azimuth) - p.y * sin(azimuth)
            val y = p.x * sin(azimuth) + p.y * cos(azimuth)
            return center + Offset((scale * x).toFloat(),
                (scale * (-y * sin(elevation) - p.z * cos(elevation))).toFloat())
        }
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
            drawCircle(Navy, 4.dp.toPx(), at)
            if (geometry.relative.size <= 36)
                label(measurer, bolt.number.toString(), at + Offset(5.dp.toPx(), 0f), Navy)
            if (maxShear > 0.0) {
                val v = bolt.shear.resultant
                arrow(at, project(anchor + Vector3(v.x / maxShear * arrowScale, v.y / maxShear * arrowScale, 0.0)), shearColor)
            }
            if (maxAxial > 0.0 && bolt.axial.total != 0.0) {
                val z = bolt.axial.total / maxAxial * arrowScale
                arrow(at, project(anchor + Vector3(0.0, 0.0, z)), if (z > 0.0) tensionColor else compressionColor)
            }
        }
        drawCircle(Warning, 3.dp.toPx(), center)
    }
    Text("拖动旋转。蓝色为剪力，红色为拉向需求，橙色为压向反力需求。剪力与轴向箭头分别按各自最大绝对值缩放。俯视时轴向箭头沿视线投影。")
}
