package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import org.junit.Assert.*
import org.junit.Test

class SpatialBoltGroupCalculatorTest {
    private val square = listOf(Point(0.0, 0.0), Point(40.0, 0.0), Point(0.0, 40.0), Point(40.0, 40.0))
    private val section = SectionProperties(100.0, 100.0, true)
    private val zero = Vector3.Zero

    private fun solve(points: List<Point>, force: Vector3 = zero, moment: Vector3 = zero) =
        SpatialBoltGroupCalculator.calculate(points, SpatialLoad(force, moment), section)

    @Test fun referenceTransformationUsesAllCrossProductTermsExactlyOnce() {
        val force = Vector3(11.0, -7.0, 13.0)
        val moment = Vector3(100.0, 200.0, 300.0)
        val offset = Vector3(2.0, -3.0, 5.0)
        val centroid = Point(20.0, 20.0)
        val byOffset = SpatialLoadTransformer.transform(
            SpatialLoad(force, moment, LoadReferencePoint(offset, ReferenceFrame.Centroid)), centroid)
        val byGlobal = SpatialLoadTransformer.transform(
            SpatialLoad(force, moment, LoadReferencePoint(Vector3(22.0, 17.0, 5.0), ReferenceFrame.Global)), centroid)
        assertEquals(offset, byGlobal.offset)
        assertEquals(Vector3(-4.0, 29.0, 19.0), byOffset.extraMoment)
        assertEquals(Vector3(96.0, 229.0, 319.0), byGlobal.centroidMoment)
        assertEquals(byOffset.centroidMoment, byGlobal.centroidMoment)
        assertEquals(moment, SpatialLoadTransformer.transform(SpatialLoad(force, moment), centroid).centroidMoment)
    }

    @Test fun asymmetricLayoutKeepsProductOfInertiaAndAllSixResiduals() {
        val points = listOf(Point(0.0, 0.0), Point(60.0, 0.0), Point(0.0, 30.0))
        val result = solve(points, Vector3(1800.0, -2200.0, 3000.0), Vector3(9000.0, -12000.0, 4000.0))
        val g = result.trace.geometry
        assertEquals(-600.0, g.ixy, 1e-10)
        assertEquals(1080000.0, g.determinant, 1e-7)
        assertEquals(2, g.rank)
        assertTrue(result.balanced)
        assertEquals(6, result.trace.balance.size)
        listOf(500.0, 1200.0, 1300.0).zip(result.bolts).forEach { (expected, bolt) ->
            assertEquals(expected, bolt.axial.total, 1e-8)
            assertEquals(expected, bolt.axial.direct + bolt.axial.fromMx + bolt.axial.fromMy, 1e-8)
        }
        val a = Math.toRadians(g.majorAxisDegrees!!)
        assertEquals(g.major, g.relative.sumOf { val v = -it.x * kotlin.math.sin(a) + it.y * kotlin.math.cos(a); v * v }, 1e-8)
    }

    @Test fun rotatedLineAcceptsSupportedDirectionAndRejectsOrthogonalDemand() {
        val points = listOf(Point(-10.0, -10.0), Point(10.0, 10.0))
        val supported = solve(points, moment = Vector3(250.0, -250.0, 50.0))
        assertEquals(1, supported.trace.geometry.rank)
        assertTrue(supported.balanced)
        assertEquals(12.5, supported.bolts.last().axial.total, 1e-12)
        val unsupported = solve(points, moment = Vector3(250.0, 250.0, 50.0))
        assertFalse(unsupported.balanced)
        assertEquals(listOf("Mx", "My"), unsupported.trace.balance.filterNot { it.passed }.map { it.name })
        assertNull(unsupported.bolts.first().stress.getValue(StressKind.Shear).stress)
        assertFalse(solve(points, moment = Vector3(1e-12, 1e-12, 0.0)).balanced)
    }

    @Test fun pointSupportAllowsDirectLoadsAndRejectsAnyNonzeroTorque() {
        val point = listOf(Point(10.0, 6.0))
        val direct = solve(point, Vector3(120.0, -70.0, 900.0))
        assertTrue(direct.balanced)
        assertEquals(0, direct.trace.geometry.rank)
        assertEquals(900.0, direct.bolts.single().axial.total, 1e-12)
        val failed = solve(point, moment = Vector3(0.0, 0.0, 1e-12))
        assertEquals("Mz", failed.trace.balance.single { !it.passed }.name)
    }

    @Test fun compressionRemainsSignedAndDisablesCombinationForEntireGroup() {
        val r = solve(square, Vector3(1200.0, 0.0, 0.0), Vector3(20000.0, 0.0, 0.0))
        assertTrue(r.balanced)
        assertTrue(r.hasCompression)
        assertEquals(-250.0, r.bolts.first().axial.total, 1e-10)
        assertNull(r.bolts.first().stress.getValue(StressKind.Tension).stress)
        assertTrue(r.bolts.all { it.stress.getValue(StressKind.Equivalent).stress == null })
    }

    @Test fun sameSectionSupportsComparisonAndDistinctPlanesOnlyReference() {
        val load = SpatialLoad(Vector3(4000.0, 0.0, 8000.0), zero)
        val limits = AllowableStresses(shear = 20.0, tension = 25.0, equivalent = 50.0)
        val r = SpatialBoltGroupCalculator.calculate(square, load, section, limits)
        val combination = r.bolts.first().stress.getValue(StressKind.Equivalent)
        assertEquals(kotlin.math.sqrt(700.0), combination.stress!!, 1e-12)
        assertEquals(kotlin.math.sqrt(700.0) / 50, combination.utilization!!, 1e-12)
        val tension = r.bolts.first().stress.getValue(StressKind.Tension)
        assertEquals(0.8, tension.utilization!!, 1e-12)
        assertEquals(1.25, tension.margin!!, 1e-12)
        assertEquals(listOf(1, 2, 3, 4), r.peak { it.maxUtilization }!!.numbers)
        assertNull(r.trace.geometry.majorAxisDegrees)
        val different = SpatialBoltGroupCalculator.calculate(square, load, SectionProperties(100.0, 80.0, false), limits)
            .bolts.first().stress.getValue(StressKind.Equivalent)
        assertNotNull(different.stress)
        assertNull(different.utilization)
    }

    @Test fun smallEigenvalueRaisesWarningAndDoesNotUseRawDeterminant() {
        val points = listOf(Point(-10.0, 0.0), Point(10.0, 0.0), Point(0.0, 0.000001))
        val r = solve(points, moment = Vector3(1.0, 0.0, 0.0))
        assertEquals(1, r.trace.geometry.rank)
        assertTrue(r.trace.geometry.nearSingular)
        assertFalse(r.balanced)
    }

    @Test fun oldPlanarForcesMatchAndLengthUnitsPreserveGeometryAndSpatialPoint() {
        val d = DesignInput(layout = Layout.Custom, useReference = true,
            custom = listOf(CoordinateInput("12.5", "-60"), CoordinateInput("3", "1")))
            .with(Field.RefZ, "1200").with(Field.RefX, "-625.25").with(Field.Fy, "-0.5")
        val meters = d.withUnit(Units.Metre)
        assertEquals("1.2", meters[Field.RefZ])
        assertEquals(geometry(d), geometry(meters))
        assertEquals(spatialLoads(d), spatialLoads(meters))
        val legacy = BoltGroupCalculator.calculate(square, Loads(3300.0, -750.0, 0.0, 0.0, 0.0, -2300.0), 100.0, null)
        val spatial = solve(square, Vector3(3300.0, -750.0, 0.0), Vector3(0.0, 0.0, -2300.0))
        legacy.bolts.zip(spatial.bolts).forEach { (old, current) ->
            assertEquals(old.stress, current.shear.stress, 1e-12)
            assertEquals(old.resultant, current.shear.resultant)
        }
    }

    @Test fun zeroAndMissingAllowablesHaveNoRatios() {
        val noLoad = solve(square, Vector3(-0.0, 0.0, 0.0))
        assertTrue(noLoad.unloaded)
        assertTrue(noLoad.bolts.all { bolt -> bolt.stress.values.all { it.utilization == null && it.margin == null } })
        val loaded = solve(square, Vector3(0.0, 0.0, 100.0))
        assertNotNull(loaded.peak { it.stress.getValue(StressKind.Tension).stress })
        assertNull(loaded.peak { it.maxUtilization })
    }
}
