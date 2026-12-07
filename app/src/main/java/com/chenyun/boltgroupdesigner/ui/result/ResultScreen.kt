package com.chenyun.boltgroupdesigner.ui.result

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import com.chenyun.boltgroupdesigner.domain.validation.geometry
import com.chenyun.boltgroupdesigner.graphics.BoltLayoutCanvas
import com.chenyun.boltgroupdesigner.graphics.SpatialDistributionCanvas
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel
import com.chenyun.boltgroupdesigner.ui.design.LoadTrace

@Composable
fun ResultScreen(vm: DesignViewModel, edit: () -> Unit) {
    val result = vm.result
    val draft = vm.draft
    if (result == null) {
        Page {
            Heading("结果", draft.name)
            Panel {
                Text("当前参数尚无计算结果。", style = MaterialTheme.typography.bodyLarge)
                Button(edit, Modifier.heightIn(min = 48.dp)) { Text("返回设计") }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Heading(draft.name) }
        val tabs = listOf("计算概览", "受力图形", "螺栓明细", "平衡校验")
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEachIndexed { i, label ->
                val selected = vm.resultTab == i
                Surface(Modifier.weight(1f).heightIn(min = 48.dp)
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
        when (vm.resultTab) {
            0 -> Page(Modifier.weight(1f)) { Overview(result, draft) }
            1 -> Page(Modifier.weight(1f)) {
                if (!result.balanced) Panel { FailedBalance(result) }
                else Panel {
                    var view by rememberSaveable { mutableIntStateOf(0) }
                    Choice("图形", listOf("三维载荷分布", "平面剪力图"), view, { view = it })
                    val edge = geometry(draft).edge
                    if (view == 0) SpatialDistributionCanvas(result, edge)
                    else {
                        BoltLayoutCanvas(result.bolts.map { it.shear.point }, edge, Modifier.height(270.dp),
                            result.bolts.map { it.shear }, result.peak { it.shear.magnitude }?.numbers.orEmpty(), draft.lengthUnit)
                        Text("箭头为单栓合成剪力。红色为并列最大剪力位置。")
                    }
                }
            }
            2 -> if (!result.balanced) Page(Modifier.weight(1f)) { Panel { FailedBalance(result) } }
            else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(result.bolts, key = { it.number }) { BoltDetail(it, draft) }
            }
            else -> Page(Modifier.weight(1f)) { BalanceDetails(result, draft) }
        }
    }
}

@Composable
private fun FailedBalance(result: SpatialResult) {
    val failed = result.trace.balance.filterNot { it.passed }.joinToString("、") { it.name }
    Text("平衡失败（$failed），应力校核已停止。", color = MaterialTheme.colorScheme.error)
    if (result.trace.geometry.rank < 2 && result.trace.balance.any { it.name in listOf("Mx", "My") && !it.passed })
        Text("当前布置无法通过所选模型平衡指定方向的倾覆力矩。")
    if (result.trace.geometry.j == 0.0 && result.trace.balance.any { it.name == "Mz" && !it.passed })
        Text("J = 0，当前布置无法通过离散剪力模型平衡 Mz。")
    Text("请查看平衡校验并检查布置、参考点及载荷。")
}

@Composable
private fun Overview(result: SpatialResult, draft: DesignInput) {
    val geometry = result.trace.geometry
    Panel {
        Text(result.status, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        KeyValue("螺栓数量", result.bolts.size.toString())
        if (!result.balanced) FailedBalance(result)
        else {
            if (result.hasCompression) {
                Text("存在压向支承反力需求。当前未建模接触、预紧和分离，线性分布仅供分析，不能作为实际螺栓轴向力的最终结论。组合指标已停用。",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
            } else if (result.bolts.first().stress.getValue(StressKind.Equivalent).evaluable.not()) {
                Text("拉伸与剪切截面不同或未经确认。名义组合应力仅供参考，不代表同一材料点的等效应力。",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            PeakValue("最大剪力", result.peak { it.shear.magnitude }, draft.forceUnit)
            PeakValue("最大轴向拉向载荷", result.peak { it.axial.total }, draft.forceUnit)
            val utilization = result.peak { it.maxUtilization }
            KeyValue("最大利用率位置", utilization?.let { "${format(it.value * 100)}% · ${boltNumbers(it)}" } ?: "—")
        }
    }
    if (result.balanced && !result.unloaded) Panel {
        StressKind.entries.forEach { kind ->
            val peak = result.peak { it.stress.getValue(kind).stress }
            val check = peak?.let { p -> result.bolts.first { it.number == p.numbers.first() }.stress.getValue(kind) }
                ?: result.bolts.first().stress.getValue(kind)
            PeakValue("最大名义${kind.label}应力", peak, null)
            CheckDetails(kind, check)
        }
        Text("组合指标使用名义 von Mises 公式。各项仅与用户输入许用值比较，整套连接强度需另行校核。",
            style = MaterialTheme.typography.bodyMedium)
    }
    Panel {
        KeyValue("形心（${draft.lengthUnit.label}）",
            "(${format(geometry.centroid.x / draft.lengthUnit.factor)}, ${format(geometry.centroid.y / draft.lengthUnit.factor)})")
        KeyValue("螺栓组 J", "${format(geometry.j)} mm²")
        KeyValue("形心处 Mz", quantity(result.trace.transformation.centroidMoment.z, draft.momentUnit))
        if (geometry.nearSingular) Text("几何矩阵接近奇异，倾覆分布对坐标与载荷扰动敏感。", color = MaterialTheme.colorScheme.error)
        Text(SpatialBoltGroupCalculator.MODEL, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun BalanceDetails(result: SpatialResult, draft: DesignInput) {
    val trace = result.trace
    val g = trace.geometry
    Panel {
        Text(if (result.balanced) "六分量平衡校验通过" else "六分量平衡校验失败", style = MaterialTheme.typography.titleLarge)
        Text("表中为分配到各位置的载荷需求，实际支承反力方向与之相反。残差 = 分配合计 − 目标。")
        if (!result.balanced) FailedBalance(result)
    }
    trace.balance.forEach { term ->
        Panel {
            val state = when {
                !term.supported -> "超出几何可平衡方向"
                term.passed -> "平衡"
                else -> "超出容限"
            }
            Text("${term.name} · $state", style = MaterialTheme.typography.titleMedium,
                color = if (term.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            KeyValue("目标", "${format(term.expected)} ${term.unit}")
            KeyValue("分配合计", "${format(term.distributed)} ${term.unit}")
            KeyValue("残差", "${format(term.residual)} ${term.unit}")
            KeyValue("允许绝对残差", "${format(term.tolerance)} ${term.unit}")
        }
    }
    Panel { LoadTrace(trace.transformation, draft) }
    Panel {
        Text("几何矩阵和轴向求解", style = MaterialTheme.typography.titleMedium)
        KeyValue("Ix / Iy", "${format(g.ix)} / ${format(g.iy)} mm²")
        KeyValue("Ixy / J", "${format(g.ixy)} / ${format(g.j)} mm²")
        KeyValue("行列式 D", "${format(g.determinant)} (mm²)²")
        KeyValue("主几何二次矩", "${format(g.major)} / ${format(g.minor)} mm²")
        KeyValue("大主值对应轴方向", g.majorAxisDegrees?.let { "${format(it)}°，由 +X 逆时针" } ?: "不唯一")
        KeyValue("几何矩阵秩", g.rank.toString())
        KeyValue("条件数", g.condition?.let(::format) ?: "奇异 · 伪逆")
        KeyValue("Mx 分项系数 (a, b)", "(${format(trace.mxCoefficients.x)}, ${format(trace.mxCoefficients.y)}) N/mm")
        KeyValue("My 分项系数 (a, b)", "(${format(trace.myCoefficients.x)}, ${format(trace.myCoefficients.y)}) N/mm")
        Text("Ni = Fz/n + a·Xi + b·Yi。系数由 [Iy Ixy; Ixy Ix] 对称特征分解求得。")
        Text("Ix、Iy、Ixy、J 为螺栓中心的离散几何二次矩，单位 mm²。")
        if (g.nearSingular) Text("近似奇异，结果对几何扰动敏感。", color = MaterialTheme.colorScheme.error)
    }
    Panel {
        Text("面积与应力公式", style = MaterialTheme.typography.titleMedium)
        KeyValue("剪切面积", "${format(trace.sections.shearArea)} mm²")
        KeyValue("剪切面积依据", trace.sections.shearSource)
        KeyValue("拉伸面积", "${format(trace.sections.tensionArea)} mm²")
        KeyValue("拉伸面积依据", trace.sections.tensionSource)
        Text("V = V直接 + V扭矩，τ = |V|/A剪。拉向名义应力 σ = N/A拉。名义组合指标为 √(σ² + 3τ²)。")
    }
}

@Composable
private fun BoltDetail(bolt: SpatialBolt, draft: DesignInput) {
    val shear = bolt.shear
    val unit = draft.forceUnit
    val l = draft.lengthUnit
    fun components(x: Double, y: Double) = "(${format(x / unit.factor)}, ${format(y / unit.factor)}) ${unit.label}"
    Panel {
        Text("螺栓 ${bolt.number} · (${format(shear.point.x / l.factor)}, ${format(shear.point.y / l.factor)}) ${l.label}",
            style = MaterialTheme.typography.titleMedium)
        KeyValue("直接剪力 (X, Y)", components(shear.direct.x, shear.direct.y))
        KeyValue("扭矩剪力 (X, Y)", components(shear.torsion.x, shear.torsion.y))
        KeyValue("合成剪力 (X, Y)", components(shear.resultant.x, shear.resultant.y))
        KeyValue("合成剪力大小", quantity(shear.magnitude, unit))
        KeyValue("直接轴向载荷", quantity(bolt.axial.direct, unit))
        KeyValue("Mx 附加轴向载荷", quantity(bolt.axial.fromMx, unit))
        KeyValue("My 附加轴向载荷", quantity(bolt.axial.fromMy, unit))
        val axialLabel = if (bolt.axial.total < 0.0) "压向支承反力需求" else "轴向拉向需求"
        KeyValue(axialLabel, quantity(bolt.axial.total, unit))
        StressKind.entries.forEach { kind ->
            val check = bolt.stress.getValue(kind)
            val reference = if (!check.evaluable && check.stress != null) "（参考）" else ""
            KeyValue("名义${kind.label}应力$reference", check.stress?.let { "${format(it)} MPa" } ?: "不适用")
            CheckDetails(kind, check)
        }
    }
}

@Composable
private fun CheckDetails(kind: StressKind, check: StressCheck) {
    val utilization = check.utilization
    val comparison = when {
        utilization != null -> "${format(utilization * 100)}% · ${if (utilization > 1.0) "超出许用" else "未超许用"}"
        check.stress == 0.0 -> "无对应载荷"
        !check.evaluable || check.stress == null -> "不适用"
        check.allowable == null -> "未完成校核 · 缺许用值"
        else -> "超出显示范围"
    }
    KeyValue("${kind.label}利用率", comparison)
    check.margin?.let { KeyValue("${kind.label}裕度比", format(it)) }
}

@Composable
private fun PeakValue(label: String, peak: Peak?, unit: Units?) {
    val value = peak?.let { if (unit == null) "${format(it.value)} MPa" else quantity(it.value, unit) }
    KeyValue(label, if (peak != null) "$value · ${boltNumbers(peak)}" else "—")
}

private fun boltNumbers(peak: Peak) = "${peak.numbers.joinToString("、")} 号"
private fun quantity(value: Double, unit: Units) = "${format(value / unit.factor)} ${unit.label}"
