package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import org.junit.Assert.*
import org.junit.Test

class BoltGroupCalculatorTest {
    private val square = listOf(Point(0.0, 0.0), Point(50.0, 0.0), Point(0.0, 50.0), Point(50.0, 50.0))
    private fun load(fx: Double = 0.0, fy: Double = 0.0, mz: Double = 0.0, reference: Point? = null) =
        Loads(fx, fy, 0.0, 0.0, 0.0, mz, reference)

    @Test fun directShearAndUtilization() {
        val result = BoltGroupCalculator.calculate(square, load(fx = -4000.0), 100.0, 20.0)
        assertEquals(5000.0, result.geometryJ, 0.0)
        assertEquals(-1000.0, result.critical.resultant.x, 0.0)
        assertEquals(10.0, result.critical.stress, 0.0)
        assertEquals(0.5, result.utilization!!, 0.0)
        assertEquals(2.0, result.marginRatio!!, 0.0)
        assertEquals(CheckStatus.WithinLimit, result.status)
    }

    @Test fun signedForcesAndEccentricMomentSatisfyEquilibrium() {
        val loads = load(-3000.0, 900.0, -10_000.0, Point(45.0, 30.0))
        val result = BoltGroupCalculator.calculate(square, loads, 80.0, null)
        assertEquals(23_000.0, result.centroidMoment, 0.0)
        assertEquals(loads.fx, result.bolts.sumOf { it.resultant.x }, 1e-9)
        assertEquals(loads.fy, result.bolts.sumOf { it.resultant.y }, 1e-9)
        val balancedMoment = result.bolts.sumOf {
            (it.point.x - 25) * it.resultant.y - (it.point.y - 25) * it.resultant.x
        }
        assertEquals(result.centroidMoment, balancedMoment, 1e-9)
        assertEquals(CheckStatus.NoAllowable, result.status)
        assertNull(result.utilization)
    }

    @Test fun zeroLoadAndSingleBolt() {
        val p = listOf(Point(100.0, 100.0))
        val zero = BoltGroupCalculator.calculate(p, load(), 100.0, 200.0)
        assertEquals(CheckStatus.Unloaded, zero.status)
        assertNull(zero.marginRatio)
        assertEquals(10.0, BoltGroupCalculator.calculate(p, load(fy = 1000.0), 100.0, null).critical.stress, 0.0)
        assertThrows(IllegalArgumentException::class.java) {
            BoltGroupCalculator.calculate(p, load(mz = 1.0), 100.0, null)
        }
    }

    @Test fun invalidInputsAreRejected() {
        listOf(load(fx = Double.POSITIVE_INFINITY), load(fx = 1e300), load().copy(mx = 1.0)).forEach {
            assertThrows(IllegalArgumentException::class.java) { BoltGroupCalculator.calculate(square, it, 100.0, null) }
        }
        assertThrows(IllegalArgumentException::class.java) { BoltGroupCalculator.calculate(emptyList(), load(), 100.0, null) }
        assertThrows(IllegalArgumentException::class.java) { BoltGroupCalculator.calculate(square + square.first(), load(), 100.0, null) }
        assertThrows(IllegalArgumentException::class.java) { BoltGroupCalculator.calculate(square, load(), 0.0, null) }
    }

    @Test fun unitChangesPreserveSignedPhysicalLoad() {
        val d = DesignInput().with(Field.Fx, "-1.23456789").with(Field.Mz, "20.125")
        val changed = d.withUnit(Units.Newton).withUnit(Units.NewtonMillimetre)
        assertEquals("-1234.56789", changed[Field.Fx])
        assertEquals("20125", changed[Field.Mz])
        assertEquals(loads(d).loads!!.fx, loads(changed).loads!!.fx, 1e-9)
        assertEquals(loads(d).loads!!.mz, loads(changed).loads!!.mz, 1e-9)
    }

    @Test fun unitChangeAlsoRescalesLongDecimalAcceptedByTheInput() {
        val initial = DesignInput().with(Field.Fx, "1." + "0".repeat(75) + "1")
        val converted = initial.withUnit(Units.Newton)
        assertEquals(loads(initial).loads!!.fx, loads(converted).loads!!.fx, 1e-9)
    }

    @Test fun layoutsAndFieldErrors() {
        val expected = listOf(4, 4, 4, 4, 4, 1)
        Layout.entries.zip(expected).forEach { (layout, n) ->
            assertEquals(n, geometry(DesignInput(layout = layout)).points.size)
        }
        val custom = DesignInput(layout = Layout.Custom, custom = listOf(CoordinateInput(), CoordinateInput("-0.0", "0")))
        assertTrue(geometry(custom).errors.containsKey("x1"))
        assertTrue(geometry(DesignInput().with(Field.Dx, "0")).errors.containsKey(Field.Dx.name))
        assertTrue(loads(DesignInput().with(Field.Fz, "1")).errors.containsKey(Field.Fz.name))
        assertTrue(loads(DesignInput().with(Field.Fx, "NaN")).errors.containsKey(Field.Fx.name))
    }
}
