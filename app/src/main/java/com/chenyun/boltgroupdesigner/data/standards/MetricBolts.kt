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
        27 to 3.0, 30 to 3.5, 33 to 3.5, 36 to 4.0,
        // Append only: the legacy draft stores the index of the selected size.
        3 to .5, 39 to 4.0, 42 to 4.5, 45 to 4.5, 48 to 5.0, 52 to 5.0,
        56 to 5.5, 60 to 5.5, 64 to 6.0
    ).map { MetricBolt(it.first, it.second) }
    const val PITCH_SOURCE = "https://mlc.org.uk/guides/metric-thread-pitch-chart"
    private val fine = mapOf(
        3 to listOf(.35), 4 to listOf(.5), 5 to listOf(.5), 6 to listOf(.75),
        8 to listOf(1.0,.75), 10 to listOf(1.25,1.0), 12 to listOf(1.5,1.25),
        14 to listOf(1.5), 16 to listOf(1.5), 18 to listOf(2.0,1.5), 20 to listOf(2.0,1.5),
        22 to listOf(2.0,1.5), 24 to listOf(2.0), 27 to listOf(2.0), 30 to listOf(2.0),
        33 to listOf(2.0), 36 to listOf(3.0), 39 to listOf(3.0), 42 to listOf(3.0),
        45 to listOf(3.0), 48 to listOf(3.0), 52 to listOf(4.0), 56 to listOf(4.0), 60 to listOf(4.0), 64 to listOf(4.0),
    )
    fun pitches(spec: MetricBolt) = listOf(spec.pitch) + fine[spec.diameter].orEmpty()
    val grades = listOf("4.6", "4.8", "5.6", "5.8", "6.8", "8.8", "9.8", "10.9", "12.9")
}
