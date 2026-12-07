package com.chenyun.boltgroupdesigner.ui.result

import androidx.compose.foundation.layout.*
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalContext
import com.chenyun.boltgroupdesigner.graphics.ResultMetric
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
import com.chenyun.boltgroupdesigner.domain.model.Connection
import com.chenyun.boltgroupdesigner.domain.validation.JointInputReader
import com.chenyun.boltgroupdesigner.graphics.JointSectionCanvas
import com.chenyun.boltgroupdesigner.graphics.PreloadCurve
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import com.chenyun.boltgroupdesigner.domain.validation.geometry
import com.chenyun.boltgroupdesigner.graphics.SpatialDistributionCanvas
import com.chenyun.boltgroupdesigner.ui.components.*
import com.chenyun.boltgroupdesigner.ui.design.DesignViewModel
import com.chenyun.boltgroupdesigner.ui.design.LoadTrace

@Composable
fun ResultScreen(vm: DesignViewModel, openScene: () -> Unit, edit: () -> Unit) {
    val result = vm.result
    val draft = vm.draft
    val engineering = vm.jointResult
    val assembly = remember(draft) { vm.boltDimensions(draft)?.let { JointInputReader(draft).assembly(it) } }

    if (result == null) {
        Page {
            Row {
                Box(Modifier.weight(1f)){Heading("结果", draft.name)}
                TextButton(openScene,Modifier.heightIn(min=48.dp)){Text("三维")}
            }
            Panel {
                val problem = vm.failure
                Text(when {
                    problem != null -> problem
                    vm.sectionInputs().errors.isNotEmpty() ||
                        com.chenyun.boltgroupdesigner.domain.validation.spatialLoads(draft).errors.isNotEmpty() ||
                        geometry(draft).errors.isNotEmpty() -> "输入不完整"
                    else -> "未计算"
                }, style = MaterialTheme.typography.bodyLarge)
                Button(edit, Modifier.heightIn(min = 48.dp)) { Text("返回设计") }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),
            verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.weight(1f)){Heading(draft.name)}
            TextButton(openScene,Modifier.heightIn(min=48.dp)){Text("三维")}
        }
        val tabs = listOf("综合概览", "失效模式", "受力图形", "螺栓明细", "计算过程")
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEachIndexed { i, label ->
                val activeTab = vm.resultTab == i
                Surface(Modifier.weight(1f).heightIn(min = 48.dp)
                    .selectable(selected = activeTab, role = Role.Tab, onClick = { vm.resultTab = i }),
                    color = if (activeTab) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(5.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium,
                            color = if (activeTab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        when (vm.resultTab) {
            0 -> Page(Modifier.weight(1f)) {
                Overview(result, draft)
                engineering?.let { ComprehensiveSummary(it,draft.forceUnit,draft.momentUnit) }
                if (result.balanced) ResultChart(result,engineering,draft,vm.selectedBolt) {
                    vm.selectedBolt=it
                    vm.resultTab=3
                }
            }
            1 -> Page(Modifier.weight(1f)) {
                engineering?.let { FailureCards(it,assembly,draft.lengthUnit) }
            }
            2 -> Page(Modifier.weight(1f)) {
                if (!result.balanced) Panel { FailedBalance(result) }
                else Panel {
                    var view by rememberSaveable { mutableIntStateOf(0) }
                    Choice("图形", listOf("三维载荷分布", "平面剪力图", "连接剖面", "预紧曲线"), view, { view = it })
                    val edge = geometry(draft).edge
                    key(view) {
                        when (view) {
                            0, 1 -> {
                                if (draft.connection == Connection.Friction || draft.joint.preloadEnabled)
                                    Text("V1.1 线性需求参考图。实际夹紧、螺栓总轴向力与滑移请查看综合校核。")
                                SpatialDistributionCanvas(result, edge, planar = view == 1, selected = vm.selectedBolt) {
                                    vm.selectedBolt = it
                                    vm.resultTab = 3
                                }
                            }
                            2 -> assembly?.let { JointSectionCanvas(it,engineering,draft.lengthUnit) }
                            else -> if (engineering?.operatingContact != null) PreloadCurve(engineering,draft.forceUnit)
                                else Text("只有已验证的单螺栓理想同轴工况可显示预紧曲线。")
                        }
                    }
                }
            }
            3 -> Page(Modifier.weight(1f)) {
                if (!result.balanced) Panel { FailedBalance(result) }
                else {
                    var sort by rememberSaveable { mutableIntStateOf(0) }
                    val metrics = ResultMetric.entries
                    val ordered = if (sort == 0) result.bolts else result.bolts.sortedByDescending {
                        metrics[sort - 1].value(it)?.let { value -> kotlin.math.abs(value) } ?: -1.0
                    }
                    val index = ordered.indexOfFirst { it.number == vm.selectedBolt }.coerceAtLeast(0)
                    Panel {
                        Choice("排序", listOf("编号") + metrics.map { it.label }, sort, { sort = it })
                        Choice("选择螺栓", ordered.map { "${it.number} 号" }, index, { vm.selectedBolt = ordered[it].number })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton({ vm.selectedBolt = ordered[index - 1].number }, enabled = index > 0) { Text("上一栓") }
                            Text("${index + 1} / ${ordered.size}", Modifier.align(Alignment.CenterVertically))
                            TextButton({ vm.selectedBolt = ordered[index + 1].number }, enabled = index < ordered.lastIndex) { Text("下一栓") }
                        }
                    }
                    if (draft.connection == Connection.Friction || draft.joint.preloadEnabled)
                        Panel { Text("线性分配需求参考。实际预紧与摩擦强度以失效模式校核为准。") }
                    BoltDetail(ordered[index], draft)
                }
            }
            else -> Page(Modifier.weight(1f)) {
                val bolt = result.bolts.firstOrNull { it.number == vm.selectedBolt } ?: result.bolts.first()
                val precision = LocalPrecision.current
                val fmt: (Double) -> String = { format(it,precision) }
                val report = calculationReport(result, draft, bolt, fmt) +
                    (engineering?.let { jointTrace(it,fmt) } ?: emptyList())
                val context = LocalContext.current
                var copied by remember { mutableStateOf(false) }
                Panel {
                    Choice("查看计算过程", result.bolts.map { "${it.number} 号螺栓" }, bolt.number - 1, {
                        vm.selectedBolt = it + 1
                        copied = false
                    })
                    Button({
                        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@Button
                        clipboard.setPrimaryClip(ClipData.newPlainText("螺栓组计算过程",
                            report.joinToString("\n\n",transform=ReportSection::asText)))
                        copied = true
                    }, Modifier.heightIn(min = 48.dp)) { Text(if (copied) "已复制计算过程" else "复制为文本") }
                }
                Panel { PdfExport(draft.name,report) }
                report.forEach { section -> Panel {
                    Text(section.title, style = MaterialTheme.typography.titleMedium)
                    FormulaBlock(*section.equations.toTypedArray())
                    Text(section.body)
                } }
                BalanceDetails(result, draft)
            }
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
        Text("当前布置的极惯性矩为零，离散剪力模型无法平衡绕 Z 轴的扭矩。")
    Text("请查看平衡校验并检查布置、参考点及载荷。")
}

@Composable
private fun Overview(result: SpatialResult, draft: DesignInput) {
    val geometry = result.trace.geometry
    val legacyCheck = draft.connection != Connection.Friction && !draft.joint.preloadEnabled
    Panel {
        Text(result.status, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        KeyValue("螺栓数量", result.bolts.size.toString())
        KeyValue("平衡校验", if (result.balanced) "六分量通过" else "失败")
        KeyValue("模型适用性", if (!result.balanced) "模型不适用" else if (result.hasCompression) "仅线性分布" else "理想化载荷分配")
        val shear = result.peak { it.stress.getValue(StressKind.Shear).stress }
        val shearCheck = result.bolts.first().stress.getValue(StressKind.Shear)
        if (legacyCheck && result.balanced && shear != null) {
            val limit = shearCheck.allowable
            KeyValue("基础剪应力校核", when {
                limit == null -> "仅计算载荷与名义应力"
                shear.value <= limit -> "满足输入许用值"
                else -> "不满足输入许用值"
            })
        }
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
            KeyValue("最大利用率位置", utilization?.let { "${number(it.value * 100)}% · ${boltNumbers(it)}" } ?: "—")
        }
    }
    if (legacyCheck && result.balanced && !result.unloaded) Panel {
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
            "(${number(geometry.centroid.x / draft.lengthUnit.factor)}, ${number(geometry.centroid.y / draft.lengthUnit.factor)})")
        KeyValue("螺栓组 J", "${number(geometry.j)} mm²")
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
        Text("表中为分配到各位置的载荷需求，实际支承反力方向与之相反。")
        FormulaBlock(equation("残差 = 分配合计 − 目标"))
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
            KeyValue("目标", "${number(term.expected)} ${term.unit}")
            KeyValue("分配合计", "${number(term.distributed)} ${term.unit}")
            KeyValue("残差", "${number(term.residual)} ${term.unit}")
            KeyValue("允许绝对残差", "${number(term.tolerance)} ${term.unit}")
        }
    }
    Panel { LoadTrace(trace.transformation, draft) }
    Panel {
        Text("几何矩阵和轴向求解", style = MaterialTheme.typography.titleMedium)
        KeyValue("Ix / Iy", "${number(g.ix)} / ${number(g.iy)} mm²")
        KeyValue("Ixy / J", "${number(g.ixy)} / ${number(g.j)} mm²")
        KeyValue("行列式 D", "${number(g.determinant)} (mm²)²")
        KeyValue("主几何二次矩", "${number(g.major)} / ${number(g.minor)} mm²")
        KeyValue("大主值对应轴方向", g.majorAxisDegrees?.let { "${number(it)}°，由 +X 逆时针" } ?: "不唯一")
        KeyValue("几何矩阵秩", g.rank.toString())
        KeyValue("条件数", g.condition?.let { number(it) } ?: "奇异 · 伪逆")
        KeyValue("Mx 分项系数 (a, b)", "(${number(trace.mxCoefficients.x)}, ${number(trace.mxCoefficients.y)}) N/mm")
        KeyValue("My 分项系数 (a, b)", "(${number(trace.myCoefficients.x)}, ${number(trace.myCoefficients.y)}) N/mm")
        FormulaBlock(fraction("Nᵢ = ","Fz","n"," + aXᵢ + bYᵢ"))
        Text("系数由对称几何矩阵的特征分解求得。")
        Text("Ix、Iy、Ixy、J 为螺栓中心的离散几何二次矩，单位 mm²。")
        if (g.nearSingular) Text("近似奇异，结果对几何扰动敏感。", color = MaterialTheme.colorScheme.error)
    }
    Panel {
        Text("面积与应力公式", style = MaterialTheme.typography.titleMedium)
        KeyValue("剪切面积", "${number(trace.sections.shearArea)} mm²")
        KeyValue("剪切面积依据", trace.sections.shearSource)
        KeyValue("拉伸面积", "${number(trace.sections.tensionArea)} mm²")
        KeyValue("拉伸面积依据", trace.sections.tensionSource)
        FormulaBlock(equation("V = V直接 + V扭矩"), fraction("τ = ","|V|","A剪"),fraction("σ = ","N","A拉"),equation("σₑ = √(σ² + 3τ²)"))
    }
}

@Composable
private fun BoltDetail(bolt: SpatialBolt, draft: DesignInput) {
    val shear = bolt.shear
    val unit = draft.forceUnit
    val l = draft.lengthUnit
    val precision = LocalPrecision.current
    fun components(x: Double, y: Double) = "(${format(x / unit.factor, precision)}, ${format(y / unit.factor, precision)}) ${unit.label}"
    Panel {
        Text("螺栓 ${bolt.number} · (${number(shear.point.x / l.factor)}, ${number(shear.point.y / l.factor)}) ${l.label}",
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
            KeyValue("名义${kind.label}应力$reference", check.stress?.let { "${number(it)} MPa" } ?: "不适用")
            CheckDetails(kind, check)
        }
    }
}

@Composable
private fun CheckDetails(kind: StressKind, check: StressCheck) {
    val utilization = check.utilization
    val comparison = when {
        utilization != null -> "${number(utilization * 100)}% · ${if (utilization > 1.0) "超出许用" else "未超许用"}"
        check.stress == 0.0 -> "无对应载荷"
        !check.evaluable || check.stress == null -> "不适用"
        check.allowable == null -> "未完成校核 · 缺许用值"
        else -> "超出显示范围"
    }
    KeyValue("${kind.label}利用率", comparison)
    check.margin?.let { KeyValue("${kind.label}裕度比", number(it)) }
}

@Composable
private fun PeakValue(label: String, peak: Peak?, unit: Units?) {
    val value = peak?.let { if (unit == null) "${number(it.value)} MPa" else quantity(it.value, unit) }
    KeyValue(label, if (peak != null) "$value · ${boltNumbers(peak)}" else "—")
}

private fun boltNumbers(peak: Peak) = "${peak.numbers.joinToString("、")} 号"
@Composable
private fun quantity(value: Double, unit: Units) = "${number(value / unit.factor)} ${unit.label}"
