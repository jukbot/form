package app.form.report

import app.form.admin.AppSettings
import app.form.hal.ReportPrinter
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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReportTemplatesTest {

    private val thaiRegex = Regex("[\\u0E00-\\u0E7F]")

    private fun sampleSeg(base: Double) = SegmentalValues(
        rightArm = base * 0.105,
        leftArm = base * 0.10,
        trunk = base * 0.48,
        rightLeg = base * 0.252,
        leftLeg = base * 0.25,
    )

    private fun sampleExtended(weightKg: Double = 64.5) = ExtendedBodyMetrics(
        bodyWaterKg = MetricRange(36.2, 34.0, 41.0),
        bodyFatMassKg = MetricRange(12.2, 9.0, 15.0),
        proteinKg = MetricRange(10.1, 9.2, 11.4),
        mineralsKg = MetricRange(3.4, 3.0, 4.0),
        fatFreeMassKg = MetricRange(52.3, 49.0, 58.0),
        muscleMassKg = MetricRange(48.9, 45.0, 54.0),
        boneMassKg = MetricRange(2.8, 2.5, 3.3),
        skeletalMuscleKg = MetricRange(29.8, 27.0, 33.0),
        intracellularWaterKg = MetricRange(22.6, 21.0, 26.0),
        extracellularWaterKg = MetricRange(13.6, 12.5, 16.0),
        bodyCellMassKg = MetricRange(32.7, 30.0, 38.0),
        subcutaneousFatMassKg = 10.1,
        bodyAge = 29,
        bodyType = 5,
        smi = 8,
        whr = MetricRange(0.84, 0.78, 0.90),
        visceralFatLow = 1,
        visceralFatHigh = 9,
        obesityDegreePct = 98.5,
        obesityDegreeLow = 90,
        obesityDegreeHigh = 110,
        bmiLow = 18.5,
        bmiHigh = 22.9,
        bmrLowKcal = 1420,
        bmrHighKcal = 1640,
        recommendedCaloriesKcal = 2120,
        idealWeightKg = 64.0,
        targetWeightKg = 64.0,
        weightControlKg = weightKg - 64.0,
        muscleControlKg = 1.2,
        fatControlKg = -0.5,
        subcutaneousFatPct = MetricRange(15.6, 12.0, 20.0),
        impedance20kHzOhm = SegmentalValues(278.0, 282.0, 29.0, 245.0, 248.0),
        impedance100kHzOhm = SegmentalValues(236.0, 239.0, 22.0, 210.0, 212.0),
    )

    private fun sampleScan(
        uuid: String = "scan-001",
        mode: ScanMode = ScanMode.FULL_BIA,
        weightKg: Double = 64.5,
        epochMs: Long = 1_735_000_000_000L,
    ) = CanonicalScan(
        scanUuid = uuid,
        userUuid = "user-001",
        measuredAtEpochMs = epochMs,
        localMinuteOfDay = 600,
        scanMode = mode,
        sexAtScan = Gender.MALE,
        ageAtScan = 31,
        heightCmAtScan = 172,
        weightKg = weightKg,
        bmi = 21.8,
        bodyFatPct = if (mode == ScanMode.FULL_BIA) 18.9 else null,
        bodyFatLowPct = if (mode == ScanMode.FULL_BIA) 12.0 else null,
        bodyFatHighPct = if (mode == ScanMode.FULL_BIA) 20.0 else null,
        muscleKg = if (mode == ScanMode.FULL_BIA) 29.8 else null,
        muscleLowKg = if (mode == ScanMode.FULL_BIA) 27.0 else null,
        muscleHighKg = if (mode == ScanMode.FULL_BIA) 33.0 else null,
        visceralFatLevel = if (mode == ScanMode.FULL_BIA) 6 else null,
        bmrKcal = if (mode == ScanMode.FULL_BIA) 1530 else null,
        bodyScore = if (mode == ScanMode.FULL_BIA) 84 else null,
        segmental = if (mode == ScanMode.FULL_BIA) {
            SegmentalSummary(
                fatKg = sampleSeg(12.2),
                fatPctStandard = SegmentalValues(96.0, 95.0, 101.0, 93.0, 94.0),
                muscleKg = sampleSeg(29.8),
                musclePctStandard = SegmentalValues(106.0, 104.0, 102.0, 105.0, 103.0),
            )
        } else {
            null
        },
        extended = if (mode == ScanMode.FULL_BIA) sampleExtended(weightKg) else null,
    )

    @Test
    fun `a4 full bia produces two pages with all sections and zero thai text in en mode`() {
        val prev = sampleScan(uuid = "scan-000", weightKg = 65.2, epochMs = 1_734_400_000_000L)
        val curr = sampleScan(uuid = "scan-001", weightKg = 64.5, epochMs = 1_735_000_000_000L)
        val guidance = GuidanceEngine.evaluate(curr, prev)

        val model = A4ReportModelBuilder.build(
            scan = curr,
            phoneNormalized = "0812345678",
            historyDesc = listOf(curr, prev),
            guidance = guidance,
            unitSystem = UnitSystem.METRIC,
            isEn = true,
            cloudR2Connected = false,
        )

        assertEquals(2, model.pageCount)
        assertTrue(model.isFullBia)
        assertFalse(model.showCloudQr)
        assertEquals(5, model.rangeBars.size)
        assertEquals(3, model.historySeries.size)
        assertEquals(8, model.trainerStrip.size)
        assertEquals("In-Depth Details", model.page2Title)
        assertTrue(model.trainerStrip.any { it.label == "Basal Metabolic Rate (BMR)" })
        assertTrue(model.trainerStrip.any { it.label == "Fat-Free Mass (FFM)" })
        assertTrue(model.trainerStrip.any { it.label == "Skeletal Muscle Index (SMI)" })
        assertEquals(12, model.compRows.size)
        assertTrue(model.compRows.any { it.label == "Skeletal Muscle Mass (SMM)" })
        assertTrue(model.compRows.any { it.label == "ECW ratio *" })
        assertEquals(5, model.muscleSegments.size)
        assertEquals(5, model.fatSegments.size)
        assertEquals(9, model.bodyTypeLabels.size)
        assertEquals(3, model.bodyTypeRowAxes.size)
        assertEquals(3, model.bodyTypeColAxes.size)
        assertTrue(model.bodyTypeActiveIdx in 0..8)
        assertEquals(5, model.impedanceRows.size)

        val enTexts = buildList {
            add(model.reportTitle)
            add(model.page2Title)
            add(model.roleLabel)
            add(model.whoDisplay)
            add(model.sexAgeHeightLine)
            add(model.demogLine)
            add(model.rangeSourceNote)
            add(model.page2DemogLine)
            add(model.page2DeviceLine)
            add(model.dateTimeText)
            add(model.storageStatusTitle)
            add(model.storageStatusSub)
            add(model.guidanceHeading)
            add(model.guidanceHeadline)
            addAll(model.guidanceTips)
            model.targetLine?.let(::add)
            model.timeVarianceNote?.let(::add)
            add(model.historyEmptyNote)
            add(model.musclePanelTitle)
            add(model.fatPanelTitle)
            add(model.nextRescanText)
            add(model.footerP1)
            add(model.footerP2)
            add(model.footerP2Disclaimer)
            add(model.disclaimer)
            model.coreCards.forEach { add("${it.label} ${it.deltaText.orEmpty()}") }
            model.rangeBars.forEach { add("${it.label} ${it.subtitle} ${it.rangeText}") }
            model.historySeries.forEach { add(it.label) }
            model.trainerStrip.forEach { add("${it.label} ${it.value}") }
            model.compRows.forEach { add("${it.label} ${it.status.pillText(true)}") }
            model.muscleSegments.forEach { add(it.label) }
            model.fatSegments.forEach { add(it.label) }
            model.weightPlan.forEach { add("${it.label} ${it.value}") }
            model.indices.forEach { add(it.label) }
            addAll(model.bodyTypeLabels)
            addAll(model.bodyTypeRowAxes)
            addAll(model.bodyTypeColAxes)
            model.impedanceRows.forEach { add(it.segment) }
        }
        assertTrue(
            enTexts.none { thaiRegex.containsMatchIn(it) },
            "Expected no Thai characters in EN A4 model, found: ${enTexts.filter { thaiRegex.containsMatchIn(it) }}",
        )
    }

    @Test
    fun `a4 weight only scan collapses cleanly to one page`() {
        val scan = sampleScan(mode = ScanMode.WEIGHT_ONLY)
        val model = A4ReportModelBuilder.build(
            scan = scan,
            phoneNormalized = null,
            historyDesc = emptyList(),
            guidance = GuidanceEngine.evaluate(scan, null),
            isEn = false,
            cloudR2Connected = false,
        )

        assertEquals(1, model.pageCount)
        assertFalse(model.isFullBia)
        assertFalse(model.showCloudQr)
        assertEquals(2, model.rangeBars.size)
        assertTrue(model.compRows.isEmpty())
    }

    @Test
    fun `cloud qr block is shown only when r2 is connected and scan belongs to a member`() {
        val scan = sampleScan()
        val guidance = GuidanceEngine.evaluate(scan, null)

        assertFalse(
            A4ReportModelBuilder.build(scan, "0812345678", emptyList(), guidance, cloudR2Connected = false).showCloudQr,
        )
        assertFalse(
            A4ReportModelBuilder.build(scan, null, emptyList(), guidance, cloudR2Connected = true).showCloudQr,
        )
        assertTrue(
            A4ReportModelBuilder.build(scan, "0812345678", emptyList(), guidance, cloudR2Connected = true).showCloudQr,
        )

        assertFalse(
            ThermalSlipModelBuilder.build(scan, "0812345678", emptyList(), guidance, isGuest = false, cloudR2Connected = false).showCloudQr,
        )
        assertFalse(
            ThermalSlipModelBuilder.build(scan, null, emptyList(), guidance, isGuest = true, cloudR2Connected = true).showCloudQr,
        )
        assertTrue(
            ThermalSlipModelBuilder.build(scan, "0812345678", emptyList(), guidance, isGuest = false, cloudR2Connected = true).showCloudQr,
        )
    }

    @Test
    fun `thermal slip distinguishes member vs guest and keeps en leak free`() {
        val prev = sampleScan(uuid = "scan-000", weightKg = 65.2, epochMs = 1_734_400_000_000L)
        val curr = sampleScan(uuid = "scan-001", weightKg = 64.5, epochMs = 1_735_000_000_000L)
        val guidance = GuidanceEngine.evaluate(curr, prev)

        val memberEn = ThermalSlipModelBuilder.build(
            scan = curr,
            phoneNormalized = "0812345678",
            historyDesc = listOf(curr, prev),
            guidance = guidance,
            viewMode = ReportViewMode.ADVANCED,
            isEn = true,
            isGuest = false,
            cloudR2Connected = false,
        )
        assertFalse(memberEn.isGuest)
        assertTrue(memberEn.rows.any { it.prevDeltaText != null })
        assertTrue(memberEn.advancedLines.isNotEmpty())
        val slipTexts = listOf(
            memberEn.title,
            memberEn.dateTimeText,
            memberEn.roleLabel,
            memberEn.whoText,
            memberEn.demogLine,
            memberEn.guidanceHeadline,
            memberEn.guidanceTip.orEmpty(),
            memberEn.deskCue,
            memberEn.storageNoticeTitle,
            memberEn.storageNoticeSub,
            memberEn.nextRescanText,
            memberEn.legendText,
            memberEn.disclaimerText,
        ) + memberEn.rows.map { "${it.label} ${it.prevDeltaText.orEmpty()}" } +
            memberEn.keyTiles.map { it.label } +
            memberEn.advancedLines
        assertTrue(slipTexts.none { thaiRegex.containsMatchIn(it) })

        val guestTh = ThermalSlipModelBuilder.build(
            scan = curr,
            phoneNormalized = null,
            historyDesc = listOf(curr, prev),
            guidance = guidance,
            viewMode = ReportViewMode.NORMAL,
            isEn = false,
            isGuest = true,
            cloudR2Connected = false,
        )
        assertTrue(guestTh.isGuest)
        assertTrue(guestTh.rows.all { it.prevDeltaText == null })
        assertTrue(guestTh.advancedLines.isEmpty())
    }

    @Test
    fun `appSettings keeps printers off by default and requires valid r2 fields`() {
        val defaults = AppSettings()
        assertFalse(defaults.enable58mmPrinter)
        assertFalse(defaults.enableA4Printer)
        assertEquals("COLOR", defaults.a4ColorMode)
        assertFalse(defaults.isCloudR2Connected)

        assertFalse(
            defaults.copy(r2Connected = true, r2Endpoint = "", r2Bucket = "form").isCloudR2Connected,
        )
        assertFalse(
            defaults.copy(r2Connected = true, r2Endpoint = "https://abc.r2.cloudflarestorage.com", r2Bucket = "").isCloudR2Connected,
        )
        assertTrue(
            defaults.copy(
                r2Connected = true,
                r2Endpoint = "https://abc.r2.cloudflarestorage.com",
                r2Bucket = "form-kiosk-reports",
            ).isCloudR2Connected,
        )

        assertEquals("", defaults.gymHeaderLabel)
        assertEquals("", defaults.kioskCodeTag)
        val branded = defaults.copy(gymName = "FORM Fitness", branchName = "สาขาอารีย์", kioskCode = "A70-0142")
        assertEquals("FORM Fitness · สาขาอารีย์", branded.gymHeaderLabel)
        assertEquals("#A70-0142", branded.kioskCodeTag)
        assertEquals("#A70-0142", defaults.copy(kioskCode = "#A70-0142").kioskCodeTag)
        assertEquals("FORM Fitness", defaults.copy(gymName = "FORM Fitness").gymHeaderLabel)

        val scan = sampleScan()
        val a4 = A4ReportModelBuilder.build(
            scan = scan,
            phoneNormalized = "0812345678",
            historyDesc = emptyList(),
            guidance = GuidanceEngine.evaluate(scan, null),
            gymBranchLabel = branded.gymHeaderLabel,
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "v1.4.2",
        )
        assertEquals("FORM Fitness · สาขาอารีย์", a4.gymBranchLabel)
        assertTrue(a4.footerP1.endsWith("· ZC-356 · BMH05108 v1.4.2"))
        assertTrue(a4.footerP2.endsWith("· ZC-356 · BMH05108 v1.4.2"))

        val a4NoFw = A4ReportModelBuilder.build(
            scan = scan,
            phoneNormalized = "0812345678",
            historyDesc = emptyList(),
            guidance = GuidanceEngine.evaluate(scan, null),
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "",
        )
        assertTrue(a4NoFw.footerP1.endsWith("· ZC-356 · BMH05108"))
        assertTrue(a4NoFw.footerP2.endsWith("· ZC-356 · BMH05108 20/100 kHz"))

        val slip = ThermalSlipModelBuilder.build(
            scan = scan,
            phoneNormalized = "0812345678",
            historyDesc = emptyList(),
            guidance = GuidanceEngine.evaluate(scan, null),
            gymBranchLabel = branded.gymHeaderLabel,
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "v1.4.2",
        )
        assertEquals("FORM Fitness · สาขาอารีย์", slip.gymBranchLabel)
        assertEquals("ZC-356 · BMH05108 v1.4.2", slip.hardwareFooterText)

        val slipNoFw = ThermalSlipModelBuilder.build(
            scan = scan,
            phoneNormalized = null,
            historyDesc = emptyList(),
            guidance = GuidanceEngine.evaluate(scan, null),
            deviceModel = "ZC-356",
            bmhFirmwareVersion = "",
        )
        assertEquals("ZC-356 · BMH05108", slipNoFw.hardwareFooterText)
    }

    @Test
    fun `admin test print requests bypass disabled kiosk toggles without affecting normal prints`() = kotlinx.coroutines.test.runTest {
        var a4Printed = 0
        var slipPrinted = 0
        val fakeUsb = object : ReportPrinter {
            override val name = "FakeUSB"
            override suspend fun isAvailable() = true
            override suspend fun printBytes(payload: ByteArray): Result<Unit> {
                a4Printed++
                return Result.success(Unit)
            }
            override suspend fun closeForHandoff() = Unit
        }
        val coordinator = ReportPrintCoordinator(
            settingsProvider = { AppSettings() }, // Both printers OFF by default
            renderA4Pdf = { _, _, _, _, _, _ -> "%PDF-1.4".toByteArray() },
            renderThermal58mm = { _, _, _, _, _, _ ->
                EscPosBandEncoder.encodeMonochromeRows(EscPosBandEncoder.buildDiagnosticTestRows(), 16)
            },
            savePdfArtifact = { uuid, _, _ -> java.io.File.createTempFile(uuid, ".pdf").apply { deleteOnExit() } },
            usbA4Printer = fakeUsb,
            printThermalJob = {
                slipPrinted++
                Result.success(42L)
            },
        )

        // Normal kiosk request stays blocked when toggles are OFF
        val normalReq = TestPrintSampleFactory.buildTestRequest(PrintTarget.A4).copy(ignoreEnableToggle = false)
        assertTrue(coordinator.print(normalReq) is PrintOutcome.Disabled)
        assertEquals(0, a4Printed)

        // Admin test prints execute directly for both 58mm slip and A4
        val slipOut = coordinator.print(TestPrintSampleFactory.buildTestRequest(PrintTarget.THERMAL_58MM))
        assertTrue(slipOut is PrintOutcome.Printed)
        assertEquals(1, slipPrinted)

        val a4Out = coordinator.print(TestPrintSampleFactory.buildTestRequest(PrintTarget.A4))
        assertTrue(a4Out is PrintOutcome.Printed)
        assertEquals(1, a4Printed)
    }
}
