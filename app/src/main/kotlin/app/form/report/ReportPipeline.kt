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

/**
 * Phase II seam for uploading generated A4 PDFs to Cloudflare R2 and returning a public/signed URL
 * for member QR handoff.
 */
interface ReportCloudUploader {
    suspend fun uploadA4Pdf(
        scanUuid: String,
        pdfFile: File,
        settings: AppSettings,
    ): Result<String>
}

object DisabledReportCloudUploader : ReportCloudUploader {
    override suspend fun uploadA4Pdf(
        scanUuid: String,
        pdfFile: File,
        settings: AppSettings,
    ): Result<String> = Result.failure(
        UnsupportedOperationException("Cloudflare R2 upload is not configured yet"),
    )
}

data class PreviewPageResult(
    val rendered: RenderedPdfPage,
    val sourceLabel: String,
)

/**
 * Unified report pipeline collapsing metadata assembly, A4/58mm rendering, PDF artifact caching,
 * bitmap preview generation, printer dispatch, and the Phase II Cloudflare R2 upload seam
 * into one deep module (eliminates temp-file I/O in Compose UI and glue closures in DI).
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
    private val cloudUploader: ReportCloudUploader = DisabledReportCloudUploader,
) {
    private val previewMutex = Mutex()
    private var cachedPreviewKey: String? = null
    private var cachedPreviewFile: File? = null

    val printCoordinator: ReportPrintCoordinator = ReportPrintCoordinator(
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

    suspend fun renderA4Bytes(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
    ): ByteArray = withContext(Dispatchers.IO) {
        renderA4WithOptions(scan, phoneNormalized, historyDesc, guidance, buildOptions(viewMode = viewMode))
    }

    suspend fun exportA4Pdf(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
        isGuest: Boolean = phoneNormalized == null,
    ): File = withContext(Dispatchers.IO) {
        val bytes = renderA4WithOptions(scan, phoneNormalized, historyDesc, guidance, buildOptions(viewMode = viewMode))
        fileManager.writeReportPdf(scan.scanUuid, bytes, isGuest)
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

    // Phase II: Renders A4 PDF and dispatches it to the Cloudflare R2 uploader adapter.
    suspend fun uploadA4ToCloud(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
    ): Result<String> = withContext(Dispatchers.IO) {
        val settings = settingsProvider()
        if (!settings.isCloudR2Connected) {
            return@withContext Result.failure(IllegalStateException("Cloudflare R2 is not connected"))
        }
        val pdfFile = exportA4Pdf(
            scan = scan,
            phoneNormalized = phoneNormalized,
            historyDesc = historyDesc,
            guidance = guidance,
            viewMode = viewMode,
            isGuest = phoneNormalized == null,
        )
        cloudUploader.uploadA4Pdf(scan.scanUuid, pdfFile, settings)
    }
}
