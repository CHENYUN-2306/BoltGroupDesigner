package com.chenyun.boltgroupdesigner.data.standards

enum class CatalogKind(val label: String) {
    Standard("标准"), Bolt("螺栓"), Nut("螺母"), Washer("垫圈"), Material("材料"), Friction("摩擦"), Cost("成本"), Custom("自定义")
}

data class CatalogEntry(val id: String, val kind: CatalogKind, val name: String, val grade: String = "",
    val standard: String = "", val detail: String, val source: String, val status: String = "待验证",
    val year: Int? = null, val verifiedOn: String? = null, val revisionStatus: String = "待复核")

data class SupplierBolt(val sku: String, val diameter: Int, val length: Int, val grade: String,
    val standard: String, val headHeight: Double, val headAcrossFlats: Double, val massGrams: Double, val slug: String) {
    val thread get() = MetricBolts.sizes.first { it.diameter == diameter }
    val name get() = "M$diameter × $length · $grade"
    val proof get() = requireNotNull(BoltAllowablePreset.proof(grade,diameter))
    val source get() = "https://www.fabory.com/en_NL/$slug/p/$sku"
    val entry get() = CatalogEntry(sku,CatalogKind.Bolt,name,grade,standard,
        "全螺纹六角头 · 粗牙 ${thread.pitch} mm · 名义应力面积（公式估算）${"%.2f".format(java.util.Locale.ROOT,thread.tensileArea)} mm²。供应商给定头高 $headHeight mm、对边 $headAcrossFlats mm、单件质量 $massGrams g。螺母、垫圈、安装孔及价格按项目复核。",
        source,"供应商组合已核验",verifiedOn=EngineeringLibrary.reviewDate,revisionStatus="供应商目录版本未注明")
}

object EngineeringLibrary {
    const val reviewDate = "2026-12-07"
    const val version = "2026-12-07.1"
    private const val isoDin = "ISO 4017 / DIN 933"
    val bolts = listOf(
        SupplierBolt("01210080050",8,50,"8.8",isoDin,5.3,13.0,21.23,"hexagon-head-screw-iso-4017-din-933-steel-zinc-plated-8-8-m8x50"),
        SupplierBolt("01210100031",10,30,"8.8",isoDin,6.4,16.0,26.2,"hexagon-head-screw-iso-4017-din-933-steel-zinc-plated-8-8-m10x30"),
        SupplierBolt("01410100040",10,40,"8.8","DIN 933",6.4,17.0,30.5,"hexagon-head-screw-iso-metric-thread-din-933-steel-hot-dip-galvanized-8-8-m10x40"),
        SupplierBolt("01410120040",12,40,"8.8","DIN 933",7.5,19.0,45.25,"hexagon-head-screw-iso-metric-thread-din-933-steel-hot-dip-galvanized-8-8-m12x40"),
        SupplierBolt("01210160040",16,40,"8.8",isoDin,10.0,24.0,87.92,"hexagon-head-screw-iso-4017-din-933-steel-zinc-plated-8-8-m16x40"),
        SupplierBolt("01410160050",16,50,"8.8","DIN 933",10.0,24.0,99.42,"hexagon-head-screw-iso-metric-thread-din-933-steel-hot-dip-galvanized-8-8-m16x50"),
        SupplierBolt("01230200060",20,60,"8.8","ISO 4017",12.5,30.0,196.0,"hexagon-head-screw-iso-4017-steel-zinc-plated-yellow-passivated-8-8-m20x60"),
    )
    private fun pending(code:String,title:String,url:String)=CatalogEntry("std:$code",CatalogKind.Standard,
        "$code · $title",standard=code,detail="目录与项目适用性待复核，未实现此标准的条款校核。",source=url)
    private val extra = listOf(
        pending("GB/T 6170","六角螺母","https://openstd.samr.gov.cn/"),
        pending("GB/T 197","普通螺纹公差","https://openstd.samr.gov.cn/"),
        pending("ISO 898-2","螺母机械性能","https://www.iso.org/"),
        pending("ISO 3506-2","耐腐蚀不锈钢螺母","https://www.iso.org/"),
        CatalogEntry("std:ISO 4014",CatalogKind.Standard,"ISO 4014 · 六角头螺栓",standard="ISO 4014",
            detail="钢与不锈钢公制粗牙螺栓 M1.6–M64，产品等级 A/B。未实现设计条款校核。",
            source="https://www.iso.org/standard/72579.html",status="官方目录已核验",year=2022,verifiedOn=reviewDate,revisionStatus="官方目录列为已发布"),
        pending("ISO 4017","全螺纹六角头螺钉","https://www.iso.org/"),
        pending("ISO 4762","内六角圆柱头螺钉","https://www.iso.org/"),
        pending("ISO 10642","内六角沉头螺钉","https://www.iso.org/"),
        pending("DIN 933","全螺纹六角头螺钉","https://www.dinmedia.de/"),
        pending("ASTM F3125","高强度结构螺栓","https://www.astm.org/"),
        pending("SAE J429","机械紧固件机械及材料要求","https://www.sae.org/standards/"),
        pending("ASME B18.2.1","英制螺栓与螺钉","https://www.asme.org/codes-standards"),
    )
    private val additionalMaterials = listOf(
        "Q460" to "低合金结构钢","20钢" to "优质碳素钢","35钢" to "优质碳素钢","35CrMo" to "合金结构钢",
        "316L" to "不锈钢","17-4PH" to "沉淀硬化不锈钢","6061-T6" to "铝合金 T6",
        "7075-T6" to "铝合金 T6","2024-T3" to "铝合金 T3","HT200" to "灰铸铁","HT250" to "灰铸铁",
        "QT450" to "球墨铸铁（完整牌号待核）","H62" to "铜合金","H65" to "铜合金",
        "A2-50" to "不锈钢紧固件","A2-80" to "不锈钢紧固件","A4-70" to "不锈钢紧固件")
    val records by lazy {
        StandardRepository.records.map { rec ->
            CatalogEntry("std:${rec.code}",CatalogKind.Standard,"${rec.code} · ${rec.title}",standard=rec.code,
                detail="${rec.kind.label} · ${rec.scope} · ${rec.unsupported}",source=rec.source,
                status=rec.verification.label,year=rec.year,verifiedOn=if(rec.year!=null)reviewDate else null)
        } + extra + bolts.map { it.entry } +
        MetricBolts.sizes.map { t -> CatalogEntry("thread:${t.diameter}",CatalogKind.Bolt,t.label+" · 螺纹索引",
            detail="粗牙／细牙螺距 ${MetricBolts.pitches(t).joinToString()} mm。非产品规格组合。",
            source=MetricBolts.PITCH_SOURCE,status="参考螺距表") } +
        MaterialRepository.records.map { rec -> CatalogEntry("mat:${rec.name}",CatalogKind.Material,rec.name,
            detail="${rec.category} · 状态、产品形式及厚度须核对材质证明。",source=rec.source,
            status=rec.verification.label,grade=rec.name.takeIf { it in MetricBolts.grades }.orEmpty()) } +
        additionalMaterials.map { (name,type)->CatalogEntry("mat:$name",CatalogKind.Material,name,
            detail="$type · 性能、产品形式、厚度及温度范围待核实。",source="按材料证书录入") } +
        listOf(
            CatalogEntry("type:nut",CatalogKind.Nut,"六角螺母",standard="GB/T 6170",detail="尺寸和适用等级待录入。",source="https://openstd.samr.gov.cn/"),
            CatalogEntry("type:washer",CatalogKind.Washer,"平垫圈",standard="GB/T 97.1",detail="尺寸和材料状态待录入。",source="https://openstd.samr.gov.cn/"),
            CatalogEntry("template:friction",CatalogKind.Friction,"摩擦参数录入依据",detail="表面处理、润滑状态和试验条件必须可追溯。",source="项目资料"),
            CatalogEntry("template:cost",CatalogKind.Cost,"成本参数录入依据",detail="采购、加工与装配费用采用用户明确估算。",source="项目报价")
        ) + listOf("六角头螺栓","内六角圆柱头螺钉","内六角沉头螺钉","双头螺柱","法兰面螺栓","高强度结构螺栓").map {
            CatalogEntry("type:$it",CatalogKind.Bolt,it,detail="类型目录，未建立可用于自动选型的核验规格。",source="项目或标准原文")
        }
    }
}
