package com.chenyun.boltgroupdesigner

import com.chenyun.boltgroupdesigner.domain.calculation.LayerCheckInput
import com.chenyun.boltgroupdesigner.domain.model.Point
import com.chenyun.boltgroupdesigner.domain.model.Vector3
import com.chenyun.boltgroupdesigner.domain.validation.BoltDimensions
import com.chenyun.boltgroupdesigner.domain.validation.JointAssembly
import com.chenyun.boltgroupdesigner.graphics.mesh.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI

class SceneGeometryTest {
    private val layer = LayerCheckInput("P1",8.0,null,null,null,null,null,null,null,null,null,null)
    private val assembly = JointAssembly(BoltDimensions(12.0,1.75),40.0,20.0,20.0,16.0,14.0,
        10.0,8.0,13.0,22.0,2.0,2,listOf(layer,layer))

    @Test fun meshUsesOriginalPositionsAndPlateHoles() {
        val points = listOf(Point(-20.0,0.0),Point(20.0,0.0))
        val mesh = MeshBuilder.build(points,Point(0.0,0.0),12.0,assembly)
        assertEquals(points.map { it.x },mesh.bolts.map { it.x })
        assertTrue(mesh.faces.any { it.part == Part.Plate && it.holes.size == 2 })
        assertTrue(mesh.faces.any { it.part == Part.Head && it.outline.size == 6 })
        assertTrue(mesh.faces.any { it.part == Part.Washer && it.holes.isNotEmpty() })
        assertTrue(mesh.faces.any { it.part == Part.Nut })
        assertTrue(mesh.faces.any { it.part == Part.Rod })
    }

    @Test fun fallbackGeometryIsExplicitAndRejectsOverlappingHoleContours() {
        val points = listOf(Point(0.0,0.0),Point(2.0,0.0))
        val mesh = MeshBuilder.build(points,Point(1.0,0.0),2.0,assembly.copy(hole=null,total=null,layers=emptyList()))
        assertTrue(mesh.omitted.any { "孔径示意" in it })
        assertTrue(mesh.omitted.any { "螺栓长度示意" in it })
        assertTrue(mesh.faces.filter { it.part == Part.Plate }.all { it.holes.isEmpty() })
    }

    @Test fun cameraTopViewAndPerspectiveUseConsistentPositionAndDepth() {
        val sample = Vector3(10.0,8.0,10.0)
        val top = Camera(yaw=0.0,pitch=PI/2)
        val orthogonal = top.project(sample,400.0,400.0,50.0)
        val perspective = top.copy(perspective=true).project(sample,400.0,400.0,50.0)
        assertTrue(orthogonal.x>200 && orthogonal.y<200)
        assertTrue(perspective.x>orthogonal.x)
        assertEquals(10.0,perspective.depth,1e-10)
        val fitted = top.copy(target=sample).project(sample,400.0,300.0,50.0)
        assertEquals(200.0,fitted.x,1e-10)
        assertEquals(150.0,fitted.y,1e-10)
    }

    @Test fun pickingUsesClosestAndFrontmostCenter() {
        val candidates=listOf(ScreenPoint(12.0,14.0,-1.0),ScreenPoint(12.0,14.0,3.0),ScreenPoint(30.0,30.0,18.0))
        assertEquals(2,hitCandidates(candidates,12.0,14.0,6.0))
        assertNull(hitCandidates(candidates,100.0,100.0,6.0))
    }

    @Test fun explodingChangesDisplayCoordinatesOnly() {
        val point=Point(30.0,5.0)
        val mesh=MeshBuilder.build(listOf(point),point,12.0,assembly)
        val head=mesh.faces.first{it.part==Part.Head}
        assertTrue(head.spread>0)
        assertEquals(listOf(0.0),mesh.bolts.map{it.x})
        assertEquals(30.0,point.x,0.0)
    }
}
