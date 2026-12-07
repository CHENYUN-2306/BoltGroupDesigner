package com.chenyun.boltgroupdesigner.domain.calculation

import com.chenyun.boltgroupdesigner.domain.model.Connection
import com.chenyun.boltgroupdesigner.domain.model.SectionProperties
import kotlin.math.abs

enum class CheckState(val label: String) {
    Pass("满足"), Fail("不满足"), Missing("缺少参数"), NotRun("未计算"), Inapplicable("模型不适用"),
    Unverified("数据待核实"), NotSelected("不属于当前连接形式"), Unsupported("尚未实现")
}

data class EngineeringCheck(
    val name: String, val formula: String, val unit: String, val state: CheckState,
    val value: Double? = null, val limit: Double? = null, val location: String = "",
    val explanation: String = "", val required: Boolean = true, val suggestion: String = "",
    val inputs: Map<String, Double> = emptyMap(), val source: String = "简化力学模型 / 用户输入",
) {
    val utilization get() = if (value != null && limit != null && limit > 0) (value / limit).takeIf(Double::isFinite) else null
    val margin get() = if (value != null && value > 0 && limit != null) (limit / value).takeIf(Double::isFinite) else null
}

data class LayerCheckInput(
    val name: String, val thickness: Double?, val modulus: Double?, val effectiveArea: Double?,
    val bearingForce: Double?, val bearingAllow: Double?, val width: Double?, val holeWidths: List<Double>?,
    val sectionForce: Double?, val netAllow: Double?, val ligament: Double?, val tearAllow: Double?,
    val poisson: Double? = null,
)

data class JointDesignInput(
    val connection: Connection, val diameter: Double, val pitch: Double, val sections: SectionProperties,
    val preloadInput: PreloadInput?, val boltDirect: Double?, val memberDirect: Double?,
    val boltSegments: List<ElasticSegment>, val layers: List<LayerCheckInput>,
    val tensionAllow: Double?, val shearAllow: Double?, val combinedAllow: Double?,
    val planes: Int, val equalPlanes: Boolean, val coaxial: Boolean, val friction: Double?, val faces: Int?,
    val externalThreadArea: Double?, val internalThreadArea: Double?, val externalThreadAllow: Double?,
    val internalThreadAllow: Double?, val fatigueMin: Double?, val fatigueMax: Double?,
    val assemblyProblems: List<String>, val preloadRequested: Boolean = preloadInput != null,
    val memberConeRequested: Boolean = false, val memberDirectRequested: Boolean = false,
)

data class JointResult(
    val checks: List<EngineeringCheck>, val preload: PreloadResult?, val boltStiffness: StiffnessResult?,
    val memberStiffness: StiffnessResult?, val ratio: Double?, val contact: ContactPoint?,
    val strengthContact: ContactPoint?, val slip: SlipResult?, val operatingContact: ContactPoint? = null,
) {
    val status get() = when {
        checks.any { it.required && it.state == CheckState.Fail } -> "存在不满足项"
        checks.any { it.required && it.state != CheckState.Pass } || checks.none { it.required } -> "校核不完整"
        else -> "所选模型及校核项目满足要求"
    }
}

object DesignCheckEngine {
    fun evaluate(input: JointDesignInput, spatial: SpatialResult): JointResult = with(input) {
        val checks = mutableListOf<EngineeringCheck>()
        fun report(name: String, formula: String, unit: String, state: CheckState, explanation: String,
                   location: String = "", required: Boolean = true, value: Double? = null, limit: Double? = null,
                   suggestion: String = "", inputs: Map<String, Double> = emptyMap()) {
            checks += EngineeringCheck(name, formula, unit, state, value, limit, location, explanation, required,
                suggestion, inputs)
        }
        fun compare(name: String, formula: String, value: Double?, limit: Double?, location: String,
                    description: String, suggestion: String, inputs: Map<String, Double> = emptyMap()) {
            val state = when {
                value == null -> CheckState.Missing
                limit == null || !limit.isFinite() || limit <= 0 -> CheckState.Missing
                value <= limit -> CheckState.Pass
                else -> CheckState.Fail
            }
            report(name, formula, "MPa", state, description, location, value = value, limit = limit,
                suggestion = suggestion, inputs = inputs)
        }
        val f = spatial.trace.transformation.input.force
        val m = spatial.trace.transformation.centroidMoment
        val frictionJoint = connection == Connection.Friction
        if (assemblyProblems.isNotEmpty()) report("连接结构", "装配一致性", "", CheckState.Missing,
            assemblyProblems.joinToString("；"))
        val preloadAttempt = preloadInput?.let { runCatching { PreloadCalculator.calculate(it, sections.tensionArea, diameter) } }
        val preload = preloadAttempt?.getOrNull()
        if ((preloadRequested || frictionJoint) && preload == null)
            report("预紧力", "FV / K", "N", CheckState.Missing, preloadAttempt?.exceptionOrNull()?.message ?: "请补全预紧力参数。")
        val bolt = runCatching { JointStiffnessCalculator.stiffness(boltDirect, boltSegments) }.getOrNull()
        val members = layers.mapNotNull { layer ->
            val (t,e,a) = listOf(layer.thickness, layer.modulus, layer.effectiveArea)
            if (t != null && e != null && a != null) ElasticSegment(layer.name,t,e,a) else null
        }
        val member = if (memberConeRequested) null else runCatching {
            JointStiffnessCalculator.stiffness(memberDirect, members.takeIf { !memberDirectRequested && it.size == layers.size }.orEmpty())
        }.getOrNull()
        val ratio = if (bolt != null && member != null) runCatching {
            JointStiffnessCalculator.ratio(bolt.value, member.value)
        }.getOrNull() else null
        val canContact = spatial.balanced && spatial.bolts.size == 1 && coaxial &&
            f.z >= 0 && m.x == 0.0 && m.y == 0.0
        fun contact(load: Double, axial: Double = f.z) = if (canContact && ratio != null)
            runCatching { JointContactSolver.coaxial(load, ratio, axial) }.getOrNull() else null
        val low = preload?.remaining?.min?.let { contact(it) }
        val operating = preload?.remaining?.target?.let { contact(it) }
        val high = preload?.remaining?.max?.let { contact(it) }
        val active = preloadRequested || frictionJoint
        report("接触面分离", "FK=FV−(1−C)FA", "N", when {
            !active -> CheckState.NotSelected
            memberConeRequested -> CheckState.Unsupported
            !canContact -> CheckState.Inapplicable
            low == null -> CheckState.Missing
            low.state == ContactState.Closed -> CheckState.Pass
            else -> CheckState.Fail
        }, when {
            !active -> "当前采用未预紧的空间分配模型。"
            memberConeRequested -> "压力锥模型等待验证。"
            !canContact -> "仅支持单个理想同轴连接。复杂螺栓组的非线性接触与压向外载荷未开放。"
            low == null -> "需要有效预紧力与两侧刚度。"
            else -> "${low.state.label}。采用最小剩余预紧力，分离临界外载荷 ${low.separationLoad} N。"
        }, "单螺栓", required = active, value = low?.clamp,
            suggestion = "检查预紧力、接触刚度、载荷引入位置及连接布置。")
        val slip = if (frictionJoint && low != null && faces == 1 && m.z == 0.0 && friction != null)
            runCatching { SlipResistanceCalculator.singleFace(low.clamp, requireNotNull(friction), f.x, f.y) }.getOrNull()
        else null
        report("连接面滑移", "R=μFK，η=V/R", "N", when {
            !frictionJoint -> CheckState.NotSelected
            m.z != 0.0 || (faces != null && faces > 1) -> CheckState.Unsupported
            slip == null -> CheckState.Missing
            slip.state == SlipState.Before || (slip.demand == 0.0 && slip.resistance == 0.0) -> CheckState.Pass
            else -> CheckState.Fail
        }, slip?.state?.label ?: if (frictionJoint) "需要单一有效传力面、纯平移及最小夹紧力。多面路径与摩擦扭矩联合平衡未实现。" else "当前连接形式不计摩擦传力。",
            "有效摩擦面", frictionJoint, slip?.demand, slip?.resistance, "检查预紧力、摩擦条件及实际传力路径。")
        val loadStateKnown = spatial.balanced && (!frictionJoint || slip?.state == SlipState.Before)
        val shearPeak = spatial.peak { it.shear.magnitude }
        val shearForce = if (loadStateKnown) if (frictionJoint) 0.0 else shearPeak?.value ?: 0.0 else null
        val pull = spatial.peak { it.axial.total }
        val boltForce = if (!spatial.balanced) null else if (active) high?.let { maxOf(it.bolt, requireNotNull(preload).initial.max) }
            else if (spatial.hasCompression) null else pull?.value ?: 0.0
        val sigma = boltForce?.let { runCatching { NominalStrength.tension(it, sections.tensionArea) }.getOrNull() }
        val tau = shearForce?.let { runCatching { NominalStrength.shear(it, sections.shearArea, planes, equalPlanes) }.getOrNull() }
        val pullPosition = if (active) "单螺栓" else pull?.numbers?.joinToString().orEmpty()
        val shearPosition = if (frictionJoint) "滑移前摩擦传力" else shearPeak?.numbers?.joinToString().orEmpty()
        compare("螺栓拉伸", "σ=Fb/As", sigma, tensionAllow, pullPosition,
            "强度取装配最大与最大剩余预紧工况运行螺栓力的较大者。未预紧模型使用可适用的拉向需求。",
            "检查有效截面积、数量或材料。", mapOf("As mm²" to sections.tensionArea) + listOfNotNull(boltForce?.let { "Fb N" to it }))
        compare("螺栓剪切", "τ=V/(m·A)", tau, shearAllow, shearPosition,
            if (frictionJoint) "仅在确认为滑移前时取杆部剪力为零。滑移后承压未建立。" else "多剪切面要求均匀分担。",
            "检查剪切面位置、规格和载荷分配。", mapOf("A mm²" to sections.shearArea, "m" to planes.toDouble()) +
                listOfNotNull(shearForce?.let { "V N" to it }))
        val combinations = if (sections.sameMaterialSection && abs(sections.tensionArea - sections.shearArea) <= 1e-12 * sections.shearArea &&
            sigma != null && tau != null) {
            if (active) listOf(NominalStrength.combined(sigma, tau) to "单螺栓")
            else spatial.bolts.map { b ->
                NominalStrength.combined(b.axial.total.coerceAtLeast(0.0) / sections.tensionArea,
                    NominalStrength.shear(b.shear.magnitude, sections.shearArea, planes, equalPlanes)) to b.number.toString()
            }
        } else emptyList()
        val combo = combinations.maxOfOrNull { it.first }?.takeIf { it.isFinite() }
        val comboPositions = combinations.filter { combo != null && abs(it.first - combo) <= 1e-9 * combo }
            .joinToString { it.second }
        compare("拉剪组合", "√(σ²+3τ²)", combo, combinedAllow, comboPositions,
            "仅同一有效截面、无未解决载荷分配时报告名义材料指标。未计装配扭转应力。",
            "检查同一截面处的拉剪需求。")
        layers.forEach { layer ->
            val t = layer.thickness
            val v = if (loadStateKnown && !frictionJoint) layer.bearingForce else null
            fun nominal(block: () -> Double) = runCatching(block).getOrNull()
            if (!frictionJoint) {
                compare("孔壁挤压", "p=V/(d·t)", if (t != null && v != null) nominal { NominalStrength.bearing(v, diameter, t) } else null,
                    layer.bearingAllow, layer.name, "单板最不利单孔实际力，名义平均应力。",
                    "检查板厚、孔径、材料与实际传力。")
                compare("边缘撕裂", "τ=V/(2·t·l)", if (t != null && v != null && layer.ligament != null)
                    nominal { NominalStrength.tear(v,t,layer.ligament) } else null, layer.tearAllow, layer.name,
                    "沿实际载荷方向量取有效韧带。仅理想双剪切路径，块体剪切未实现。", "检查端距、边距及板厚。")
            }
            compare("板净截面", "σ=F/[t·(b−Σdh)]",
                if (loadStateKnown && t != null && layer.sectionForce != null && layer.width != null && layer.holeWidths != null)
                    nominal { NominalStrength.net(layer.sectionForce,layer.width,t,layer.holeWidths) } else null,
                layer.netAllow, layer.name, "仅直线净截面。输入实际截面力及穿过截面的有效孔宽。",
                "检查板宽、板厚或调整孔位。")
        }
        if (layers.isEmpty()) report("板件校核", "逐层实际传力", "MPa", CheckState.Missing, "请填写各层连接板及实际受力。")
        listOf(Triple("外螺纹脱扣",externalThreadArea,externalThreadAllow), Triple("内螺纹脱扣",internalThreadArea,internalThreadAllow))
            .forEach { (name,area,limit) ->
                compare(name, "τ=Fb/Athread", if (boltForce != null && area != null)
                    runCatching { NominalStrength.stripping(boltForce,area) }.getOrNull() else null,
                    limit, pullPosition, "有效抗剪面积与许用值均来自用户验证输入。", "检查啮合长度、材料和内外螺纹尺寸。")
            }
        val maxCycle = fatigueMax?.let { preload?.remaining?.min?.let { p -> contact(p,it) } }
        val minCycle = fatigueMin?.let { preload?.remaining?.min?.let { p -> contact(p,it) } }
        val screen = if (fatigueMax != null && fatigueMin != null && fatigueMax >= fatigueMin &&
            maxCycle?.state == ContactState.Closed && minCycle?.state == ContactState.Closed) {
            val p = requireNotNull(preload).remaining.target
            val maxStress = contact(p, fatigueMax)?.bolt?.div(sections.tensionArea)
            val minStress = contact(p, fatigueMin)?.bolt?.div(sections.tensionArea)
            if (maxStress != null && minStress != null) runCatching { NominalStrength.fatigue(maxStress,minStress) }.getOrNull() else null
        } else null
        report("疲劳筛查", "σa=(σmax−σmin)/2", "MPa",
            if (screen != null) CheckState.NotRun else if (fatigueMin != null && fatigueMax != null) CheckState.Inapplicable else CheckState.Missing,
            if (screen == null) "需有效循环上下限，全循环须保持接触，仅适用理想同轴连接。"
            else "应力幅为计算值，平均应力 ${screen.second} MPa。未输入疲劳曲线，不预测寿命。",
            required = false, value = screen?.first)
        JointResult(checks, preload, bolt, member, ratio, low, high, slip, operating)
    }
}
