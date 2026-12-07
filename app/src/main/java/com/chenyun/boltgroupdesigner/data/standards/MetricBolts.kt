package com.chenyun.boltgroupdesigner.data.standards

import kotlin.math.PI
import kotlin.math.pow

data class MetricBolt(val diameter: Int, val pitch: Double) {
    val label get() = "M$diameter"
    val shankArea get() = PI * diameter.toDouble().pow(2) / 4.0
    val tensileArea get() = PI / 4.0 * (diameter - 0.9382 * pitch).pow(2)
}

object MetricBolts {
    val sizes = listOf(
        4 to .7, 5 to .8, 6 to 1.0, 8 to 1.25, 10 to 1.5, 12 to 1.75,
        14 to 2.0, 16 to 2.0, 18 to 2.5, 20 to 2.5, 22 to 2.5, 24 to 3.0,
        27 to 3.0, 30 to 3.5, 33 to 3.5, 36 to 4.0
    ).map { MetricBolt(it.first, it.second) }
    val grades = listOf("4.6", "4.8", "5.6", "5.8", "6.8", "8.8", "9.8", "10.9", "12.9")
}
