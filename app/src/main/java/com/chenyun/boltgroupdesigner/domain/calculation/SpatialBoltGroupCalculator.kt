package com.chenyun.boltgroupdesigner.domain.calculation

import com.chenyun.boltgroupdesigner.domain.model.*
import kotlin.math.*

data class LoadTransformation(
    val input: SpatialLoad, val offset: Vector3, val extraMoment: Vector3, val centroidMoment: Vector3,
)

object SpatialLoadTransformer {
    fun transform(load: SpatialLoad, centroid: Point): LoadTransformation {
        require(listOf(load.force.x, load.force.y, load.force.z, load.moment.x, load.moment.y, load.moment.z)
            .all { abs(it) <= BoltGroupCalculator.MAX_LOAD }) { "载荷超出数值范围" }
        val offset = load.reference?.let { ref ->
            val p = ref.coordinates
            require(listOf(p.x, p.y, p.z).all { abs(it) <= BoltGroupCalculator.MAX_COORDINATE }) { "作用点坐标超出范围" }
            if (ref.frame == ReferenceFrame.Global) Vector3(p.x - centroid.x, p.y - centroid.y, p.z) else p
        } ?: Vector3.Zero
        val extra = offset.cross(load.force)
        return LoadTransformation(load, offset, extra, load.moment + extra)
    }
}

data class AxialDistribution(val direct: Double, val fromMx: Double, val fromMy: Double) {
    val total get() = direct + (fromMx + fromMy)
}

enum class StressKind(val label: String) { Tension("拉伸"), Shear("剪切"), Equivalent("组合") }

data class StressCheck(val stress: Double?, val allowable: Double?, val evaluable: Boolean = true) {
    val utilization = if (evaluable && stress != null && stress > 0.0 && allowable != null)
        (stress / allowable).takeIf(Double::isFinite) else null
    val margin = if (utilization != null && stress != null && allowable != null)
        (allowable / stress).takeIf(Double::isFinite) else null
}

data class SpatialBolt(
    val shear: BoltForce, val axial: AxialDistribution, val stress: Map<StressKind, StressCheck>,
) {
    val number get() = shear.number
    val maxUtilization get() = stress.values.mapNotNull { it.utilization }.maxOrNull()
}

data class BalanceComponent(
    val name: String, val expected: Double, val distributed: Double, val isMoment: Boolean,
    val supported: Boolean = true,
) {
    val unit get() = if (isMoment) "N·mm" else "N"
    val residual get() = distributed - expected
    val tolerance get() = (if (isMoment) 1e-6 else 1e-8) + 1e-9 * abs(expected)
    val passed get() = supported && residual.isFinite() && abs(residual) <= tolerance
}

object EquilibriumValidator {
    fun check(g: BoltGroupGeometry, load: LoadTransformation, bolts: List<SpatialBolt>): List<BalanceComponent> {
        val f = load.input.force
        val m = load.centroidMoment
        return listOf(
            BalanceComponent("Fx", f.x, bolts.sumOf { it.shear.resultant.x }, false),
            BalanceComponent("Fy", f.y, bolts.sumOf { it.shear.resultant.y }, false),
            BalanceComponent("Fz", f.z, bolts.sumOf { it.axial.total }, false),
            BalanceComponent("Mx", m.x, bolts.indices.sumOf { g.relative[it].y * bolts[it].axial.total }, true),
            BalanceComponent("My", m.y, bolts.indices.sumOf { -g.relative[it].x * bolts[it].axial.total }, true),
            BalanceComponent("Mz", m.z, bolts.indices.sumOf {
                val p = g.relative[it]
                val v = bolts[it].shear.resultant
                p.x * v.y - p.y * v.x
            }, true),
        )
    }
}

data class Peak(val value: Double, val numbers: List<Int>)

data class CalculationTrace(
    val transformation: LoadTransformation, val geometry: BoltGroupGeometry,
    val sections: SectionProperties, val mxCoefficients: Point, val myCoefficients: Point,
    val balance: List<BalanceComponent>,
)

data class SpatialResult(
    val bolts: List<SpatialBolt>, val trace: CalculationTrace, val hasCompression: Boolean,
) {
    val balanced get() = trace.balance.all { it.passed }
    val unloaded get() = trace.balance.all { it.expected == 0.0 }
    val status get() = when {
        !balanced -> "平衡失败 · 校核已停止"
        unloaded -> "无载荷"
        hasCompression -> "理想化分布 · 存在压向反力需求"
        else -> "六分量分布已完成"
    }
    fun peak(value: (SpatialBolt) -> Double?): Peak? {
        val values = bolts.mapNotNull { b -> value(b)?.takeIf { it > 0.0 }?.let { b.number to it } }
        val max = values.maxOfOrNull { it.second } ?: return null
        return Peak(max, values.filter { abs(it.second - max) <= 1e-9 * max }.map { it.first })
    }
}

object SpatialBoltGroupCalculator {
    const val MODEL = "刚性连接板、等刚度螺栓、弹性剪力分配和双向线性轴向支承。忽略摩擦分担、孔隙、滑移及非线性接触。预紧、连接刚度、压缩接触、分离和撬力未建模。孔壁承压、螺纹脱扣、疲劳和塑性变形未校核，未分别求解螺栓与连接件刚度。本模型只给出载荷需求及名义应力。"

    fun calculate(
        points: List<Point>, load: SpatialLoad, sections: SectionProperties,
        allowable: AllowableStresses = AllowableStresses(),
    ): SpatialResult {
        require(listOf(sections.shearArea, sections.tensionArea).all { it.isFinite() && it in 1e-6..1e6 }) {
            "有效面积超出范围"
        }
        require(listOfNotNull(allowable.shear, allowable.tension, allowable.equivalent).all { it.isFinite() && it > 0.0 }) {
            "许用应力须为有限正数"
        }
        val geometry = BoltGroupGeometry.from(points)
        val transformed = SpatialLoadTransformer.transform(load, geometry.centroid)
        val f = load.force
        val m = transformed.centroidMoment
        val n = points.size
        val mx = geometry.solve(0.0, m.x)
        val my = geometry.solve(-m.y, 0.0)
        val directShear = Point(f.x / n, f.y / n)
        fun dot(a: Point, b: Point) = a.x * b.x + a.y * b.y

        val distributions = geometry.relative.map { p ->
            AxialDistribution(f.z / n, dot(mx, p), dot(my, p))
        }
        val hasCompression = distributions.any { it.total < 0.0 }
        val combinedApplicable = !hasCompression && sections.sameMaterialSection &&
            abs(sections.tensionArea - sections.shearArea) <= 1e-12 * sections.shearArea

        val raw = geometry.relative.mapIndexed { i, p ->
            val torsion = if (geometry.j == 0.0) Point(0.0, 0.0)
                else Point(-m.z * p.y / geometry.j, m.z * p.x / geometry.j)
            val v = Point(directShear.x + torsion.x, directShear.y + torsion.y)
            val shear = hypot(v.x, v.y)
            val tau = shear / sections.shearArea
            val axial = distributions[i]
            val sigma = if (axial.total >= 0.0) axial.total / sections.tensionArea else null
            val equivalent = if (hasCompression || sigma == null) null else hypot(sigma, sqrt(3.0) * tau)
            require(listOfNotNull(tau, sigma, equivalent, axial.total).all(Double::isFinite)) { "计算结果超出数值范围" }
            SpatialBolt(BoltForce(i + 1, points[i], directShear, torsion, v, shear, tau), axial, mapOf(
                StressKind.Shear to StressCheck(tau, allowable.shear),
                StressKind.Tension to StressCheck(sigma, allowable.tension),
                StressKind.Equivalent to StressCheck(equivalent, allowable.equivalent, combinedApplicable),
            ))
        }
        val balance = EquilibriumValidator.check(geometry, transformed, raw)
        // Engineering residual tolerance cannot authorize a moment outside the geometric support space.
        val targetSize = hypot(m.x, m.y)
        val unsupported = if (geometry.rank == 1) -m.y * geometry.v.x + m.x * geometry.v.y else 0.0
        val projectedOut = abs(unsupported) > 1e-12 * targetSize
        val verified = balance.map {
            val supported = when (it.name) {
                "Mz" -> geometry.j != 0.0 || m.z == 0.0
                "Mx" -> if (geometry.rank == 0) m.x == 0.0 else !(projectedOut && abs(unsupported * geometry.v.y) > 1e-12 * targetSize / 2)
                "My" -> if (geometry.rank == 0) m.y == 0.0 else !(projectedOut && abs(unsupported * geometry.v.x) > 1e-12 * targetSize / 2)
                else -> true
            }
            it.copy(supported = supported)
        }
        val bolts = if (verified.all { it.passed }) raw else raw.map { bolt ->
            bolt.copy(stress = bolt.stress.mapValues { (_, check) -> check.copy(stress = null, evaluable = false) })
        }
        return SpatialResult(bolts, CalculationTrace(transformed, geometry, sections, mx, my, verified), hasCompression)
    }
}
