package com.chenyun.boltgroupdesigner.domain.model

data class Vector3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(other: Vector3) = Vector3(x + other.x, y + other.y, z + other.z)
    fun cross(other: Vector3) = Vector3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x,
    )
    companion object { val Zero = Vector3(0.0, 0.0, 0.0) }
}

enum class ReferenceFrame(val label: String) {
    Global("全局原点"), Centroid("螺栓组形心")
}

data class LoadReferencePoint(val coordinates: Vector3, val frame: ReferenceFrame)
data class SpatialLoad(
    val force: Vector3, val moment: Vector3, val reference: LoadReferencePoint? = null,
)

data class SectionProperties(
    val shearArea: Double, val tensionArea: Double,
    val sameMaterialSection: Boolean,
    val shearSource: String = "", val tensionSource: String = "",
)

data class AllowableStresses(
    val shear: Double? = null, val tension: Double? = null, val equivalent: Double? = null,
)
