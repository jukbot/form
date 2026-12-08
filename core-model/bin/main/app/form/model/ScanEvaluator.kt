package app.form.model

import kotlin.math.abs

enum class ClinicalBand {
    LOW,
    NORMAL,
    HIGH,
    NA,
    ;

    companion object {
        fun fromRange(value: Double?, low: Double?, high: Double?): ClinicalBand {
            if (value == null || low == null || high == null || high <= low) return NA
            return when {
                value < low -> LOW
                value > high -> HIGH
                else -> NORMAL
            }
        }
    }
}

data class BodyTypeAssessment(
    val cellIndex: Int,
    val labelTh: String,
    val labelEn: String,
)

data class SegmentalBalanceAssessment(
    val armDiffKg: Double,
    val legDiffKg: Double,
    val armBalanced: Boolean,
    val legBalanced: Boolean,
    val trunkFatPctStandard: Double,
    val trunkFatHigh: Boolean,
)

data class SmiAssessment(
    val valueKgPerM2: Double,
    val cutoffKgPerM2: Double,
    val band: ClinicalBand,
)

data class EcwAssessment(
    val ratio: Double,
    val band: ClinicalBand,
)

data class EvaluatedScan(
    val bodyFatBand: ClinicalBand,
    val muscleBand: ClinicalBand,
    val visceralBand: ClinicalBand,
    val bmiBand: ClinicalBand,
    val smi: SmiAssessment?,
    val ecw: EcwAssessment?,
    val bodyType: BodyTypeAssessment?,
    val segmentalBalance: SegmentalBalanceAssessment?,
    val guidance: GuidanceResult,
)

/**
 * Pure in-process domain evaluator owning all clinical thresholds and interpretations for a
 * [CanonicalScan]: range bands, 3x3 body-type matrix, segmental L-R symmetry, normalized SMI
 * (BMH05108 raw int -> kg/m²), ECW/TBW ratio, and bilingual guidance.
 *
 * Consumed directly by audio, kiosk UI, A4 PDF, and 58mm thermal slip so clinical thresholds
 * have single locality and cannot drift between surfaces.
 */
object ScanEvaluator {
    const val ARM_SYMMETRY_MAX_DIFF_KG = 0.4
    const val LEG_SYMMETRY_MAX_DIFF_KG = 0.8
    const val TRUNK_FAT_HIGH_PCT = 120.0
    const val SMI_CUTOFF_MALE = 7.0
    const val SMI_CUTOFF_FEMALE = 5.7
    const val ECW_LOW = 0.360
    const val ECW_HIGH = 0.390

    private val BODY_TYPE_LABELS_TH = listOf(
        "อ้วนกล้ามน้อย", "อ้วน", "อ้วนมีกล้าม",
        "ขาดการออกกำลังกาย", "มาตรฐาน", "มาตรฐานมีกล้าม",
        "ผอม", "ผอมมีกล้าม", "นักกีฬา",
    )

    private val BODY_TYPE_LABELS_EN = listOf(
        "Over-fat, low muscle", "Over-fat", "Over-fat, muscular",
        "Under-exercised", "Standard", "Standard, muscular",
        "Thin", "Thin, muscular", "Athletic",
    )

    fun evaluate(scan: CanonicalScan, previous: CanonicalScan? = null): EvaluatedScan {
        val ext = scan.extended
        val bmiLow = ext?.bmiLow ?: 18.5
        val bmiHigh = ext?.bmiHigh ?: 22.9
        val bmiBand = ClinicalBand.fromRange(scan.bmi, bmiLow, bmiHigh)
        val bodyFatBand = ClinicalBand.fromRange(scan.bodyFatPct, scan.bodyFatLowPct, scan.bodyFatHighPct)
        val muscleBand = ClinicalBand.fromRange(scan.muscleKg, scan.muscleLowKg, scan.muscleHighKg)
        val visceralBand = when {
            scan.visceralFatLevel == null -> ClinicalBand.NA
            ext != null -> ClinicalBand.fromRange(
                scan.visceralFatLevel.toDouble(),
                ext.visceralFatLow.toDouble(),
                ext.visceralFatHigh.toDouble(),
            )
            else -> ClinicalBand.fromRange(scan.visceralFatLevel.toDouble(), 1.0, 9.0)
        }

        val smi = ext?.let { evaluateSmi(it.smi, scan.sexAtScan) }
        val ecw = ext?.let { evaluateEcw(it) }
        val bodyType = evaluateBodyType(scan, bodyFatBand, muscleBand)
        val balance = scan.segmental?.let { evaluateSegmentalBalance(it) }
        val guidance = GuidanceEngine.evaluate(scan, previous)

        return EvaluatedScan(
            bodyFatBand = bodyFatBand,
            muscleBand = muscleBand,
            visceralBand = visceralBand,
            bmiBand = bmiBand,
            smi = smi,
            ecw = ecw,
            bodyType = bodyType,
            segmentalBalance = balance,
            guidance = guidance,
        )
    }

    /**
     * BMH05108 D0 reports SMI scaled by 10x (e.g., 74 -> 7.4 kg/m²).
     * Normalizes raw integer values consistently for both UI and PDF reports.
     */
    fun normalizeSmi(rawSmi: Int): Double =
        if (rawSmi >= 20) rawSmi / 10.0 else rawSmi.toDouble()

    fun evaluateSmi(rawSmi: Int, sex: Gender): SmiAssessment {
        val value = normalizeSmi(rawSmi)
        val cutoff = if (sex == Gender.MALE) SMI_CUTOFF_MALE else SMI_CUTOFF_FEMALE
        val band = if (value < cutoff) ClinicalBand.LOW else ClinicalBand.NORMAL
        return SmiAssessment(valueKgPerM2 = value, cutoffKgPerM2 = cutoff, band = band)
    }

    fun evaluateEcw(ext: ExtendedBodyMetrics): EcwAssessment? {
        val totalWater = ext.bodyWaterKg.value
        if (totalWater <= 0.1) return null
        val ratio = ext.extracellularWaterKg.value / totalWater
        val band = ClinicalBand.fromRange(ratio, ECW_LOW, ECW_HIGH)
        return EcwAssessment(ratio = ratio, band = band)
    }

    fun evaluateBodyType(
        scan: CanonicalScan,
        fatBand: ClinicalBand = ClinicalBand.fromRange(scan.bodyFatPct, scan.bodyFatLowPct, scan.bodyFatHighPct),
        muscleBand: ClinicalBand = ClinicalBand.fromRange(scan.muscleKg, scan.muscleLowKg, scan.muscleHighKg),
    ): BodyTypeAssessment? {
        if (scan.scanMode != ScanMode.FULL_BIA || scan.bodyFatPct == null) return null
        val fatRow = when (fatBand) {
            ClinicalBand.HIGH -> 0
            ClinicalBand.LOW -> 2
            else -> 1
        }
        val musCol = when (muscleBand) {
            ClinicalBand.LOW -> 0
            ClinicalBand.HIGH -> 2
            else -> 1
        }
        val cellIndex = (fatRow * 3 + musCol).coerceIn(0, 8)
        return BodyTypeAssessment(
            cellIndex = cellIndex,
            labelTh = BODY_TYPE_LABELS_TH[cellIndex],
            labelEn = BODY_TYPE_LABELS_EN[cellIndex],
        )
    }

    fun evaluateSegmentalBalance(seg: SegmentalSummary): SegmentalBalanceAssessment {
        val armDiff = abs(seg.muscleKg.leftArm - seg.muscleKg.rightArm)
        val legDiff = abs(seg.muscleKg.leftLeg - seg.muscleKg.rightLeg)
        val trunkFatPct = seg.fatPctStandard.trunk
        return SegmentalBalanceAssessment(
            armDiffKg = armDiff,
            legDiffKg = legDiff,
            armBalanced = armDiff <= ARM_SYMMETRY_MAX_DIFF_KG,
            legBalanced = legDiff <= LEG_SYMMETRY_MAX_DIFF_KG,
            trunkFatPctStandard = trunkFatPct,
            trunkFatHigh = trunkFatPct > TRUNK_FAT_HIGH_PCT,
        )
    }

    fun bodyTypeLabels(isEn: Boolean): List<String> =
        if (isEn) BODY_TYPE_LABELS_EN else BODY_TYPE_LABELS_TH
}
