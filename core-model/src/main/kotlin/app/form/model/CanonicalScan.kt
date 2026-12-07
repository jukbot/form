package app.form.model

import kotlinx.serialization.Serializable

@Serializable
enum class Gender {
    FEMALE,
    MALE,
}

@Serializable
enum class ScanMode {
    FULL_BIA,
    WEIGHT_ONLY,
}

@Serializable
enum class UnitSystem {
    METRIC,
    IMPERIAL,
}

enum class TrendStatus {
    IMPROVED,
    STABLE,
    ATTENTION,
}

@Serializable
data class UserProfile(
    val userUuid: String,
    val phoneNormalized: String,
    val gender: Gender,
    val age: Int,
    val heightCm: Int,
    val pdpaAcceptedAtEpochMs: Long? = null,
) {
    init {
        require(age in 6..99) { "Age must be in 6..99, got $age" }
        require(heightCm in 90..220) { "Height must be in 90..220 cm, got $heightCm" }
    }
}

/**
 * Cached raw BMH05108 impedance payload kept in memory until a scan is committed,
 * allowing instant on-chip recalculation (55 1E D0) if the user re-binds to a different phone.
 */
data class RawImpedanceCache(
    val weightKg: Double,
    val pl20kHz: ByteArray,
    val pl100kHz: ByteArray,
) {
    init {
        require(pl20kHz.size == 10) { "pl20kHz must be 10 bytes" }
        require(pl100kHz.size == 10) { "pl100kHz must be 10 bytes" }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RawImpedanceCache) return false
        return weightKg == other.weightKg &&
            pl20kHz.contentEquals(other.pl20kHz) &&
            pl100kHz.contentEquals(other.pl100kHz)
    }

    override fun hashCode(): Int {
        var result = weightKg.hashCode()
        result = 31 * result + pl20kHz.contentHashCode()
        result = 31 * result + pl100kHz.contentHashCode()
        return result
    }
}

@Serializable
data class MetricRange(
    val value: Double,
    val low: Double,
    val high: Double,
)

@Serializable
data class SegmentalValues(
    val rightArm: Double,
    val leftArm: Double,
    val trunk: Double,
    val rightLeg: Double,
    val leftLeg: Double,
)

@Serializable
data class SegmentalSummary(
    val fatKg: SegmentalValues,
    val fatPctStandard: SegmentalValues,
    val muscleKg: SegmentalValues,
    val musclePctStandard: SegmentalValues,
)

@Serializable
data class ExtendedBodyMetrics(
    val bodyWaterKg: MetricRange,
    val bodyFatMassKg: MetricRange,
    val proteinKg: MetricRange,
    val mineralsKg: MetricRange,
    val fatFreeMassKg: MetricRange,
    val muscleMassKg: MetricRange,
    val boneMassKg: MetricRange,
    val skeletalMuscleKg: MetricRange,
    val intracellularWaterKg: MetricRange,
    val extracellularWaterKg: MetricRange,
    val bodyCellMassKg: MetricRange,
    val subcutaneousFatMassKg: Double,
    val bodyAge: Int,
    val bodyType: Int,
    val smi: Int,
    val whr: MetricRange,
    val visceralFatLow: Int,
    val visceralFatHigh: Int,
    val obesityDegreePct: Double,
    val obesityDegreeLow: Int,
    val obesityDegreeHigh: Int,
    val bmiLow: Double,
    val bmiHigh: Double,
    val bmrLowKcal: Int,
    val bmrHighKcal: Int,
    val recommendedCaloriesKcal: Int,
    val idealWeightKg: Double,
    val targetWeightKg: Double,
    val weightControlKg: Double,
    val muscleControlKg: Double,
    val fatControlKg: Double,
    val subcutaneousFatPct: MetricRange,
    val impedance20kHzOhm: SegmentalValues,
    val impedance100kHzOhm: SegmentalValues,
)

@Serializable
data class CanonicalScan(
    val scanUuid: String,
    val userUuid: String,
    val measuredAtEpochMs: Long,
    val localMinuteOfDay: Int,
    val scanMode: ScanMode,
    val sexAtScan: Gender,
    val ageAtScan: Int,
    val heightCmAtScan: Int,
    val weightKg: Double,
    val bmi: Double,
    val bodyFatPct: Double? = null,
    val bodyFatLowPct: Double? = null,
    val bodyFatHighPct: Double? = null,
    val muscleKg: Double? = null,
    val muscleLowKg: Double? = null,
    val muscleHighKg: Double? = null,
    val visceralFatLevel: Int? = null,
    val bmrKcal: Int? = null,
    val bodyScore: Int? = null,
    val guidanceVersion: String = "v1",
    val segmental: SegmentalSummary? = null,
    val extended: ExtendedBodyMetrics? = null,
)
