package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.LoadTransformation
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.dimension
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.graphics.mesh.*
import com.chenyun.boltgroupdesigner.ui.components.format
import kotlin.math.*

@Composable
fun PlanDrawing(
    g: Geometry, centroid: Point, load: LoadTransformation?, critical: Set<Int>, selected: Int, draft: DesignInput,
    camera: Camera, modifier: Modifier = Modifier, onPick: (Int) -> Unit, onZoom: (Float) -> Unit, onPan: (Offset) -> Unit,
) {
    val style = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val transform = remember(g,centroid) {
        val x = g.points.maxOf { abs(it.x-centroid.x) }
        val y = g.points.maxOf { abs(it.y-centroid.y) }
        maxOf(x,y,1.0)+g.edge
    }
    val live by rememberUpdatedState(camera)
    val pick by rememberUpdatedState(onPick)
    val zoom by rememberUpdatedState(onZoom)
    val pan by rememberUpdatedState(onPan)
    fun topView(c: Camera) = Camera(0.0,PI/2,c.zoom,c.panX,c.panY)
    Canvas(modifier.clipToBounds().semantics { contentDescription = "二维螺栓工程布置图" }.pointerInput(g,centroid) {
        detectTapGestures { hit ->
            val positions = g.points.map { topView(live).project(
                Vector3(it.x-centroid.x,it.y-centroid.y,0.0),size.width.toDouble(),size.height.toDouble(),transform) }
            hitCandidates(positions,hit.x.toDouble(),hit.y.toDouble(),25.dp.toPx().toDouble())?.let(pick)
        }
    }.pointerInput(Unit) {
        detectTransformGestures { _,offset,factor,_ -> zoom(factor); pan(offset) }
    }) {
        val c = topView(camera)
        fun project(x: Double,y: Double): Offset {
            val p=c.project(Vector3(x-centroid.x,y-centroid.y,0.0),size.width.toDouble(),size.height.toDouble(),transform)
            return Offset(p.x.toFloat(),p.y.toFloat())
        }
        val minX=g.points.minOf { it.x }-g.edge
        val maxX=g.points.maxOf { it.x }+g.edge
        val minY=g.points.minOf { it.y }-g.edge
        val maxY=g.points.maxOf { it.y }+g.edge
        val tl=project(minX,maxY)
        val br=project(maxX,minY)
        val rect = Size((br.x-tl.x).coerceAtLeast(1f),(br.y-tl.y).coerceAtLeast(1f))
        drawRect(style.background)
        drawRect(style.surfaceVariant,tl,rect)
        drawRect(style.outline,tl,rect,style=Stroke(1.dp.toPx()))
        val center=project(centroid.x,centroid.y)
        val dashed=PathEffect.dashPathEffect(floatArrayOf(8f,5f))
        drawLine(AxisColors[0],Offset(8f,center.y),Offset(size.width-8f,center.y),pathEffect=dashed)
        drawLine(AxisColors[1],Offset(center.x,8f),Offset(center.x,size.height-8f),pathEffect=dashed)
        label(measurer,"X",Offset(size.width-18.dp.toPx(),center.y+2f),AxisColors[0])
        label(measurer,"Y",Offset(center.x+5f,4f),AxisColors[1])
        drawCircle(style.primary,3.dp.toPx(),center)
        label(measurer,"C",center+Offset(5f,5f),style.onSurface)
        val zero=project(0.0,0.0)
        if ((zero-center).getDistance()>14.dp.toPx()) {
            drawCircle(style.outline,3.dp.toPx(),zero)
            label(measurer,"O",zero+Offset(-12.dp.toPx(),-13.dp.toPx()),style.onSurface)
        }
        val unit=draft.lengthUnit
        fun caption(value:Double) = "${format(value/unit.factor)} ${unit.label}"
        val row = br.y+9.dp.toPx()
        if (br.x-tl.x>28.dp.toPx()) dimension(Offset(tl.x,row),Offset(br.x,row),measurer,caption(maxX-minX),Offset(tl.x,row+3.dp.toPx()),style.onSurfaceVariant)
        val column = tl.x-10.dp.toPx()
        if (br.y-tl.y>28.dp.toPx() && column>0) {
            drawLine(style.onSurfaceVariant,Offset(column,tl.y),Offset(column,br.y),1.dp.toPx())
            label(measurer,caption(maxY-minY),Offset(column+3f,tl.y-18.dp.toPx()),style.onSurface)
        }
        if (draft.layout == Layout.Circular) {
            val r = g.points.maxOf { it.distance(centroid) }
            if (r>0) {
                val diameter = g.points.first().distance(Point(0.0,0.0))*2
                val o = project(0.0,0.0)
                val radius = (project(diameter/2,0.0)-o).getDistance()
                drawCircle(style.primary,radius,o,style=Stroke(1.dp.toPx(),pathEffect=dashed))
                label(measurer,"分度圆 Ø${caption(diameter)}",Offset(tl.x,(tl.y-26.dp.toPx()).coerceAtLeast(2f)),style.onSurface)
            }
        }
        val first=g.points.first()
        val nearest=g.points.drop(1).minByOrNull { first.distance(it) }
        if (nearest!=null && (project(nearest.x,nearest.y)-project(first.x,first.y)).getDistance()>38.dp.toPx()) {
            val y=tl.y-6.dp.toPx()
            label(measurer,"中心距 ${caption(first.distance(nearest))}",
                Offset(tl.x+12.dp.toPx(),(y-15.dp.toPx()).coerceAtLeast(2f)),style.onSurfaceVariant)
        }
        if(g.edge>0) label(measurer,"边距 ${caption(g.edge)}",Offset(tl.x,(row+21.dp.toPx()).coerceAtLeast(0f)),style.onSurfaceVariant)
        g.points.forEachIndexed { i,p ->
            val at=project(p.x,p.y)
            val color=if(i+1 in critical) MaterialThemeColorDanger else style.primary
            val active=i+1==selected || i+1 in critical
            if(active)drawCircle(color.copy(alpha=.2f),10.dp.toPx(),at)
            drawCircle(style.surface,5.dp.toPx(),at)
            drawCircle(color,5.dp.toPx(),at,style=Stroke(1.5.dp.toPx()))
            if(g.points.size<=48||active)label(measurer,(i+1).toString(),at+Offset(6f,-16.dp.toPx()),style.onSurface)
        }
        load?.let {
            val p=project(centroid.x+it.offset.x,centroid.y+it.offset.y)
            drawCircle(style.primary,3.dp.toPx(),p)
            if ((p-center).getDistance()>8.dp.toPx()) label(measurer,"P",p+Offset(4f,2f),style.primary)
            val f=it.input.force
            val norm=hypot(f.x,f.y)
            if(norm>0)arrow(p,p+Offset((f.x/norm*45.dp.toPx()).toFloat(),(-f.y/norm*45.dp.toPx()).toFloat()),style.primary)
        }
    }
}

private val MaterialThemeColorDanger=androidx.compose.ui.graphics.Color(0xFFE44542)
