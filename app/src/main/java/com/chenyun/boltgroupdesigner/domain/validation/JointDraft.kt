package com.chenyun.boltgroupdesigner.domain.validation

import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import kotlin.math.PI

enum class JointUnit { Length, Force, Moment, Area, Stress, Stiffness, Scalar, Text, Count }
enum class JointField(val label: String, val type: JointUnit) {
    BoltDiameter("自定义公称直径", JointUnit.Length), Pitch("自定义螺距", JointUnit.Length),
    AllowableMode("许用模式", JointUnit.Text), SafetyFactor("安全系数", JointUnit.Scalar),
    BoltSource("螺栓规格来源", JointUnit.Text), BoltMaterial("螺栓材料及状态", JointUnit.Text),
    NutMaterial("螺母或内螺纹材料及状态", JointUnit.Text),
    Total("螺栓公称总长度", JointUnit.Length), Shank("光杆长度", JointUnit.Length),
    Thread("螺纹长度", JointUnit.Length), Grip("夹紧长度", JointUnit.Length),
    Hole("螺栓孔直径", JointUnit.Length), Nut("螺母高度", JointUnit.Length), Engage("有效啮合长度", JointUnit.Length),
    WasherInner("垫圈内径", JointUnit.Length), WasherOuter("垫圈外径", JointUnit.Length), WasherThickness("垫圈厚度", JointUnit.Length),
    Washers("垫圈数量", JointUnit.Count), RequiredEdge("用户要求的最小中心边距", JointUnit.Length),
    EndDistance("实际载荷方向孔中心至端部距离", JointUnit.Length),
    BoltE("螺栓弹性模量", JointUnit.Stress), BoltPoisson("螺栓泊松比", JointUnit.Scalar),
    EffectiveShank("光杆受拉等效长度", JointUnit.Length), EffectiveThread("螺纹受拉等效长度", JointUnit.Length),
    HeadEquivalent("头部等效长度", JointUnit.Length), NutEquivalent("螺母或内螺纹等效长度", JointUnit.Length),
    BoltK("直接输入螺栓刚度", JointUnit.Stiffness), MemberK("直接输入连接件刚度", JointUnit.Stiffness),
    PreloadTarget("预紧输入", JointUnit.Force), Error("装配误差比例 (0–1)", JointUnit.Scalar),
    Loss("运行预紧损失比例 (0–1)", JointUnit.Scalar), Minimum("装配预紧下限", JointUnit.Force),
    Maximum("装配预紧上限", JointUnit.Force), Factor("材料预紧系数 α", JointUnit.Scalar),
    NutFactor("扭矩系数 K", JointUnit.Scalar), Friction("摩擦系数 μ", JointUnit.Scalar),
    Faces("有效摩擦面数量", JointUnit.Count), Planes("有效剪切面数量", JointUnit.Count),
    ExternalArea("外螺纹有效抗剪面积", JointUnit.Area), InternalArea("内螺纹有效抗剪面积", JointUnit.Area),
    ThreadSource("内外螺纹有效面积来源", JointUnit.Text),
    ExternalAllow("外螺纹许用剪应力", JointUnit.Stress), InternalAllow("内螺纹许用剪应力", JointUnit.Stress),
    FatigueMin("最小运行轴向载荷", JointUnit.Force), FatigueMax("最大运行轴向载荷", JointUnit.Force),
}

enum class LayerField(val label: String, val type: JointUnit) {
    Material("材料与状态", JointUnit.Text), Thickness("层厚", JointUnit.Length), Modulus("弹性模量", JointUnit.Stress),
    Poisson("泊松比", JointUnit.Scalar), EffectiveArea("有效受压面积", JointUnit.Area),
    BearingForce("该层最不利单孔作用力", JointUnit.Force), BearingAllow("许用名义承压", JointUnit.Stress),
    Width("直线净截面板宽", JointUnit.Length), HoleWidths("该直线截面孔宽（逗号分隔，无孔填 0）", JointUnit.Length),
    SectionForce("实际截面内力", JointUnit.Force), NetAllow("许用净截面应力", JointUnit.Stress),
    Ligament("沿载荷方向有效韧带", JointUnit.Length), TearAllow("许用撕裂路径剪应力", JointUnit.Stress),
}

enum class FastenerEnd(val label: String) { Nut("螺栓与螺母"), Tapped("螺栓与螺纹孔") }
enum class MemberModel(val label: String) { Direct("已知刚度"), Area("分层有效受压面积"), Cone("压力锥 · 待验证") }

data class JointDraft(
    val values: Map<JointField, String> = emptyMap(), val layers: List<Map<LayerField, String>> = emptyList(),
    val end: FastenerEnd = FastenerEnd.Nut, val preloadEnabled: Boolean = false,
    val preloadMode: PreloadMode = PreloadMode.Direct, val memberModel: MemberModel = MemberModel.Area,
    val equalPlanes: Boolean = false, val coaxial: Boolean = false, val customBolt: Boolean = false,
    val pitchIndex: Int = 0,
) {
    operator fun get(field: JointField) = values[field].orEmpty()
    fun with(field: JointField, value: String) = copy(values = values + (field to value))
    fun type(field: JointField) = if (field != JointField.PreloadTarget) field.type else when (preloadMode) {
        PreloadMode.Direct -> JointUnit.Force
        PreloadMode.Stress, PreloadMode.Strength -> JointUnit.Stress
        PreloadMode.Torque -> JointUnit.Moment
    }
    fun converted(type: JointUnit, convert: (String) -> String) = copy(
        values = values.mapValues { (key,v) -> if (type(key) == type) convert(v) else v },
        layers = layers.map { layer -> layer.mapValues { (key,v) ->
            when {
                key.type != type -> v
                key == LayerField.HoleWidths -> v.split(',', '，').joinToString(",") { convert(it) }
                else -> convert(v)
            }
        } },
    )
}

fun DesignInput.unitText(type: JointUnit) = when (type) {
    JointUnit.Length -> lengthUnit.label
    JointUnit.Force -> forceUnit.label
    JointUnit.Moment -> momentUnit.label
    JointUnit.Area -> "mm²"
    JointUnit.Stress -> "MPa"
    JointUnit.Stiffness -> "N/mm"
    else -> ""
}

data class BoltDimensions(val diameter: Double, val pitch: Double) {
    val shankArea get() = PI * diameter * diameter / 4
    val tensionArea get() = PI * (diameter - .9382 * pitch).let { it * it } / 4
}

data class JointAssembly(
    val dimensions: BoltDimensions, val total: Double?, val shank: Double?, val thread: Double?,
    val grip: Double?, val hole: Double?, val nut: Double?, val engage: Double?, val washerInner: Double?,
    val washerOuter: Double?, val washerThickness: Double?, val washers: Int?,
    val layers: List<LayerCheckInput>, val endDistance: Double? = null,
    val end: FastenerEnd = FastenerEnd.Nut,
)

class JointInputReader(private val draft: DesignInput) {
    private val j = draft.joint
    val problems = mutableListOf<String>()

    private fun value(raw: String, unit: JointUnit, label: String, zero: Boolean): Double? {
        if (raw.isBlank()) return null
        val scale = when (unit) {
            JointUnit.Length -> draft.lengthUnit.factor
            JointUnit.Force -> draft.forceUnit.factor
            JointUnit.Moment -> draft.momentUnit.factor
            else -> 1.0
        }
        val n = raw.trim().toBigDecimalOrNull()?.toDouble()?.times(scale)
        if (n == null || !n.isFinite() || (if (zero) n < 0 else n <= 0) || n > 1e12 ||
            (unit == JointUnit.Count && n != n.toInt().toDouble())) {
            problems += "$label 数值无效"
            return null
        }
        return n
    }
    fun field(key: JointField, zero: Boolean = false) = value(j[key], j.type(key), key.label, zero)
    fun dimensions(default: BoltDimensions): BoltDimensions? {
        if (!j.customBolt) return default
        val dia = field(JointField.BoltDiameter)
        val pitch = field(JointField.Pitch)
        if (dia == null || pitch == null || dia <= pitch || dia > 10000 || j[JointField.BoltSource].isBlank()) {
            return null
        }
        return BoltDimensions(dia, pitch)
    }

    private fun readLayer(i: Int, entries: Map<LayerField,String>): LayerCheckInput {
        fun read(key: LayerField, zero: Boolean = false) =
            value(entries[key].orEmpty(), key.type, "第 ${i+1} 层 ${key.label}",zero)
        val holes = entries[LayerField.HoleWidths]?.takeIf(String::isNotBlank)?.let { raw ->
            if (raw.trim() == "0") emptyList() else {
                val list = raw.split(',', '，').map { piece ->
                    value(piece,JointUnit.Length,"第 ${i+1} 层孔宽",false)
                }
                if (list.any { it == null } || list.isEmpty()) {
                    problems += "第 ${i+1} 层孔宽列表无效"
                    null
                } else list.filterNotNull()
            }
        }
        val poisson = read(LayerField.Poisson,true)
        if (poisson != null && poisson >= .5) problems += "第 ${i+1} 层泊松比须小于 0.5"
        return LayerCheckInput("第 ${i+1} 层 ${entries[LayerField.Material].orEmpty()}".trim(),
            read(LayerField.Thickness),read(LayerField.Modulus),read(LayerField.EffectiveArea),
            read(LayerField.BearingForce,true),read(LayerField.BearingAllow),read(LayerField.Width),holes,
            read(LayerField.SectionForce,true),read(LayerField.NetAllow),read(LayerField.Ligament),read(LayerField.TearAllow),poisson)
    }

    fun assembly(dimensions: BoltDimensions) = JointAssembly(dimensions, field(JointField.Total),
        field(JointField.Shank, true), field(JointField.Thread), field(JointField.Grip), field(JointField.Hole),
        field(JointField.Nut), field(JointField.Engage), field(JointField.WasherInner), field(JointField.WasherOuter),
        field(JointField.WasherThickness), field(JointField.Washers,true)?.toInt(),
        j.layers.mapIndexed(::readLayer), field(JointField.EndDistance), j.end)

    fun design(geometry: Geometry, dims: BoltDimensions, sections: SectionProperties, limits: AllowableStresses): JointDesignInput {
        val a = assembly(dims)
        val active = j.preloadEnabled || draft.connection == Connection.Friction
        val requiredEdge = field(JointField.RequiredEdge)
        val bore = a.hole
        val grip = a.grip
        val total = a.total
        val engagement = a.engage
        val head = field(JointField.HeadEquivalent)
        val nutEquivalent = field(JointField.NutEquivalent)
        val E = field(JointField.BoltE)
        val boltPoisson = field(JointField.BoltPoisson, true)
        val segmentShank = field(JointField.EffectiveShank)
        val segmentThread = field(JointField.EffectiveThread)
        val stacked = a.layers.mapNotNull { it.thickness }
        if (bore != null) {
            if (bore < dims.diameter) problems += "通孔直径小于螺栓公称直径"
            if (geometry.edge <= bore / 2) problems += "包络板边存在外露或零净距螺栓孔"
            if (geometry.points.indices.any { i -> (0 until i).any { k -> geometry.points[i].distance(geometry.points[k]) <= bore } })
                problems += "螺栓孔相碰或重叠"
            if (a.endDistance != null && a.endDistance <= bore / 2) problems += "端部孔有效韧带不足"
        }
        if (requiredEdge != null && geometry.edge < requiredEdge) problems += "中心边距小于用户要求"
        if (boltPoisson != null && boltPoisson >= .5) problems += "螺栓泊松比须小于 0.5"
        if (total != null && grip != null && engagement != null && total < grip + engagement)
            problems += "螺栓长度不足以覆盖夹紧段和啮合段"
        if (a.shank != null && a.thread != null && total != null && a.shank + a.thread > total * (1 + 1e-9))
            problems += "光杆和螺纹长度之和超过公称长度"
        if (a.thread != null && engagement != null && engagement > a.thread) problems += "啮合长度超过螺纹长度"
        if (j.end == FastenerEnd.Nut && a.nut != null && engagement != null && engagement > a.nut)
            problems += "啮合长度超过螺母高度"
        if (a.washers != null && a.washers !in 0..20) problems += "垫圈数量须为 0–20"
        if ((a.washers ?: 0) > 0 && listOf(a.washerInner,a.washerOuter,a.washerThickness).any { it == null })
            problems += "请填写使用的垫圈尺寸"
        if (a.washerInner != null && a.washerInner < dims.diameter) problems += "垫圈内径小于螺栓直径"
        if (a.washerOuter != null && a.washerInner != null && a.washerOuter <= a.washerInner)
            problems += "垫圈外径必须大于内径"
        if (a.washerOuter != null && bore != null && a.washerOuter <= bore) problems += "垫圈外径须大于通孔直径"
        if (grip != null && stacked.isNotEmpty() && stacked.size == a.layers.size && a.washers != null) {
            val sum = stacked.sum() + a.washers * (a.washerThickness ?: 0.0)
            if (kotlin.math.abs(grip-sum) > 1e-6 + 1e-7*grip) problems += "夹紧长度须与夹紧层及垫圈总厚一致"
        }
        if (active && (total == null || grip == null || engagement == null || bore == null))
            problems += "完整装配校核需要螺栓长度、夹紧长度、啮合长度和孔径"
        val target = field(JointField.PreloadTarget)
        val error = field(JointField.Error,true)
        val loss = field(JointField.Loss,true)
        val low = field(JointField.Minimum,true)
        val high = field(JointField.Maximum)
        val factor = field(JointField.Factor)
        val k = field(JointField.NutFactor)
        val preload = if (active && target != null) PreloadInput(j.preloadMode,target,error ?: 0.0,loss ?: 0.0,low,high,factor,k) else null
        val segments = if (E != null && (segmentShank != null || segmentThread != null))
            listOfNotNull(segmentShank?.let { ElasticSegment("光杆",it,E,dims.shankArea) },
                segmentThread?.let { ElasticSegment("螺纹",it,E,sections.tensionArea) },
                head?.let { ElasticSegment("头部等效段",it,E,dims.shankArea) },
                nutEquivalent?.let { ElasticSegment("螺母或内螺纹等效段",it,E,sections.tensionArea) })
        else emptyList()
        val externalArea = field(JointField.ExternalArea)
        val internalArea = field(JointField.InternalArea)
        if ((externalArea != null || internalArea != null) && (j[JointField.ThreadSource].isBlank() || engagement == null))
            problems += "螺纹脱扣需要有效啮合长度及面积来源"
        val threadAllowed = engagement != null && j[JointField.ThreadSource].isNotBlank()
        return JointDesignInput(draft.connection,dims.diameter,dims.pitch,sections,preload,field(JointField.BoltK),
            if (j.memberModel == MemberModel.Direct) field(JointField.MemberK) else null,segments,a.layers,
            limits.tension,limits.shear,limits.equivalent,field(JointField.Planes)?.toInt() ?: 1,
            j.equalPlanes,j.coaxial,field(JointField.Friction,true),field(JointField.Faces)?.toInt(),
            externalArea.takeIf { threadAllowed },internalArea.takeIf { threadAllowed },field(JointField.ExternalAllow),
            field(JointField.InternalAllow),field(JointField.FatigueMin,true),field(JointField.FatigueMax,true),
            problems.distinct(),active,j.memberModel == MemberModel.Cone,j.memberModel == MemberModel.Direct)
    }
}
