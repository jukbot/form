package app.form.report

import app.form.model.CanonicalScan
import app.form.model.ExtendedBodyMetrics
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.MetricRange
import app.form.model.ScanMode
import app.form.model.SegmentalSummary
import app.form.model.SegmentalValues
import app.form.session.ReportViewMode

/**
 * Generates a realistic 5-scan FULL_BIA sample payload for Admin test printing of both
 * 58mm thermal slips and 2-page A4 reports without polluting real member records.
 */
object TestPrintSampleFactory {

    private const val DAY_MS = 86_400_000L

    fun buildTestRequest(
        target: PrintTarget,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): PrintRequest {
        val s1 = makeSampleScan("test-print-01", nowEpochMs - 28 * DAY_MS, 68.5, 24.4, 25.9, 8, 72)
        val s2 = makeSampleScan("test-print-02", nowEpochMs - 21 * DAY_MS, 67.9, 23.8, 26.0, 8, 74)
        val s3 = makeSampleScan("test-print-03", nowEpochMs - 14 * DAY_MS, 67.3, 23.1, 26.2, 7, 75)
        val s4 = makeSampleScan("test-print-04", nowEpochMs - 7 * DAY_MS, 66.8, 22.5, 26.4, 7, 76)
        val latest = makeSampleScan("test-print-live", nowEpochMs, 66.2, 21.8, 26.6, 6, 78)
        val historyDesc = listOf(latest, s4, s3, s2, s1)
        val guidance = GuidanceEngine.evaluate(latest, s4)

        return PrintRequest(
            scan = latest,
            phoneNormalized = "0812345678",
            historyDesc = historyDesc,
            guidance = guidance,
            viewMode = ReportViewMode.ADVANCED,
            isGuest = true, // Store test PDF in guest_tmp so it never mixes with saved member reports.
            target = target,
            ignoreEnableToggle = true,
        )
    }

    private fun makeSampleScan(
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
            userUuid = "admin-test-sample",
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
}
