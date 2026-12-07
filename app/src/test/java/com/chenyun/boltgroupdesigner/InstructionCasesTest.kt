package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class InstructionCasesTest {
    private val square = listOf(Point(-50.0,-50.0),Point(-50.0,50.0),Point(50.0,-50.0),Point(50.0,50.0))
    private val section = SectionProperties(100.0,100.0,true)
    private val zero = Vector3.Zero
    private fun run(points: List<Point> = square, f: Vector3 = zero, m: Vector3 = zero,
                    reference: LoadReferencePoint? = null) =
        SpatialBoltGroupCalculator.calculate(points, SpatialLoad(f,m,reference), section)
    private fun axial(result: SpatialResult, vararg expected: Double) {
        assertTrue(result.balanced)
        assertEquals(expected.size,result.bolts.size)
        expected.zip(result.bolts).forEach { (v,b) -> assertEquals(v,b.axial.total,1e-8) }
    }

    @Test fun purePlanarShearAndAllTies() {
        val r = run(f = Vector3(10000.0,0.0,0.0))
        r.bolts.forEach { assertEquals(2500.0,it.shear.magnitude,1e-9) }
        assertEquals(listOf(1,2,3,4),r.peak { it.shear.magnitude }!!.numbers)
        assertEquals(25.0,r.bolts.first().shear.stress,1e-9)
    }

    @Test fun pureTorsionAndCombinedPlanarShear() {
        val mz = Vector3(0.0,0.0,1e6)
        val pure = run(m=mz)
        assertEquals(20000.0,pure.trace.geometry.j,1e-9)
        pure.bolts.forEach { assertEquals(3535.53390593,it.shear.magnitude,1e-7) }
        val mixed = run(f=Vector3(10000.0,0.0,0.0),m=mz)
        assertEquals(5590.16994375,mixed.bolts.maxOf { it.shear.magnitude },1e-7)
        assertEquals(2500.0,mixed.bolts.minOf { it.shear.magnitude },1e-9)
    }

    @Test fun pureAxialForce() = axial(run(f=Vector3(0.0,0.0,40000.0)),10000.0,10000.0,10000.0,10000.0)

    @Test fun pureOverturningXAndY() {
        val mx = run(m=Vector3(1e6,0.0,0.0))
        assertEquals(10000.0,mx.trace.geometry.ix,1e-8)
        assertTrue(mx.hasCompression)
        axial(mx,-5000.0,5000.0,-5000.0,5000.0)
        axial(run(m=Vector3(0.0,1e6,0.0)),5000.0,5000.0,-5000.0,-5000.0)
    }

    @Test fun combinedBiaxialOverturning() =
        axial(run(f=Vector3(0.0,0.0,40000.0),m=Vector3(1e6,600000.0,0.0)),8000.0,18000.0,2000.0,12000.0)

    @Test fun parallelAndNonparallelEccentricity() {
        val f=Vector3(1000.0,2000.0,3000.0)
        fun ref(v: Vector3) = LoadReferencePoint(v,ReferenceFrame.Centroid)
        assertEquals(zero,run(f=f,reference=ref(Vector3(10.0,20.0,30.0))).trace.transformation.centroidMoment)
        assertEquals(Vector3(-40000.0,-10000.0,20000.0),
            run(f=f,reference=ref(Vector3(10.0,0.0,20.0))).trace.transformation.centroidMoment)
    }

    @Test fun correctedAsymmetricManualCase() {
        val p=listOf(Point(0.0,0.0),Point(100.0,0.0),Point(20.0,80.0))
        val r=run(p,Vector3(0.0,0.0,30000.0),Vector3(800000.0,600000.0,0.0))
        assertNotEquals(0.0,r.trace.geometry.ixy,1e-9)
        axial(r,8000.0,2000.0,20000.0)
    }

    @Test fun collinearAxisAndCombinedStress() {
        val line=listOf(Point(-50.0,0.0),Point(0.0,0.0),Point(50.0,0.0))
        axial(run(line,m=Vector3(0.0,100000.0,0.0)),1000.0,0.0,-1000.0)
        assertFalse(run(line,m=Vector3(100000.0,0.0,0.0)).balanced)
        val r=run(listOf(Point(0.0,0.0)),Vector3(5000.0,0.0,10000.0))
        assertEquals(sqrt(17500.0),r.bolts.single().stress.getValue(StressKind.Equivalent).stress!!,1e-9)
    }

    @Test fun randomizedAsymmetricBalanceRotationAndTranslation() {
        val rnd=Random(110)
        val theta=.46
        fun rotate(x: Double,y: Double)=Point(x*cos(theta)-y*sin(theta),x*sin(theta)+y*cos(theta))
        fun rotate(v: Vector3): Vector3 = rotate(v.x,v.y).let { Vector3(it.x,it.y,v.z) }
        repeat(100) {
            val p=List(9) { Point(rnd.nextDouble(-80.0,100.0),rnd.nextDouble(-30.0,60.0)) }
            val f=Vector3(2000.0,-4500.0,3000.0)
            val m=Vector3(-40000.0,56000.0,rnd.nextDouble(-90000.0,50000.0))
            val original=run(p,f,m)
            val moved=run(p.map { rotate(it.x,it.y).let { q -> Point(q.x+375.0,q.y-770.0) } },rotate(f),rotate(m))
            assertTrue(original.balanced && moved.balanced)
            original.bolts.zip(moved.bolts).forEach { (a,b) ->
                assertEquals(a.axial.total,b.axial.total,1e-8)
                assertEquals(a.shear.magnitude,b.shear.magnitude,1e-8)
            }
        }
    }

    @Test fun nonfiniteSpatialInputsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { run(f=Vector3(0.0,Double.NaN,0.0)) }
        assertThrows(IllegalArgumentException::class.java) { run(reference=LoadReferencePoint(Vector3(0.0,0.0,Double.POSITIVE_INFINITY),ReferenceFrame.Centroid)) }
    }
}
