package com.chenyun.boltgroupdesigner.ui.result

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label
import com.chenyun.boltgroupdesigner.graphics.mesh.SceneMetric
import com.chenyun.boltgroupdesigner.graphics.mesh.sceneColor
import com.chenyun.boltgroupdesigner.ui.components.*
import kotlin.math.abs
import kotlin.math.floor

@Composable
internal fun ResultChart(r: SpatialResult,joint: JointResult?,d: DesignInput,selected: Int,onPick: (Int) -> Unit) {
    val metrics=listOf(SceneMetric.Axial,SceneMetric.Shear,SceneMetric.Equivalent,SceneMetric.Margin,SceneMetric.Utilization)
    var index by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val metric=metrics[index]
    val inForce=metric.unit=="N"
    val unit=if(inForce)d.forceUnit.label else metric.unit
    val values=remember(r,joint,d.connection,d.joint,d.forceUnit,metric) {
        metric.values(r,joint,d).map { it?.let { n -> if(inForce)n/d.forceUnit.factor else n } }
    }
    val active=values.filterNotNull()
    val low=active.minOrNull()?:0.0
    val high=active.maxOrNull()?:0.0
    val count=values.size
    val per=12
    val last=((count-1)/per).coerceAtLeast(0)
    val from=page.coerceIn(0,last)*per
    val data=values.drop(from).take(per)
    val shape=MaterialTheme.colorScheme
    val measurer=rememberTextMeasurer()
    val layer=rememberGraphicsLayer()
    val precision=LocalPrecision.current
    val pick by rememberUpdatedState(onPick)
    Panel {
        Choice("图表指标",metrics.map { it.label },index,{index=it; page=0})
        if(active.isEmpty())Text("当前工况没有可用的${metric.label}。")
        else {
            Canvas(Modifier.fillMaxWidth().height(164.dp).recordForExport(layer)
                .semantics { contentDescription = "螺栓${metric.label}柱状图" }.pointerInput(data,from) {
                    detectTapGestures { point ->
                        val left=30.dp.toPx()
                        val right=size.width-7.dp.toPx()
                        if(point.x in left..right && data.isNotEmpty()) {
                            val slot=floor(((point.x-left)/(right-left))*data.size).toInt().coerceIn(data.indices)
                            pick(from+slot+1)
                        }
                    }
                }) {
                val baselineLow=minOf(0.0,low)
                val baselineHigh=maxOf(0.0,high)
                val span=(baselineHigh-baselineLow).coerceAtLeast(1e-12)
                val left=30.dp.toPx()
                val right=size.width-7.dp.toPx()
                val bottom=size.height-23.dp.toPx()
                val top=15.dp.toPx()
                fun y(v: Double)=bottom-((v-baselineLow)/span*(bottom-top)).toFloat()
                val zero=y(0.0)
                drawRect(shape.surface)
                drawLine(shape.outline,Offset(left,zero),Offset(right,zero))
                label(measurer,unit,Offset(3f,2f),shape.onSurface)
                val width=(right-left).coerceAtLeast(1f)/data.size.coerceAtLeast(1)
                data.forEachIndexed { i,v ->
                    val x=left+width*(i+.5f)
                    val num=from+i+1
                    val color=if(num==selected) shape.primary else sceneColor(v,low,high,metric)
                    if(v!=null) {
                        val yv=y(v)
                        drawRect(color,Offset(x-width*.26f,minOf(yv,zero)),Size(width*.52f,abs(zero-yv).coerceAtLeast(2f)))
                    }
                    label(measurer,num.toString(),Offset(x-6.dp.toPx(),bottom+4.dp.toPx()),shape.onSurface)
                }
            }
            if(count>per)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton({page--},enabled=page>0){Text("上一组")}
                TextButton({page++},enabled=page<last){Text("下一组")}
            }
            Text("范围 ${format(low,precision)}–${format(high,precision)} $unit · 点击柱条定位螺栓。",
                style=MaterialTheme.typography.bodyMedium)
            PngExport(layer,"BoltGroupDesigner_V1.4.0-chart.png",d.name,
                "${d.layout.label} · ${r.bolts.size} 栓 · ${d.connection.label} · V1.4.0",
                "${metric.label} · $unit · 当前第 ${page+1} 组")
        }
    }
}
