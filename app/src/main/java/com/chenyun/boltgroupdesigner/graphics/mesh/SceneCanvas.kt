package com.chenyun.boltgroupdesigner.graphics.mesh

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.LoadTransformation
import com.chenyun.boltgroupdesigner.domain.model.Vector3
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.graphics.arrow
import com.chenyun.boltgroupdesigner.ui.components.format
import kotlin.math.*

enum class DrawMode(val label: String) {
    Solid("实体"), Wire("线框"), Transparent("半透明"), Explosion("爆炸视图"),
    Loads("载荷矢量"), Axial("轴向力"), Shear("剪切力"), Tension("拉应力"), ShearStress("剪应力"),
    Equivalent("等效应力"), Margin("安全系数"), Utilization("强度利用率"), Critical("危险螺栓"), Preload("预紧力");

    val metric get() = SceneMetric.entries.firstOrNull { it.name == name }
}

enum class Finish(val title: String, val bolt: Color, val plate: Color, val shine: Float) {
    Carbon("普通碳钢",Color(0xFF8295AB),Color(0xFF6985A1),.17f),
    Stainless("不锈钢",Color(0xFFBACBDD),Color(0xFF93AAC0),.40f),
    Alloy("合金钢",Color(0xFF768C9E),Color(0xFF4F687E),.25f),
    Aluminum("铝合金",Color(0xFFC4D2DE),Color(0xFF9BAFBC),.24f),
    Zinc("镀锌钢",Color(0xFFCED4B9),Color(0xFFA4ADA0),.34f),
    Oxide("黑色氧化钢",Color(0xFF475563),Color(0xFF394954),.13f),
}

val AxisColors = listOf(Color(0xFFE44542),Color(0xFF2BA265),Color(0xFF2685EA))
private val mapColors = listOf(Color(0xFF14A56B),Color(0xFFE8CA31),Color(0xFFFF860D),Color(0xFFE04447))

internal fun sceneColor(value: Double?, min: Double, max: Double, metric: SceneMetric?): Color {
    if (value == null || !value.isFinite()) return Color(0xFF8D98A5)
    if (metric == SceneMetric.Utilization || metric == SceneMetric.Critical) return when {
        value < 50 -> mapColors[0]
        value < 80 -> mapColors[1]
        value < 100 -> mapColors[2]
        else -> mapColors[3]
    }
    if (metric == SceneMetric.Axial && min < 0) {
        val scale = maxOf(abs(min),abs(max),1e-9)
        return if (value < 0) lerp(Color(0xFFA9B6C3),AxisColors[2],(-value/scale).toFloat())
        else lerp(Color(0xFFA9B6C3),mapColors.last(),(value/scale).toFloat())
    }
    val pos = if (max > min) ((value-min)/(max-min)).coerceIn(0.0,1.0)*3 else if (value == 0.0) 0.0 else 3.0
    val i = pos.toInt().coerceAtMost(2)
    return lerp(mapColors[i],mapColors[i+1],(pos-i).toFloat())
}

data class SceneStyle(
    val mode: DrawMode, val finish: Finish, val explosion: Double, val hidden: Set<Part>,
    val grid: Boolean, val axes: Boolean, val labels: Boolean, val compact: Boolean,
    val loadMask: Int, val resultants: Boolean, val loadScale: Double,
    val forceFactor: Double, val forceUnit: String, val momentFactor: Double, val momentUnit: String,
    val useCentroid: Boolean,
    val highlightedComponent: Int = -1, val negativeGuide: Boolean = false,
)

@Composable
fun SceneCanvas(
    mesh: AssemblyMesh, camera: Camera, style: SceneStyle, values: List<Double?>, critical: Set<Int>,
    load: LoadTransformation?, selected: Int, modifier: Modifier = Modifier,
    onSelect: (Int, Boolean) -> Unit, onTransform: (Offset, Float, Boolean) -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val theme = MaterialTheme.colorScheme
    val onPick by rememberUpdatedState(onSelect)
    val onMove by rememberUpdatedState(onTransform)
    val view by rememberUpdatedState(camera)
    val explode by rememberUpdatedState(style.explosion)
    val bounds = remember(values) {
        val usable = values.filterNotNull().filter(Double::isFinite)
        (usable.minOrNull() ?: 0.0) to (usable.maxOrNull() ?: 0.0)
    }
    Canvas(modifier.clipToBounds().semantics { contentDescription = "三维装配与载荷，${mesh.bolts.size} 个螺栓" }
        .pointerInput(mesh) {
            fun hit(offset: Offset): Int? {
                val projected = mesh.bolts.map {
                    view.project(it+Vector3(0.0,0.0,explode*.66),size.width.toDouble(),size.height.toDouble(),mesh.span)
                }
                return hitCandidates(projected,offset.x.toDouble(),offset.y.toDouble(),28.dp.toPx().toDouble())
            }
            detectTapGestures(onTap = { p -> hit(p)?.let { onPick(it,false) } },
                onDoubleTap = { p -> hit(p)?.let { onPick(it,true) } })
        }.pointerInput(Unit) {
            // Wait for motion past touch slop so single taps remain available for picking.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var moved = false
                var total = Offset.Zero
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.any { it.isConsumed }) break
                    val pan = event.calculatePan()
                    val ratio = event.calculateZoom()
                    val multi = event.changes.count { it.pressed } >= 2
                    total += pan
                    if (!moved && (total.getDistance() > viewConfiguration.touchSlop ||
                            abs(1f-ratio)*event.calculateCentroidSize(useCurrent = false) > viewConfiguration.touchSlop)) moved = true
                    if (moved) {
                        onMove(pan,ratio,multi)
                        event.changes.forEach { if (it.pressed) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }) {
        val w = size.width.toDouble()
        val h = size.height.toDouble()
        fun projected(p: Vector3) = camera.project(p,w,h,mesh.span)
        fun onscreen(p: ScreenPoint) = Offset(p.x.toFloat(),p.y.toFloat())
        fun screen(p: Vector3) = onscreen(projected(p))
        fun path(outline: List<ScreenPoint>, holes: List<List<ScreenPoint>> = emptyList()) = Path().apply {
            fillType = PathFillType.EvenOdd
            fun contour(list: List<ScreenPoint>) {
                moveTo(list.first().x.toFloat(),list.first().y.toFloat())
                for (point in list.drop(1)) lineTo(point.x.toFloat(),point.y.toFloat())
                close()
            }
            contour(outline)
            holes.forEach(::contour)
        }
        drawRect(theme.background)
        if (style.grid) {
            val step = mesh.span/5
            val ground = mesh.lowerZ-mesh.span*.08-style.explosion*2
            for (i in -7..7) {
                val a = step*i
                drawLine(theme.outlineVariant,screen(Vector3(a,-step*7,ground)),screen(Vector3(a,step*7,ground)),1.dp.toPx())
                drawLine(theme.outlineVariant,screen(Vector3(-step*7,a,ground)),screen(Vector3(step*7,a,ground)),1.dp.toPx())
            }
        }
        val transparent = style.mode == DrawMode.Transparent
        val wire = style.mode == DrawMode.Wire
        val direction = Vector3(-.4,-.5,.75).normalized()
        val shown = mesh.faces.asSequence().filter { face ->
            face.part !in style.hidden && (wire || transparent || camera.frontFacing(face.normal))
        }.map { face ->
            val jump = Vector3(0.0,0.0,style.explosion*face.spread)
            Triple(face, face.outline.map { projected(it+jump) }, face.holes.map { ring -> ring.map { projected(it+jump) } })
        }.sortedBy { (_,vertices,_) -> vertices.sumOf { it.depth }/vertices.size }
        for ((face,vertices,holes) in shown) {
            val bolt = face.bolt
            val metric = style.mode.metric
            val base = when {
                bolt == null -> style.finish.plate
                metric != null -> sceneColor(values.getOrNull(bolt-1),bounds.first,bounds.second,metric)
                else -> style.finish.bolt
            }
            val lighting = .60f + (.37*face.normal.dot(direction).coerceAtLeast(0.0)).toFloat()
            val reflection = style.finish.shine * (lighting-.43f).coerceAtLeast(0f)
            var color = lerp(Color(0xFF172738),base,lighting)
            color = lerp(color,Color.White,reflection)
            if (bolt != null && bolt == selected) color = lerp(color,Color(0xFF57BFFF),.4f)
            val contour = path(vertices,holes)
            if (!wire) drawPath(contour,color.copy(alpha=if (transparent) .27f else 1f))
            if (!style.compact || wire || face.part == Part.Plate)
                drawPath(contour,if (bolt == selected) Color(0xFF66CAFF) else theme.onSurface.copy(alpha=if (wire) .65f else .22f),
                    style = Stroke(if (bolt == selected) 1.4.dp.toPx() else .65.dp.toPx()))
        }
        if (style.labels || selected > 0 || critical.isNotEmpty()) {
            mesh.bolts.forEachIndexed { i,p ->
                val bolt = i+1
                if (bolt == selected || bolt in critical || style.labels && mesh.bolts.size <= 48) {
                    val at = screen(p+Vector3(0.0,0.0,style.explosion*.66))
                    val color = if (bolt in critical) Color(0xFFE34D51) else theme.primary
                    if (bolt == selected || bolt in critical) drawCircle(color,9.dp.toPx(),at,style=Stroke(1.7.dp.toPx()))
                    label(measurer,bolt.toString(),at+Offset(8.dp.toPx(),-16.dp.toPx()),theme.onSurface)
                }
            }
        }
        if (style.axes) {
            val origin = screen(Vector3.Zero)
            drawCircle(theme.onSurface,3.dp.toPx(),origin)
            label(measurer,"O",origin+Offset(3f,3f),theme.onSurface)
            listOf(Vector3(1.0,0.0,0.0),Vector3(0.0,1.0,0.0),Vector3(0.0,0.0,1.0)).forEachIndexed { i, axis ->
                val end = screen(axis*(mesh.span*.80))
                val highlighted = style.highlightedComponent >= 0 && style.highlightedComponent % 3 == i
                if (highlighted) drawLine(AxisColors[i].copy(alpha=.26f),origin,end,7.dp.toPx())
                arrow(origin,end,AxisColors[i])
                label(measurer,"XYZ"[i].toString(),end+Offset(2f,2f),AxisColors[i])
            }
        }
        if (style.mode == DrawMode.Explosion && style.labels && style.explosion > 0) {
            if (Part.Head !in style.hidden)
                mesh.bolts.firstOrNull()?.let { label(measurer,Part.Head.label,screen(it+Vector3(0.0,0.0,style.explosion*.66)),theme.onSurface) }
            if (Part.Washer !in style.hidden && mesh.faces.any { it.part == Part.Washer })
                label(measurer,"垫圈",screen(Vector3(mesh.span*.10,0.0,style.explosion*.28)),theme.onSurface)
            label(measurer,"连接板",screen(Vector3(mesh.span*.76,mesh.span*.45,-style.explosion*.52)),theme.onSurface)
            if (Part.Nut !in style.hidden && mesh.faces.any { it.part == Part.Nut })
                label(measurer,"螺母",screen(Vector3(0.0,0.0,mesh.lowerZ-style.explosion)),theme.onSurface)
        }
        if (style.mode == DrawMode.Loads && (load != null || style.highlightedComponent >= 0)) {
            val point = if (style.useCentroid) Vector3.Zero else load?.offset ?: Vector3.Zero
            val at = screen(point)
            drawCircle(theme.primary,4.dp.toPx(),at)
            label(measurer,if (style.useCentroid) "C" else "P",at+Offset(4f,-15f),theme.primary)
            if (!style.useCentroid && point != Vector3.Zero)
                drawLine(theme.outline,screen(Vector3.Zero),at,1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(6f,4f)))
            val f = load?.input?.force ?: Vector3.Zero
            val m = if (style.useCentroid) load?.centroidMoment ?: Vector3.Zero else load?.input?.moment ?: Vector3.Zero
            val force = listOf(f.x,f.y,f.z)
            val moment = listOf(m.x,m.y,m.z)
            val fMax = force.maxOf { abs(it) }
            val mMax = moment.maxOf { abs(it) }
            val axes = listOf(Vector3(1.0,0.0,0.0),Vector3(0.0,1.0,0.0),Vector3(0.0,0.0,1.0))
            val factor = mesh.span*.70*style.loadScale
            axes.forEachIndexed { i,v ->
                val value = force[i]
                if ((value != 0.0 || style.highlightedComponent == i) && style.loadMask and (1 shl i) != 0) {
                    val length = if(value == 0.0) if(style.negativeGuide) -.75 else .75 else value/fMax
                    val end = screen(point+v*(factor*length))
                    arrow(at,end,AxisColors[i])
                    if (style.labels && value != 0.0) label(measurer,"F${"xyz"[i]} ${format(value/style.forceFactor)} ${style.forceUnit}",end,AxisColors[i])
                }
                val torque = moment[i]
                if ((torque != 0.0 || style.highlightedComponent == i+3) && style.loadMask and (1 shl (i+3)) != 0) {
                    val a = axes[(i+1)%3]
                    val b = axes[(i+2)%3]
                    val radius = factor*(.26+if(torque == 0.0) .25 else .36*abs(torque)/mMax)
                    val arc = List(24) { k ->
                        val angle = (if(torque==0.0) if(style.negativeGuide) -1.0 else 1.0 else sign(torque))*k*.20
                        screen(point+a*(radius*cos(angle))+b*(radius*sin(angle)))
                    }
                    arc.zipWithNext().forEach { (s,t) -> drawLine(AxisColors[i],s,t,2.dp.toPx()) }
                    arrow(arc[20],arc.last(),AxisColors[i])
                    if (style.labels && torque != 0.0) label(measurer,"M${"xyz"[i]} ${format(torque/style.momentFactor)} ${style.momentUnit}",arc.last(),AxisColors[i])
                }
            }
            if (style.resultants && fMax > 0) {
                val end = screen(point+f*(factor/hypot(hypot(f.x,f.y),f.z)))
                arrow(at,end,theme.onSurface)
                if (style.labels) label(measurer,"ΣF",end,theme.onSurface)
            }
        }
    }
}
