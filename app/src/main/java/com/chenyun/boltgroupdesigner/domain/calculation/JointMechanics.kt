package com.chenyun.boltgroupdesigner.domain.calculation

import kotlin.math.*

enum class PreloadMode(val label: String) {
    Direct("目标预紧力"), Stress("目标预紧应力"), Strength("材料强度 × 系数"), Torque("由拧紧扭矩反算")
}

data class PreloadInput(
    val mode: PreloadMode, val target: Double, val errorFraction: Double = 0.0,
    val lossFraction: Double = 0.0, val min: Double? = null, val max: Double? = null,
    val coefficient: Double? = null, val nutFactor: Double? = null,
)

data class LoadRange(val min: Double, val target: Double, val max: Double) {
    fun scale(factor: Double) = LoadRange(min * factor, target * factor, max * factor)
}

data class PreloadResult(val initial: LoadRange, val remaining: LoadRange, val torque: LoadRange?)

private fun positive(value: Double) = value.isFinite() && value > 0
private fun nonnegative(value: Double) = value.isFinite() && value >= 0

object PreloadCalculator {
    fun calculate(input: PreloadInput, area: Double, diameter: Double): PreloadResult {
        require(positive(area) && positive(diameter) && positive(input.target)) { "预紧输入、面积和直径必须为有限正数" }
        require(input.errorFraction in 0.0..1.0 && input.lossFraction in 0.0..1.0) { "误差与损失比例应为 0–1" }
        val k = input.nutFactor
        require(k == null || positive(k)) { "K 必须为有限正数" }
        val target = when (input.mode) {
            PreloadMode.Direct -> input.target
            PreloadMode.Stress -> input.target * area
            PreloadMode.Strength -> {
                val factor = input.coefficient ?: error("请输入材料预紧系数 α")
                require(factor > 0 && factor <= 1) { "α 应大于 0 且不大于 1" }
                input.target * factor * area
            }
            PreloadMode.Torque -> input.target / ((k ?: error("反算预紧力需要扭矩系数 K")) * diameter)
        }
        require(positive(target)) { "目标预紧力超出数值范围" }
        val low = input.min ?: target * (1 - input.errorFraction)
        val high = input.max ?: target * (1 + input.errorFraction)
        require(nonnegative(low) && positive(high) && low <= target && target <= high) { "预紧上下限必须包含目标值" }
        val initial = LoadRange(low, target, high)
        val torque = k?.let { initial.scale(it * diameter) }
        require(torque == null || listOf(torque.min, torque.target, torque.max).all(::nonnegative)) { "扭矩超出数值范围" }
        return PreloadResult(initial, initial.scale(1 - input.lossFraction), torque)
    }
}

data class ElasticSegment(val name: String, val length: Double, val modulus: Double, val area: Double) {
    val flexibility get() = length / modulus / area
}

data class StiffnessResult(val value: Double, val segments: List<ElasticSegment>) {
    val flexibility get() = 1 / value
}

object JointStiffnessCalculator {
    fun stiffness(direct: Double?, segments: List<ElasticSegment>): StiffnessResult {
        if (direct != null) {
            require(positive(direct) && positive(1 / direct)) { "直接刚度必须为有限正数" }
            return StiffnessResult(direct, emptyList())
        }
        require(segments.isNotEmpty() && segments.all { positive(it.length) && positive(it.modulus) && positive(it.area) }) {
            "每个弹性段需要有效长度、弹性模量和有效面积"
        }
        val value = 1 / segments.sumOf { it.flexibility }
        require(positive(value)) { "串联刚度超出数值范围" }
        return StiffnessResult(value, segments)
    }

    fun ratio(bolt: Double, member: Double): Double {
        require(positive(bolt) && positive(member)) { "螺栓和连接件刚度必须为有限正数" }
        val normalized = max(bolt, member)
        val value = (bolt / normalized) / (bolt / normalized + member / normalized)
        require(value > 0 && value < 1) { "刚度比超出数值分辨范围" }
        return value
    }
}

enum class ContactState(val label: String) { Closed("未分离"), Critical("分离临界"), Open("理想同轴连接已分离") }
data class ContactPoint(val external: Double, val bolt: Double, val clamp: Double, val separationLoad: Double,
    val state: ContactState) {
    val balanceResidual get() = bolt - clamp - external
}

object JointContactSolver {
    /** The input must represent a single, ideal coaxial bolt under tensile or zero external axial force. */
    fun coaxial(preload: Double, ratio: Double, tension: Double): ContactPoint {
        require(nonnegative(preload) && nonnegative(tension) && ratio > 0 && ratio < 1) { "同轴接触模型要求非负预紧和拉向载荷" }
        val threshold = preload / (1 - ratio)
        require(threshold.isFinite()) { "分离临界载荷超出数值范围" }
        val point = when {
            tension < threshold -> ContactPoint(tension, preload + ratio * tension,
                (preload - (1 - ratio) * tension).coerceAtLeast(0.0), threshold, ContactState.Closed)
            tension == threshold -> ContactPoint(tension, tension, 0.0, threshold, ContactState.Critical)
            else -> ContactPoint(tension, tension, 0.0, threshold, ContactState.Open)
        }
        require(point.bolt.isFinite() && point.clamp.isFinite() &&
            abs(point.balanceResidual) <= 1e-8 + 1e-9 * max(preload, tension)) { "轴向平衡验证失败" }
        return point
    }
}

enum class SlipState(val label: String) { Before("滑移前"), Critical("达到滑移临界"), After("超过滑移容量 · 滑移后未建模") }
data class SlipResult(val demand: Double, val resistance: Double, val state: SlipState)

object SlipResistanceCalculator {
    fun singleFace(clamp: Double, coefficient: Double, fx: Double, fy: Double): SlipResult {
        require(nonnegative(clamp) && nonnegative(coefficient) && fx.isFinite() && fy.isFinite()) { "摩擦参数或载荷无效" }
        val capacity = clamp * coefficient
        val demand = hypot(fx, fy)
        require(capacity.isFinite() && demand.isFinite()) { "抗滑移结果超出数值范围" }
        val tolerance = 1e-9 * max(capacity, demand)
        val state = when {
            demand < capacity - tolerance -> SlipState.Before
            demand > capacity + tolerance -> SlipState.After
            else -> SlipState.Critical
        }
        return SlipResult(demand, capacity, state)
    }
}

object NominalStrength {
    private fun quotient(load: Double, area: Double): Double {
        require(nonnegative(load) && positive(area)) { "载荷或有效面积无效" }
        return (load / area).also { require(it.isFinite()) { "名义应力超出数值范围" } }
    }

    fun tension(force: Double, area: Double) = quotient(force, area)
    fun shear(force: Double, area: Double, planes: Int, equalPlanes: Boolean): Double {
        require(planes in 1..20 && (planes == 1 || equalPlanes)) { "多剪切面必须核实相同面积与均匀分担" }
        return quotient(force / planes, area)
    }
    fun combined(sigma: Double, tau: Double) = hypot(sigma, sqrt(3.0) * tau)
    fun bearing(force: Double, diameter: Double, thickness: Double): Double {
        require(positive(diameter) && positive(thickness)) { "承压直径与板厚须为有限正数" }
        return quotient(force, diameter * thickness)
    }
    fun netArea(width: Double, thickness: Double, holes: List<Double>): Double {
        require(positive(width) && positive(thickness) && holes.all(::positive)) { "净截面尺寸无效" }
        return ((width - holes.sum()) * thickness).also { require(positive(it)) { "直线净截面面积必须大于零" } }
    }
    fun net(force: Double, width: Double, thickness: Double, holes: List<Double>) = quotient(force, netArea(width, thickness, holes))
    fun tearArea(thickness: Double, ligament: Double): Double {
        require(positive(thickness) && positive(ligament)) { "板厚与有效韧带必须为有限正数" }
        return (2 * thickness * ligament).also { require(positive(it)) }
    }
    fun tear(force: Double, thickness: Double, ligament: Double) = quotient(force, tearArea(thickness, ligament))
    fun stripping(force: Double, verifiedEffectiveArea: Double) = quotient(force, verifiedEffectiveArea)
    fun fatigue(maximum: Double, minimum: Double): Pair<Double, Double> {
        require(nonnegative(minimum) && nonnegative(maximum) && maximum >= minimum) { "疲劳循环上下限无效" }
        return (maximum - minimum) / 2 to minimum / 2 + maximum / 2
    }
}
