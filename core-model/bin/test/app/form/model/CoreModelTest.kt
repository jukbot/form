package app.form.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoreModelTest {
    @Test
    fun phoneNormalizationAndMasking() {
        assertEquals("0812345678", PhoneNormalizer.normalize("081-234-5678"))
        assertEquals("0812345678", PhoneNormalizer.normalize("+66 81 234 5678"))
        assertNull(PhoneNormalizer.normalize("12345"))
        assertEquals("08x-xxx-5678", PhoneNormalizer.mask("0812345678"))
    }

    @Test
    fun guidanceDeadzoneMarksSmallFluctuationsStable() {
        val prev = sampleScan(weightKg = 68.0, muscleKg = 31.8, bodyFatPct = 18.2, minuteOfDay = 540)
        val curr = sampleScan(weightKg = 68.2, muscleKg = 31.6, bodyFatPct = 18.6, minuteOfDay = 570)
        val res = GuidanceEngine.evaluate(curr, prev)
        assertEquals(TrendStatus.STABLE, res.muscleTrend)
        assertEquals(TrendStatus.STABLE, res.fatTrend)
        assertNull(res.timeOfDayVarianceNoteTh)
    }

    @Test
    fun guidanceSuppressesWeightLossForSeniorsInSafeBmiBand() {
        val senior = sampleScan(
            age = 68,
            weightKg = 69.0,
            bmi = 24.5,
            bodyFatPct = 29.0,
            bodyFatHighPct = 25.0,
            muscleKg = 24.0,
            muscleLowKg = 26.0,
        )
        val res = GuidanceEngine.evaluate(senior, null)
        assertTrue(res.recommendationsTh.any { it.contains("60") })
        assertTrue(res.recommendationsTh.none { it.contains("ลดอาหารหวานมัน") })
    }

    @Test
    fun guidanceFlagsCircularTimeOfDayOver4Hours() {
        val morning = sampleScan(minuteOfDay = 8 * 60)
        val evening = sampleScan(minuteOfDay = 18 * 60)
        val res = GuidanceEngine.evaluate(evening, morning)
        assertNotNull(res.timeOfDayVarianceNoteTh)
    }

    @Test
    fun plausibilityGuardFlagsLargeJumpWithin30Days() {
        val day0 = 1_700_000_000_000L
        val day10 = day0 + 10L * 86_400_000L
        val out = PlausibilityGuard.check(78.5, day10, 68.0, day0)
        assertTrue(out is PlausibilityOutcome.SuspiciousWeightJump)

        val day45 = day0 + 45L * 86_400_000L
        assertEquals(PlausibilityOutcome.Plausible, PlausibilityGuard.check(78.5, day45, 68.0, day0))
    }

    @Test
    fun sameDayCheckFindsRecentOverwriteAndStrictlyPreviousDayComparison() {
        val tzOffset = 7 * 3_600_000L
        val now = 1_700_050_000_000L
        val fiveMinAgo = sampleScan(scanUuid = "today-recent", measuredAtEpochMs = now - 5 * 60_000L)
        val earlierToday = sampleScan(scanUuid = "today-morning", measuredAtEpochMs = now - 3 * 3_600_000L)
        val yesterday = sampleScan(scanUuid = "yesterday", measuredAtEpochMs = now - 86_400_000L)

        val check = ScanHistoryRules.checkSameDay(
            scansDesc = listOf(fiveMinAgo, earlierToday, yesterday),
            nowEpochMs = now,
            tzOffsetMs = tzOffset,
        )
        assertEquals("today-recent", check.recentScanWithin10Min?.scanUuid)
        assertEquals("yesterday", check.previousDayLatestScan?.scanUuid)
    }

    @Test
    fun consistencyMilestonesAndClockSanityWork() {
        val now = 1_700_050_000_000L
        val s1 = sampleScan(scanUuid = "s1", measuredAtEpochMs = now)
        val s2 = sampleScan(scanUuid = "s2", measuredAtEpochMs = now - 7L * 86_400_000L)
        val s3 = sampleScan(scanUuid = "s3", measuredAtEpochMs = now - 14L * 86_400_000L)

        assertTrue(ScanHistoryRules.computeMilestone(listOf(s1), now).badgeTh.contains("ครั้งที่ 1"))
        assertTrue(ScanHistoryRules.computeMilestone(listOf(s1), now).badgeEn.contains("1st scan"))
        assertTrue(ScanHistoryRules.computeMilestone(listOf(s1, s2), now).badgeTh.contains("ปลดล็อก"))
        assertTrue(ScanHistoryRules.computeMilestone(listOf(s1, s2), now).badgeEn.contains("Visit #2"))
        assertTrue(ScanHistoryRules.computeMilestone(listOf(s1, s2, s3), now).badgeTh.contains("3 ครั้งใน 30 วัน"))
        assertTrue(ScanHistoryRules.computeMilestone(listOf(s1, s2, s3), now).badgeEn.contains("3 scans in 30 days"))

        assertTrue(ScanHistoryRules.isClockSuspicious(nowEpochMs = 100L, buildTimeMs = 200L, latestScanEpochMs = null))
        assertTrue(ScanHistoryRules.isClockSuspicious(nowEpochMs = 250L, buildTimeMs = 200L, latestScanEpochMs = 300L))
        assertTrue(!ScanHistoryRules.isClockSuspicious(nowEpochMs = 500L, buildTimeMs = 200L, latestScanEpochMs = 300L))
    }

    @Test
    fun unitFormatterFormatsMetricAndImperialConsistently() {
        assertEquals("70.0 kg", UnitFormatter.formatWeight(70.0, UnitSystem.METRIC))
        assertEquals("154.3 lb", UnitFormatter.formatWeight(70.0, UnitSystem.IMPERIAL))
        assertEquals("20.0–30.0", UnitFormatter.formatWeightRange(20.0, 30.0, UnitSystem.METRIC))
        assertEquals("44.1–66.1 lb", UnitFormatter.formatWeightRange(20.0, 30.0, UnitSystem.IMPERIAL, includeUnit = true))
        assertEquals("-1.5 kg", UnitFormatter.formatWeightDelta(-1.5, UnitSystem.METRIC))
        assertEquals("+2.2 lb", UnitFormatter.formatWeightDelta(1.0, UnitSystem.IMPERIAL))
        assertEquals("180 cm", UnitFormatter.formatHeight(180, UnitSystem.METRIC))
        assertEquals("5'11\"", UnitFormatter.formatHeight(180, UnitSystem.IMPERIAL))
        assertEquals("22.6", UnitFormatter.formatOneDecimal(22.64))
        assertEquals("0.84", UnitFormatter.formatTwoDecimals(0.841))
        assertEquals("+2.4", UnitFormatter.formatSignedOneDecimal(2.4))
    }

    @Test
    fun findPreviousDayScanForSkipsSameDayAndPrefersEarlierFullBia() {
        val tzOffsetMs = 7L * 3_600_000L
        val day3Evening = 1_700_220_000_000L
        val day3Morning = day3Evening - 6L * 3_600_000L
        val day2 = day3Evening - 24L * 3_600_000L
        val day1 = day3Evening - 48L * 3_600_000L

        val sDay3Evening = sampleScan(scanUuid = "d3-pm", measuredAtEpochMs = day3Evening)
        val sDay3Morning = sampleScan(scanUuid = "d3-am", measuredAtEpochMs = day3Morning)
        val sDay2WeightOnly = sampleScan(scanUuid = "d2-wo", measuredAtEpochMs = day2).copy(scanMode = ScanMode.WEIGHT_ONLY)
        val sDay1 = sampleScan(scanUuid = "d1", measuredAtEpochMs = day1)

        val historyDesc = listOf(sDay3Evening, sDay3Morning, sDay2WeightOnly, sDay1)

        // Same-day morning scan must be skipped; earlier calendar day is selected
        val cmpForDay3 = ScanHistoryRules.findPreviousDayScanFor(sDay3Evening, historyDesc, tzOffsetMs)
        assertEquals("d2-wo", cmpForDay3?.scanUuid)

        // Oldest day has no earlier calendar day -> null
        val cmpForDay1 = ScanHistoryRules.findPreviousDayScanFor(sDay1, historyDesc, tzOffsetMs)
        assertEquals(null, cmpForDay1)
    }

    @Test
    fun `ScanEvaluator normalizes SMI, evaluates 3x3 body type, segmental balance, and bilingual guidance`() {
        // BMH05108 SMI raw int 74 -> 7.4 kg/m² (>= 7.0 male cutoff => NORMAL); 55 -> 5.5 (< 5.7 female => LOW)
        assertEquals(7.4, ScanEvaluator.normalizeSmi(74), 0.001)
        assertEquals(ClinicalBand.NORMAL, ScanEvaluator.evaluateSmi(74, Gender.MALE).band)
        assertEquals(ClinicalBand.LOW, ScanEvaluator.evaluateSmi(55, Gender.FEMALE).band)

        // Athletic cell (fat LOW -> row 2, muscle HIGH -> col 2 => cell 8)
        val athletic = sampleScan(bodyFatPct = 9.5, bodyFatHighPct = 20.0, muscleKg = 38.0, muscleLowKg = 28.0).copy(
            bodyFatLowPct = 11.0,
            muscleHighKg = 35.0,
            segmental = SegmentalSummary(
                muscleKg = SegmentalValues(leftArm = 3.2, rightArm = 3.8, trunk = 25.0, leftLeg = 9.1, rightLeg = 9.3),
                musclePctStandard = SegmentalValues(105.0, 110.0, 102.0, 104.0, 105.0),
                fatKg = SegmentalValues(0.4, 0.4, 4.0, 1.2, 1.2),
                fatPctStandard = SegmentalValues(70.0, 70.0, 125.0, 80.0, 80.0),
            ),
        )
        val eval = ScanEvaluator.evaluate(athletic)
        assertEquals(8, eval.bodyType?.cellIndex)
        assertEquals("Athletic", eval.bodyType?.labelEn)
        assertEquals("นักกีฬา", eval.bodyType?.labelTh)
        // Arm diff 0.6 > 0.4 -> imbalanced; Leg diff 0.2 <= 0.8 -> balanced; Trunk fat 125% > 120% -> high
        assertFalse(eval.segmentalBalance!!.armBalanced)
        assertTrue(eval.segmentalBalance!!.legBalanced)
        assertTrue(eval.segmentalBalance!!.trunkFatHigh)

        // Senior bilingual guidance parity: both TH & EN suppress weight-loss tip in BMI 20..27
        val senior = sampleScan(age = 66, bmi = 24.5, bodyFatPct = 31.0, bodyFatHighPct = 26.0)
        val g = GuidanceEngine.evaluate(senior, null)
        assertTrue(g.headline(isEn = true).contains("Senior"))
        assertTrue(g.recommendations(isEn = true).any { it.contains("age 60+") })
        assertFalse(g.recommendations(isEn = true).any { it.contains("Body fat is above standard range") })
    }

    private fun sampleScan(
        scanUuid: String = "scn-1",
        measuredAtEpochMs: Long = 1_700_000_000_000L,
        age: Int = 32,
        weightKg: Double = 68.4,
        bmi: Double = 22.6,
        bodyFatPct: Double = 18.2,
        bodyFatHighPct: Double = 22.0,
        muscleKg: Double = 31.8,
        muscleLowKg: Double = 28.0,
        minuteOfDay: Int = 540,
    ) = CanonicalScan(
        scanUuid = scanUuid,
        userUuid = "usr-1",
        measuredAtEpochMs = measuredAtEpochMs,
        localMinuteOfDay = minuteOfDay,
        scanMode = ScanMode.FULL_BIA,
        sexAtScan = Gender.MALE,
        ageAtScan = age,
        heightCmAtScan = 174,
        weightKg = weightKg,
        bmi = bmi,
        bodyFatPct = bodyFatPct,
        bodyFatHighPct = bodyFatHighPct,
        muscleKg = muscleKg,
        muscleLowKg = muscleLowKg,
        visceralFatLevel = 6,
        bmrKcal = 1640,
        bodyScore = 86,
    )
}
