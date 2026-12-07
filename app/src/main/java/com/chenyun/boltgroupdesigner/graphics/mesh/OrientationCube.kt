package com.chenyun.boltgroupdesigner.graphics.mesh

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.domain.model.Vector3
import com.chenyun.boltgroupdesigner.graphics.DimensionRenderer.label

private data class CubeFace(val letter: String, val axis: Int, val side: Double)
private val cube = listOf(CubeFace("右",0,1.0),CubeFace("左",0,-1.0),CubeFace("前",1,1.0),
    CubeFace("后",1,-1.0),CubeFace("上",2,1.0),CubeFace("下",2,-1.0))

@Composable
fun OrientationCube(camera: Camera, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val view = Camera(camera.yaw,camera.pitch)
        fun point(face: CubeFace,a: Double,b: Double) = when (face.axis) {
            0 -> Vector3(face.side,a,b)
            1 -> Vector3(a,face.side,b)
            else -> Vector3(a,b,face.side)
        }
        fun project(p: Vector3) = view.project(p,size.width.toDouble(),size.height.toDouble(),1.6)
        cube.filter { view.frontFacing(point(it,0.0,0.0)) }.sortedBy { project(point(it,0.0,0.0)).depth }.forEach { face ->
            val corners = listOf(-1.0 to -1.0, 1.0 to -1.0, 1.0 to 1.0, -1.0 to 1.0).map { (a,b) -> project(point(face,a,b)) }
            val outline = Path().apply {
                moveTo(corners[0].x.toFloat(),corners[0].y.toFloat())
                corners.drop(1).forEach { lineTo(it.x.toFloat(),it.y.toFloat()) }
                close()
            }
            drawPath(outline,AxisColors[face.axis].copy(alpha=.32f))
            drawPath(outline,scheme.onSurfaceVariant,style=Stroke(1.dp.toPx()))
            val p=project(point(face,0.0,0.0))
            label(measurer,face.letter,Offset(p.x.toFloat()-6.dp.toPx(),p.y.toFloat()-8.dp.toPx()),scheme.onSurface)
        }
    }
}
