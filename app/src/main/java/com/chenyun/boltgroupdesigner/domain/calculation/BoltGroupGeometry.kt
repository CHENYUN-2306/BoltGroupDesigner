package com.chenyun.boltgroupdesigner.domain.calculation

import com.chenyun.boltgroupdesigner.domain.model.Point
import kotlin.math.*

/** Axis vectors u and v diagonalize the coordinate Gram matrix [Iy Ixy; Ixy Ix]. */
data class BoltGroupGeometry(
    val centroid: Point, val relative: List<Point>,
    val ix: Double, val iy: Double, val ixy: Double,
    val major: Double, val minor: Double, val u: Point, val v: Point, val rank: Int,
) {
    val j get() = ix + iy
    val determinant get() = major * minor
    val condition get() = if (rank == 2) major / minor else null
    val nearSingular get() = condition?.let { it >= 1e6 } ?: (rank == 1 && minor > major * 1e-24)
    // The axis with maximum inertia is perpendicular to the maximum coordinate variance direction.
    val majorAxisDegrees get() = if (major == 0.0 || (major - minor) <= major * 1e-12) null
        else (Math.toDegrees(atan2(u.y, u.x)) + 270.0) % 180.0

    fun solve(rhsX: Double, rhsY: Double): Point {
        if (rank == 0) return Point(0.0, 0.0)
        val along = (rhsX * u.x + rhsY * u.y) / major
        val across = if (rank == 2) (rhsX * v.x + rhsY * v.y) / minor else 0.0
        return Point(along * u.x + across * v.x, along * u.y + across * v.y)
    }

    companion object {
        fun from(points: List<Point>): BoltGroupGeometry {
            require(points.size in 1..BoltGroupCalculator.MAX_BOLTS) { "螺栓数量应为 1–200" }
            require(points.all { abs(it.x) <= BoltGroupCalculator.MAX_COORDINATE && abs(it.y) <= BoltGroupCalculator.MAX_COORDINATE }) {
                "螺栓坐标超出范围"
            }
            require(points.indices.none { i -> (0 until i).any { j -> points[i].distance(points[j]) < 1e-9 } }) {
                "存在重复或无法区分的坐标"
            }
            val anchor = points.first()
            val dx = points.sumOf { it.x - anchor.x } / points.size
            val dy = points.sumOf { it.y - anchor.y } / points.size
            val relative = points.map { Point((it.x - anchor.x) - dx, (it.y - anchor.y) - dy) }
            val ix = relative.sumOf { it.y * it.y }
            val iy = relative.sumOf { it.x * it.x }
            val ixy = relative.sumOf { it.x * it.y }
            val angle = 0.5 * atan2(2 * ixy, iy - ix)
            val u = Point(cos(angle), sin(angle))
            val v = Point(-u.y, u.x)
            val major = (ix + iy + hypot(iy - ix, 2 * ixy)) / 2
            // Sum projected squares rather than subtracting nearly equal eigenvalues.
            val minor = relative.sumOf { val q = it.x * v.x + it.y * v.y; q * q }.coerceAtMost(major)
            val rank = when {
                major == 0.0 -> 0
                minor <= major * 1e-12 -> 1
                else -> 2
            }
            return BoltGroupGeometry(Point(anchor.x + dx, anchor.y + dy), relative, ix, iy, ixy, major, minor, u, v, rank)
        }
    }
}
