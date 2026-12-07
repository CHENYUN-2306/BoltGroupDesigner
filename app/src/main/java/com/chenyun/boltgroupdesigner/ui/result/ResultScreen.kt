package com.chenyun.boltgroupdesigner.ui.result

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.geometry
import com.chenyun.boltgroupdesigner.graphics.BoltLayoutCanvas
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel

@Composable
fun ResultScreen(vm: DesignViewModel, edit: () -> Unit) {
    val r = vm.result
    val d = vm.draft
    if (r == null) {
        Page {
            Heading("结果", d.name)
            Panel {
                Text("当前参数尚无计算结果。", style = MaterialTheme.typography.bodyLarge)
                Button(edit, Modifier.heightIn(min = 48.dp)) { Text("返回设计") }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Heading(d.name) }
        val tabs = listOf("计算概览", "受力图形", "螺栓明细")
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEachIndexed { i, label ->
                val selected = vm.resultTab == i
                Surface(modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .selectable(selected = selected, role = Role.Tab, onClick = { vm.resultTab = i }),
                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(5.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        val critical = r.critical
        when (vm.resultTab) {
            0 -> Page(Modifier.weight(1f)) {
                Panel {
                    Text(r.status.label, style = MaterialTheme.typography.titleMedium,
                        color = if (r.status == CheckStatus.ExceedsLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    Text("${format(critical.stress)} MPa", style = MaterialTheme.typography.headlineMedium)
                    Text("最大名义剪应力", style = MaterialTheme.typography.bodyMedium)
                    KeyValue("螺栓数量", r.bolts.size.toString())
                    KeyValue("最大单栓剪力", force(critical.magnitude, d.forceUnit))
                    KeyValue("最大载荷螺栓", if (critical.magnitude == 0.0) "—" else "第 ${critical.number} 栓")
                    r.utilization?.let { KeyValue("剪应力利用率", "${format(it * 100)}%") }
                    r.marginRatio?.let { KeyValue("剪应力裕度比", format(it)) }
                }
                Panel {
                    KeyValue("形心（mm）", "(${format(r.centroid.x)}, ${format(r.centroid.y)})")
                    KeyValue("螺栓组几何参数 J", "${format(r.geometryJ)} mm²")
                    KeyValue("形心处 Mz", "${format(r.centroidMoment / d.momentUnit.factor)} ${d.momentUnit.label}")
                    Text("J 为螺栓中心相对形心的半径平方和。剪应力裕度比仅适用于本次名义剪应力比较。",
                        style = MaterialTheme.typography.bodyMedium)
                    Text(BoltGroupCalculator.MODEL, style = MaterialTheme.typography.bodyMedium)
                }
            }
            1 -> Page(Modifier.weight(1f)) {
                Panel {
                    BoltLayoutCanvas(r.bolts.map { it.point }, geometry(d).edge, Modifier.height(270.dp), r)
                    Text("箭头为单栓合成剪力，长度按最大值归一化。红色标记最大载荷螺栓。",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(r.bolts, key = { it.number }) { bolt ->
                    Panel {
                        Text("螺栓 ${bolt.number} · (${format(bolt.point.x)}, ${format(bolt.point.y)}) mm",
                            style = MaterialTheme.typography.titleMedium)
                        val unit = d.forceUnit
                        fun components(x: Double, y: Double) = "(${format(x / unit.factor)}, ${format(y / unit.factor)}) ${unit.label}"
                        KeyValue("直接剪力 (X, Y)", components(bolt.direct.x, bolt.direct.y))
                        KeyValue("扭矩剪力 (X, Y)", components(bolt.torsion.x, bolt.torsion.y))
                        KeyValue("合成剪力 (X, Y)", components(bolt.resultant.x, bolt.resultant.y))
                        KeyValue("合成剪力大小", force(bolt.magnitude, unit))
                        KeyValue("名义剪应力", "${format(bolt.stress)} MPa")
                    }
                }
            }
        }
    }
}

private fun force(value: Double, unit: Units) = "${format(value / unit.factor)} ${unit.label}"
