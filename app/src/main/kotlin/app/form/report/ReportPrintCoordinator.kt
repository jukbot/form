package app.form.report

import app.form.admin.AppSettings
import app.form.hal.ReportPrinter
import app.form.hal.printer.EscPosBandEncoder
import app.form.hal.printer.LanA4Printer
import app.form.hal.printer.LanPrintMode
import app.form.model.CanonicalScan
import app.form.model.GuidanceResult
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class PrintTarget {
    AUTO,
    A4,
    THERMAL_58MM,
}

sealed interface PrintOutcome {
    val savedPdfPath: String? get() = null
    data class Disabled(val reasonTh: String) : PrintOutcome
    data class Printed(val channel: String, override val savedPdfPath: String? = null) : PrintOutcome
    data class Failed(val reasonTh: String, override val savedPdfPath: String? = null) : PrintOutcome
}

data class PrintRequest(
    val scan: CanonicalScan,
    val phoneNormalized: String?,
    val historyDesc: List<CanonicalScan>,
    val guidance: GuidanceResult,
    val viewMode: ReportViewMode = ReportViewMode.NORMAL,
    val isGuest: Boolean = false,
    val target: PrintTarget = PrintTarget.AUTO,
    /** Set true only for explicit Admin test-print triggers so hardware can be verified before enabling for kiosk users. */
    val ignoreEnableToggle: Boolean = false,
)

/**
 * Coordinates A4 PDF and 58mm thermal printing strictly honoring [AppSettings] defaults
 * (`enable58mmPrinter = false`, `enableA4Printer = false`).
 *
 * A4 routing order:
 * 1. Driverless IPP-over-USB (`UsbIppA4Printer`, honoring locked VID:PID when set)
 * 2. LAN IPP 631 / Raw TCP 9100 (`LanA4Printer`, when `lanA4Host` is configured)
 * 3. Android `PrintManager` fallback (`onAndroidPrintManagerFallback`, if provided)
 */
class ReportPrintCoordinator(
    private val settingsProvider: () -> AppSettings,
    private val renderA4Pdf: (CanonicalScan, String?, List<CanonicalScan>, GuidanceResult, ReportViewMode, UnitSystem) -> ByteArray,
    private val renderThermal58mm: (CanonicalScan, String?, List<CanonicalScan>, GuidanceResult, ReportViewMode, UnitSystem) -> EscPosBandEncoder.EncodedJob,
    private val savePdfArtifact: suspend (scanUuid: String, pdfBytes: ByteArray, isGuest: Boolean) -> File,
    private val usbA4Printer: ReportPrinter,
    private val lanA4PrinterFactory: (host: String, port: Int, rawTcp: Boolean) -> ReportPrinter = { host, port, rawTcp ->
        LanA4Printer(
            host = host,
            port = port,
            mode = if (rawTcp) LanPrintMode.RAW_TCP_9100 else LanPrintMode.IPP_631,
        )
    },
    private val printThermalJob: suspend (EscPosBandEncoder.EncodedJob) -> Result<Long>,
    private val onAndroidPrintManagerFallback: ((jobTitle: String, pdfFile: File) -> Boolean)? = null,
) {
    private data class A4Attempt(val savedPath: String, val channel: String?, val errorTh: String?)

    suspend fun renderA4PreviewBytes(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
    ): ByteArray = withContext(Dispatchers.IO) {
        val settings = settingsProvider()
        renderA4Pdf(
            scan,
            phoneNormalized,
            historyDesc,
            guidance,
            viewMode,
            settings.unitSystem,
        )
    }

    suspend fun print(request: PrintRequest): PrintOutcome = withContext(Dispatchers.IO) {
        val settings = settingsProvider()
        val wantA4 = when {
            request.target == PrintTarget.THERMAL_58MM -> false
            request.target == PrintTarget.A4 && request.ignoreEnableToggle -> true
            else -> settings.enableA4Printer
        }
        val want58mm = when {
            request.target == PrintTarget.A4 -> false
            request.target == PrintTarget.THERMAL_58MM && request.ignoreEnableToggle -> true
            else -> settings.enable58mmPrinter
        }

        if (!wantA4 && !want58mm) {
            val targetLabel = when (request.target) {
                PrintTarget.A4 -> "เครื่องพิมพ์ A4"
                PrintTarget.THERMAL_58MM -> "เครื่องพิมพ์สลิป 58mm"
                PrintTarget.AUTO -> "เครื่องพิมพ์"
            }
            return@withContext PrintOutcome.Disabled("ปิดการใช้งาน${targetLabel}ไว้ในการตั้งค่า")
        }

        val channels = mutableListOf<String>()
        val errors = mutableListOf<String>()
        var savedPdfPath: String? = null

        if (wantA4) {
            val attempt = printA4(request, settings)
            savedPdfPath = attempt.savedPath
            attempt.channel?.let { channels += it }
            attempt.errorTh?.let { errors += it }
        }

        if (want58mm) {
            val job = renderThermal58mm(
                request.scan,
                request.phoneNormalized,
                request.historyDesc,
                request.guidance,
                request.viewMode,
                settings.unitSystem,
            )
            printThermalJob(job).fold(
                onSuccess = { elapsed -> channels += "58mm Thermal (${elapsed} ms)" },
                onFailure = { err -> errors += "58mm ล้มเหลว: ${err.message}" },
            )
        }

        when {
            channels.isNotEmpty() && errors.isEmpty() ->
                PrintOutcome.Printed(channel = channels.joinToString(" + "), savedPdfPath = savedPdfPath)
            channels.isNotEmpty() ->
                PrintOutcome.Printed(
                    channel = "${channels.joinToString(" + ")} (บางส่วนไม่สำเร็จ: ${errors.joinToString("; ")})",
                    savedPdfPath = savedPdfPath,
                )
            else ->
                PrintOutcome.Failed(reasonTh = errors.joinToString("; "), savedPdfPath = savedPdfPath)
        }
    }

    private suspend fun printA4(request: PrintRequest, settings: AppSettings): A4Attempt {
        val pdfBytes = renderA4Pdf(
            request.scan,
            request.phoneNormalized,
            request.historyDesc,
            request.guidance,
            request.viewMode,
            settings.unitSystem,
        )
        val savedFile = savePdfArtifact(request.scan.scanUuid, pdfBytes, request.isGuest)
        val savedPath = savedFile.absolutePath

        if (usbA4Printer.isAvailable()) {
            val res = usbA4Printer.printBytes(pdfBytes)
            return if (res.isSuccess) {
                A4Attempt(savedPath, channel = "USB IPP A4", errorTh = null)
            } else {
                A4Attempt(savedPath, channel = null, errorTh = "USB A4 พิมพ์ไม่สำเร็จ: ${res.exceptionOrNull()?.message}")
            }
        }

        val host = settings.lanA4Host.trim()
        if (host.isNotEmpty()) {
            val lanPrinter = lanA4PrinterFactory(host, settings.lanA4Port, settings.lanA4RawTcp)
            if (lanPrinter.isAvailable()) {
                val res = lanPrinter.printBytes(pdfBytes)
                return if (res.isSuccess) {
                    A4Attempt(savedPath, channel = "LAN A4 ($host:${settings.lanA4Port})", errorTh = null)
                } else {
                    A4Attempt(savedPath, channel = null, errorTh = "LAN A4 พิมพ์ไม่สำเร็จ: ${res.exceptionOrNull()?.message}")
                }
            }
        }

        val fallback = onAndroidPrintManagerFallback
        if (fallback != null && fallback("FORM-${request.scan.scanUuid.take(8)}", savedFile)) {
            return A4Attempt(savedPath, channel = "Android PrintManager", errorTh = null)
        }

        return A4Attempt(savedPath, channel = null, errorTh = "ไม่พบเครื่องพิมพ์ A4 (USB/LAN)")
    }
}
