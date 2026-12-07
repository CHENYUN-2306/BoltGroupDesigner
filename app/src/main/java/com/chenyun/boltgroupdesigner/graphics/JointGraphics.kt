package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.theme.*

@Composable
fun JointSectionCanvas(assembly: JointAssembly, result: JointResult?, unit: Units, edit: ((JointField) -> Unit)? = null) {
    val precision = LocalPrecision.current
    val measurer = rememberTextMeasurer()
    val a = assembly
    val dims = listOf(
        Triple("d",a.dimensions.diameter,JointField.BoltDiameter),
        Triple("孔",a.hole,JointField.Hole),
        Triple("夹紧",a.grip,JointField.Grip),
        Triple("啮合",a.engage,JointField.Engage),
    )
    Canvas(Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = "螺栓连接定性剖面图" }) {
        val center = size.width * .48f
        val shaft = (size.width * .067f).coerceAtLeast(6.dp.toPx())
        val bore = shaft * ((a.hole ?: a.dimensions.diameter) / a.dimensions.diameter).coerceIn(1.0,2.3).toFloat()
        val y0 = size.height * .235f
        val thicknesses = a.layers.map { it.thickness ?: 1.0 }.ifEmpty { listOf(1.0,1.0) }
        val sum = thicknesses.sum()
        val left = size.width * .18f
        val right = size.width * .80f
        val split = result?.contact?.state == ContactState.Open
        val gap = if (split) 5.dp.toPx() else 1.dp.toPx()
        var y = y0
        thicknesses.forEachIndexed { index, thickness ->
            val h = (size.height * .47f * (thickness / sum).toFloat()).coerceAtLeast(1f)
            val fill = if (index % 2 == 0) Color(0xFFCFDEEB) else Color(0xFFAFCAE1)
            drawRect(fill,Offset(left,y),Size((center-bore-left).coerceAtLeast(0f),h))
            drawRect(fill,Offset(center+bore,y),Size((right-center-bore).coerceAtLeast(0f),h))
            drawLine(Navy,Offset(left,y),Offset(right,y),1.dp.toPx())
            a.layers.getOrNull(index)?.thickness?.let {
                if (index < 5 && h > 12.dp.toPx()) label(measurer,"${format(it / unit.factor,precision)}",Offset(left+4.dp.toPx(),y))
            }
            y += h + if (index < thicknesses.lastIndex) gap else 0f
        }
        val head = 11.dp.toPx()
        val nut = 13.dp.toPx()
        val top = y0 - head - 5.dp.toPx()
        val tail = (y + nut + 11.dp.toPx()).coerceAtMost(size.height - 8.dp.toPx())
        if ((a.washers ?: 0) > 0) {
            val washer = a.washerThickness?.let { it / (a.grip ?: it) * size.height * .45 }?.toFloat()?.coerceIn(2f,8.dp.toPx()) ?: 2.dp.toPx()
            drawRect(Color(0xFF788797),Offset(center-shaft*1.8f,y0-washer),Size(shaft*3.6f,washer))
            if (a.end == FastenerEnd.Nut && (a.washers ?: 0) > 1)
                drawRect(Color(0xFF788797),Offset(center-shaft*1.8f,y),Size(shaft*3.6f,washer))
        }
        drawRect(Navy,Offset(center-shaft,top),Size(2*shaft,(tail-top).coerceAtLeast(1f)))
        drawRect(Blue,Offset(center-shaft*1.56f,top),Size(shaft*3.12f,head))
        if (a.end == FastenerEnd.Nut)
            drawRect(Blue,Offset(center-shaft*1.49f,y),Size(shaft*2.98f,nut))
        else drawRect(Color(0xFF68859F),Offset(center-shaft*1.78f,y),Size(shaft*3.56f,nut),style = Stroke(2.dp.toPx()))
        val threadStart = if (a.thread != null && a.total != null)
            tail - (tail-top) * (a.thread/a.total).coerceIn(0.0,1.0).toFloat() else y - 8.dp.toPx()
        for (i in 0..7) {
            val t = threadStart + (tail-threadStart)*i/8
            drawLine(Color.White,Offset(center-shaft,t),Offset(center+shaft,t-2.dp.toPx()),1.dp.toPx())
        }
        if (result?.preload != null) {
            arrow(Offset(center - shaft*2.3f,top),Offset(center - shaft*2.3f,y0+7.dp.toPx()),Blue)
            arrow(Offset(center - shaft*2.3f,tail),Offset(center - shaft*2.3f,y-7.dp.toPx()),Blue)
        }
        result?.contact?.let {
            if (it.external > 0) arrow(Offset(center+shaft*2.55f,y0),Offset(center+shaft*2.55f,5.dp.toPx()),Danger)
            if (it.clamp > 0) arrow(Offset(right-8.dp.toPx(),y0-8.dp.toPx()),Offset(right-8.dp.toPx(),y0+16.dp.toPx()),Success)
        }
        if (result?.slip?.state == SlipState.Before)
            arrow(Offset(right,y0 + size.height*.15f),Offset(right - size.width*.12f,y0 + size.height*.15f),Warning)
        drawLine(Warning,Offset(left-4.dp.toPx(),y0+size.height*.24f),Offset(right+4.dp.toPx(),y0+size.height*.24f),1.dp.toPx())
    }
    if (edit != null) {
        dims.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((name,value,key) in row) {
                    OutlinedButton({ edit(key) },Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("$name ${value?.let { number(it / unit.factor) + " " + unit.label } ?: "待填"}")
                    }
                }
            }
        }
    }
    Text("定性剖面 · 蓝：预紧 · 红：外载 · 绿：夹紧 · 橙：摩擦或剪切面示意。板间间隙仅示意已判断的同轴分离。")
}

@Composable
fun PreloadCurve(result: JointResult, unit: Units) {
    val ratio = result.ratio ?: return
    val operating = result.operatingContact ?: return
    val preload = result.preload?.remaining?.target ?: return
    val extent = maxOf(operating.separationLoad * 1.3,operating.external * 1.1,1.0)
    var fraction by rememberSaveable(operating.external,extent) { mutableFloatStateOf((operating.external / extent).toFloat()) }
    val working = JointContactSolver.coaxial(preload,ratio,extent*fraction)
    val end = JointContactSolver.coaxial(preload,ratio,extent)
    Text("理想单螺栓同轴曲线 · 运行目标预紧", style = MaterialTheme.typography.titleMedium)
    KeyValue("相对刚度 C",number(ratio))
    KeyValue("运行目标预紧力","${number(preload/unit.factor)} ${unit.label}")
    KeyValue("螺栓 / 连接件刚度","${number(result.boltStiffness?.value ?: 0.0)} / ${number(result.memberStiffness?.value ?: 0.0)} N/mm")
    KeyValue("分离临界外载","${number(operating.separationLoad/unit.factor)} ${unit.label}")
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(164.dp).semantics { contentDescription = "同轴螺栓预紧力响应曲线" }) {
        val corner = Offset(23.dp.toPx(),size.height-24.dp.toPx())
        val w = (size.width-corner.x-10.dp.toPx()).coerceAtLeast(1f)
        val h = (corner.y-16.dp.toPx()).coerceAtLeast(1f)
        val maxY = maxOf(end.bolt,preload,1.0)
        fun position(x: Double, y: Double) = Offset(corner.x+(x/extent*w).toFloat(),corner.y-(y/maxY*h).toFloat())
        arrow(corner,Offset(size.width-4.dp.toPx(),corner.y),SecondaryInk)
        arrow(corner,Offset(corner.x,4.dp.toPx()),SecondaryInk)
        label(measurer,"FA (${unit.label})",Offset(size.width-64.dp.toPx(),corner.y+2.dp.toPx()))
        label(measurer,unit.label,Offset(corner.x+4.dp.toPx(),0f))
        val sep = operating.separationLoad
        val split = JointContactSolver.coaxial(preload,ratio,sep)
        drawLine(Blue,position(0.0,preload),position(sep,split.bolt),2.dp.toPx())
        drawLine(Blue,position(sep,split.bolt),position(extent,end.bolt),2.dp.toPx())
        drawLine(Success,position(0.0,preload),position(sep,0.0),2.dp.toPx())
        drawLine(Success,position(sep,0.0),position(extent,0.0),2.dp.toPx())
        drawLine(Warning,position(sep,0.0),position(sep,split.bolt),1.dp.toPx())
        drawCircle(Danger,4.dp.toPx(),position(working.external,working.bolt))
        drawCircle(Success,4.dp.toPx(),position(working.external,working.clamp))
    }
    Text("蓝：螺栓总轴向力 · 绿：剩余夹紧力 · 橙：分离点。滑块只预览曲线。")
    Slider(fraction,{ fraction = it })
    KeyValue("预览外载 / 螺栓力 / 夹紧力",
        "${number(working.external/unit.factor)} / ${number(working.bolt/unit.factor)} / ${number(working.clamp/unit.factor)} ${unit.label}")
}
