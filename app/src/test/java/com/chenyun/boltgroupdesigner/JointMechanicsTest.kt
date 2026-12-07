package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.data.standards.*
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import org.junit.Assert.*
import org.junit.Test

class JointMechanicsTest {
    private fun near(expected: Double, actual: Double) = assertEquals(expected,actual,1e-6)
    private val section = SectionProperties(100.0,100.0,true)

    @Test fun torqueAndItsInverse() {
        val direct = PreloadCalculator.calculate(PreloadInput(PreloadMode.Direct,40000.0,nutFactor=.2),100.0,16.0)
        near(128000.0,direct.torque!!.target)
        near(128.0,direct.torque.target/Units.NewtonMetre.factor)
        near(40000.0,PreloadCalculator.calculate(PreloadInput(PreloadMode.Torque,128000.0,nutFactor=.2),100.0,16.0).initial.target)
    }
    @Test fun stressAndMaterialFactorPreload() {
        near(40000.0,PreloadCalculator.calculate(PreloadInput(PreloadMode.Stress,400.0),100.0,16.0).initial.target)
        near(40000.0,PreloadCalculator.calculate(PreloadInput(PreloadMode.Strength,800.0,coefficient=.5),100.0,16.0).initial.target)
    }
    @Test fun preloadScatterLossAndExplicitBounds() {
        val bounds = PreloadCalculator.calculate(PreloadInput(PreloadMode.Direct,40000.0,.10,.10,min=30000.0),100.0,16.0)
        near(30000.0,bounds.initial.min)
        near(44000.0,bounds.initial.max)
        near(27000.0,bounds.remaining.min)
        near(39600.0,bounds.remaining.max)
    }
    @Test fun oneStiffnessSegment() {
        near(420000.0,JointStiffnessCalculator.stiffness(null,listOf(ElasticSegment("杆",50.0,210000.0,100.0))).value)
    }
    @Test fun serialStiffness() {
        near(240000.0,JointStiffnessCalculator.stiffness(null,listOf(
            ElasticSegment("一",50.0,200000.0,100.0),ElasticSegment("二",50.0,300000.0,100.0))).value)
    }
    @Test fun relativeStiffness() = near(.25,JointStiffnessCalculator.ratio(300000.0,900000.0))
    @Test fun closedJointAndEquilibrium() {
        val p = JointContactSolver.coaxial(40000.0,.25,30000.0)
        near(47500.0,p.bolt); near(17500.0,p.clamp); near(0.0,p.balanceResidual)
        assertEquals(ContactState.Closed,p.state)
    }
    @Test fun separationThresholdAndCritical() {
        val p = JointContactSolver.coaxial(40000.0,.25,0.0)
        near(53333.333333,p.separationLoad)
        assertEquals(ContactState.Critical,JointContactSolver.coaxial(40000.0,.25,p.separationLoad).state)
    }
    @Test fun afterSeparation() {
        val p = JointContactSolver.coaxial(40000.0,.25,60000.0)
        near(60000.0,p.bolt); near(0.0,p.clamp)
        assertEquals(ContactState.Open,p.state)
    }
    @Test fun preloadEquilibriumAtZeroExternalLoad() {
        val p = JointContactSolver.coaxial(40000.0,.25,0.0)
        near(40000.0,p.bolt); near(40000.0,p.clamp)
    }
    @Test fun slipOnePlane() {
        near(12000.0,SlipResistanceCalculator.singleFace(40000.0,.3,0.0,0.0).resistance)
        assertEquals(SlipState.Critical,SlipResistanceCalculator.singleFace(40000.0,.3,12000.0,0.0).state)
        assertEquals(SlipState.After,SlipResistanceCalculator.singleFace(40000.0,.3,13000.0,0.0).state)
    }
    @Test fun tension() = near(200.0,NominalStrength.tension(40000.0,200.0))
    @Test fun singleShear() = near(100.0,NominalStrength.shear(10000.0,100.0,1,false))
    @Test fun equalDoubleShear() = near(50.0,NominalStrength.shear(10000.0,100.0,2,true))
    @Test fun equivalent() = near(132.2875655,NominalStrength.combined(100.0,50.0))
    @Test fun bearing() = near(62.5,NominalStrength.bearing(10000.0,16.0,10.0))
    @Test fun netSection() {
        near(640.0,NominalStrength.netArea(100.0,10.0,listOf(18.0,18.0)))
        near(100.0,NominalStrength.net(64000.0,100.0,10.0,listOf(18.0,18.0)))
    }
    @Test fun edgeTearOut() {
        near(400.0,NominalStrength.tearArea(10.0,20.0))
        near(25.0,NominalStrength.tear(10000.0,10.0,20.0))
    }
    @Test fun threadStripping() = near(100.0,NominalStrength.stripping(20000.0,200.0))
    @Test fun fatigue() {
        val (amplitude,mean) = NominalStrength.fatigue(200.0,100.0)
        near(50.0,amplitude); near(150.0,mean)
    }

    private fun design(connection: Connection = Connection.Friction) = JointDesignInput(
        connection,16.0,2.0,section,PreloadInput(PreloadMode.Direct,40000.0,.1,.05),
        300000.0,900000.0,emptyList(),emptyList(),null,null,null,1,false,true,.3,1,
        null,null,null,null,null,null,emptyList())
    private fun spatial(f: Vector3, m: Vector3 = Vector3.Zero, points: List<Point> = listOf(Point(0.0,0.0))) =
        SpatialBoltGroupCalculator.calculate(points,SpatialLoad(f,m),section)

    @Test fun lowerPreloadForSlipAndSeparationUpperForStrength() {
        val r = DesignCheckEngine.evaluate(design(),spatial(Vector3(5000.0,0.0,20000.0)))
        near(19200.0,r.contact!!.clamp)
        near(5760.0,r.slip!!.resistance)
        near(46800.0,r.strengthContact!!.bolt)
        near(468.0,r.checks.first { it.name == "螺栓拉伸" }.value!!)
        near(0.0,r.checks.first { it.name == "螺栓剪切" }.value!!)
    }
    @Test fun excludesUnverifiedGroupContactAndFrictionTorque() {
        val r = DesignCheckEngine.evaluate(design(),spatial(Vector3(0.0,0.0,1e4),Vector3(0.0,0.0,100.0),
            listOf(Point(0.0,0.0),Point(20.0,0.0))))
        assertNull(r.contact)
        assertNull(r.slip)
        assertEquals(CheckState.Unsupported,r.checks.first { it.name == "连接面滑移" }.state)
        assertNull(r.checks.first { it.name == "螺栓剪切" }.value)
    }
    @Test fun missingAllowableOrRequiredModeCannotPass() {
        val r = DesignCheckEngine.evaluate(design(),spatial(Vector3(5000.0,0.0,20000.0)))
        assertEquals(CheckState.Missing,r.checks.first { it.name == "螺栓拉伸" }.state)
        assertEquals("校核不完整",r.status)
    }
    @Test fun slipAfterLimitDoesNotAttributeLoadToBothMechanisms() {
        val r = DesignCheckEngine.evaluate(design(),spatial(Vector3(15000.0,0.0,30000.0)))
        assertEquals(SlipState.After,r.slip?.state)
        assertEquals("存在不满足项",r.status)
        assertNull(r.checks.first { it.name == "螺栓剪切" }.value)
    }
    @Test fun catalogsSeparateSourcesAndAllowables() {
        assertEquals(13,StandardRepository.records.size)
        assertTrue(StandardRepository.records.all { it.source.isNotBlank() && it.unsupported.isNotBlank() })
        assertTrue(MaterialRepository.records.all { it.source.isNotBlank() && it.allowable == null })
        assertEquals(25,MetricBolts.sizes.size)
        assertEquals(12,MetricBolts.sizes[5].diameter)
    }
    @Test fun addedUnitsConvertWithoutAffectingOtherFields() {
        val j = JointDraft(preloadMode=PreloadMode.Torque).with(JointField.PreloadTarget,"128")
            .with(JointField.Hole,"18").with(JointField.FatigueMax,"50")
            .copy(layers=listOf(mapOf(LayerField.HoleWidths to "18,20",LayerField.Modulus to "210000")))
        val new = DesignInput(joint=j).withUnit(Units.NewtonMillimetre).withUnit(Units.Newton).withUnit(Units.Metre).joint
        assertEquals("128000",new[JointField.PreloadTarget])
        assertEquals("0.018",new[JointField.Hole])
        assertEquals("50000",new[JointField.FatigueMax])
        assertEquals("0.018,0.02",new.layers.single()[LayerField.HoleWidths])
        assertEquals("210000",new.layers.single()[LayerField.Modulus])
    }
    @Test fun rejectsInvalidEngineeringParameters() {
        assertThrows(IllegalArgumentException::class.java) { NominalStrength.shear(1000.0,100.0,2,false) }
        assertThrows(IllegalArgumentException::class.java) { NominalStrength.bearing(1000.0,-5.0,-2.0) }
        assertThrows(IllegalArgumentException::class.java) { JointStiffnessCalculator.ratio(0.0,1.0) }
        assertThrows(IllegalArgumentException::class.java) { JointContactSolver.coaxial(40.0,.25,-3.0) }
        assertThrows(IllegalArgumentException::class.java) { SlipResistanceCalculator.singleFace(40000.0,Double.NaN,0.0,0.0) }
    }
    @Test fun contradictoryManualExamplePreservesActualMomentBalance() {
        val points = listOf(Point(0.0,0.0),Point(100.0,0.0),Point(20.0,80.0))
        val r = spatial(Vector3(0.0,0.0,30000.0),Vector3(800000.0,600000.0,0.0),points)
        assertTrue(r.balanced)
        val proposed = listOf(12000.0,-2000.0,20000.0)
        near(1000000.0,points.zip(proposed).sumOf { (p,force) -> -(p.x-40.0)*force })
        listOf(8000.0,2000.0,20000.0).zip(r.bolts).forEach { (force,b) -> near(force,b.axial.total) }
    }
}
