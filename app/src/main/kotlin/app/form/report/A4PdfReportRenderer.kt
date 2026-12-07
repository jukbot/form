package app.form.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import app.form.model.CanonicalScan
import app.form.model.GuidanceResult
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import java.io.ByteArrayOutputStream

/**
 * Renders FORM's 2-page Vector A4 PDF report (`595 x 842 pt`) matching
 * `mock/claude-design.html` ("A4 หน้า 1 — สรุปสำหรับทุกคน" & "A4 หน้า 2 — รายละเอียดสำหรับเทรนเนอร์").
 */
class A4PdfReportRenderer(context: Context) {

    private val fonts = A4PdfFonts(context)

    fun render(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        options: ReportRenderOptions,
    ): ByteArray = render(
        scan = scan,
        phoneNormalized = phoneNormalized,
        historyDesc = historyDesc,
        guidance = guidance,
        viewMode = options.viewMode,
        unitSystem = options.unitSystem,
        isEn = options.isEn,
        blackAndWhite = options.blackAndWhite,
        cloudR2Connected = options.cloudR2Connected,
        gymBranchLabel = options.gymBranchLabel,
        deviceModel = options.deviceModel,
        bmhFirmwareVersion = options.bmhFirmwareVersion,
    )

    fun render(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        // Phase II: Use viewMode if compact vs detailed A4 layout toggle is introduced.
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        isEn: Boolean = false,
        blackAndWhite: Boolean = false,
        cloudR2Connected: Boolean = false,
        gymBranchLabel: String = "",
        deviceModel: String = "",
        bmhFirmwareVersion: String = "",
    ): ByteArray {
        val model = A4ReportModelBuilder.build(
            scan = scan,
            phoneNormalized = phoneNormalized,
            historyDesc = historyDesc,
            guidance = guidance,
            unitSystem = unitSystem,
            isEn = isEn,
            cloudR2Connected = cloudR2Connected,
            gymBranchLabel = gymBranchLabel,
            deviceModel = deviceModel,
            bmhFirmwareVersion = bmhFirmwareVersion,
        )
        val pal = A4PdfPalette(blackAndWhite)
        val doc = PdfDocument()
        try {
            val p1Info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val p1 = doc.startPage(p1Info)
            A4Page1Renderer.drawScaled(p1.canvas, model, pal, fonts)
            doc.finishPage(p1)

            if (model.pageCount >= 2 && model.isFullBia) {
                val p2Info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 2).create()
                val p2 = doc.startPage(p2Info)
                A4Page2Renderer.drawScaled(p2.canvas, model, pal, fonts)
                doc.finishPage(p2)
            }

            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }

    /**
     * Renders vector A4 pages onto host-inspection bitmaps using the exact same Page 1 / Page 2
     * Canvas code path used for [PdfDocument] output. Callers must recycle bitmaps.
     */
    internal fun renderPageBitmaps(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        isEn: Boolean = false,
        blackAndWhite: Boolean = false,
        cloudR2Connected: Boolean = false,
        gymBranchLabel: String = "",
        deviceModel: String = "",
        bmhFirmwareVersion: String = "",
        scale: Float = 2f,
    ): List<Bitmap> {
        val model = A4ReportModelBuilder.build(
            scan = scan,
            phoneNormalized = phoneNormalized,
            historyDesc = historyDesc,
            guidance = guidance,
            unitSystem = unitSystem,
            isEn = isEn,
            cloudR2Connected = cloudR2Connected,
            gymBranchLabel = gymBranchLabel,
            deviceModel = deviceModel,
            bmhFirmwareVersion = bmhFirmwareVersion,
        )
        val pal = A4PdfPalette(blackAndWhite)
        val w = (PAGE_WIDTH * scale).toInt().coerceAtLeast(PAGE_WIDTH)
        val h = (PAGE_HEIGHT * scale).toInt().coerceAtLeast(PAGE_HEIGHT)
        val bitmaps = mutableListOf<Bitmap>()
        try {
            val p1 = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bitmaps += p1
            Canvas(p1).apply {
                save()
                scale(scale, scale)
                A4Page1Renderer.drawScaled(this, model, pal, fonts)
                restore()
            }
            if (model.pageCount >= 2 && model.isFullBia) {
                val p2 = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bitmaps += p2
                Canvas(p2).apply {
                    save()
                    scale(scale, scale)
                    A4Page2Renderer.drawScaled(this, model, pal, fonts)
                    restore()
                }
            }
            return bitmaps
        } catch (t: Throwable) {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            throw t
        }
    }

    companion object {
        const val PAGE_WIDTH = A4PdfDraw.PAGE_WIDTH
        const val PAGE_HEIGHT = A4PdfDraw.PAGE_HEIGHT
    }
}
