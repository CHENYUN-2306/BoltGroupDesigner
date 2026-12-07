package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.data.standards.BoltAllowablePreset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

class BoltAllowablePresetTest {
    @Test fun grade88UsesDiameterBreakAndReferenceRange() {
        assertEquals(580.0,BoltAllowablePreset.proof("8.8",16)!!,0.0)
        assertEquals(600.0,BoltAllowablePreset.proof("8.8",18)!!,0.0)
        assertNull(BoltAllowablePreset.proof("8.8",42))
        assertNull(BoltAllowablePreset.proof("9.8",18))
        assertNull(BoltAllowablePreset.proof("A2-70",12))
    }

    @Test fun factorAndPureShearRelation() {
        val values=BoltAllowablePreset.estimate(580.0,2.0)
        assertEquals(290.0,values.tension!!,0.0)
        assertEquals(values.tension,values.equivalent)
        assertEquals(290.0/sqrt(3.0),values.shear!!,1e-9)
        assertThrows(IllegalArgumentException::class.java) { BoltAllowablePreset.estimate(580.0,1.0) }
    }
}
