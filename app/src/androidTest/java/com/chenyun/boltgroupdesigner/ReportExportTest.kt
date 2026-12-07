package com.chenyun.boltgroupdesigner

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import com.chenyun.boltgroupdesigner.ui.components.fraction
import com.chenyun.boltgroupdesigner.ui.components.writeReport
import com.chenyun.boltgroupdesigner.ui.result.ReportSection
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ReportExportTest {
    @Test fun exportsReadableMultipagePdf() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("bolt-report-", ".pdf",context.cacheDir)
        try {
            file.outputStream().use { out ->
                writeReport(out,"验收 · 预紧",List(30) {
                    ReportSection("刚度与承载", "单位 N/mm。输入与解释独立于公式。",
                        listOf(fraction("k = ","1","Σ(L/EA)")))
                })
            }
            assertTrue(file.length() > 1000)
            ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).let { descriptor ->
                PdfRenderer(descriptor).use { assertTrue(it.pageCount > 1) }
            }
        } finally { file.delete() }
    }
}
