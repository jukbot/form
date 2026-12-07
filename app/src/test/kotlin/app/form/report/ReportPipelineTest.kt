package app.form.report

import app.form.admin.AppSettings
import app.form.hal.ReportPrinter
import app.form.hal.printer.EscPosBandEncoder
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.ScanMode
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ReportPipelineTest {

    private fun sampleScan(uuid: String = "scn-pipe-1") = CanonicalScan(
        scanUuid = uuid,
        userUuid = "u-1",
        measuredAtEpochMs = 1_750_000_000_000L,
        localMinuteOfDay = 600,
        scanMode = ScanMode.FULL_BIA,
        sexAtScan = Gender.MALE,
        ageAtScan = 32,
        heightCmAtScan = 176,
        weightKg = 72.4,
        bmi = 23.4,
        bodyFatPct = 18.2,
        muscleKg = 33.1,
        visceralFatLevel = 7,
        bmrKcal = 1680,
        bodyScore = 84,
    )

    @Test
    fun `ReportPipeline reuses cached preview PDF across pages and dispatches Phase II R2 upload seam`(
        @TempDir tmpDir: File,
    ) = runTest {
        var settings = AppSettings(
            unitSystem = UnitSystem.IMPERIAL,
            languageCode = "en",
            a4ColorMode = "BW",
            gymName = "FORM Lab",
            branchName = "Ari",
            r2Endpoint = "https://acc.r2.cloudflarestorage.com",
            r2Bucket = "form-reports",
            r2Connected = false,
        )
        var renderCalls = 0
        var uploadedKey: String? = null
        val fileMgr = ReportFileManager(File(tmpDir, "reports"), File(tmpDir, "guest_tmp"))
        val previewCache = File(tmpDir, "pdf_preview")

        val pipeline = ReportPipeline(
            settingsProvider = { settings },
            renderA4WithOptions = { _, _, _, _, _ ->
                renderCalls++
                "%PDF-1.4\nTEST".toByteArray()
            },
            renderThermalWithOptions = { _, _, _, _, _, _ ->
                EscPosBandEncoder.encodeMonochromeRows(emptyList())
            },
            fileManager = fileMgr,
            previewCacheDir = previewCache,
            usbA4Printer = object : ReportPrinter {
                override val name: String = "StubUSB"
                override suspend fun isAvailable(): Boolean = false
                override suspend fun printBytes(payload: ByteArray): Result<Unit> = Result.success(Unit)
                override suspend fun closeForHandoff() = Unit
            },
            printThermalJob = { Result.success(50L) },
            firmwareVersionProvider = { "V2.0" },
            deviceModelProvider = { "ZC-356" },
            pageRasterizer = { file, pageIdx ->
                assertTrue(file.exists())
                Result.success(RenderedPdfPage(pageCount = 2, bitmap = null))
            },
            cloudUploader = object : ReportCloudUploader {
                override suspend fun uploadA4Pdf(scanUuid: String, pdfFile: File, settings: AppSettings): Result<String> {
                    uploadedKey = "${settings.r2Bucket}/$scanUuid.pdf"
                    return Result.success("https://cdn.form.fit/$scanUuid.pdf")
                }
            },
        )

        // 1. Options assembly reads settings + firmware cleanly
        val opts = pipeline.buildOptions(viewMode = ReportViewMode.ADVANCED)
        assertEquals(UnitSystem.IMPERIAL, opts.unitSystem)
        assertTrue(opts.isEn)
        assertTrue(opts.blackAndWhite)
        assertEquals("FORM Lab · Ari", opts.gymBranchLabel)
        assertEquals("V2.0", opts.bmhFirmwareVersion)

        // 2. Preview rendering caches temp PDF across Page 1 -> Page 2 toggles (only 1 render call)
        val scan = sampleScan()
        val guidance = GuidanceEngine.evaluate(scan, null)
        val p1 = pipeline.renderPreviewPage(scan, "0812345678", emptyList(), guidance, ReportViewMode.NORMAL, 0, false, isEn = true)
        val p2 = pipeline.renderPreviewPage(scan, "0812345678", emptyList(), guidance, ReportViewMode.NORMAL, 1, false, isEn = true)
        assertTrue(p1.isSuccess && p2.isSuccess)
        assertEquals(1, renderCalls)

        // 3. Clearing preview cache deletes temp files cleanly
        pipeline.clearPreviewCache()
        assertEquals(0, previewCache.listFiles().orEmpty().size)

        // 4. Phase II Cloudflare R2 upload fails safely when disconnected, succeeds when connected
        val offlineRes = pipeline.uploadA4ToCloud(scan, "0812345678", emptyList(), guidance)
        assertTrue(offlineRes.isFailure)

        settings = settings.copy(r2Connected = true)
        val onlineRes = pipeline.uploadA4ToCloud(scan, "0812345678", emptyList(), guidance)
        assertTrue(onlineRes.isSuccess)
        assertEquals("https://cdn.form.fit/scn-pipe-1.pdf", onlineRes.getOrNull())
        assertEquals("form-reports/scn-pipe-1.pdf", uploadedKey)
        assertFalse(fileMgr.findReportFile("scn-pipe-1") == null)
    }
}
