package com.chenyun.boltgroupdesigner.graphics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chenyun.boltgroupdesigner.ui.theme.SecondaryInk

object DimensionRenderer {
    fun DrawScope.label(measurer: TextMeasurer, value: String, at: Offset, color: Color = SecondaryInk) {
        drawText(measurer, value, topLeft = at, style = TextStyle(color = color, fontSize = 12.sp))
    }

    fun DrawScope.dimension(from: Offset, to: Offset, measurer: TextMeasurer, value: String, textAt: Offset, color: Color = SecondaryInk) {
        drawLine(color, from, to, 1.dp.toPx())
        val tick = Offset(3.dp.toPx(), -3.dp.toPx())
        drawLine(color, from - tick, from + tick, 1.dp.toPx())
        drawLine(color, to - tick, to + tick, 1.dp.toPx())
        label(measurer, value, textAt, color)
    }
}
