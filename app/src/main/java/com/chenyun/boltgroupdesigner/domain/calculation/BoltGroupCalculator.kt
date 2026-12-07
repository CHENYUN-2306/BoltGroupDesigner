package com.chenyun.boltgroupdesigner.domain.calculation

import com.chenyun.boltgroupdesigner.domain.model.*
import kotlin.math.abs
import kotlin.math.hypot

data class BoltForce(
    val number: Int, val point: Point, val direct: Point, val torsion: Point,
    val resultant: Point, val magnitude: Double, val stress: Double,
)

enum class CheckStatus(val label: String) {
    Unloaded("无载荷"), NoAllowable("仅计算受力与应力"),
    WithinLimit("名义剪应力未超输入许用值"), ExceedsLimit("名义剪应力超过输入许用值")
}

data class GroupResult(
    val centroid: Point, val geometryJ: Double, val centroidMoment: Double,
    val bolts: List<BoltForce>, val critical: BoltForce, val utilization: Double?,
    val marginRatio: Double?, val status: CheckStatus,
)

object BoltGroupCalculator {
    const val MAX_BOLTS = 200
    const val MAX_COORDINATE = 1e6
    const val MAX_LOAD = 1e12
    const val MODEL = "刚性连接板、螺栓等刚度、平面内弹性剪力分配、单剪切面。忽略连接面摩擦、孔隙及非线性接触。轴向荷载、倾覆力矩、孔壁承压及板件破坏均未校核。"

    fun calculate(points: List<Point>, loads: Loads, area: Double, allowable: Double?): GroupResult {
        require(points.size in 1..MAX_BOLTS) { "螺栓数量应为 1–200" }
        require(points.all { coordinate(it.x) && coordinate(it.y) }) { "螺栓坐标超出范围" }
        require(points.distinct().size == points.size && points.indices.none { i ->
            (0 until i).any { j -> points[i].distance(points[j]) < 1e-9 }
        }) { "存在重复或无法区分的坐标" }
        require(listOf(loads.fx, loads.fy, loads.fz, loads.mx, loads.my, loads.mz).all {
            it.isFinite() && abs(it) <= MAX_LOAD
        }) { "载荷超出数值范围" }
        require(loads.fz == 0.0 && loads.mx == 0.0 && loads.my == 0.0) {
            "当前模型要求 Fz、Mx、My 为零"
        }
        require(area.isFinite() && area in 1e-6..1e6) { "有效剪切面积超出范围" }
        require(allowable == null || allowable.isFinite() && allowable in 1e-6..1e6) {
            "许用剪应力超出范围"
        }

        val centroid = centroid(points)
        val moment = loads.reference?.let {
            require(coordinate(it.x) && coordinate(it.y)) { "载荷参考点超出坐标范围" }
            loads.mz + (it.x - centroid.x) * loads.fy - (it.y - centroid.y) * loads.fx
        } ?: loads.mz
        val relative = points.map { Point(it.x - centroid.x, it.y - centroid.y) }
        val geometryJ = relative.sumOf { it.x * it.x + it.y * it.y }
        require(geometryJ > 0.0 || moment == 0.0) { "J = 0，当前布置不能使用该模型承受扭矩" }
        val direct = Point(loads.fx / points.size, loads.fy / points.size)
        val bolts = relative.mapIndexed { i, p ->
            val torsion = if (moment == 0.0) Point(0.0, 0.0)
                else Point(-moment * p.y / geometryJ, moment * p.x / geometryJ)
            val resultant = Point(direct.x + torsion.x, direct.y + torsion.y)
            val magnitude = hypot(resultant.x, resultant.y)
            val stress = magnitude / area
            require(stress.isFinite()) { "计算结果超出数值范围" }
            BoltForce(i + 1, points[i], direct, torsion, resultant, magnitude, stress)
        }
        val critical = bolts.maxBy { it.magnitude }
        val stress = critical.stress
        val status = when {
            stress == 0.0 -> CheckStatus.Unloaded
            allowable == null -> CheckStatus.NoAllowable
            stress <= allowable -> CheckStatus.WithinLimit
            else -> CheckStatus.ExceedsLimit
        }
        val utilization = if (stress > 0.0) allowable?.let { stress / it } else null
        val margin = if (stress > 0.0) allowable?.let { it / stress } else null
        return GroupResult(centroid, geometryJ, moment, bolts, critical,
            utilization?.takeIf { it.isFinite() }, margin?.takeIf { it.isFinite() }, status)
    }

    private fun coordinate(value: Double) = value.isFinite() && abs(value) <= MAX_COORDINATE
    fun centroid(points: List<Point>) = Point(points.sumOf { it.x } / points.size, points.sumOf { it.y } / points.size)
}
