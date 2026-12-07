package com.chenyun.boltgroupdesigner.data.standards

import com.chenyun.boltgroupdesigner.domain.model.AllowableStresses
import kotlin.math.sqrt

object BoltAllowablePreset {
    const val source = "Bossard F-004 · ISO 898-1 保证应力表"
    const val sourceUrl = "https://media.bossard.com/global-en/-/media/bossard-group/website/documents/technical-resources/en/f-004-en.pdf"
    val factors = listOf(1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 4.0, 5.0)

    fun proof(grade: String, diameter: Int): Double? {
        if (diameter !in 3..39) return null
        return when (grade) {
            "4.6" -> 225.0
            "4.8" -> 310.0
            "5.6" -> 280.0
            "5.8" -> 380.0
            "6.8" -> 440.0
            "8.8" -> if (diameter <= 16) 580.0 else 600.0
            "9.8" -> if (diameter <= 16) 650.0 else null
            "10.9" -> 830.0
            "12.9" -> 970.0
            else -> null
        }
    }

    fun estimate(proof: Double, factor: Double): AllowableStresses {
        require(proof.isFinite() && proof > 0 && factor.isFinite() && factor > 1)
        val allowable = proof / factor
        return AllowableStresses(shear = allowable / sqrt(3.0), tension = allowable, equivalent = allowable)
    }
}
