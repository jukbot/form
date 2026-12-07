package app.form.report

import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * Fallback Android PrintManager adapter streaming a pre-rendered A4 PDF file on an IO thread.
 */
class PdfFilePrintAdapter(
    private val pdfFile: File,
    private val jobTitle: String,
) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("$jobTitle.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        ioExecutor.execute {
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return@execute
            }
            runCatching {
                FileInputStream(pdfFile).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        val buf = ByteArray(16_384)
                        while (true) {
                            if (cancellationSignal?.isCanceled == true) {
                                callback.onWriteCancelled()
                                return@execute
                            }
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                        }
                    }
                }
            }.fold(
                onSuccess = { callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) },
                onFailure = { err -> callback.onWriteFailed(err.message ?: "PDF write failed") },
            )
        }
    }

    private companion object {
        val ioExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "form-pdf-print").apply { isDaemon = true }
        }
    }
}
