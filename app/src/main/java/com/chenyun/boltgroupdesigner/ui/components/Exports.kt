package com.chenyun.boltgroupdesigner.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chenyun.boltgroupdesigner.data.local.DraftCodec
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import com.chenyun.boltgroupdesigner.ui.result.ReportSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

@Composable
internal fun FileExport(label: String, name: String, mime: String, modifier: Modifier = Modifier,
    drawExport: suspend (OutputStream) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(drawExport)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        if (uri != null) scope.launch {
            busy = true
            message = try {
                val output = withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri) }
                    ?: error("无法打开文件")
                output.use { latest(it) }
                "导出已保存"
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "导出失败，请重试或检查目标目录"
            } finally {
                busy = false
            }
        }
    }
    OutlinedButton({ launcher.launch(name) },modifier.heightIn(min=48.dp),enabled = !busy) {
        Text(if (busy) "正在导出…" else label)
    }
    if (message.isNotEmpty()) Text(message,style = MaterialTheme.typography.bodyMedium)
}

fun Modifier.recordForExport(layer: GraphicsLayer) = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

@Composable
internal fun PngExport(layer: GraphicsLayer, name: String, title: String, metadata: String, legend: String) {
    FileExport("导出 PNG",name,"image/png") { stream ->
        val original = layer.toImageBitmap().asAndroidBitmap()
        withContext(Dispatchers.IO) {
            val width = maxOf(original.width,680)
            val imageHeight = ((original.height.toLong() * width) / original.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
            fun layout(text: String, size: Float, color: Int) = StaticLayout.Builder.obtain(text,0,text.length,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=size; this.color=color },width-36)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
            val heading = layout(title,25f,Color.rgb(24,42,63))
            val detail = layout(metadata,17f,Color.DKGRAY)
            val foot = layout(legend,17f,Color.DKGRAY)
            val header = heading.height+detail.height+42
            val output = Bitmap.createBitmap(width,imageHeight+header+foot.height+24,Bitmap.Config.ARGB_8888)
            val source = if (original.config == Bitmap.Config.HARDWARE)
                original.copy(Bitmap.Config.ARGB_8888,false) ?: error("无法转换图形") else original
            try {
                val canvas = Canvas(output)
                canvas.drawColor(Color.WHITE)
                fun drawBlock(block: StaticLayout, top: Float) {
                    canvas.save()
                    canvas.translate(18f,top)
                    block.draw(canvas)
                    canvas.restore()
                }
                drawBlock(heading,14f)
                drawBlock(detail,20f+heading.height)
                canvas.drawBitmap(source,null,android.graphics.Rect(0,header,width,header+imageHeight),Paint(Paint.FILTER_BITMAP_FLAG))
                drawBlock(foot,header+imageHeight+10f)
                check(output.compress(Bitmap.CompressFormat.PNG,100,stream))
            } finally {
                if (source !== original) source.recycle()
                output.recycle()
            }
        }
    }
}

@Composable
internal fun ProjectJsonExport(draft: DesignInput) {
    FileExport("导出工程 JSON","BoltGroupDesigner-project.json","application/json") { out ->
        withContext(Dispatchers.IO) { out.write(DraftCodec.encode(draft).toString(2).toByteArray()) }
    }
}

@Composable
internal fun PdfExport(name: String, sections: List<ReportSection>) {
    FileExport("导出计算报告 PDF","BoltGroupDesigner_V1.6.0-report.pdf","application/pdf") { out ->
        withContext(Dispatchers.IO) { writeReport(out,name,sections) }
    }
}

internal fun writeReport(out: OutputStream, title: String, entries: List<ReportSection>) {
    val doc = PdfDocument()
    var index = 0
    var page: PdfDocument.Page? = null
    var y = 0
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    fun openPage() {
        page?.let(doc::finishPage)
        page = doc.startPage(PdfDocument.PageInfo.Builder(595,842,++index).create())
        val canvas = requireNotNull(page).canvas
        paint.textSize = 9f
        paint.color = Color.GRAY
        paint.typeface = Typeface.DEFAULT
        canvas.drawText("BoltGroupDesigner  V1.6.0  ·  $index",38f,814f,paint)
        y = 38
    }
    fun paragraph(text: String, size: Float, centered: Boolean = false, bold: Boolean = false) {
        paint.textSize = size
        paint.color = Color.rgb(22,40,61)
        paint.typeface = if (centered) Typeface.SERIF else if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val layout = StaticLayout.Builder.obtain(text,0,text.length,paint,519).setIncludePad(false)
            .setAlignment(if(centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL).build()
        for (i in 0 until layout.lineCount) {
            if (y+size+6 > 784) {
                val savedSize = paint.textSize
                val savedColor = paint.color
                val savedFont = paint.typeface
                openPage()
                paint.textSize = savedSize
                paint.color = savedColor
                paint.typeface = savedFont
            }
            val start = layout.getLineStart(i)
            val end = layout.getLineVisibleEnd(i)
            val left = if (centered) 38f+(519-layout.getLineWidth(i))/2 else 38f
            requireNotNull(page).canvas.drawText(text,start,end,left,y+size,paint)
            y += (size+6).toInt()
        }
        y += if (centered) 4 else 6
    }
    try {
        openPage()
        paragraph(title,21f,bold=true)
        for (entry in entries) {
            if (y>730) openPage()
            paragraph(entry.title,15f,bold=true)
            entry.equations.forEach { paragraph(it.plainText(),14f,centered=true) }
            paragraph(entry.body,11f)
        }
        page?.let(doc::finishPage)
        doc.writeTo(out)
    } finally { doc.close() }
}
