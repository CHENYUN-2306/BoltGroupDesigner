package com.chenyun.boltgroupdesigner.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.BoltGroupCalculator
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.BoltLayoutCanvas
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
internal fun LayoutParameters(vm: DesignViewModel, geometry: Geometry, diameter: Double) {
    val d=vm.draft
    var custom by rememberSaveable { mutableStateOf(false) }
    var field by remember { mutableStateOf<Field?>(null) }
    val counts=listOf(Field.Rows,Field.Columns,Field.Count)
    fun label(key:Field) = when(key) {
        Field.Dx -> "列距"
        Field.Dy -> "排距"
        Field.Diameter -> "分度圆直径"
        Field.Edge -> "板边距"
        Field.Offset -> "交错偏移"
        Field.Angle -> "角度"
        else -> key.label
    }
    val fields=geometryFields(d.layout)
    Panel {
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Picker("布置类型",Layout.entries.map{it.label},d.layout.ordinal,Modifier.weight(1.5f)) {
                vm.update(d.copy(layout=Layout.entries[it]))
            }
            Picker("长度单位",listOf("mm","m"),if(d.lengthUnit==Units.Millimetre)0 else 1,Modifier.weight(1f)) {
                vm.changeUnit(if(it==0)Units.Millimetre else Units.Metre)
            }
        }
        BoltLayoutCanvas(geometry.points,geometry.edge,Modifier.height(120.dp),lengthUnit=d.lengthUnit)
        fields.chunked(2).forEach { group ->
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                group.forEach { key ->
                    val unit=when {key in counts->"";key==Field.Angle->"°";else->d.lengthUnit.label}
                    val presets=when {
                        key in counts -> listOf("1","2","3","4","5","6","8","10","12","16","20")
                        key==Field.Angle -> listOf("0","15","30","45","60","90","180","270")
                        else -> listOf(10,15,20,25,30,40,50,60,80,100,120,150,200).map {
                            java.math.BigDecimal.valueOf(it/d.lengthUnit.factor).stripTrailingZeros().toPlainString()
                        }
                    }
                    val current=d[key]
                    val values=if(current.isNotBlank() && current !in presets)presets+current else presets
                    Picker(label(key)+(if(unit.isEmpty())"" else " · $unit"),values+"自定义…",values.indexOf(current),Modifier.weight(1f)) { i->
                        if(i==values.size) field=key else vm.update(d.with(key,values[i]))
                    }
                }
                if(group.size==1)Spacer(Modifier.weight(1f))
            }
        }
        if(d.layout==Layout.Custom)
            CompactChoice("自定义坐标","${d.custom.size} 个螺栓 · 编辑") { custom=true }
        val warnings=geometry.errors.values.distinct()+geometryWarnings(geometry,diameter)
        if(warnings.isNotEmpty()) Text(warnings.first(),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.error)
    }
    field?.let { key -> ParameterDialog(label(key),{field=null}) { DesignField(vm,key,geometry.errors) } }
    if(custom) ParameterDialog("螺栓坐标（${d.lengthUnit.label}）",{custom=false}) {
        d.custom.forEachIndexed { i,point ->
            Text("螺栓 ${i+1}",style=MaterialTheme.typography.titleMedium)
            fun edit(value:CoordinateInput) {
                val current=vm.draft
                if(i in current.custom.indices)vm.update(current.copy(custom=current.custom.toMutableList().apply{set(i,value)}))
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                CompactNumber("X",point.x,{edit(point.copy(x=it))},Modifier.weight(1f),error=geometry.errors["x$i"],signed=true)
                CompactNumber("Y",point.y,{edit(point.copy(y=it))},Modifier.weight(1f),error=geometry.errors["y$i"],signed=true)
            }
            TextButton({vm.update(d.copy(custom=d.custom.filterIndexed { j,_->j!=i }))},Modifier.heightIn(min=48.dp)) {Text("删除螺栓 ${i+1}")}
        }
        OutlinedButton({vm.update(d.copy(custom=d.custom+CoordinateInput()))},enabled=d.custom.size<BoltGroupCalculator.MAX_BOLTS,
            modifier=Modifier.heightIn(min=48.dp)){Text("添加螺栓")}
    }
}
