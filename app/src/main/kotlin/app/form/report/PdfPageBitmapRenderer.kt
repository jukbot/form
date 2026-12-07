package app.form.report

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

data class RenderedPdfPage(
    val pageCount: Int,
    val bitmap: Bitmap?,
)

/**
 * Shared cancellation-safe PDF page rasterizer sized for ZC-356's 600x1024 screen
 * (~2.0 MiB ARGB_8888 per page instead of oversampling to 794x1123).
 */
object PdfPageBitmapRenderer {
    const val DEFAULT_TARGET_WIDTH_PX = 600

    suspend fun renderPage(
        pdfFile: File,
        pageIndex: Int,
        targetWidthPx: Int = DEFAULT_TARGET_WIDTH_PX,
    ): Result<RenderedPdfPage> = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount.coerceAtLeast(1)
                    val safeIdx = pageIndex.coerceIn(0, count - 1)
                    if (renderer.pageCount <= 0) {
                        return@runCatching RenderedPdfPage(pageCount = count, bitmap = null)
                    }
                    renderer.openPage(safeIdx).use { page ->
                        val h = ((targetWidthPx.toFloat() / page.width) * page.height).toInt().coerceAtLeast(100)
                        val bmp = Bitmap.createBitmap(targetWidthPx, h, Bitmap.Config.ARGB_8888)
                        try {
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            ensureActive()
                            RenderedPdfPage(pageCount = count, bitmap = bmp)
                        } catch (t: Throwable) {
                            if (!bmp.isRecycled) bmp.recycle()
                            throw t
                        }
                    }
                }
            }
        }
    }
}
