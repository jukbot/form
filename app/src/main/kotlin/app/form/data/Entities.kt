package app.form.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.form.model.CanonicalScan
import app.form.model.ExtendedBodyMetrics
import app.form.model.Gender
import app.form.model.ScanMode
import app.form.model.SegmentalSummary
import app.form.model.UnitSystem
import app.form.model.UserProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.TimeZone

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["phone_normalized"], unique = true),
    ],
)
data class UserEntity(
    @PrimaryKey
    @ColumnInfo(name = "user_uuid")
    val userUuid: String,
    @ColumnInfo(name = "phone_normalized")
    val phoneNormalized: String,
    @ColumnInfo(name = "gender")
    val gender: String,
    @ColumnInfo(name = "birth_year")
    val birthYear: Int,
    @ColumnInfo(name = "height_cm")
    val heightCm: Int,
    // Phase II: Per-member unit preference override (currently follows global kiosk UnitSystem).
    @ColumnInfo(name = "preferred_unit")
    val preferredUnit: String = UnitSystem.METRIC.name,
    @ColumnInfo(name = "created_at_utc")
    val createdAtUtc: Long,
    @ColumnInfo(name = "updated_at_utc")
    val updatedAtUtc: Long,
    @ColumnInfo(name = "pdpa_accepted_at_epoch_ms")
    val pdpaAcceptedAtEpochMs: Long? = null,
) {
    fun toDomain(nowEpochMs: Long = System.currentTimeMillis()): UserProfile {
        val computedAge = (yearFromEpoch(nowEpochMs) - birthYear).coerceIn(6, 99)
        return UserProfile(
            userUuid = userUuid,
            phoneNormalized = phoneNormalized,
            gender = Gender.valueOf(gender),
            age = computedAge,
            heightCm = heightCm,
            pdpaAcceptedAtEpochMs = pdpaAcceptedAtEpochMs,
        )
    }

    companion object {
        fun fromDomain(
            profile: UserProfile,
            nowEpochMs: Long,
            createdAtUtc: Long = nowEpochMs,
            preferredUnit: UnitSystem = UnitSystem.METRIC,
        ): UserEntity = UserEntity(
            userUuid = profile.userUuid,
            phoneNormalized = profile.phoneNormalized,
            gender = profile.gender.name,
            birthYear = yearFromEpoch(nowEpochMs) - profile.age,
            heightCm = profile.heightCm,
            preferredUnit = preferredUnit.name,
            createdAtUtc = createdAtUtc,
            updatedAtUtc = nowEpochMs,
            pdpaAcceptedAtEpochMs = profile.pdpaAcceptedAtEpochMs,
        )
    }
}

internal fun yearFromEpoch(epochMs: Long): Int =
    Calendar.getInstance(TimeZone.getDefault()).apply {
        timeInMillis = epochMs
    }.get(Calendar.YEAR)

@Entity(
    tableName = "scans",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["user_uuid"],
            childColumns = ["user_uuid"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["user_uuid", "measured_at_utc"]),
        Index(value = ["measured_at_utc"]),
    ],
)
data class ScanEntity(
    @PrimaryKey
    @ColumnInfo(name = "scan_uuid")
    val scanUuid: String,
    @ColumnInfo(name = "user_uuid")
    val userUuid: String,
    @ColumnInfo(name = "measured_at_utc")
    val measuredAtUtc: Long,
    @ColumnInfo(name = "local_minute_of_day")
    val localMinuteOfDay: Int,
    @ColumnInfo(name = "scan_mode")
    val scanMode: String,
    @ColumnInfo(name = "guidance_version")
    val guidanceVersion: String,
    @ColumnInfo(name = "sex_at_scan")
    val sexAtScan: String,
    @ColumnInfo(name = "age_at_scan")
    val ageAtScan: Int,
    @ColumnInfo(name = "height_cm_at_scan")
    val heightCmAtScan: Int,
    @ColumnInfo(name = "weight_kg")
    val weightKg: Double,
    @ColumnInfo(name = "bmi")
    val bmi: Double,
    @ColumnInfo(name = "body_fat_pct")
    val bodyFatPct: Double?,
    @ColumnInfo(name = "body_fat_low_pct")
    val bodyFatLowPct: Double?,
    @ColumnInfo(name = "body_fat_high_pct")
    val bodyFatHighPct: Double?,
    @ColumnInfo(name = "muscle_kg")
    val muscleKg: Double?,
    @ColumnInfo(name = "muscle_low_kg")
    val muscleLowKg: Double?,
    @ColumnInfo(name = "muscle_high_kg")
    val muscleHighKg: Double?,
    @ColumnInfo(name = "visceral_fat")
    val visceralFatLevel: Int?,
    @ColumnInfo(name = "bmr_kcal")
    val bmrKcal: Int?,
    @ColumnInfo(name = "body_score")
    val bodyScore: Int?,
    @ColumnInfo(name = "segmental_summary_json")
    val segmentalSummaryJson: String?,
    @ColumnInfo(name = "extended_metrics_json")
    val extendedMetricsJson: String?,
    // Phase II: Persisted path to locally cached / R2-synced PDF artifact.
    @ColumnInfo(name = "pdf_local_path")
    val pdfLocalPath: String?,
) {
    fun toDomain(json: Json = DbJson): CanonicalScan = CanonicalScan(
        scanUuid = scanUuid,
        userUuid = userUuid,
        measuredAtEpochMs = measuredAtUtc,
        localMinuteOfDay = localMinuteOfDay,
        scanMode = ScanMode.valueOf(scanMode),
        sexAtScan = Gender.valueOf(sexAtScan),
        ageAtScan = ageAtScan,
        heightCmAtScan = heightCmAtScan,
        weightKg = weightKg,
        bmi = bmi,
        bodyFatPct = bodyFatPct,
        bodyFatLowPct = bodyFatLowPct,
        bodyFatHighPct = bodyFatHighPct,
        muscleKg = muscleKg,
        muscleLowKg = muscleLowKg,
        muscleHighKg = muscleHighKg,
        visceralFatLevel = visceralFatLevel,
        bmrKcal = bmrKcal,
        bodyScore = bodyScore,
        guidanceVersion = guidanceVersion,
        segmental = segmentalSummaryJson?.let { json.decodeFromString<SegmentalSummary>(it) },
        extended = extendedMetricsJson?.let { json.decodeFromString<ExtendedBodyMetrics>(it) },
    )

    companion object {
        private val DbJson = Json { ignoreUnknownKeys = true }

        fun fromDomain(
            scan: CanonicalScan,
            pdfLocalPath: String? = null,
            json: Json = DbJson,
        ): ScanEntity = ScanEntity(
            scanUuid = scan.scanUuid,
            userUuid = scan.userUuid,
            measuredAtUtc = scan.measuredAtEpochMs,
            localMinuteOfDay = scan.localMinuteOfDay,
            scanMode = scan.scanMode.name,
            guidanceVersion = scan.guidanceVersion,
            sexAtScan = scan.sexAtScan.name,
            ageAtScan = scan.ageAtScan,
            heightCmAtScan = scan.heightCmAtScan,
            weightKg = scan.weightKg,
            bmi = scan.bmi,
            bodyFatPct = scan.bodyFatPct,
            bodyFatLowPct = scan.bodyFatLowPct,
            bodyFatHighPct = scan.bodyFatHighPct,
            muscleKg = scan.muscleKg,
            muscleLowKg = scan.muscleLowKg,
            muscleHighKg = scan.muscleHighKg,
            visceralFatLevel = scan.visceralFatLevel,
            bmrKcal = scan.bmrKcal,
            bodyScore = scan.bodyScore,
            segmentalSummaryJson = scan.segmental?.let { json.encodeToString(it) },
            extendedMetricsJson = scan.extended?.let { json.encodeToString(it) },
            pdfLocalPath = pdfLocalPath,
        )
    }
}

@Entity(
    tableName = "audit_log",
    indices = [
        Index(value = ["created_at_utc"]),
    ],
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "log_id")
    val logId: Long = 0L,
    @ColumnInfo(name = "action")
    val action: String,
    @ColumnInfo(name = "source_ref")
    val sourceRef: String,
    @ColumnInfo(name = "target_ref")
    val targetRef: String,
    @ColumnInfo(name = "created_at_utc")
    val createdAtUtc: Long,
)
