package com.chenyun.boltgroupdesigner.ui.design

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.domain.calculation.BoltGroupCalculator
import com.chenyun.boltgroupdesigner.domain.calculation.SpatialBoltGroupCalculator
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.*
import com.chenyun.boltgroupdesigner.ui.components.*

private val titles = listOf("连接形式", "螺栓组布置", "螺栓及材料", "连接板及装配", "预紧力及刚度", "空间载荷", "计算确认")

@Composable
fun DesignScreen(vm: DesignViewModel, openScene: () -> Unit, onResult: () -> Unit) {
    val d = vm.draft
    val step = vm.step
    val geometry = remember(d.layout, d.fields, d.custom, d.lengthUnit) { geometry(d) }
    val spec = MetricBolts.sizes[d.bolt]
    val dimensions = vm.boltDimensions()
    var confirmation by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val (sections, allowable, sectionErrors) = vm.sectionInputs()
    val load = spatialLoads(d)
    val stepValid = when (step) {
        0 -> d.name.isNotBlank()
        1 -> geometry.errors.isEmpty()
        2 -> sectionErrors.isEmpty()
        5 -> load.errors.isEmpty()
        else -> true
    }
    BackHandler(step > 0 || vm.busy) { if (vm.busy) vm.cancelCalculation() else vm.step-- }

    Column(Modifier.fillMaxSize()) {
        key(step) {
            Page(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if(step==5) Text("6 / 7  空间载荷",style=MaterialTheme.typography.titleMedium)
                        else Heading(titles[step],"第 ${step+1} / 7 步")
                    }
                    TextButton(openScene,Modifier.heightIn(min=48.dp)) { Text("三维") }
                    TextButton({ vm.storeDraft(); saved=true },Modifier.heightIn(min=48.dp)) {
                        Text(if(saved)"已保存" else "保存")
                    }
                }
                LinearProgressIndicator(progress = { (step + 1) / 7f }, modifier = Modifier.fillMaxWidth())
                LaunchedEffect(d, step) { saved = false }
                vm.failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                when (step) {
                    0 -> Panel {
                        Input("项目名称", d.name, { vm.update(d.copy(name = it)) },
                            if (d.name.isBlank()) "请输入项目名称" else null, numeric = false)
                        Choice("传力方式", Connection.entries.map { it.label }, d.connection.ordinal,
                            { vm.update(d.copy(connection = Connection.entries[it])) })
                        Choice("螺纹连接", FastenerEnd.entries.map { it.label }, d.joint.end.ordinal,
                            { vm.update(d.copy(joint = d.joint.copy(end = FastenerEnd.entries[it]))) })
                        Text(if (d.connection == Connection.Friction)
                            "滑移前由有效摩擦面传力。超过滑移容量后停止摩擦型强度结论。"
                        else "保留六分量载荷需求分配。预紧接触可用于满足条件的单螺栓同轴连接。")
                    }
                    1 -> LayoutParameters(vm,geometry,dimensions?.diameter ?: spec.diameter.toDouble())
                    2 -> BoltParameters(vm,allowable,sectionErrors)
                    3 -> AssemblyEditor(vm)
                    4 -> PreloadEditor(vm)
                    5 -> SpatialLoadEditor(vm, geometry, load)
                    else -> Panel {
                        KeyValue("项目",d.name)
                        KeyValue("连接／螺栓","${d.connection.label} · M${number(dimensions?.diameter ?: spec.diameter.toDouble())} × ${geometry.points.size}")
                        KeyValue("剪切面",if (d.threaded) "螺纹截面" else "光杆截面")
                        Text("拉 / 剪 / 等效许用应力（MPa）",style=MaterialTheme.typography.labelMedium)
                        Text(listOf(allowable.tension,allowable.shear,allowable.equivalent).joinToString(" / ") {
                            it?.let { value -> format(value) } ?: "—"
                        })
                        CompactChoice("布置与截面","查看尺寸及来源") { confirmation="布置与截面" }
                        CompactChoice("空间载荷","查看等效换算") { confirmation="空间载荷" }
                        CompactChoice("模型限制","查看适用条件") { confirmation="模型限制" }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step > 0) OutlinedButton(onClick = { if (vm.busy) vm.cancelCalculation() else vm.step-- },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(if (vm.busy) "取消计算" else "上一步") }
                Button(onClick = {
                    if (step < 6) vm.step++ else vm.calculate(onComplete = onResult)
                }, enabled = stepValid && (!vm.busy || vm.settings.live), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(if (vm.busy && step == 6) "计算中…" else if (step < 6) "下一步" else "开始计算")
                }
            }
        }
    }
    if(confirmation.isNotEmpty()) ParameterDialog(confirmation,{confirmation=""}) {
        when(confirmation) {
            "空间载荷" -> transformed(geometry,load)?.let { LoadTrace(it,d) }
                ?: Text("请检查载荷及几何输入。")
            "模型限制" -> Text(SpatialBoltGroupCalculator.MODEL)
            else -> {
                KeyValue("连接板","${d.joint.layers.size} 层")
                KeyValue("螺纹连接",d.joint.end.label)
                geometryFields(d.layout).forEach { field -> KeyValue(field.label,d[field]) }
                if(d.layout==Layout.Custom)d.custom.forEachIndexed { i,p -> KeyValue("螺栓 ${i+1}（${d.lengthUnit.label}）","(${p.x}, ${p.y})") }
                sections?.let {
                    KeyValue("剪切面积","${number(it.shearArea)} mm² · ${it.shearSource}")
                    KeyValue("拉伸面积","${number(it.tensionArea)} mm² · ${it.tensionSource}")
                }
            }
        }
    }

}

@Composable
internal fun DesignField(vm: DesignViewModel, field: Field, errors: Map<String, String>,
                         label: String = field.label, focused: (() -> Unit)? = null) {
    val signed = field in forceFields || field in momentFields || field in referenceFields || field == Field.Angle
    Input(label, vm.draft[field], { vm.update(vm.draft.with(field, it)) }, errors[field.name],
        modifier = Modifier.testTag("field-${field.name}").onFocusChanged { if (it.isFocused) focused?.invoke() }, signed = signed,
        resetValue = DesignInput().withUnit(vm.draft.forceUnit).withUnit(vm.draft.momentUnit).withUnit(vm.draft.lengthUnit)[field])
}
