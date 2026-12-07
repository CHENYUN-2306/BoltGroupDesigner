package com.chenyun.boltgroupdesigner.domain.optimization

import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import kotlin.math.*

enum class Pattern(val label:String){Rect("矩形"),Ring("圆周"),Row("单排"),Fixed("固定坐标")}
enum class Objective(val label:String,val unit:String,val maximize:Boolean=false){
    Fasteners("紧固件质量","kg"),Mass("总质量","kg"),Cost("总成本","元"),Footprint("安装面积","mm²"),
    Count("螺栓数量",""),Margin("最小安全裕度","",true),Utilization("最大利用率","%"),Variation("受力变异系数","")
}
data class LoadCase(val name:String,val load:SpatialLoad,val factor:Double=1.0,val type:String="使用工况"){
    fun factored():SpatialLoad {
        fun scaled(v:Vector3)=Vector3(v.x*factor,v.y*factor,v.z*factor)
        return load.copy(force=scaled(load.force),moment=scaled(load.moment))
    }
}
data class Manufacturing(val layers:Int,val plateThickness:Double,val plateDensity:Double,val fastenerExtraKg:Double,
    val boltDensity:Double,val headHeight:Double,val envelopeDiameter:Double,val holeClearance:Double,
    val engagement:Double,val unitCost:Double,val plateCostPerKg:Double,val perHoleCost:Double,val assemblyCost:Double,
    val areaFactor:Double,val areaSource:String)
data class Requirements(val maxWidth:Double,val maxHeight:Double,val minPitch:Double,val minEdge:Double,
    val minMargin:Double,val maxMass:Double?,val maxCost:Double?,val engagement:Double)
data class Candidate(val bolt:SupplierBolt,val pattern:Pattern,val positions:List<Point>,val plateThickness:Double)
data class Check(val name:String,val actual:Double?,val limit:Double?,val violation:Double,val unit:String,
    val basis:String="项目约束") { val pass get()=violation==0.0 }
data class CaseResult(val name:String,val critical:Int,val peakStress:Double,val utilization:Double,val margin:Double?)
data class Evaluation(val design:Candidate,val checks:List<Check>,val metrics:Map<Objective,Double>,val cases:List<CaseResult>){
    val feasible get()=checks.all{it.pass}
    val violation get()=checks.sumOf{it.violation}
}
data class SelectionTask(val cases:List<LoadCase>,val requirements:Requirements,val manufacturing:Manufacturing){
    init {
        val r=requirements
        val m=manufacturing
        require(cases.isNotEmpty() && cases.size<=20 && cases.all{it.name.isNotBlank()&&it.factor.isFinite()&&it.factor>0})
        require(listOf(r.maxWidth,r.maxHeight,r.minPitch,r.minEdge,r.minMargin,r.engagement,m.plateThickness,m.plateDensity,
            m.boltDensity,m.headHeight,m.envelopeDiameter,m.areaFactor).all{it.isFinite()&&it>0})
        require(listOfNotNull(r.maxMass,r.maxCost).all{it.isFinite()&&it>0})
        require(listOf(m.fastenerExtraKg,m.holeClearance,m.engagement,m.unitCost,m.plateCostPerKg,m.perHoleCost,m.assemblyCost).all{it.isFinite()&&it>=0})
        require(m.layers in 1..12 && r.minMargin>1 && m.areaFactor<=1 && m.areaSource.isNotBlank())
    }
}

object CandidateEngineering {
    fun evaluate(task:SelectionTask,c:Candidate):Evaluation {
        val r=task.requirements
        val m=task.manufacturing
        val p=c.positions
        val bolt=c.bolt
        require(p.isNotEmpty() && p.size<=64 && p.all{it.x.isFinite() && it.y.isFinite()})
        require(c.plateThickness.isFinite() && c.plateThickness>0)
        val checks=mutableListOf<Check>()
        fun requireCondition(name:String,ok:Boolean,basis:String){
            checks+=Check(name,null,null,if(ok)0.0 else 1.0,"",basis)
        }
        fun upper(name:String,value:Double,limit:Double,unit:String,basis:String="项目输入上限") {
            val error=if(!value.isFinite())1e6 else max(0.0,(value-limit)/max(abs(limit),1e-9)-1e-10)
            checks+=Check(name,value,limit,error,unit,basis)
        }
        val edge=maxOf(r.minEdge,m.envelopeDiameter/2,(bolt.diameter+m.holeClearance)/2)
        val width=p.maxOf{it.x}-p.minOf{it.x}+2*edge
        val height=p.maxOf{it.y}-p.minOf{it.y}+2*edge
        val hole=bolt.diameter+m.holeClearance
        val pitch=maxOf(hole,m.envelopeDiameter,r.minPitch)
        upper("安装宽度",width,r.maxWidth,"mm")
        upper("安装高度",height,r.maxHeight,"mm")
        if(p.size>1) {
            val spacing=p.indices.minOf{i->(i+1 until p.size).minOfOrNull{j->p[i].distance(p[j])}?:Double.MAX_VALUE}
            checks+=Check("孔距和工具包络",spacing,pitch,max(0.0,(pitch-spacing)/pitch-1e-10),"mm","项目给定头部、螺母及工具的最大包络")
        }
        val grip=c.plateThickness*m.layers
        upper("叠层和啮合长度",grip+max(r.engagement,m.engagement),bolt.length.toDouble(),"mm","按用户提供的最小有效啮合及附加长度")
        val plateArea=width*height-p.size*PI*hole.pow(2)/4
        requireCondition("孔洞扣减后的板面积",plateArea.isFinite()&&plateArea>0,"圆孔面积扣减；各层使用相同布置")
        val boltVolume = PI*bolt.diameter.toDouble().pow(2)/4*bolt.length+sqrt(3.0)/2*m.envelopeDiameter.pow(2)*m.headHeight
        val fastenerMass=p.size*(boltVolume*m.boltDensity*1e-9+m.fastenerExtraKg)
        val plateMass=plateArea.coerceAtLeast(0.0)*grip*m.plateDensity*1e-9
        val total=fastenerMass+plateMass
        val cost=p.size*(m.unitCost+m.assemblyCost+m.perHoleCost*m.layers)+plateMass*m.plateCostPerKg
        requireCondition("质量与成本可表示",total.isFinite()&&cost.isFinite(),"估算值必须有限")
        r.maxMass?.let{upper("总质量",total,it,"kg")}
        r.maxCost?.let{upper("总成本",cost,it,"元")}
        val metrics=mapOf(Objective.Fasteners to fastenerMass,Objective.Mass to total,Objective.Cost to cost,
            Objective.Footprint to width*height,Objective.Count to p.size.toDouble())
        val cases=mutableListOf<CaseResult>()
        var uneven=0.0
        if(checks.any{!it.pass}) return Evaluation(c,checks,metrics,cases)
        val area=bolt.thread.tensileArea*m.areaFactor
        val section=SectionProperties(area,area,true,m.areaSource,m.areaSource)
        val allowable=BoltAllowablePreset.estimate(bolt.proof,r.minMargin)
        for(case in task.cases) {
            val result=try{SpatialBoltGroupCalculator.calculate(p,case.factored(),section,allowable)}
                catch(_:IllegalArgumentException){null}
            if(result==null||!result.balanced||result.hasCompression){
                requireCondition("${case.name} · 模型适用性",false,"奇异载荷、压向需求或平衡失败；未求解接触")
                continue
            }
            val stresses=result.bolts.map { requireNotNull(it.stress.getValue(StressKind.Equivalent).stress) }
            val critical=stresses.indices.maxBy { stresses[it] }
            val peak=stresses[critical]
            val limit=requireNotNull(allowable.equivalent)
            upper("${case.name} · 拉伸",result.bolts.maxOf{it.stress[StressKind.Tension]?.stress?:0.0},
                requireNotNull(allowable.tension),"MPa","保证应力 / 项目安全系数 · 名义应力初筛")
            upper("${case.name} · 剪切",result.bolts.maxOf{it.shear.stress},
                requireNotNull(allowable.shear),"MPa","von Mises 纯剪切 · 名义应力初筛")
            upper("${case.name} · 拉剪组合",peak,limit,"MPa","von Mises 同截面名义应力 · 保证应力 / 项目安全系数")
            cases+=CaseResult(case.name,critical+1,peak,peak/limit,if(peak>0)bolt.proof/peak else null)
            val mean=stresses.average()
            if(mean>0)uneven=max(uneven,sqrt(stresses.sumOf{(it-mean).pow(2)}/stresses.size)/mean)
        }
        return Evaluation(c,checks,metrics+mapOf(
            Objective.Margin to (cases.mapNotNull{it.margin}.minOrNull()?:0.0),
            Objective.Utilization to (cases.maxOfOrNull{it.utilization*100}?:0.0),
            Objective.Variation to uneven),cases)
    }

    /** Recompute every case for exported/recommended designs, independent of the search cache. */
    fun verify(task:SelectionTask, proposals:List<Evaluation>) =
        proposals.map{evaluate(task,it.design)}.filter{it.feasible}
}

data class SearchSpace(val products:List<SupplierBolt>,val patterns:List<Pattern>,val rows:List<Int>,val cols:List<Int>,
    val xPitch:List<Double>,val yPitch:List<Double>,val ringDiameter:List<Double>,val thickness:List<Double>,
    val fixed:List<Point> = emptyList(),val minimumCount:Int=2,val maximumCount:Int=64) {
    val sizes get()=listOf(products.size,patterns.size,rows.size,cols.size,xPitch.size,yPitch.size,ringDiameter.size,thickness.size)
    val combinations get()=sizes.fold(1L){a,b->(a*b).coerceAtMost(1_000_000_000L)}
    fun decode(g:List<Int>):Candidate {
        val type=patterns[g[1]]
        val nx=cols[g[3]]
        val ny=rows[g[2]]
        val dx=xPitch[g[4]]
        val dy=yPitch[g[5]]
        val ring=ringDiameter[g[6]]/2
        val points=when(type){
            Pattern.Rect -> List(nx*ny){i->Point((i%nx-(nx-1)/2.0)*dx,(i/nx-(ny-1)/2.0)*dy)}
            Pattern.Row -> List(nx){Point((it-(nx-1)/2.0)*dx,0.0)}
            Pattern.Ring -> List(nx){val a=2*PI*it/nx;Point(ring*cos(a),ring*sin(a))}
            Pattern.Fixed -> fixed
        }
        return Candidate(products[g[0]],type,points,thickness[g[7]])
    }
}
