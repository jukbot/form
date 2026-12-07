package app.form.report

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import app.form.hal.printer.EscPosBandEncoder
import app.form.model.CanonicalScan
import app.form.model.ExtendedBodyMetrics
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.MetricRange
import app.form.model.ScanMode
import app.form.model.SegmentalSummary
import app.form.model.SegmentalValues
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Host-side Robolectric Native Graphics test exercising the real Android Skia/HarfBuzz
 * Canvas + bundled TTF fonts (`IBM Plex Sans Thai` + `Space Grotesk`) inside [A4PdfReportRenderer]
 * and [Thermal58mmReportRenderer], exporting high-res PNG and ESC/POS sample artifacts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportSampleRenderTest {

    private fun outDir(): File {
        val path = System.getProperty("form.reportSampleDir") ?: "build/report-samples"
        return File(path).apply { mkdirs() }
    }

    private fun makeScan(
        uuid: String,
        epochMs: Long,
        weightKg: Double,
        bodyFatPct: Double,
        muscleKg: Double,
        visceralFat: Int,
        bodyScore: Int,
    ): CanonicalScan {
        val bmi = weightKg / (1.72 * 1.72)
        val fatMass = weightKg * (bodyFatPct / 100.0)
        val ffm = weightKg - fatMass
        return CanonicalScan(
            scanUuid = uuid,
            userUuid = "user-demo-001",
            measuredAtEpochMs = epochMs,
            localMinuteOfDay = 585,
            scanMode = ScanMode.FULL_BIA,
            sexAtScan = Gender.MALE,
            ageAtScan = 31,
            heightCmAtScan = 172,
            weightKg = weightKg,
            bmi = bmi,
            bodyFatPct = bodyFatPct,
            bodyFatLowPct = 12.0,
            bodyFatHighPct = 20.0,
            muscleKg = muscleKg,
            muscleLowKg = 27.0,
            muscleHighKg = 33.0,
            visceralFatLevel = visceralFat,
            bmrKcal = 1530,
            bodyScore = bodyScore,
            segmental = SegmentalSummary(
                fatKg = SegmentalValues(
                    rightArm = fatMass * 0.068,
                    leftArm = fatMass * 0.066,
                    trunk = fatMass * 0.525,
                    rightLeg = fatMass * 0.171,
                    leftLeg = fatMass * 0.170,
                ),
                fatPctStandard = SegmentalValues(96.0, 94.0, 102.0, 93.0, 92.0),
                muscleKg = SegmentalValues(
                    rightArm = 3.12,
                    leftArm = 3.04,
                    trunk = 23.60,
                    rightLeg = 8.95,
                    leftLeg = 8.89,
                ),
                musclePctStandard = SegmentalValues(106.0, 104.0, 102.0, 105.0, 104.0),
            ),
            extended = ExtendedBodyMetrics(
                bodyWaterKg = MetricRange(38.1, 34.0, 41.0),
                bodyFatMassKg = MetricRange(fatMass, 9.0, 15.0),
                proteinKg = MetricRange(10.3, 9.2, 11.4),
                mineralsKg = MetricRange(3.5, 3.0, 4.0),
                fatFreeMassKg = MetricRange(ffm, 49.0, 58.0),
                muscleMassKg = MetricRange(48.9, 45.0, 54.0),
                boneMassKg = MetricRange(2.9, 2.5, 3.3),
                skeletalMuscleKg = MetricRange(muscleKg, 27.0, 33.0),
                intracellularWaterKg = MetricRange(23.7, 21.0, 26.0),
                extracellularWaterKg = MetricRange(14.4, 12.5, 16.0),
                bodyCellMassKg = MetricRange(34.0, 30.0, 38.0),
                subcutaneousFatMassKg = fatMass * 0.82,
                bodyAge = 34,
                bodyType = 1,
                smi = 74,
                whr = MetricRange(0.87, 0.78, 0.90),
                visceralFatLow = 1,
                visceralFatHigh = 9,
                obesityDegreePct = 104.2,
                obesityDegreeLow = 90,
                obesityDegreeHigh = 110,
                bmiLow = 18.5,
                bmiHigh = 22.9,
                bmrLowKcal = 1420,
                bmrHighKcal = 1640,
                recommendedCaloriesKcal = 2080,
                idealWeightKg = 64.0,
                targetWeightKg = 64.0,
                weightControlKg = -2.2,
                muscleControlKg = 1.6,
                fatControlKg = -3.8,
                subcutaneousFatPct = MetricRange(18.6, 12.0, 20.0),
                impedance20kHzOhm = SegmentalValues(278.4, 281.9, 29.1, 245.2, 247.8),
                impedance100kHzOhm = SegmentalValues(235.6, 238.4, 22.0, 209.8, 211.5),
            ),
        )
    }

    private fun savePngAndAssertInk(bmp: Bitmap, file: File) {
        var darkPixels = 0
        val stepX = (bmp.width / 80).coerceAtLeast(1)
        val stepY = (bmp.height / 80).coerceAtLeast(1)
        for (y in 0 until bmp.height step stepY) {
            for (x in 0 until bmp.width step stepX) {
                val px = bmp.getPixel(x, y)
                val lum = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
                if (lum < 140) darkPixels++
            }
        }
        assertTrue("Expected rendered dark ink pixels in ${file.name}, got $darkPixels", darkPixels > 25)
        FileOutputStream(file).use { out ->
            assertTrue("PNG compress failed for ${file.name}", bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
        }
    }

    private fun saveEscPosAndAssert(job: EscPosBandEncoder.EncodedJob, file: File) {
        val baos = ByteArrayOutputStream(job.totalBytes)
        job.chunks.forEach { baos.write(it) }
        val bytes = baos.toByteArray()
        assertEquals(job.totalBytes, bytes.size)
        assertTrue("ESC/POS output too small: ${bytes.size}", bytes.size > 500)
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals(0x40.toByte(), bytes[1])
        file.writeBytes(bytes)
    }

    @Test
    fun renderA4And58mmSamplesFromAppRenderers() {
        val context = RuntimeEnvironment.getApplication()
        val a4Renderer = A4PdfReportRenderer(context)
        val thermalRenderer = Thermal58mmReportRenderer(context)
        val dir = outDir()

        val dayMs = 86_400_000L
        val baseMs = 1_764_640_000_000L // ~Dec 2025
        val s1 = makeScan("scan-01", baseMs - 28 * dayMs, 68.5, 24.4, 25.9, 8, 72)
        val s2 = makeScan("scan-02", baseMs - 21 * dayMs, 67.9, 23.8, 26.0, 8, 74)
        val s3 = makeScan("scan-03", baseMs - 14 * dayMs, 67.3, 23.1, 26.2, 7, 75)
        val s4 = makeScan("scan-04", baseMs - 7 * dayMs, 66.8, 22.5, 26.4, 7, 76)
        val s5 = makeScan("scan-05", baseMs, 66.2, 21.8, 26.6, 6, 78)
        val historyDesc = listOf(s5, s4, s3, s2, s1)
        val memberGuidance = GuidanceEngine.evaluate(s5, s4)

        // 1. A4 Member TH Color (2 pages)
        val thColorPages = a4Renderer.renderPageBitmaps(
            scan = s5,
            phoneNormalized = "0812345678",
            historyDesc = historyDesc,
            guidance = memberGuidance,
            unitSystem = UnitSystem.METRIC,
            isEn = false,
            blackAndWhite = false,
            cloudR2Connected = false,
            gymBranchLabel = "FORM Fitness · สาขาอารีย์",
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "v1.4.2",
            scale = 2f,
        )
        assertEquals(2, thColorPages.size)
        try {
            savePngAndAssertInk(thColorPages[0], File(dir, "a4_member_th_color_p1.png"))
            savePngAndAssertInk(thColorPages[1], File(dir, "a4_member_th_color_p2.png"))
        } finally {
            thColorPages.forEach { if (!it.isRecycled) it.recycle() }
        }

        // 2. A4 Member TH B&W (2 pages)
        val thBwPages = a4Renderer.renderPageBitmaps(
            scan = s5,
            phoneNormalized = "0812345678",
            historyDesc = historyDesc,
            guidance = memberGuidance,
            unitSystem = UnitSystem.METRIC,
            isEn = false,
            blackAndWhite = true,
            cloudR2Connected = false,
            gymBranchLabel = "FORM Fitness · สาขาอารีย์",
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "v1.4.2",
            scale = 2f,
        )
        assertEquals(2, thBwPages.size)
        try {
            savePngAndAssertInk(thBwPages[0], File(dir, "a4_member_th_bw_p1.png"))
            savePngAndAssertInk(thBwPages[1], File(dir, "a4_member_th_bw_p2.png"))
        } finally {
            thBwPages.forEach { if (!it.isRecycled) it.recycle() }
        }

        // 3. A4 Member EN Color (2 pages)
        val enColorPages = a4Renderer.renderPageBitmaps(
            scan = s5,
            phoneNormalized = "0812345678",
            historyDesc = historyDesc,
            guidance = memberGuidance,
            unitSystem = UnitSystem.METRIC,
            isEn = true,
            blackAndWhite = false,
            cloudR2Connected = false,
            gymBranchLabel = "FORM Fitness · Ari Branch",
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "v1.4.2",
            scale = 2f,
        )
        assertEquals(2, enColorPages.size)
        try {
            savePngAndAssertInk(enColorPages[0], File(dir, "a4_member_en_color_p1.png"))
            savePngAndAssertInk(enColorPages[1], File(dir, "a4_member_en_color_p2.png"))
        } finally {
            enColorPages.forEach { if (!it.isRecycled) it.recycle() }
        }

        // 4. 58mm Thermal Slip: Member TH (ADVANCED)
        val (memberThBmp, memberThJob) = thermalRenderer.renderPreviewBitmapAndJob(
            scan = s5,
            phoneNormalized = "0812345678",
            historyDesc = historyDesc,
            guidance = memberGuidance,
            viewMode = ReportViewMode.ADVANCED,
            unitSystem = UnitSystem.METRIC,
            isEn = false,
            isGuest = false,
            cloudR2Connected = false,
            gymBranchLabel = "FORM Fitness · สาขาอารีย์",
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "v1.4.2",
        )
        try {
            savePngAndAssertInk(memberThBmp, File(dir, "slip_58mm_member_th.png"))
            saveEscPosAndAssert(memberThJob, File(dir, "slip_58mm_member_th.escpos.bin"))
        } finally {
            if (!memberThBmp.isRecycled) memberThBmp.recycle()
        }

        // 5. 58mm Thermal Slip: Guest TH (NORMAL — tests fallback when BMH FW not reported)
        val guestGuidance = GuidanceEngine.evaluate(s5, null)
        val (guestThBmp, guestThJob) = thermalRenderer.renderPreviewBitmapAndJob(
            scan = s5,
            phoneNormalized = null,
            historyDesc = emptyList(),
            guidance = guestGuidance,
            viewMode = ReportViewMode.NORMAL,
            unitSystem = UnitSystem.METRIC,
            isEn = false,
            isGuest = true,
            cloudR2Connected = false,
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "",
        )
        try {
            savePngAndAssertInk(guestThBmp, File(dir, "slip_58mm_guest_th.png"))
            saveEscPosAndAssert(guestThJob, File(dir, "slip_58mm_guest_th.escpos.bin"))
        } finally {
            if (!guestThBmp.isRecycled) guestThBmp.recycle()
        }

        // 6. 58mm Thermal Slip: Member EN (NORMAL)
        val (memberEnBmp, memberEnJob) = thermalRenderer.renderPreviewBitmapAndJob(
            scan = s5,
            phoneNormalized = "0812345678",
            historyDesc = historyDesc,
            guidance = memberGuidance,
            viewMode = ReportViewMode.NORMAL,
            unitSystem = UnitSystem.METRIC,
            isEn = true,
            isGuest = false,
            cloudR2Connected = false,
            gymBranchLabel = "FORM Fitness · Ari Branch",
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "v1.4.2",
        )
        try {
            savePngAndAssertInk(memberEnBmp, File(dir, "slip_58mm_member_en.png"))
            saveEscPosAndAssert(memberEnJob, File(dir, "slip_58mm_member_en.escpos.bin"))
        } finally {
            if (!memberEnBmp.isRecycled) memberEnBmp.recycle()
        }
    }
}
