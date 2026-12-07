package com.chenyun.boltgroupdesigner.domain.model

import kotlin.math.hypot

data class Point(val x: Double, val y: Double) {
    fun distance(other: Point) = hypot(x - other.x, y - other.y)
}
data class Loads(
    val fx: Double, val fy: Double, val fz: Double,
    val mx: Double, val my: Double, val mz: Double,
    val reference: Point? = null,
)

enum class Connection(val label: String) {
    Bearing("普通承压型连接"), Friction("预紧摩擦型连接"), Tension("轴向受拉连接")
}
enum class Layout(val label: String) {
    Rectangular("矩形布置"), Circular("圆周布置"), Single("单排布置"),
    DoubleRow("双排布置"), Staggered("交错布置"), Custom("自定义布置")
}
enum class Units(val label: String, val factor: Double) {
    Newton("N", 1.0), Kilonewton("kN", 1000.0),
    NewtonMillimetre("N·mm", 1.0), NewtonMetre("N·m", 1000.0),
    Millimetre("mm", 1.0), Metre("m", 1000.0)
}
