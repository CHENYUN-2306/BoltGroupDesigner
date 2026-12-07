package com.chenyun.boltgroupdesigner.ui.result

import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.data.standards.BoltAllowablePreset
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import com.chenyun.boltgroupdesigner.ui.components.*

internal data class ReportSection(val title: String,val body: String, val equations: List<Equation> = emptyList()) {
    fun asText() = (listOf(title) + equations.map { "    ${it.plainText()}" } + body).joinToString("\n")
}

internal fun calculationReport(r: SpatialResult, d: DesignInput, bolt: SpatialBolt, fmt: (Double) -> String): List<ReportSection> {
    val trace = r.trace
    val g = trace.geometry
    val t = trace.transformation
    val b = bolt.shear
    val p = g.relative[b.number - 1]
    val n = r.bolts.size
    fun point(p: Point) = "(${fmt(p.x)}, ${fmt(p.y)})"
    fun vector(v: Vector3) = "(${fmt(v.x)}, ${fmt(v.y)}, ${fmt(v.z)})"
    val input = (forceFields.map { "${it.name}  ${d[it]} ${d.forceUnit.label}" } +
        momentFields.map { "${it.name}  ${d[it]} ${d.momentUnit.label}" }).joinToString("；")
    val reference = if (d.useReference) "${d.referenceFrame.label}坐标 (${referenceFields.joinToString { d[it] }}) ${d.lengthUnit.label}" else "已等效至形心"
    val geometryInputs = geometryFields(d.layout).joinToString("；") { "${it.label} ${d[it]}" }
    val allPoints = r.bolts.joinToString("；") { "${it.number}:${point(it.shear.point)}" }
    val spec = MetricBolts.sizes[d.bolt]
    val label = if (d.joint.customBolt) "自定义" else spec.label
    val sums = trace.balance.joinToString("\n") {
        "${it.name}：分配 ${fmt(it.distributed)}，目标 ${fmt(it.expected)}，残差 ${fmt(it.residual)} ${it.unit}；容限 ${fmt(it.tolerance)} ${it.unit}；${if (it.passed) "通过" else "失败"}"
    }
    val allowableBasis = if (d.joint[JointField.AllowableMode] == "proof")
        "材料等级 ${d.joint[JointField.BoltMaterial]}，安全系数 ${d.joint[JointField.SafetyFactor]}，${BoltAllowablePreset.source}。仅作螺栓初步校核。\n"
        else "许用值采用手动输入。\n"
    return listOf(
        ReportSection("1 原始输入", "${d.name} · ${d.connection.label} · ${d.layout.label} · $n 栓\n$input\n规格：$label · ${MetricBolts.grades[d.grade]}；布置尺寸单位：${d.lengthUnit.label}\n$geometryInputs\n作用点：$reference\n中心坐标（mm）：$allPoints\n第 ${b.number} 栓坐标：${point(b.point)} mm"),
        ReportSection("2 单位转换","力：倍率 ${d.forceUnit.factor}，内部量 ${vector(t.input.force)} N。\n力矩：倍率 ${d.momentUnit.factor}，内部量 ${vector(t.input.moment)} N·mm。\n长度：倍率 ${d.lengthUnit.factor}，内部单位 mm。",listOf(equation("内部值 = 显示值 × 单位倍率"))),
        ReportSection("3 螺栓组形心","形心 ${point(g.centroid)} mm。螺栓数量 $n。第 ${b.number} 栓相对形心坐标 ${point(p)} mm。",
            listOf(fraction("x̄ = ","Σ xᵢ","n"),fraction("ȳ = ","Σ yᵢ","n"))),
        ReportSection("4 几何特性","Ix ${fmt(g.ix)}、Iy ${fmt(g.iy)}、Ixy ${fmt(g.ixy)}、J ${fmt(g.j)} mm²。矩阵秩 ${g.rank}，特征值 ${fmt(g.major)} / ${fmt(g.minor)} mm²。",
            listOf(equation("Iₓ = Σ Yᵢ²     Iᵧ = Σ Xᵢ²"),equation("Iₓᵧ = Σ XᵢYᵢ     J = Iₓ + Iᵧ"))),
        ReportSection("5 空间偏心换算","原始力矩 ${vector(t.input.moment)}，附加力矩 ${vector(t.extraMoment)}，形心力矩 ${vector(t.centroidMoment)} N·mm。相对作用点 ${vector(t.offset)} mm。",
            listOf(equation("M꜀ = M + e × F"))),
        ReportSection("6 剪力分配","直接剪力 ${point(b.direct)} N；扭矩剪力 ${point(b.torsion)} N；合成剪力 ${point(b.resultant)} N；幅值 ${fmt(b.magnitude)} N。",
            listOf(fraction("Vd = ","(Fₓ, Fᵧ)","n"),fraction("Vt = ","Mzc · (−Yᵢ, Xᵢ)","J"),equation("V = Vd + Vt"))),
        ReportSection("7 轴向载荷分配","Mx 系数 ${point(trace.mxCoefficients)} N/mm；My 系数 ${point(trace.myCoefficients)} N/mm。第 ${b.number} 栓直接项 ${fmt(bolt.axial.direct)}、Mx 项 ${fmt(bolt.axial.fromMx)}、My 项 ${fmt(bolt.axial.fromMy)} N。合成轴向需求 ${fmt(bolt.axial.total)} N。",
            listOf(fraction("Nᵢ = ","Fz","n"," + aXᵢ + bYᵢ"))),
        ReportSection("8 名义应力",if (!r.balanced) "平衡失败，应力输出停用。" else
            "剪切面积 ${fmt(trace.sections.shearArea)} mm²。拉伸面积 ${fmt(trace.sections.tensionArea)} mm²。\n" +
            StressKind.entries.joinToString("；") { kind ->
                val check = bolt.stress.getValue(kind)
                "${kind.label}：${check.stress?.let { "${fmt(it)} MPa${if (!check.evaluable) "（参考）" else ""}" } ?: "不适用"}"
            },listOf(fraction("τ = ","|V|","A剪"),fraction("σ = ","N","A拉"),equation("σₑ = √(σ² + 3τ²)"))),
        ReportSection("9 基础校核", allowableBasis + StressKind.entries.joinToString("\n") {
            val check = bolt.stress.getValue(it)
            "${it.label} · 许用 ${check.allowable?.let(fmt) ?: "未输入"} MPa · 利用率 ${check.utilization?.let { fmt(it * 100) + "%" } ?: "—"} · 裕度 ${check.margin?.let(fmt) ?: "—"}"
        },listOf(fraction("利用率 = ","应力","许用值"),fraction("裕度比 = ","许用值","应力"))),
        ReportSection("10 六分量平衡","力矩由形心相对坐标叉乘分配载荷。\n$sums",listOf(equation("残差 = 分配合计 − 目标"))),
        ReportSection("11 模型适用条件与限制","${r.status}。 ${SpatialBoltGroupCalculator.MODEL}"),
    )
}
