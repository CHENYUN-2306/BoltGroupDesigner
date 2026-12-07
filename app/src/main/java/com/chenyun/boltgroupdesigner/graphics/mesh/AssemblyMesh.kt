package com.chenyun.boltgroupdesigner.graphics.mesh

import com.chenyun.boltgroupdesigner.domain.model.Point
import com.chenyun.boltgroupdesigner.domain.model.Vector3
import com.chenyun.boltgroupdesigner.domain.validation.JointAssembly
import com.chenyun.boltgroupdesigner.domain.validation.FastenerEnd
import kotlin.math.*

enum class Part(val label: String) {
    Head("六角头"), Rod("螺杆与螺纹"), Washer("平垫圈"), Plate("连接板"), Nut("螺母／螺纹孔")
}

data class Face(
    val outline: List<Vector3>, val part: Part, val bolt: Int? = null, val holes: List<List<Vector3>> = emptyList(),
    val spread: Double = 0.0,
) {
    val normal = (outline[1] - outline[0]).cross(outline[2] - outline[0]).normalized()
}

data class AssemblyMesh(val faces: List<Face>, val bolts: List<Vector3>, val span: Double,
    val lowerZ: Double, val omitted: List<String>, val degraded: Boolean)

internal operator fun Vector3.minus(other: Vector3) = Vector3(x-other.x,y-other.y,z-other.z)
internal operator fun Vector3.times(k: Double) = Vector3(x*k,y*k,z*k)
internal fun Vector3.dot(b: Vector3) = x*b.x+y*b.y+z*b.z
internal fun Vector3.normalized(): Vector3 {
    val norm = hypot(hypot(x,y),z)
    return if (norm > 0) this * (1/norm) else this
}

object MeshBuilder {
    fun build(points: List<Point>, centroid: Point, edge: Double, assembly: JointAssembly, headHeight: Double? = null, headAcrossFlats: Double? = null): AssemblyMesh {
        val d = assembly.dimensions.diameter
        val r = d / 2
        val centers = points.map { Point(it.x-centroid.x,it.y-centroid.y) }
        val margin = edge.coerceAtLeast(0.0)
        val minX = (centers.minOfOrNull { it.x } ?: 0.0) - margin
        val maxX = (centers.maxOfOrNull { it.x } ?: 0.0) + margin
        val minY = (centers.minOfOrNull { it.y } ?: 0.0) - margin
        val maxY = (centers.maxOfOrNull { it.y } ?: 0.0) + margin
        val boardSpan = maxOf(abs(minX),abs(maxX),abs(minY),abs(maxY),d)
        val fallback = mutableListOf("板轮廓取布置包络与边距")
        if (headHeight == null || headAcrossFlats == null) fallback += "头部外形示意"
        val headDepth = headHeight ?: d*.45
        val headRadius = headAcrossFlats?.div(sqrt(3.0)) ?: d*.89
        val thicknesses = if (assembly.layers.isEmpty()) {
            fallback += "两层板厚示意"
            val half = assembly.grip?.div(2) ?: d*.45
            listOf(half,half)
        } else assembly.layers.mapIndexed { i, p ->
            p.thickness ?: (d*.45).also { fallback += "第 ${i+1} 层板厚示意" }
        }
        val plateDepth = thicknesses.sum()
        val holeRadius = assembly.hole?.div(2) ?: (r*1.10).also { fallback += "孔径示意" }
        val washerCount = assembly.washers ?: 0
        val washerDepth = if (washerCount > 0) assembly.washerThickness ?: (d*.10).also { fallback += "垫圈厚度示意" } else 0.0
        if (washerCount > 2) fallback += "垫圈按上下两侧示意"
        val nutDepth = if (assembly.end == FastenerEnd.Nut) assembly.nut ?: (d*.55).also { fallback += "螺母高度示意" } else 0.0
        if (nutDepth > 0) fallback += "螺母对边示意"
        val rodLength = assembly.total ?: (plateDepth + nutDepth + 2*washerDepth + d*.45).also { fallback += "螺栓长度示意" }
        val shank = assembly.shank ?: assembly.thread?.let { (rodLength-it).coerceAtLeast(0.0) }
            ?: (rodLength*.52).also { fallback += "螺纹区长度示意" }
        val small = centers.size <= 36
        val sides = if (small) 12 else 6
        val faces = ArrayList<Face>()
        fun ring(p: Point,z: Double,radius: Double,n: Int): List<Vector3> = List(n) { i ->
            val angle = 2*PI*i/n
            Vector3(p.x+cos(angle)*radius,p.y+sin(angle)*radius,z)
        }
        fun band(low: List<Vector3>, high: List<Vector3>, part: Part, bolt: Int?, spread: Double, inner: Boolean = false) {
            low.indices.forEach { i ->
                val k = (i+1)%low.size
                val vertices = listOf(low[i],low[k],high[k],high[i])
                faces += Face(if (inner) vertices.reversed() else vertices,part,bolt,spread=spread)
            }
        }
        fun cylinder(p: Point,z: Double,top: Double,radius: Double,n: Int,part: Part,bolt: Int,spread: Double,bore: Double? = null) {
            if (top <= z) return
            val low = ring(p,z,radius,n)
            val high = ring(p,top,radius,n)
            val lowH = bore?.takeIf { it < radius }?.let { ring(p,z,it,n) }
            val highH = bore?.takeIf { it < radius }?.let { ring(p,top,it,n) }
            faces += Face(low.reversed(),part,bolt,listOfNotNull(lowH),spread)
            faces += Face(high,part,bolt,listOfNotNull(highH),spread)
            band(low,high,part,bolt,spread)
            if (lowH != null && highH != null) band(lowH,highH,part,bolt,spread,true)
        }
        var station = 0.0
        thicknesses.forEachIndexed { i, t ->
            val upper = station
            station -= t
            val spread = -i*.52
            val outline = listOf(Point(minX,minY),Point(maxX,minY),Point(maxX,maxY),Point(minX,maxY))
            val lower = outline.map { Vector3(it.x,it.y,station) }
            val high = outline.map { Vector3(it.x,it.y,upper) }
            val clearance = centers.filter { p ->
                p.x-holeRadius >= minX && p.x+holeRadius <= maxX && p.y-holeRadius >= minY && p.y+holeRadius <= maxY
            }.filter { p -> centers.none { other -> other != p && p.distance(other) < holeRadius*2 } }
            if (clearance.size != centers.size) fallback += "越界或重叠孔在实体示意中省略"
            val holesUpper = clearance.map { ring(it,upper,holeRadius,sides) }
            val holesLower = clearance.map { ring(it,station,holeRadius,sides) }
            faces += Face(high,Part.Plate,holes=holesUpper,spread=spread)
            faces += Face(lower.reversed(),Part.Plate,holes=holesLower,spread=spread)
            band(lower,high,Part.Plate,null,spread)
            if (small && thicknesses.size <= 6)
                holesLower.zip(holesUpper).forEach { (lo,hi) -> band(lo,hi,Part.Plate,null,spread,true) }
        }
        val anchors = centers.map { Vector3(it.x,it.y,washerDepth+headDepth) }
        centers.forEachIndexed { i,p ->
            val bolt = i+1
            val top = washerDepth
            val bottom = top-rodLength
            val shankBottom = (top-shank).coerceIn(bottom,top)
            cylinder(p,top,top+headDepth,headRadius,6,Part.Head,bolt,.66)
            cylinder(p,shankBottom,top,r,sides,Part.Rod,bolt,.66)
            cylinder(p,bottom,shankBottom,r*.90,sides,Part.Rod,bolt,.66)
            if (small) {
                val length = shankBottom-bottom
                val pitch = assembly.dimensions.pitch.coerceAtLeast(length/14)
                val rings = (length/pitch).toInt().coerceIn(0,14)
                for (k in 0 until rings) {
                    val lower = bottom+k*pitch
                    val outer = ring(p,lower+pitch*.24,r,8)
                    band(ring(p,lower,r*.90,8),outer,Part.Rod,bolt,.66)
                    band(outer,ring(p,lower+pitch*.55,r*.90,8),Part.Rod,bolt,.66)
                }
            }
            if (washerCount > 0) {
                val outer = (assembly.washerOuter?.div(2) ?: r*1.75)
                val inner = (assembly.washerInner?.div(2) ?: r*1.08)
                if (assembly.washerOuter == null || assembly.washerInner == null) fallback += "垫圈直径示意"
                cylinder(p,0.0,washerDepth,outer,sides,Part.Washer,bolt,.28,inner)
                if (washerCount > 1)
                    cylinder(p,-plateDepth-washerDepth,-plateDepth,outer,sides,Part.Washer,bolt,-thicknesses.size*.52,inner)
            }
            val nutTop = -plateDepth-(if (washerCount > 1) washerDepth else 0.0)
            if (nutDepth > 0) cylinder(p,nutTop-nutDepth,nutTop,d*.84,6,Part.Nut,bolt,-thicknesses.size*.62,r)
        }
        val low = minOf(washerDepth-rodLength,-plateDepth-nutDepth-washerDepth)
        return AssemblyMesh(faces,anchors,maxOf(boardSpan,abs(low)*.60),low,fallback.distinct(),!small)
    }
}

data class ScreenPoint(val x: Double, val y: Double, val depth: Double)
data class Camera(
    val yaw: Double = PI/4, val pitch: Double = asin(1/sqrt(3.0)), val zoom: Double = 1.0,
    val panX: Double = 0.0, val panY: Double = 0.0, val perspective: Boolean = false,
    val target: Vector3 = Vector3.Zero,
) {
    private val u = Vector3(cos(yaw),-sin(yaw),0.0)
    private val v = Vector3(sin(yaw)*sin(pitch),cos(yaw)*sin(pitch),cos(pitch))
    private val w = u.cross(v)
    fun project(point: Vector3, width: Double, height: Double, span: Double): ScreenPoint {
        val p = point-target
        val depth = p.dot(w)
        val distance = 4*span
        val factor = if (perspective) distance/(distance-depth).coerceAtLeast(span*.70) else 1.0
        val scale = min(width,height)*.33/span * zoom * factor
        return ScreenPoint(width*(.5+panX)+p.dot(u)*scale,height*(.5+panY)-p.dot(v)*scale,depth)
    }

    fun frontFacing(normal: Vector3) = normal.dot(w) > 1e-8
}

enum class ViewPreset(val label: String, val yaw: Double, val pitch: Double) {
    Iso("等轴测",PI/4,asin(1/sqrt(3.0))), Front("主视",0.0,0.0), Back("后视",PI,0.0),
    Left("左视",-PI/2,0.0), Right("右视",PI/2,0.0), Top("俯视",0.0,PI/2), Bottom("仰视",0.0,-PI/2)
}

fun hitCandidates(projected: List<ScreenPoint>, x: Double, y: Double, radius: Double): Int? =
    projected.withIndex().filter { (_,p) -> hypot(p.x-x,p.y-y) <= radius }
        .minWithOrNull(compareBy<IndexedValue<ScreenPoint>> { hypot(it.value.x-x,it.value.y-y) }.thenByDescending { it.value.depth })
        ?.index?.plus(1)
