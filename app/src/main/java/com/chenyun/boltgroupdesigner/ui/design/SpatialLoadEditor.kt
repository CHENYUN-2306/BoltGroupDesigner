package com.chenyun.boltgroupdesigner.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.BoltGroupGeometry
import com.chenyun.boltgroupdesigner.domain.calculation.LoadTransformation
import com.chenyun.boltgroupdesigner.domain.calculation.SpatialLoadTransformer
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.ForceVectorCanvas
import com.chenyun.boltgroupdesigner.ui.components.*

@Composable
internal fun SpatialLoadEditor(vm: DesignViewModel, geometry: Geometry, input: SpatialLoadInput) {
    val d = vm.draft
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var active by remember { mutableStateOf<Field?>(null) }
    Panel {
        ForceVectorCanvas(active, active?.let { d[it].toDoubleOrNull() } ?: 0.0)
        Text("右手坐标系 · XY 为螺栓组平面，+Z 为拉向。力矩正向按右手定则。",
            style = MaterialTheme.typography.bodyMedium)
    }
    Panel {
        TabRow(tab) {
            listOf("作用力", "力矩", "作用点", "等效").forEachIndexed { i, title ->
                Tab(tab == i, onClick = { tab = i; active = null },
                    modifier = Modifier.heightIn(min = 48.dp), text = { Text(title) })
            }
        }
        when (tab) {
            0 -> {
                Choice("力单位", listOf("N", "kN"), if (d.forceUnit == Units.Newton) 0 else 1,
                    { vm.changeUnit(if (it == 0) Units.Newton else Units.Kilonewton) })
                forceFields.forEach { field ->
                    DesignField(vm, field, input.errors, "${field.label}（${d.forceUnit.label}）", { active = field })
                }
            }
            1 -> {
                Choice("力矩单位", listOf("N·mm", "N·m"), if (d.momentUnit == Units.NewtonMillimetre) 0 else 1,
                    { vm.changeUnit(if (it == 0) Units.NewtonMillimetre else Units.NewtonMetre) })
                momentFields.forEach { field ->
                    DesignField(vm, field, input.errors, "${field.label}（${d.momentUnit.label}）", { active = field })
                }
            }
            2 -> {
                Choice("输入模式", listOf("A · 已等效至形心", "B · 指定空间作用点"), if (d.useReference) 1 else 0,
                    { vm.update(d.copy(useReference = it == 1)) })
                if (d.useReference) {
                    Choice("坐标原点", ReferenceFrame.entries.map { it.label }, d.referenceFrame.ordinal,
                        { vm.update(d.copy(referenceFrame = ReferenceFrame.entries[it])) })
                    LengthUnitChoice(vm)
                    Text(if (d.referenceFrame == ReferenceFrame.Global)
                        "全局 X、Y 与几何布置共用原点，螺栓平面取 Z = 0。" else "输入相对形心的 ex、ey、ez。")
                    referenceFields.forEachIndexed { i, field ->
                        val symbol = if (d.referenceFrame == ReferenceFrame.Centroid) listOf("ex", "ey", "ez")[i] else field.label
                        DesignField(vm, field, input.errors, "$symbol（${d.lengthUnit.label}）")
                    }
                } else Text("输入的 Mx、My、Mz 已作用于形心，偏心附加力矩为零。")
            }
            else -> {
                val transformed = transformed(geometry, input)
                if (transformed != null) LoadTrace(transformed, d)
                else Text("请先修正几何与载荷输入。")
            }
        }
        if (input.errors.isNotEmpty()) {
            val invalid = Field.entries.filter { it.name in input.errors }.joinToString("、") { it.label }
            Text("需修正 $invalid", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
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
