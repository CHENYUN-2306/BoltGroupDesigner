package com.chenyun.boltgroupdesigner.data.standards

enum class Verification(val label: String) { Metadata("目录已核实"), Pending("待核实") }
enum class StandardKind(val label: String) { Dimensions("尺寸"), Properties("机械性能"), Design("工程设计") }

data class StandardRecord(
    val code: String, val title: String, val kind: StandardKind, val scope: String,
    val source: String, val year: Int? = null, val verification: Verification = Verification.Pending,
    val supported: String = "目录参考", val unsupported: String = "未核实条文、设计限值与标准符合性校核",
)

object StandardRepository {
    private const val GB = "https://openstd.samr.gov.cn/"
    private const val VDI = "https://www.vdi.de/richtlinien"
    val records = listOf(
        StandardRecord("GB/T 3098.1","螺栓、螺钉和螺柱",StandardKind.Properties,"机械性能",GB),
        StandardRecord("GB/T 3098.2","螺母",StandardKind.Properties,"机械性能",GB),
        StandardRecord("GB/T 3098.6","不锈钢螺栓、螺钉和螺柱",StandardKind.Properties,"机械性能",GB),
        StandardRecord("GB/T 5782","六角头螺栓",StandardKind.Dimensions,"紧固件外形尺寸",GB),
        StandardRecord("GB/T 5783","六角头螺栓（全螺纹）",StandardKind.Dimensions,"紧固件外形尺寸",GB),
        StandardRecord("GB/T 70.1","内六角圆柱头螺钉",StandardKind.Dimensions,"紧固件外形尺寸",GB),
        StandardRecord("GB/T 193","普通螺纹直径与螺距系列",StandardKind.Dimensions,"公制螺纹系列",GB),
        StandardRecord("GB/T 196","普通螺纹基本尺寸",StandardKind.Dimensions,"公制螺纹尺寸",GB),
        StandardRecord("GB/T 97.1","平垫圈",StandardKind.Dimensions,"紧固件尺寸",GB),
        StandardRecord("GB 50017","钢结构设计标准",StandardKind.Design,"钢结构连接设计",GB),
        StandardRecord("ISO 898-1","碳钢和合金钢螺栓、螺钉及螺柱",StandardKind.Properties,
            "带规定性能等级的粗牙和细牙紧固件","https://www.iso.org/standard/60610.html",2013,Verification.Metadata),
        StandardRecord("ISO 3506-1","耐腐蚀不锈钢紧固件",StandardKind.Properties,
            "螺栓、螺钉及螺柱","https://www.iso.org/obp/ui/#iso:std:iso:3506:-1:ed-3:v1:en"),
        StandardRecord("VDI 2230","高负荷螺栓连接系统计算",StandardKind.Design,"预紧连接设计",VDI),
    )
}

enum class MaterialRole(val label: String) { Bolt("螺栓"), Nut("螺母／内螺纹"), Plate("连接板") }

data class MaterialRecord(
    val name: String, val category: String, val roles: Set<MaterialRole>, val source: String,
    val condition: String? = null, val heatTreatment: String? = null, val dimensions: String? = null,
    val density: Double? = null, val modulus: Double? = null, val poisson: Double? = null,
    val nominalTensile: Double? = null, val tensileMinimum: Double? = null, val yieldMinimum: Double? = null,
    val proofStress: Double? = null, val fatigue: String? = null,
    val allowable: Double? = null, val verification: Verification = Verification.Pending,
)

object MaterialRepository {
    private val plate = setOf(MaterialRole.Plate)
    val records: List<MaterialRecord> =
        MetricBolts.grades.map { grade ->
            MaterialRecord(grade,"碳钢或合金钢性能等级",setOf(MaterialRole.Bolt),
                "https://www.iso.org/standard/60610.html", verification = Verification.Metadata)
        } + listOf(
            MaterialRecord("A2-70","不锈钢性能等级候选",setOf(MaterialRole.Bolt),
                "ISO 3506-1，项目适用条件和性能值待核实"),
            MaterialRecord("A4-80","不锈钢性能等级候选",setOf(MaterialRole.Bolt),
                "ISO 3506-1，项目适用条件和性能值待核实"),
            MaterialRecord("碳钢／合金钢螺母","螺母材料候选",setOf(MaterialRole.Nut),"GB/T 3098.2，采用用户材料证明"),
            MaterialRecord("不锈钢内螺纹","内螺纹材料候选",setOf(MaterialRole.Nut),"采用用户材料证明"),
        ) + listOf("Q235","Q355","45钢","40Cr","42CrMo","304不锈钢","316不锈钢","6061铝合金","7075铝合金","TC4钛合金")
            .map { MaterialRecord(it,"板材候选",plate,"按牌号、供货状态、产品厚度和材料证明核实") }
}
