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

private val titles = listOf("连接形式", "几何布置", "螺栓参数", "空间载荷", "计算确认")

@Composable
fun DesignScreen(vm: DesignViewModel, onResult: () -> Unit) {
    val d = vm.draft
    val step = vm.step
    val geometry = remember(d.layout, d.fields, d.custom, d.lengthUnit) { geometry(d) }
    val spec = MetricBolts.sizes[d.bolt]
    val (sections, allowable, sectionErrors) = vm.sectionInputs()
    val load = spatialLoads(d)
    val stepValid = when (step) {
        0 -> d.connection != Connection.Friction && d.name.isNotBlank()
        1 -> geometry.errors.isEmpty()
        2 -> sectionErrors.isEmpty()
        3 -> load.errors.isEmpty()
        else -> true
    }
    BackHandler(step > 0) { vm.step-- }

    Column(Modifier.fillMaxSize()) {
        key(step) {
            Page(Modifier.weight(1f)) {
                Heading(titles[step], "步骤 ${step + 1}/5")
                LinearProgressIndicator(progress = { (step + 1) / 5f }, modifier = Modifier.fillMaxWidth())
                vm.failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                when (step) {
                    0 -> Panel {
                        Input("项目名称", d.name, { vm.update(d.copy(name = it)) },
                            if (d.name.isBlank()) "请输入项目名称" else null, numeric = false)
                        Choice("连接类型", Connection.entries.map {
                            if (it != Connection.Friction) it.label else "${it.label}（后续版本）"
                        }, d.connection.ordinal, { vm.update(d.copy(connection = Connection.entries[it])) })
                        Text(if (d.connection != Connection.Friction)
                            "本版计算六分量载荷下的弹性剪力分配与双向线性轴向支承需求。"
                        else "该连接类型留待后续版本实现。", style = MaterialTheme.typography.bodyLarge)
                    }
                    1 -> {
                        Panel {
                            Choice("布置类型", Layout.entries.map { it.label }, d.layout.ordinal,
                                { vm.update(d.copy(layout = Layout.entries[it])) })
                            BoltLayoutCanvas(geometry.points, geometry.edge, Modifier.height(172.dp), lengthUnit = d.lengthUnit)
                            geometryWarnings(geometry, spec.diameter.toDouble()).forEach {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("板轮廓为坐标包络加边距的示意，轴线交点 C 为形心。",
                                style = MaterialTheme.typography.bodyMedium)
                        }
                        Panel {
                            LengthUnitChoice(vm)
                            geometryFields(d.layout).forEach { field ->
                                val label = when (field) {
                                    Field.Angle -> if (d.layout == Layout.Single) "排列方向（°，由 +X 逆时针）" else "初始角度（°，由 +X 逆时针）"
                                    Field.Count, Field.Rows, Field.Columns -> field.label
                                    Field.Dx -> if (d.layout == Layout.Single) "螺栓间距（${d.lengthUnit.label}）" else "${field.label}（${d.lengthUnit.label}）"
                                    else -> "${field.label}（${d.lengthUnit.label}）"
                                }
                                DesignField(vm, field, geometry.errors, label)
                            }
                            geometry.errors["geometry"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            if (d.layout == Layout.Custom) {
                                d.custom.forEachIndexed { i, point ->
                                    Text("螺栓 ${i + 1}", style = MaterialTheme.typography.titleMedium)
                                    fun edit(value: CoordinateInput) {
                                        vm.update(d.copy(custom = d.custom.toMutableList().apply { set(i, value) }))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Input("X（${d.lengthUnit.label}）", point.x, { edit(point.copy(x = it)) }, geometry.errors["x$i"],
                                            Modifier.weight(1f), signed = true)
                                        Input("Y（${d.lengthUnit.label}）", point.y, { edit(point.copy(y = it)) }, geometry.errors["y$i"],
                                            Modifier.weight(1f), signed = true)
                                    }
                                    TextButton(onClick = { vm.update(d.copy(custom = d.custom.filterIndexed { j, _ -> i != j })) },
                                        modifier = Modifier.heightIn(min = 48.dp)) { Text("删除螺栓 ${i + 1}") }
                                }
                                OutlinedButton(onClick = { vm.update(d.copy(custom = d.custom + CoordinateInput())) },
                                    enabled = d.custom.size < BoltGroupCalculator.MAX_BOLTS,
                                    modifier = Modifier.heightIn(min = 48.dp)) { Text("添加螺栓") }
                            }
                        }
                    }
                    2 -> Panel {
                        Choice("螺栓规格", MetricBolts.sizes.map { it.label }, d.bolt, { vm.update(d.copy(bolt = it)) })
                        Choice("性能等级", MetricBolts.grades, d.grade, { vm.update(d.copy(grade = it)) })
                        KeyValue("公称直径 d", "${spec.diameter} mm")
                        KeyValue("粗牙螺距 P", "${format(spec.pitch)} mm")
                        KeyValue("公称杆部面积 A", "${format(spec.shankArea)} mm²")
                        KeyValue("近似螺纹拉伸应力面积 As", "${format(spec.tensileArea)} mm²")
                        Text("As 用于表示近似螺纹拉伸应力面积。螺纹截面须填写有来源的有效剪切面积。性能等级仅作记录。",
                            style = MaterialTheme.typography.bodyMedium)
                        Choice("剪切面位置", listOf("光杆截面", "螺纹截面"), if (d.threaded) 1 else 0,
                            { vm.update(d.copy(threaded = it == 1, confirmSameSection = false)) })
                        if (!d.threaded) Choice("光杆面积取值", listOf("公称杆部面积", "自定义"), if (d.customArea) 1 else 0,
                            { vm.update(d.copy(customArea = it == 1, confirmSameSection = false)) })
                        if (d.threaded || d.customArea) {
                            DesignField(vm, Field.Area, sectionErrors)
                            Input(Field.Source.label, d[Field.Source], { vm.update(d.with(Field.Source, it)) },
                                sectionErrors[Field.Source.name], numeric = false)
                        }
                        Choice("拉伸面积取值", TensionAreaMode.entries.map { it.label }, d.tensionAreaMode.ordinal,
                            { vm.update(d.copy(tensionAreaMode = TensionAreaMode.entries[it], confirmSameSection = false)) })
                        if (d.tensionAreaMode == TensionAreaMode.Custom) {
                            DesignField(vm, Field.TensionArea, sectionErrors)
                            Input(Field.TensionSource.label, d[Field.TensionSource], { vm.update(d.with(Field.TensionSource, it)) },
                                sectionErrors[Field.TensionSource.name], numeric = false)
                        }
                        if (d.threaded || d.customArea || d.tensionAreaMode == TensionAreaMode.Custom) {
                            Choice("剪切与拉伸截面", listOf("不同或未确认", "已确认同一截面"),
                                if (d.confirmSameSection) 1 else 0, { vm.update(d.copy(confirmSameSection = it == 1)) })
                        }
                        DesignField(vm, Field.AllowableTension, sectionErrors)
                        DesignField(vm, Field.Allowable, sectionErrors)
                        DesignField(vm, Field.AllowableEquivalent, sectionErrors)
                    }
                    3 -> SpatialLoadEditor(vm, geometry, load)
                    else -> {
                        Panel {
                            KeyValue("项目", d.name)
                            KeyValue("连接形式", d.connection.label)
                            KeyValue("几何布置", "${d.layout.label} · ${geometry.points.size} 栓")
                            geometryFields(d.layout).forEach { field ->
                                val unit = when (field) {
                                    Field.Rows, Field.Columns, Field.Count -> ""
                                    Field.Angle -> " °"
                                    else -> " ${d.lengthUnit.label}"
                                }
                                KeyValue(field.label, d[field] + unit)
                            }
                            if (d.layout == Layout.Custom) d.custom.forEachIndexed { i, p ->
                                KeyValue("螺栓 ${i + 1}（${d.lengthUnit.label}）", "(${p.x}, ${p.y})")
                            }
                            KeyValue("螺栓", "${spec.label} · ${MetricBolts.grades[d.grade]}")
                            KeyValue("剪切面", if (d.threaded) "螺纹截面" else "光杆截面")
                            KeyValue("有效剪切面积", sections?.let { "${format(it.shearArea)} mm²" } ?: "待填写")
                            KeyValue("剪切面积依据", sections?.shearSource ?: "待填写")
                            KeyValue("有效拉伸面积", sections?.let { "${format(it.tensionArea)} mm²" } ?: "待填写")
                            KeyValue("拉伸面积依据", sections?.tensionSource ?: "待填写")
                            listOf("许用拉应力" to allowable.tension, "许用剪应力" to allowable.shear,
                                "许用等效应力" to allowable.equivalent).forEach { (label, value) ->
                                KeyValue(label, value?.let { "${format(it)} MPa" } ?: "未提供")
                            }
                        }
                        transformed(geometry, load)?.let { converted -> Panel { LoadTrace(converted, d) } }
                        Panel { Text(SpatialBoltGroupCalculator.MODEL, style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step > 0) OutlinedButton(onClick = { vm.step-- },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("上一步") }
                Button(onClick = {
                    if (step < 4) vm.step++ else if (vm.calculate()) onResult()
                }, enabled = stepValid, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(if (step < 4) "下一步" else "开始计算")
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
        modifier = Modifier.testTag("field-${field.name}").onFocusChanged { if (it.isFocused) focused?.invoke() }, signed = signed)
}
