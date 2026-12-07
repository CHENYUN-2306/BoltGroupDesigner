package com.chenyun.boltgroupdesigner.domain.optimization

import kotlin.math.abs
import kotlin.random.Random

enum class Algorithm(val label:String) { Enumerate("规格枚举"), Nsga2("NSGA-II"), Single("单目标枚举") }
data class SearchOptions(val algorithm:Algorithm,val objectives:List<Objective>,val seed:Int=42,
    val population:Int=100,val generations:Int=200,val crossover:Double=.9,val mutation:Double?=null,
    val weights:Map<Objective,Double> = emptyMap())
data class SearchProgress(val current:Int,val total:Long,val evaluations:Int,val feasible:Int,val frontier:Int,
    val minMass:Double?,val minCost:Double?,val maxMargin:Double?,val elapsed:Long)
data class SearchResult(val front:List<Evaluation>,val feasible:List<Evaluation>,val rejected:Map<String,Int>,val evaluations:Int)

object Pareto {
    fun dominates(a:Evaluation,b:Evaluation,objectives:List<Objective>):Boolean {
        if(a.feasible!=b.feasible)return a.feasible
        if(!a.feasible)return a.violation<b.violation
        var better=false
        for(objective in objectives){
            val x=ordered(a,objective)
            val y=ordered(b,objective)
            if(x>y)return false
            if(x<y)better=true
        }
        return better
    }
    fun ordered(e:Evaluation,o:Objective):Double {
        val v=e.metrics[o]?:return Double.MAX_VALUE
        return if(o.maximize)-v else v
    }
    fun ranks(pop:List<Evaluation>,obj:List<Objective>):List<List<Int>> {
        val wins=List(pop.size){mutableListOf<Int>()}
        val incoming=IntArray(pop.size)
        for(i in pop.indices)for(j in i+1 until pop.size){
            if(dominates(pop[i],pop[j],obj)){wins[i]+=j;incoming[j]++}
            else if(dominates(pop[j],pop[i],obj)){wins[j]+=i;incoming[i]++}
        }
        var layer=pop.indices.filter{incoming[it]==0}
        return buildList{
            while(layer.isNotEmpty()){
                add(layer)
                layer=buildList { for(i in layer)for(j in wins[i])if(--incoming[j]==0)add(j) }
            }
        }
    }
    fun crowding(pop:List<Evaluation>,front:List<Int>,obj:List<Objective>):Map<Int,Double>{
        val values=front.associateWith{0.0}.toMutableMap()
        if(front.size<=2)return front.associateWith{Double.POSITIVE_INFINITY}
        for(o in obj){
            val ranked=front.sortedBy{ordered(pop[it],o)}
            val span=ordered(pop[ranked.last()],o)-ordered(pop[ranked.first()],o)
            if(span<=0||!span.isFinite())continue
            values[ranked.first()]=Double.POSITIVE_INFINITY
            values[ranked.last()]=Double.POSITIVE_INFINITY
            for(k in 1 until ranked.lastIndex){
                val d=(ordered(pop[ranked[k+1]],o)-ordered(pop[ranked[k-1]],o))/span
                values[ranked[k]]=values.getValue(ranked[k])+d
            }
        }
        return values
    }
    fun score(all:List<Evaluation>,options:SearchOptions):List<Evaluation> {
        val objectives=options.objectives
        val initial=objectives.associateWith{o->all.minOfOrNull{ordered(it,o)}?:0.0}
        val ranges=objectives.associateWith{o->(all.maxOfOrNull{ordered(it,o)}?:0.0)-initial.getValue(o)}
        return all.sortedBy{e->objectives.sumOf { o ->
            val range=ranges.getValue(o)
            if(range>0)(ordered(e,o)-initial.getValue(o))/range*(options.weights[o]?:1.0) else 0.0
        }}
    }
}

object OptimizationSearch {
    suspend fun run(task:SelectionTask,space:SearchSpace,options:SearchOptions,
        checkpoint:suspend ()->Boolean={true},progress:(SearchProgress)->Unit={}):SearchResult{
        require(space.sizes.all{it>0}&&options.objectives.isNotEmpty()&&options.population in 4..200 &&
            options.generations in 1..500 && options.crossover in 0.0..1.0 && (options.mutation?:0.0) in 0.0..1.0)
        require(options.weights.values.all{it.isFinite()&&it>=0.0})
        require(space.patterns.none{it==Pattern.Fixed}||space.fixed.isNotEmpty())
        require(options.algorithm==Algorithm.Nsga2||space.combinations<=20_000){"候选空间过大，请缩小范围或使用 NSGA-II"}
        require(space.minimumCount in 1..space.maximumCount && space.maximumCount<=64)
        require(space.rows.all{it in 1..64} && space.cols.all{it in 1..64})
        val started=System.nanoTime()
        val cache=linkedMapOf<Candidate,Evaluation>()
        val feasible=mutableListOf<Evaluation>()
        val front=mutableListOf<Evaluation>()
        val rejects=linkedMapOf<String,Int>()
        fun evaluate(g:List<Int>):Evaluation {
            val candidate=space.decode(g)
            val known=cache[candidate]
            if(known!=null)return known
            val result=if(candidate.positions.size in space.minimumCount..space.maximumCount)CandidateEngineering.evaluate(task,candidate)
            else Evaluation(candidate,listOf(Check("螺栓数量",candidate.positions.size.toDouble(),space.maximumCount.toDouble(),1.0,"")),emptyMap(),emptyList())
            cache[candidate]=result
            if(result.feasible){
                feasible+=result
                if(front.none{Pareto.dominates(it,result,options.objectives)}){
                    front.removeAll{Pareto.dominates(result,it,options.objectives)}
                    front+=result
                }
            }else result.checks.filterNot{it.pass}.forEach{rejects[it.name]=(rejects[it.name]?:0)+1}
            return result
        }
        fun report(i:Int,total:Long){
            progress(SearchProgress(i,total,cache.size,feasible.size,front.size,feasible.minOfOrNull{it.metrics.getValue(Objective.Mass)},
                feasible.minOfOrNull{it.metrics.getValue(Objective.Cost)},feasible.maxOfOrNull{it.metrics.getValue(Objective.Margin)},
                (System.nanoTime()-started)/1_000_000))
        }
        if(options.algorithm!=Algorithm.Nsga2){
            val dims=space.sizes
            for(k in 0 until space.combinations.toInt()){
                if(k%32==0 && !checkpoint())break
                var rest=k
                val g=dims.map{val digit=rest%it;rest/=it;digit}
                evaluate(g)
                if(k%64==0 || k+1==space.combinations.toInt()) report(k+1,space.combinations)
            }
        }else{
            val random=Random(options.seed)
            val n=options.population
            val dims=space.sizes
            fun genome()=dims.map{random.nextInt(it)}
            var population=mutableListOf<Pair<List<Int>,Evaluation>>()
            repeat(n){
                if(!checkpoint())return@repeat
                val g=genome();population+=g to evaluate(g)
            }
            for(gen in 1..options.generations){
                if(population.isEmpty()||!checkpoint())break
                val old=population.map{it.second}
                val ranks=IntArray(old.size)
                val crowd=DoubleArray(old.size)
                Pareto.ranks(old,options.objectives).forEachIndexed { r,layer ->
                    val around=Pareto.crowding(old,layer,options.objectives)
                    layer.forEach{ranks[it]=r;crowd[it]=around.getValue(it)}
                }
                fun parent():List<Int>{
                    val a=random.nextInt(old.size);val b=random.nextInt(old.size)
                    return population[if(ranks[a]<ranks[b]||ranks[a]==ranks[b]&&crowd[a]>=crowd[b])a else b].first
                }
                val merged=population.toMutableList()
                for(i in 0 until n){
                    if(i%12==0&&!checkpoint())break
                    val a=parent();val b=parent()
                    val cross=random.nextDouble()<options.crossover
                    val child=dims.indices.map { j ->
                        if(random.nextDouble()<(options.mutation?:1.0/dims.size))random.nextInt(dims[j])
                        else if(cross&&random.nextBoolean())b[j] else a[j]
                    }
                    merged+=child to evaluate(child)
                }
                val evaluated=merged.map{it.second}
                population=Pareto.ranks(evaluated,options.objectives).flatMap{layer->
                    val distances=Pareto.crowding(evaluated,layer,options.objectives)
                    layer.sortedByDescending{distances.getValue(it)}
                }.take(n).map{merged[it]}.toMutableList()
                report(gen,options.generations.toLong())
            }
        }
        val champions=Objective.entries.mapNotNull{o->feasible.minByOrNull{Pareto.ordered(it,o)}}
        val ranked=Pareto.score(front,options)
        val prepared=(ranked.take(250)+champions+Pareto.score(feasible,options).take(250)).distinctBy{it.design}
        val verified=CandidateEngineering.verify(task,prepared)
        val validFront=verified.filter{v->front.any{it.design==v.design}}
        return SearchResult(validFront,verified,rejects.toMap(),cache.size)
    }
}
