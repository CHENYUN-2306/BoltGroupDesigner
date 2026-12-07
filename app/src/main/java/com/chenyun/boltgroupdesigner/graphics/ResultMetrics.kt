package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.ui.graphics.Color
import com.chenyun.boltgroupdesigner.domain.calculation.SpatialBolt
import com.chenyun.boltgroupdesigner.domain.calculation.StressKind
import kotlin.math.abs

enum class ResultMetric(val label: String, val unit: String) {
    Shear("剪力", "N"), Axial("轴向载荷", "N"), Tension("名义拉应力", "MPa"),
    ShearStress("名义剪应力", "MPa"), Equivalent("适用组合应力", "MPa"), Utilization("最大利用率", "%");

    fun value(bolt: SpatialBolt): Double? = when (this) {
        Shear -> bolt.shear.magnitude
        Axial -> bolt.axial.total
        Tension -> bolt.stress.getValue(StressKind.Tension).stress
        ShearStress -> bolt.shear.stress
        Equivalent -> bolt.stress.getValue(StressKind.Equivalent).takeIf { it.evaluable }?.stress
        Utilization -> bolt.maxUtilization?.times(100.0)
    }

    fun color(value: Double?, max: Double): Color = when {
        value == null -> Color(0xFF85858B)
        this == Axial -> when {
            value > 0 -> Color(0xFFCC332C)
            value < 0 -> Color(0xFF245B99)
            else -> Color(0xFF85858B)
        }
        this == Utilization -> when {
            value < 80 -> Color(0xFF218445)
            value <= 100 -> Color(0xFFBA5D00)
            else -> Color(0xFFCC332C)
        }
        max <= 0 -> Color(0xFF85858B)
        abs(value) >= max * (1 - 1e-9) -> Color(0xFFCC332C)
        abs(value) / max >= 2.0 / 3 -> Color(0xFFEC7800)
        abs(value) / max >= 1.0 / 3 -> Color(0xFFCCAA00)
        else -> Color(0xFF218445)
    }

    val legend get() = when (this) {
        Axial -> "红色拉向 · 蓝色压向需求 · 灰色为零"
        Utilization -> "绿 <80% · 橙 80–100% · 红 >100% · 灰 未完成。阈值仅用于显示。"
        else -> "绿 低 · 黄 中 · 橙 高 · 红 最大（并列同色）· 灰 无数据或无载荷。颜色只表示相对大小。"
    }
}
