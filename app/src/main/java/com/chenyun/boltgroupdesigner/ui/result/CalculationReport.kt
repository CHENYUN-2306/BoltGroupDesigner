package com.chenyun.boltgroupdesigner.ui.result

import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*

internal fun calculationReport(r: SpatialResult, d: DesignInput, bolt: SpatialBolt, fmt: (Double) -> String): List<Pair<String, String>> {
    val trace = r.trace
    val g = trace.geometry
    val t = trace.transformation
    val b = bolt.shear
    val p = g.relative[b.number - 1]
    val n = r.bolts.size
    fun point(p: Point) = "(${fmt(p.x)}, ${fmt(p.y)})"
    fun vector(v: Vector3) = "(${fmt(v.x)}, ${fmt(v.y)}, ${fmt(v.z)})"
    val input = (forceFields.map { "${it.name}=${d[it]} ${d.forceUnit.label}" } +
        momentFields.map { "${it.name}=${d[it]} ${d.momentUnit.label}" }).joinToString("；")
    val reference = if (d.useReference) "${d.referenceFrame.label}坐标 (${referenceFields.joinToString { d[it] }}) ${d.lengthUnit.label}" else "已等效至形心"
    val geometryInputs = geometryFields(d.layout).joinToString("；") { "${it.label}=${d[it]}" }
    val allPoints = r.bolts.joinToString("；") { "${it.number}:${point(it.shear.point)}" }
    val spec = MetricBolts.sizes[d.bolt]
    val sums = trace.balance.joinToString("\n") {
        "${it.name}：${fmt(it.distributed)} − ${fmt(it.expected)} = ${fmt(it.residual)} ${it.unit}；容限 ${fmt(it.tolerance)} ${it.unit}；${if (it.passed) "通过" else "失败"}"
    }
    return listOf(
        "1 原始输入" to "${d.name} · ${d.connection.label} · ${d.layout.label} · $n 栓\n$input\n规格：${spec.label} · ${MetricBolts.grades[d.grade]}；布置尺寸单位：${d.lengthUnit.label}\n$geometryInputs\n作用点：$reference\n中心坐标（mm）：$allPoints\n第 ${b.number} 栓坐标：${point(b.point)} mm",
        "2 单位转换" to "显示值 × 单位倍率 = 内部值。力 × ${d.forceUnit.factor} → ${vector(t.input.force)} N；力矩 × ${d.momentUnit.factor} → ${vector(t.input.moment)} N·mm；长度 × ${d.lengthUnit.factor} → mm。",
        "3 螺栓组形心" to "C = (Σxi/n, Σyi/n) = ${point(g.centroid)} mm，n = $n。第 ${b.number} 栓相对形心坐标 = ${point(p)} mm。",
        "4 几何特性" to "Ix = ΣYi² = ${fmt(g.ix)} mm²；Iy = ΣXi² = ${fmt(g.iy)} mm²；Ixy = ΣXiYi = ${fmt(g.ixy)} mm²；J = Ix + Iy = ${fmt(g.j)} mm²。矩阵秩 ${g.rank}，特征值 ${fmt(g.major)} / ${fmt(g.minor)} mm²。",
        "5 空间偏心换算" to "Mc = M + e × F = ${vector(t.input.moment)} + ${vector(t.extraMoment)} = ${vector(t.centroidMoment)} N·mm。e 为相对形心位置 ${vector(t.offset)} mm。",
        "6 剪力分配" to "Vd = (Fx/n, Fy/n) = ${point(b.direct)} N；Vt = Mzc/J · (−Yi, Xi) = ${point(b.torsion)} N；V = Vd + Vt = ${point(b.resultant)} N；|V| = ${fmt(b.magnitude)} N。",
        "7 轴向载荷分配" to "Ni = Fz/n + aXi + bYi。Mx 系数 ${point(trace.mxCoefficients)} N/mm；My 系数 ${point(trace.myCoefficients)} N/mm。第 ${b.number} 栓直接项 ${fmt(bolt.axial.direct)} + Mx项 ${fmt(bolt.axial.fromMx)} + My项 ${fmt(bolt.axial.fromMy)} = ${fmt(bolt.axial.total)} N。",
        "8 名义应力" to if (!r.balanced) "平衡失败，应力输出停用。" else
            "τ = ${fmt(b.magnitude)}/${fmt(trace.sections.shearArea)} = ${fmt(b.stress)} MPa。σ = N/A拉，A拉=${fmt(trace.sections.tensionArea)} mm²。组合指标 = √(σ²+3τ²)。\n" +
            StressKind.entries.joinToString("；") { kind ->
                val check = bolt.stress.getValue(kind)
                "${kind.label}：${check.stress?.let { "${fmt(it)} MPa${if (!check.evaluable) "（参考）" else ""}" } ?: "不适用"}"
            },
        "9 基础校核" to "利用率 = 应力/许用值，裕度比 = 许用值/应力。\n" + StressKind.entries.joinToString("\n") {
            val check = bolt.stress.getValue(it)
            "${it.label} · 许用 ${check.allowable?.let(fmt) ?: "未输入"} MPa · 利用率 ${check.utilization?.let { fmt(it * 100) + "%" } ?: "—"} · 裕度 ${check.margin?.let(fmt) ?: "—"}"
        },
        "10 六分量平衡" to "残差 = 分配合计 − 目标。力矩由形心相对坐标叉乘分配载荷。\n$sums",
        "11 模型适用条件与限制" to "${r.status}。 ${SpatialBoltGroupCalculator.MODEL}",
    )
}
