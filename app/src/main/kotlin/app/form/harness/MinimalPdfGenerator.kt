package app.form.harness

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a lightweight single-page A4 PDF (595 x 842 pt) using Android's native PdfDocument
 * to validate IPP-over-USB `application/pdf` printing in Gate 1A-4.
 */
object MinimalPdfGenerator {
    fun buildGate1A4TestPdf(): ByteArray {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.BLACK
                textSize = 24f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val bodyPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 14f
                isAntiAlias = true
            }
            val linePaint = Paint().apply {
                color = Color.BLACK
                strokeWidth = 2f
            }

            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

            canvas.drawText("FORM — Gate 1A-4 IPP-over-USB A4 Test", 48f, 72f, titlePaint)
            canvas.drawLine(48f, 88f, 547f, 88f, linePaint)
            canvas.drawText("Generated at: $timestamp", 48f, 120f, bodyPaint)
            canvas.drawText("Device: ZC-356 (RK3566 / Android 11 API 30)", 48f, 148f, bodyPaint)
            canvas.drawText("Format: application/pdf (595 x 842 pt A4)", 48f, 176f, bodyPaint)
            canvas.drawText("If you can read this clearly on A4 paper, Gate 1A-4 PASSES.", 48f, 220f, bodyPaint)

            doc.finishPage(page)

            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }
}
