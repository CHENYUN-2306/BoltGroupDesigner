package com.chenyun.boltgroupdesigner.ui.optimization

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chenyun.boltgroupdesigner.data.catalog.LibraryStore
import com.chenyun.boltgroupdesigner.data.local.DraftCodec
import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.optimization.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal enum class Parameter(val label:String,val initial:String="") {
    Width("最大宽度 mm","150"), Height("最大高度 mm","150"), Edge("中心边距 mm","15"),
    Pitch("最小孔距 mm","25"), Margin("最小安全系数","2"), MaxMass("最大质量 kg（可选）"),
    MaxCost("最大成本 元（可选）"), MinCount("最少螺栓","2"), MaxCount("最多螺栓","8"),
    Rows("行数候选","2"), Cols("列数／圆周数量候选","2,3,4,6"),
    Dx("横距 mm 候选","30,45,60"), Dy("纵距 mm 候选","30,45"),
    Ring("圆周直径 mm 候选","60,90"), Thickness("单层板厚 mm 候选","5,8"),
    MinDia("最小直径 mm","8"), MaxDia("最大直径 mm","20"),
    Layers("板层数","2"), Material("板材料与状态"), PlateDensity("板密度 kg/m³"),
    BoltDensity("螺栓密度 kg/m³"), Extra("每栓螺母垫圈质量 kg"),
    Head("头部高度 mm"), Envelope("头部／螺母／工具最大包络直径 mm"),
    Hole("孔径增量 mm"), Engagement("最小附加啮合长度 mm"),
    Area("同一截面有效面积 / 近似 As"), Source("有效抗拉及抗剪面积依据"),
    Purchase("单套采购成本 元"), PlateCost("板材单价 元/kg"),
    Process("单层单孔加工成本 元"), Assembly("单套装配成本 元"),
    Population("种群数量","100"), Generations("最大迭代代数","200"), Seed("随机种子","42"),
    Cross("交叉概率","0.9"), Mutation("变异概率（选填）"), Weights("按目标顺序的权重（选填）")
}

internal data class CaseInput(val name:String,val type:String,val factor:String,val draft:DesignInput) {
    fun resolve() = LoadCase(name,requireNotNull(spatialLoads(draft).load){"请检查 "+name+" 的载荷"},
        requireNotNull(factor.toDoubleOrNull()){"请检查 "+name+" 的系数"},type)
}

internal class OptimizationViewModel(app:Application):AndroidViewModel(app) {
    private val store=LibraryStore(app)
    val values=mutableStateMapOf<Parameter,String>()
    val cases=mutableStateListOf<CaseInput>()
    var mode by mutableIntStateOf(0)
    var patterns by mutableStateOf(setOf(Pattern.Rect,Pattern.Ring,Pattern.Row))
    var objectives by mutableStateOf(setOf(Objective.Mass,Objective.Cost,Objective.Margin))
    var algorithm by mutableStateOf(Algorithm.Nsga2)
    var page by mutableIntStateOf(0)
    var message by mutableStateOf("")
    var progress by mutableStateOf<SearchProgress?>(null)
    var result by mutableStateOf<SearchResult?>(null)
    var session by mutableStateOf<SelectionTask?>(null)
    var runConfig by mutableStateOf("")
    var runMaterial by mutableStateOf("")
    var previous by mutableStateOf<DesignInput?>(null)
    var running by mutableStateOf(false)
    var paused by mutableStateOf(false)
    private var job: Job?=null
    @Volatile private var pauseFlag=false
    @Volatile private var stopping=false

    init {
        viewModelScope.launch {
            val payload=withContext(Dispatchers.IO){runCatching{store.project("current")}.getOrNull()}
            if(payload!=null) runCatching {
                val obj=JSONObject(payload)
                val data=obj.getJSONObject("parameters")
                Parameter.entries.forEach { p -> if(data.has(p.name)) values[p]=data.getString(p.name) }
                mode=obj.getInt("mode")
                algorithm=Algorithm.valueOf(obj.getString("algorithm"))
                patterns=obj.getJSONArray("patterns").strings().map(Pattern::valueOf).toSet()
                objectives=obj.getJSONArray("objectives").strings().map(Objective::valueOf).toSet()
                val array=obj.getJSONArray("cases")
                cases.addAll(List(array.length()) {
                    val c=array.getJSONObject(it)
                    CaseInput(c.getString("name"),c.getString("type"),c.getString("factor"),DraftCodec.decode(c.getJSONObject("draft")))
                })
            }.onFailure { message="已保存的优化设置无法读取。" }
        }
    }

    fun raw(p:Parameter)=values[p]?:p.initial

    private fun config()=JSONObject()
        .put("database",EngineeringLibrary.version).put("mode",mode).put("algorithm",algorithm.name)
        .put("patterns",JSONArray(patterns.map{it.name})).put("objectives",JSONArray(Objective.entries.filter{it in objectives}.map{it.name}))
        .put("parameters",JSONObject(Parameter.entries.associate{it.name to raw(it)}))
        .put("cases",JSONArray(cases.map{JSONObject().put("name",it.name).put("type",it.type)
            .put("factor",it.factor).put("draft",DraftCodec.encode(it.draft))}))

    fun save(){
        val encoded=config().toString()
        viewModelScope.launch {
            message=withContext(Dispatchers.IO) { runCatching { store.saveProject("current",encoded) }
                .fold({"优化设置已保存"},{"优化设置保存失败"}) }
        }
    }

    fun start(draft:DesignInput) {
        if(running)return
        val (task,space,options)=runCatching { prepare(draft) }.getOrElse {
            message=it.message?:"请检查优化参数"
            return
        }
        val payload=config().put("effectiveAlgorithm",options.algorithm.name).put("baseline",DraftCodec.encode(draft))
            .put("combinations",space.combinations).toString(2)
        runConfig=payload
        runMaterial=raw(Parameter.Material)
        session=task
        progress=null
        result=null
        pauseFlag=false
        paused=false
        stopping=false
        running=true
        page=5
        message=""
        job=viewModelScope.launch {
            try {
                val evaluated=withContext(Dispatchers.Default) {
                    val context=currentCoroutineContext()
                    OptimizationSearch.run(task,space,options,checkpoint={
                        context.ensureActive()
                        while(pauseFlag&&!stopping) delay(80)
                        !stopping
                    },progress={progress=it})
                }
                result=evaluated
                message=if(evaluated.feasible.isEmpty()) "无满足启用约束的方案" else "已独立复核 "+evaluated.feasible.size+" 个保留方案"
                withContext(Dispatchers.IO) {
                    store.saveProject("current",payload,evaluated.feasible.map { evaluationJson(it).toString() })
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception){message=e.message?:"搜索失败"}
            finally{running=false;paused=false}
        }
    }

    fun pause(){paused=!paused;pauseFlag=paused}
    fun finish(){stopping=true;pauseFlag=false;paused=false}
    fun cancel(){job?.cancel()}

    private fun prepare(d:DesignInput):Triple<SelectionTask,SearchSpace,SearchOptions>{
        fun number(p:Parameter)=requireNotNull(raw(p).trim().toDoubleOrNull()?.takeIf{it.isFinite()}){"请填写"+p.label}
        fun optional(p:Parameter)=if(raw(p).isBlank())null else number(p)
        fun count(p:Parameter)=requireNotNull(raw(p).trim().toIntOrNull()){p.label+"须为整数"}
        fun samples(p:Parameter)=raw(p).split(',', '，').map { token ->
            requireNotNull(token.trim().toDoubleOrNull()?.takeIf{it.isFinite()&&it in 0.01..100_000.0}){p.label+"须为正数，以逗号分隔"}
        }.distinct().also {require(it.size<=12){"每项最多 12 个候选"}}
        fun counts(p:Parameter)=samples(p).map{require(it in 1.0..64.0 && it==it.toInt().toDouble()){p.label+"须为 1–64 的整数"};it.toInt()}
        require(d.connection==Connection.Bearing && !d.joint.preloadEnabled){"优化仅支持未预紧的普通承压连接名义应力模型"}
        require(raw(Parameter.Material).isNotBlank()){"请填写板材料与状态"}
        val inputCases=if(cases.isEmpty()) listOf(CaseInput("当前草稿","使用工况","1",d)) else cases.toList()
        val allCases=inputCases.map{it.resolve()}
        require(allCases.map{it.name}.distinct().size==allCases.size){"工况名称不能重复"}
        require(allCases.any{it.load.force!=Vector3.Zero||it.load.moment!=Vector3.Zero}){"至少需要一个非零载荷工况"}
        val thickness=samples(Parameter.Thickness)
        val engagement=number(Parameter.Engagement)
        val manufacturing=Manufacturing(count(Parameter.Layers),thickness.first(),number(Parameter.PlateDensity),
            number(Parameter.Extra),number(Parameter.BoltDensity),number(Parameter.Head),number(Parameter.Envelope),number(Parameter.Hole),
            engagement,number(Parameter.Purchase),number(Parameter.PlateCost),number(Parameter.Process),number(Parameter.Assembly),
            number(Parameter.Area),raw(Parameter.Source).trim())
        val minCount=count(Parameter.MinCount)
        val maxCount=count(Parameter.MaxCount)
        require(minCount in 1..maxCount && maxCount<=64){"螺栓数量范围应在 1–64 内"}
        val requirements=Requirements(number(Parameter.Width),number(Parameter.Height),number(Parameter.Pitch),number(Parameter.Edge),
            number(Parameter.Margin),optional(Parameter.MaxMass),optional(Parameter.MaxCost),engagement)
        val geom=geometry(d)
        val activePatterns=if(mode==0)setOf(Pattern.Fixed) else patterns
        if(Pattern.Fixed in activePatterns)require(geom.errors.isEmpty()&&geom.points.isNotEmpty()){"请修正当前草稿的固定坐标"}
        val dia=count(Parameter.MinDia)..count(Parameter.MaxDia)
        val products=EngineeringLibrary.bolts.filter{it.diameter in dia}
        require(products.isNotEmpty()){"当前规格范围内没有已核验供应商条目"}
        val space=SearchSpace(products,Pattern.entries.filter{it in activePatterns},
            if(Pattern.Rect in activePatterns)counts(Parameter.Rows) else listOf(1),
            if(activePatterns.any{it!=Pattern.Fixed})counts(Parameter.Cols) else listOf(1),
            if(activePatterns.any{it==Pattern.Rect||it==Pattern.Row})samples(Parameter.Dx) else listOf(1.0),
            if(Pattern.Rect in activePatterns)samples(Parameter.Dy) else listOf(1.0),
            if(Pattern.Ring in activePatterns)samples(Parameter.Ring) else listOf(1.0),thickness,
            geom.points,minCount,maxCount)
        val method=if(mode==2)algorithm else Algorithm.Enumerate
        val selected=Objective.entries.filter{it in objectives}.let{if(method==Algorithm.Single)it.take(1) else it}
        require(selected.isNotEmpty() && activePatterns.isNotEmpty()){"请选择布置和至少一个目标"}
        val weights=if(raw(Parameter.Weights).isBlank()||mode!=2)emptyMap() else {
            val w=raw(Parameter.Weights).split(',', '，').map { requireNotNull(it.trim().toDoubleOrNull()?.takeIf{x->x.isFinite()&&x>=0}){"权重须为非负数"} }
            require(w.size==selected.size&&w.any{it>0}){"权重个数须与目标相同，并至少有一个正权重"}
            selected.zip(w).toMap()
        }
        return Triple(SelectionTask(allCases,requirements,manufacturing),space,
            if(mode==2) SearchOptions(method,selected,count(Parameter.Seed),count(Parameter.Population),count(Parameter.Generations),
                number(Parameter.Cross),optional(Parameter.Mutation),weights) else SearchOptions(method,selected))
    }
}

private fun JSONArray.strings()=List(length()){getString(it)}
internal fun evaluationJson(e:Evaluation)=JSONObject().put("sku",e.design.bolt.sku).put("specification",e.design.bolt.name)
    .put("source",e.design.bolt.source).put("standard",e.design.bolt.standard).put("pattern",e.design.pattern.label)
    .put("thickness",e.design.plateThickness).put("positions",JSONArray(e.design.positions.map{JSONArray(listOf(it.x,it.y))}))
    .put("metrics",JSONObject(e.metrics.mapKeys{it.key.name}))
    .put("cases",JSONArray(e.cases.map{JSONObject().put("name",it.name).put("critical",it.critical)
        .put("stress",it.peakStress).put("utilization",it.utilization).put("margin",it.margin?:JSONObject.NULL)}))
    .put("checks",JSONArray(e.checks.map{JSONObject().put("name",it.name).put("actual",it.actual?:JSONObject.NULL)
        .put("limit",it.limit?:JSONObject.NULL).put("violation",it.violation).put("unit",it.unit).put("basis",it.basis)}))
