package app.form.report

import app.form.admin.AppSettings
import app.form.admin.DeviceHardwareInfo
import app.form.hal.ReportPrinter
import app.form.hal.printer.EscPosBandEncoder
import app.form.model.CanonicalScan
import app.form.model.GuidanceResult
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class PreviewPageResult(
    val rendered: RenderedPdfPage,
    val sourceLabel: String,
)

/**
 * Deep unified reporting module owning metadata assembly, A4/58mm rendering, PDF artifact caching,
 * bitmap preview generation, and printer dispatch behind one interface.
 */
class ReportPipeline(
    private val settingsProvider: () -> AppSettings,
    private val renderA4WithOptions: (CanonicalScan, String?, List<CanonicalScan>, GuidanceResult, ReportRenderOptions) -> ByteArray,
    private val renderThermalWithOptions: (CanonicalScan, String?, List<CanonicalScan>, GuidanceResult, ReportRenderOptions, Boolean) -> EscPosBandEncoder.EncodedJob,
    val fileManager: ReportFileManager,
    private val previewCacheDir: File,
    usbA4Printer: ReportPrinter,
    printThermalJob: suspend (EscPosBandEncoder.EncodedJob) -> Result<Long>,
    onAndroidPrintManagerFallback: ((jobTitle: String, pdfFile: File) -> Boolean)? = null,
    private val firmwareVersionProvider: () -> String? = { null },
    private val deviceModelProvider: () -> String = { DeviceHardwareInfo.currentDeviceModel() },
    private val pageRasterizer: suspend (File, Int) -> Result<RenderedPdfPage> = { file, pageIdx ->
        PdfPageBitmapRenderer.renderPage(file, pageIdx)
    },
) {
    private val previewMutex = Mutex()
    private var cachedPreviewKey: String? = null
    private var cachedPreviewFile: File? = null

    private val printCoordinator: ReportPrintCoordinator = ReportPrintCoordinator(
        settingsProvider = settingsProvider,
        renderA4Pdf = { scan, phone, history, guidance, mode, unit ->
            renderA4WithOptions(scan, phone, history, guidance, buildOptions(unit, mode))
        },
        renderThermal58mm = { scan, phone, history, guidance, mode, unit ->
            renderThermalWithOptions(scan, phone, history, guidance, buildOptions(unit, mode), phone == null)
        },
        savePdfArtifact = { uuid, bytes, isGuest ->
            fileManager.writeReportPdf(uuid, bytes, isGuest)
        },
        usbA4Printer = usbA4Printer,
        printThermalJob = printThermalJob,
        onAndroidPrintManagerFallback = onAndroidPrintManagerFallback,
    )

    fun buildOptions(
        unitSystem: UnitSystem? = null,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
    ): ReportRenderOptions {
        val s = settingsProvider()
        return ReportRenderOptions(
            unitSystem = unitSystem ?: s.unitSystem,
            isEn = s.isEnglish,
            blackAndWhite = s.a4ColorMode == "BW",
            cloudR2Connected = s.isCloudR2Connected,
            gymBranchLabel = s.gymHeaderLabel,
            deviceModel = deviceModelProvider(),
            bmhFirmwareVersion = firmwareVersionProvider()?.takeIf { it.isNotBlank() } ?: s.bmhFirmwareVersion,
            viewMode = viewMode,
        )
    }

    /**
     * Renders a single preview page bitmap off the main thread. Reuses a single cached preview PDF
     * file while toggling pages (Page 1 <-> Page 2) for the same scan & render options, so Compose
     * screens never touch [File.createTempFile] or [previewCacheDir].
     */
    suspend fun renderPreviewPage(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode,
        pageIndex: Int,
        preferSavedFile: Boolean,
        isEn: Boolean,
    ): Result<PreviewPageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val savedFile = if (preferSavedFile) fileManager.findReportFile(scan.scanUuid) else null
            if (savedFile != null) {
                val rendered = pageRasterizer(savedFile, pageIndex).getOrThrow()
                val label = if (isEn) "Saved file: ${savedFile.name}" else "ไฟล์ที่บันทึกไว้: ${savedFile.name}"
                return@runCatching PreviewPageResult(rendered = rendered, sourceLabel = label)
            }

            val opts = buildOptions(viewMode = viewMode)
            val cacheKey = "${scan.scanUuid}|${phoneNormalized.orEmpty()}|${opts.hashCode()}|${historyDesc.size}"
            val pdfFile = previewMutex.withLock {
                val existing = cachedPreviewFile
                if (cachedPreviewKey == cacheKey && existing != null && existing.exists()) {
                    existing
                } else {
                    existing?.delete()
                    previewCacheDir.mkdirs()
                    val created = File.createTempFile("form_preview_", ".pdf", previewCacheDir)
                    try {
                        val bytes = renderA4WithOptions(scan, phoneNormalized, historyDesc, guidance, opts)
                        created.writeBytes(bytes)
                        cachedPreviewKey = cacheKey
                        cachedPreviewFile = created
                        created
                    } catch (t: Throwable) {
                        created.delete()
                        cachedPreviewKey = null
                        cachedPreviewFile = null
                        throw t
                    }
                }
            }
            val rendered = pageRasterizer(pdfFile, pageIndex).getOrThrow()
            val label = if (isEn) {
                "Generated on-the-fly from SQLCipher record"
            } else {
                "สร้างตัวอย่างจากข้อมูลใน SQLCipher"
            }
            PreviewPageResult(rendered = rendered, sourceLabel = label)
        }
    }

    suspend fun clearPreviewCache() = withContext(Dispatchers.IO) {
        previewMutex.withLock {
            cachedPreviewFile?.delete()
            cachedPreviewFile = null
            cachedPreviewKey = null
        }
    }

    suspend fun print(request: PrintRequest): PrintOutcome = printCoordinator.print(request)
}
