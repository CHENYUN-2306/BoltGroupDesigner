package com.chenyun.boltgroupdesigner.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.chenyun.boltgroupdesigner.graphics.mesh.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.chenyun.boltgroupdesigner.domain.calculation.BoltGroupGeometry
import com.chenyun.boltgroupdesigner.domain.calculation.LoadTransformation
import com.chenyun.boltgroupdesigner.domain.calculation.SpatialLoadTransformer
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
internal fun SpatialLoadEditor(vm: DesignViewModel, geometry: Geometry, input: SpatialLoadInput) {
    val d=vm.draft
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var active by rememberSaveable { mutableStateOf<Field?>(Field.Fx) }
    val all=forceFields+momentFields
    val dims=vm.boltDimensions()
    val assembly=remember(d.joint,dims,d.lengthUnit,d.forceUnit,d.momentUnit) {
        dims?.let { JointInputReader(d).assembly(it) }
    }
    var mesh by remember(geometry.points,geometry.edge,assembly) { mutableStateOf<AssemblyMesh?>(null) }
    LaunchedEffect(geometry.points,geometry.edge,assembly) {
        if(assembly!=null && geometry.points.isNotEmpty()) {
            val completed=withContext(Dispatchers.Default) {
                runCatching { MeshBuilder.build(geometry.points,BoltGroupGeometry.from(geometry.points).centroid,geometry.edge,assembly) }.getOrNull()
            }
            mesh=completed
        }
    }
    var yaw by rememberSaveable { mutableDoubleStateOf(ViewPreset.Iso.yaw) }
    var pitch by rememberSaveable { mutableDoubleStateOf(ViewPreset.Iso.pitch) }
    val transformed=remember(geometry,input){transformed(geometry,input)}
    val selected=all.indexOf(active)
    val keyboard=WindowInsets.ime.getBottom(LocalDensity.current)>0
    Surface(Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surface) {
      Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        CompactTabs(listOf("作用力","力矩","作用点","等效"),tab) { index ->
            tab=index
            active=when(index){0->Field.Fx;1->Field.Mx;else->null}
        }
        if(tab<2) {
            val current=mesh
            if(current!=null) {
                val style=SceneStyle(DrawMode.Loads,Finish.Carbon,0.0,emptySet(),false,true,true,true,
                    if(selected<0) 0 else 1 shl selected,false,1.25,d.forceUnit.factor,d.forceUnit.label,
                    d.momentUnit.factor,d.momentUnit.label,!d.useReference,
                    highlightedComponent=selected,negativeGuide=active?.let { d[it].trim().startsWith("-") }==true)
                SceneCanvas(current,Camera(yaw,pitch),style,emptyList(),emptySet(),transformed,0,
                    Modifier.fillMaxWidth().height(if(keyboard) 82.dp else 108.dp).testTag("load-assembly"),
                    onSelect={_,_->},onTransform={ pan,_,multi ->
                        if(!multi){yaw+=pan.x*.011;pitch=(pitch+pan.y*.011).coerceIn(-1.55,1.55)}
                    })
            } else if(geometry.points.isEmpty()||assembly==null) Text("请先设置有效布置和螺栓规格。")
            else LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
            val component=active
            val guide = when {
                component==null -> "选择分量"
                d[component].toDoubleOrNull()==null || d[component].toDoubleOrNull()==0.0 -> "${component.name} 方向示意"
                else -> "${component.name} 正负方向"
            }
            val unit=if(tab==0)d.forceUnit else d.momentUnit
            Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1.4f)) {
                    Text(guide,style=MaterialTheme.typography.labelMedium)
                    Text(if(tab==1) "右手定则" else "+Z 为拉向",style=MaterialTheme.typography.labelMedium)
                }
                if(tab==0) Picker("力单位",listOf("N","kN"),if(unit==Units.Newton)0 else 1,Modifier.weight(1f)) {
                    vm.changeUnit(if(it==0)Units.Newton else Units.Kilonewton)
                } else Picker("力矩单位",listOf("N·mm","N·m"),if(unit==Units.NewtonMillimetre)0 else 1,Modifier.weight(1f)) {
                    vm.changeUnit(if(it==0)Units.NewtonMillimetre else Units.NewtonMetre)
                }
            }
            val fields=if(tab==0)forceFields else momentFields
            fields.forEach { f ->
                CompactNumber("${f.name} · ${unit.label}",d[f],{vm.update(vm.draft.with(f,it))},
                    tag="field-${f.name}",error=input.errors[f.name],signed=true,active=active==f,onFocus={active=f})
            }
        } else if(tab==2) {
            Picker("输入模式",listOf("已等效至形心","指定空间作用点"),if(d.useReference)1 else 0) {
                vm.update(d.copy(useReference=it==1))
            }
            if(d.useReference) {
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Picker("坐标原点",ReferenceFrame.entries.map{it.label},d.referenceFrame.ordinal,Modifier.weight(1f)) {
                        vm.update(d.copy(referenceFrame=ReferenceFrame.entries[it]))
                    }
                    Picker("长度单位",listOf("mm","m"),if(d.lengthUnit==Units.Millimetre)0 else 1,Modifier.weight(1f)) {
                        vm.changeUnit(if(it==0)Units.Millimetre else Units.Metre)
                    }
                }
                referenceFields.forEachIndexed { i,f ->
                    CompactNumber("${listOf("X","Y","Z")[i]} · ${d.lengthUnit.label}",d[f],{vm.update(vm.draft.with(f,it))},
                        error=input.errors[f.name],signed=true)
                }
            } else Text("力矩参考点为螺栓组形心。")
        } else {
            var explain by remember { mutableStateOf(false) }
            if(transformed!=null) {
                KeyValue("合力分量",vectorText(transformed.input.force,d.forceUnit))
                KeyValue("形心力矩",vectorText(transformed.centroidMoment,d.momentUnit))
                CompactChoice("载荷换算","查看分量与公式") { explain=true }
                if(explain) ParameterDialog("空间载荷转换",{explain=false}) { LoadTrace(transformed,d) }
            } else Text("请检查几何与载荷输入。")
        }
        val otherErrors=input.errors.keys.filter { key -> when(tab) {
            0 -> forceFields.none { it.name==key }
            1 -> momentFields.none { it.name==key }
            2 -> referenceFields.none { it.name==key }
            else -> true
        } }
        if(otherErrors.isNotEmpty())Text("其他参数待修正：${otherErrors.joinToString("、")}",color=MaterialTheme.colorScheme.error,
            style=MaterialTheme.typography.labelMedium)
      }
    }
}

internal fun transformed(geometry: Geometry, input: SpatialLoadInput): LoadTransformation? =
    input.load?.takeIf { geometry.points.isNotEmpty() }?.let {
        runCatching { SpatialLoadTransformer.transform(it, BoltGroupGeometry.from(geometry.points).centroid) }.getOrNull()
    }

@Composable
internal fun LengthUnitChoice(vm: DesignViewModel) {
    Choice("长度单位", listOf("mm", "m"), if (vm.draft.lengthUnit == Units.Millimetre) 0 else 1,
        { vm.changeUnit(if (it == 0) Units.Millimetre else Units.Metre) })
}

@Composable
internal fun vectorText(v: Vector3, unit: Units) =
    "(${number(v.x / unit.factor)}, ${number(v.y / unit.factor)}, ${number(v.z / unit.factor)}) ${unit.label}"

@Composable
internal fun LoadTrace(load: LoadTransformation, draft: DesignInput) {
    Text("空间载荷转换", style = MaterialTheme.typography.titleMedium)
    KeyValue("力 Fx / Fy / Fz", vectorText(load.input.force, draft.forceUnit))
    KeyValue("相对形心 ex / ey / ez", vectorText(load.offset, draft.lengthUnit))
    KeyValue("原始力矩 Mx / My / Mz", vectorText(load.input.moment, draft.momentUnit))
    KeyValue("偏心附加力矩", vectorText(load.extraMoment, draft.momentUnit))
    KeyValue("形心等效力矩", vectorText(load.centroidMoment, draft.momentUnit))
    FormulaBlock(equation("M꜀ = M + e × F"),equation("ΔMₓ = eᵧ Fz − ez Fᵧ"),
        equation("ΔMᵧ = ez Fₓ − eₓ Fz"),equation("ΔMz = eₓ Fᵧ − eᵧ Fₓ"))
    Text("附加力矩按输入作用点相对形心的偏移计算。", style = MaterialTheme.typography.bodyMedium)
}
