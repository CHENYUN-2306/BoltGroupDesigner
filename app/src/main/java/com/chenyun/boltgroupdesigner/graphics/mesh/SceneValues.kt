package com.chenyun.boltgroupdesigner.graphics.mesh

import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.Connection
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput

enum class SceneMetric(val label: String, val unit: String) {
    Axial("轴向力","N"), Shear("剪力","N"), Tension("拉应力","MPa"), ShearStress("剪应力","MPa"),
    Equivalent("等效应力","MPa"), Margin("安全系数",""), Utilization("强度利用率","%"),
    Preload("运行目标预紧","N"), Critical("控制螺栓","%");

    fun values(result: SpatialResult?, joint: JointResult?, draft: DesignInput): List<Double?> {
        if (result == null || !result.balanced) return emptyList()
        val active = draft.joint.preloadEnabled || draft.connection == Connection.Friction
        val rel = if (draft.connection == Connection.Friction) joint?.slip?.state == SlipState.Before else true
        return result.bolts.map { b ->
            val checks = if (result.bolts.size == 1 && (active || draft.joint[com.chenyun.boltgroupdesigner.domain.validation.JointField.Planes].isNotBlank()))
                joint?.checks.orEmpty().filter { it.name in listOf("螺栓拉伸","螺栓剪切","拉剪组合") } else emptyList()
            fun stress(kind: StressKind): Double? {
                if (!rel && kind != StressKind.Tension) return null
                val match = when (kind) {
                    StressKind.Tension -> "螺栓拉伸"
                    StressKind.Shear -> "螺栓剪切"
                    StressKind.Equivalent -> "拉剪组合"
                }
                return if (active || checks.isNotEmpty()) checks.firstOrNull { it.name == match }?.value
                    else b.stress[kind]?.takeIf { it.evaluable }?.stress
            }
            val contact = joint?.operatingContact
            val axial = if (active && result.bolts.size == 1) contact?.bolt else if (!active) b.axial.total else null
            val shear = if (draft.connection == Connection.Friction) {
                if (rel) 0.0 else null
            } else b.shear.magnitude
            val utilization = if (active || checks.isNotEmpty()) checks.mapNotNull { it.utilization }.maxOrNull()
                else b.maxUtilization
            val margin = if (active || checks.isNotEmpty()) checks.mapNotNull { it.margin }.minOrNull()
                else b.stress.values.mapNotNull { it.margin }.minOrNull()
            when (this) {
                Axial -> axial
                Shear -> shear
                Tension -> stress(StressKind.Tension)
                ShearStress -> stress(StressKind.Shear)
                Equivalent -> stress(StressKind.Equivalent)
                Margin -> margin
                Utilization, Critical -> utilization?.times(100)?.takeIf(Double::isFinite)
                Preload -> joint?.preload?.remaining?.target
            }
        }
    }
}
