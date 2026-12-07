package com.chenyun.boltgroupdesigner.ui.design

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.domain.calculation.BoltGroupCalculator
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.graphics.*
import com.chenyun.boltgroupdesigner.ui.components.*

private val titles = listOf("连接形式", "几何布置", "螺栓参数", "载荷输入", "计算确认")

@Composable
fun DesignScreen(vm: DesignViewModel, onResult: () -> Unit) {
    val d = vm.draft
    val step = vm.step
    val geometry = remember(d.layout, d.fields, d.custom) { geometry(d) }
    val spec = MetricBolts.sizes[d.bolt]
    val (shearArea, allowable, shearErrors) = vm.shearInputs()
    val load = loads(d)
    val stepValid = when (step) {
        0 -> d.connection == Connection.Bearing && d.name.isNotBlank()
        1 -> geometry.errors.isEmpty()
        2 -> shearErrors.isEmpty()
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
                            if (it == Connection.Bearing) it.label else "${it.label}（后续版本）"
                        }, d.connection.ordinal, { vm.update(d.copy(connection = Connection.entries[it])) })
                        Text(if (d.connection == Connection.Bearing)
                            "本版计算平面内弹性剪力分配与单剪切面名义剪应力。"
                        else "该连接类型留待后续版本实现。", style = MaterialTheme.typography.bodyLarge)
                    }
                    1 -> {
                        Panel {
                            Choice("布置类型", Layout.entries.map { it.label }, d.layout.ordinal,
                                { vm.update(d.copy(layout = Layout.entries[it])) })
                            BoltLayoutCanvas(geometry.points, geometry.edge, Modifier.height(172.dp))
                            geometryWarnings(geometry, spec.diameter.toDouble()).forEach {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("板轮廓为坐标包络加边距的示意，轴线交点 C 为形心。",
                                style = MaterialTheme.typography.bodyMedium)
                        }
                        Panel {
                            geometryFields(d.layout).forEach { field ->
                                val label = when (field) {
                                    Field.Angle -> if (d.layout == Layout.Single) "排列方向（°，由 +X 逆时针）" else "初始角度（°，由 +X 逆时针）"
                                    Field.Count, Field.Rows, Field.Columns -> field.label
                                    Field.Dx -> if (d.layout == Layout.Single) "螺栓间距（mm）" else "${field.label}（mm）"
                                    else -> "${field.label}（mm）"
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
                                        Input("X（mm）", point.x, { edit(point.copy(x = it)) }, geometry.errors["x$i"],
                                            Modifier.weight(1f), signed = true)
                                        Input("Y（mm）", point.y, { edit(point.copy(y = it)) }, geometry.errors["y$i"],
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
                            { vm.update(d.copy(threaded = it == 1)) })
                        if (!d.threaded) Choice("光杆面积取值", listOf("公称杆部面积", "自定义"), if (d.customArea) 1 else 0,
                            { vm.update(d.copy(customArea = it == 1)) })
                        if (d.threaded || d.customArea) {
                            DesignField(vm, Field.Area, shearErrors)
                            Input(Field.Source.label, d[Field.Source], { vm.update(d.with(Field.Source, it)) },
                                shearErrors[Field.Source.name], numeric = false)
                        }
                        DesignField(vm, Field.Allowable, shearErrors)
                    }
                    3 -> {
                        Panel {
                            ForceVectorCanvas()
                            Text("正力沿正轴，正力矩按右手定则。V1.0.0 支持 Fx、Fy、Mz。", style = MaterialTheme.typography.bodyMedium)
                        }
                        Panel {
                            Choice("力单位", listOf("N", "kN"), if (d.forceUnit == Units.Newton) 0 else 1,
                                { vm.changeUnit(if (it == 0) Units.Newton else Units.Kilonewton) })
                            forceFields.forEach { DesignField(vm, it, load.errors, "${it.label}（${d.forceUnit.label}）") }
                            Choice("力矩单位", listOf("N·mm", "N·m"), if (d.momentUnit == Units.NewtonMillimetre) 0 else 1,
                                { vm.changeUnit(if (it == 0) Units.NewtonMillimetre else Units.NewtonMetre) })
                            momentFields.forEach { DesignField(vm, it, load.errors, "${it.label}（${d.momentUnit.label}）") }
                            Choice("力矩基准", listOf("螺栓组形心", "载荷参考点"), if (d.useReference) 1 else 0,
                                { vm.update(d.copy(useReference = it == 1)) })
                            if (d.useReference) {
                                Text("参考点坐标与螺栓坐标使用同一原点。输入相对参考点的 Mz，计算时自动换算至形心。",
                                    style = MaterialTheme.typography.bodyMedium)
                                DesignField(vm, Field.RefX, load.errors)
                                DesignField(vm, Field.RefY, load.errors)
                            }
                        }
                    }
                    else -> {
                        Panel {
                            KeyValue("项目", d.name)
                            KeyValue("连接形式", d.connection.label)
                            KeyValue("几何布置", "${d.layout.label} · ${geometry.points.size} 栓")
                            geometryFields(d.layout).forEach { field ->
                                val unit = when (field) {
                                    Field.Rows, Field.Columns, Field.Count -> ""
                                    Field.Angle -> " °"
                                    else -> " mm"
                                }
                                KeyValue(field.label, d[field] + unit)
                            }
                            if (d.layout == Layout.Custom) d.custom.forEachIndexed { i, p ->
                                KeyValue("螺栓 ${i + 1}（mm）", "(${p.x}, ${p.y})")
                            }
                            KeyValue("螺栓", "${spec.label} · ${MetricBolts.grades[d.grade]}")
                            KeyValue("剪切面", if (d.threaded) "螺纹截面" else "光杆截面")
                            KeyValue("有效剪切面积", shearArea?.let { "${format(it)} mm²" } ?: "待填写")
                            if (d.threaded || d.customArea) KeyValue("面积依据", d[Field.Source])
                            KeyValue("许用剪应力", allowable?.let { "${format(it)} MPa" } ?: "未提供")
                            forceFields.forEach { KeyValue(it.name, "${d[it]} ${d.forceUnit.label}") }
                            momentFields.forEach { KeyValue(it.name, "${d[it]} ${d.momentUnit.label}") }
                            KeyValue("力矩基准", if (d.useReference) "(${d[Field.RefX]}, ${d[Field.RefY]}) mm" else "螺栓组形心")
                        }
                        Panel { Text(BoltGroupCalculator.MODEL, style = MaterialTheme.typography.bodyLarge) }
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
private fun DesignField(vm: DesignViewModel, field: Field, errors: Map<String, String>, label: String = field.label) {
    val signed = field in forceFields || field in momentFields ||
        field == Field.Angle || field == Field.RefX || field == Field.RefY
    Input(label, vm.draft[field], { vm.update(vm.draft.with(field, it)) }, errors[field.name], signed = signed)
}
