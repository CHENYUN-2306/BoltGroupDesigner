package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.optimization.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.coroutines.*

class OptimizationTest {
    private val product=EngineeringLibrary.bolts.first()
    private val manufacturing=Manufacturing(2,5.0,7850.0,.004,7850.0,5.0,16.0,2.0,5.0,
        1.0,5.0,.4,.5,.7,"test same-section effective area")
    private val requirements=Requirements(180.0,180.0,20.0,15.0,2.0,null,null,5.0)
    private fun load(name:String,f:Double,factor:Double=1.0)=LoadCase(name,SpatialLoad(Vector3(f,0.0,100.0),Vector3.Zero),factor)
    private fun task(vararg cases:LoadCase)=SelectionTask(cases.toList().ifEmpty{listOf(load("normal",1000.0))},requirements,manufacturing)
    private val space=SearchSpace(listOf(product,EngineeringLibrary.bolts[1]),listOf(Pattern.Rect),listOf(2),listOf(2,3),
        listOf(30.0,50.0),listOf(40.0),listOf(50.0),listOf(5.0))
    private val options=SearchOptions(Algorithm.Enumerate,listOf(Objective.Mass,Objective.Margin),seed=14,population=32,generations=8)
    private fun runNow(block:suspend ()->SearchResult):SearchResult{
        var answer:Result<SearchResult>?=null
        block.startCoroutine(object:Continuation<SearchResult>{
            override val context=EmptyCoroutineContext
            override fun resumeWith(result:Result<SearchResult>){answer=result}
        })
        return requireNotNull(answer).getOrThrow()
    }

    @Test fun catalogIdentifiersAndSources() {
        val records=EngineeringLibrary.records
        assertEquals(records.size,records.map{it.id}.distinct().size)
        assertTrue(records.all{it.source.isNotBlank()&&it.status.isNotBlank()})
        assertTrue(EngineeringLibrary.bolts.all{it.proof>0&&it.thread.tensileArea>0&&it.source.endsWith(it.sku)})
        assertTrue(records.any{it.kind==CatalogKind.Standard&&it.year==2022})
    }

    @Test fun combinedMassCostAndAllLoadCases() {
        val c=space.decode(List(8){0})
        val result=CandidateEngineering.evaluate(task(load("A",1000.0),load("B",1200.0,2.0)),c)
        assertTrue(result.feasible)
        val hole=10.0
        val plateMass=((30+30)*(40+30)-4*Math.PI*hole*hole/4)*10*7850e-9
        val boltMass=4*((Math.PI*8*8/4*50+kotlin.math.sqrt(3.0)/2*16*16*5)*7850e-9+.004)
        assertEquals(boltMass+plateMass,result.metrics.getValue(Objective.Mass),1e-12)
        assertEquals(4*(1+.5+.4*2)+plateMass*5,result.metrics.getValue(Objective.Cost),1e-12)
        assertEquals("B",result.cases.maxBy{it.utilization}.name)
        assertEquals(2,result.cases.size)
    }

    @Test fun rejectedCompressionAndNoFeasibleResult() {
        val bad=LoadCase("contact",SpatialLoad(Vector3.Zero,Vector3(100_000.0,0.0,0.0)))
        val result=runNow { OptimizationSearch.run(task(bad),space,options) }
        assertTrue(result.feasible.isEmpty())
        assertTrue(result.rejected.keys.any{it.contains("模型适用性")})
    }

    @Test fun feasibleFirstAndCrowdingKnownFront() {
        val c=space.decode(List(8){0})
        fun sample(x:Double,y:Double,violation:Double=0.0)=Evaluation(c,
            listOf(Check("test",null,null,violation,"")),mapOf(Objective.Mass to x,Objective.Cost to y),emptyList())
        val pop=listOf(sample(1.0,3.0),sample(2.0,2.0),sample(3.0,1.0),sample(3.0,3.0),sample(0.0,0.0,1.0))
        val objectives=listOf(Objective.Mass,Objective.Cost)
        assertEquals(listOf(listOf(0,1,2),listOf(3),listOf(4)),Pareto.ranks(pop,objectives))
        val distance=Pareto.crowding(pop,listOf(0,1,2),objectives)
        assertTrue(distance.getValue(0).isInfinite()&&distance.getValue(2).isInfinite())
        assertEquals(2.0,distance.getValue(1),1e-12)
    }

    @Test fun seededNsgaMatchesCompleteSmallEnumeration() {
        val expected=runNow{OptimizationSearch.run(task(),space,options)}
        val params=options.copy(algorithm=Algorithm.Nsga2)
        val observed=runNow{OptimizationSearch.run(task(),space,params)}
        assertEquals(observed,runNow{OptimizationSearch.run(task(),space,params)})
        assertEquals(expected.front.map{it.design}.toSet(),observed.front.map{it.design}.toSet())
        assertEquals(observed.feasible,CandidateEngineering.verify(task(),observed.feasible))
    }

    @Test fun stopDoesNotEvaluateCandidates() {
        for(algorithm in listOf(Algorithm.Enumerate,Algorithm.Nsga2)) {
            val result=runNow{OptimizationSearch.run(task(),space,options.copy(algorithm=algorithm),checkpoint={false})}
            assertEquals(0,result.evaluations)
        }
    }
}
