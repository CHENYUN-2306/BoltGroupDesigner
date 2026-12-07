package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.data.local.DraftCodec
import com.chenyun.boltgroupdesigner.domain.model.ReferenceFrame
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DraftMigrationTest {
    @Test fun v1DraftKeepsPlanarReferenceAndExistingValues() {
        val stored = JSONObject(
            """{"name":"旧方案","layout":"Custom","fields":{"Fx":"-2.5","Mz":"50","RefX":"70","RefY":"-20","Area":"84","Source":"项目依据","Allowable":"80"},"coords":[{"x":"30","y":"-10"}],"useReference":true,"customArea":true,"forceUnit":"Kilonewton","momentUnit":"NewtonMetre"}"""
        )
        val draft = DraftCodec.decode(stored)
        val spatial = requireNotNull(spatialLoads(draft).load)
        val reference = requireNotNull(spatial.reference)
        assertEquals("旧方案", draft.name)
        assertEquals(Units.Millimetre, draft.lengthUnit)
        assertEquals(ReferenceFrame.Global, reference.frame)
        assertEquals(-2500.0, spatial.force.x, 0.0)
        assertEquals(50000.0, spatial.moment.z, 0.0)
        assertEquals(70.0, reference.coordinates.x, 0.0)
        assertEquals(0.0, reference.coordinates.z, 0.0)
        assertEquals("84", draft[Field.Area])
        assertEquals("80", draft[Field.Allowable])
        val upgraded = draft.copy(tensionAreaMode = TensionAreaMode.Custom, referenceFrame = ReferenceFrame.Centroid)
            .with(Field.RefZ, "45").with(Field.TensionArea, "86").with(Field.TensionSource, "拉伸依据")
            .withUnit(Units.Metre)
        assertEquals(upgraded, DraftCodec.decode(DraftCodec.encode(upgraded)))
    }
}
