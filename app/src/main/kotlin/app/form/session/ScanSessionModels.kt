package app.form.session

import app.form.hal.BiaErrorReason
import app.form.hal.BiaEvent
import app.form.model.CanonicalScan
import app.form.model.ConsistencyMilestone
import app.form.model.GuidanceResult
import app.form.model.KioskErrorCode
import app.form.model.PlausibilityOutcome
import app.form.model.RawImpedanceCache
import app.form.model.ScanMode
import app.form.model.UserLookupResult
import app.form.model.UserProfile

enum class ReportViewMode {
    NORMAL,
    ADVANCED,
}

enum class SessionStage {
    STANDBY,
    IDENTIFY,
    PROFILE_INPUT,
    WEIGHING,
    BIA_SCANNING,
    BIA_RETRY,
    PLAUSIBILITY_CONFIRM,
    RESULT,
}

enum class BiaScanPhase {
    /** Waiting for both hands to grip the handles while feet stand on plates (0xB1 status 0x00/0x01). */
    WAITING_FOR_GRIP,
    /** All 8 electrodes contacted — actively measuring 20 kHz impedance (0xB1 20 kHz status 0x02). */
    MEASURING_20KHZ,
    /** 20 kHz complete — actively measuring 100 kHz impedance (0xB1 100 kHz status 0x02). */
    MEASURING_100KHZ,
    /** Both frequencies captured — computing D0 body composition packets. */
    COMPUTING,
}

sealed interface SessionSoundEvent {
    data object WeightLocked : SessionSoundEvent
    data class ScanCompleted(val scan: CanonicalScan) : SessionSoundEvent
    data class KioskError(val code: KioskErrorCode) : SessionSoundEvent
    data object UserError : SessionSoundEvent
    data object HardwareError : SessionSoundEvent
    data object SystemError : SessionSoundEvent
}

data class ScanSessionState(
    val stage: SessionStage = SessionStage.STANDBY,
    val standingOnScale: Boolean = false,
    val scanMode: ScanMode = ScanMode.FULL_BIA,
    val reportViewMode: ReportViewMode = ReportViewMode.NORMAL,
    val isGuest: Boolean = false,
    val enteredPhone: String = "",
    val lookupResult: UserLookupResult? = null,
    val activeProfile: UserProfile? = null,
    val lockedWeightKg: Double? = null,
    val biaPhase: BiaScanPhase = BiaScanPhase.WAITING_FOR_GRIP,
    val biaStatusMessageTh: String = "",
    val biaError: BiaEvent.Error? = null,
    val biaFailureCount: Int = 0,
    val weighingErrorCode: KioskErrorCode? = null,
    val cachedImpedance: RawImpedanceCache? = null,
    val plausibilityWarning: PlausibilityOutcome.SuspiciousWeightJump? = null,
    val pendingScan: CanonicalScan? = null,
    val resultSessionToken: Long = 0L,
    val previousDayScan: CanonicalScan? = null,
    val recentScanWithin10Min: CanonicalScan? = null,
    val recentScans: List<CanonicalScan> = emptyList(),
    val guidance: GuidanceResult? = null,
    val milestone: ConsistencyMilestone? = null,
    val savedCommitCompleted: Boolean = false,
    val errorMessageTh: String? = null,
    val showCountdownBanner: Boolean = false,
) {
    fun resolveBiaErrorCode(): KioskErrorCode {
        val err = biaError
        return when {
            biaFailureCount >= 3 -> KioskErrorCode.BIA_FAILED_3X
            err == null -> KioskErrorCode.SENSOR_BUSY
            else -> when (err.reason) {
                BiaErrorReason.LIMB_INCOMPLETE -> KioskErrorCode.LIMB_INCOMPLETE
                BiaErrorReason.PROFILE_OUT_OF_RANGE -> KioskErrorCode.PROFILE_OUT_OF_RANGE
                BiaErrorReason.DRY_SKIN -> KioskErrorCode.BIA_DRY_SKIN
                BiaErrorReason.CONTACT_INCOMPLETE -> KioskErrorCode.BIA_CONTACT_INCOMPLETE
                BiaErrorReason.POSTURE_LOST -> KioskErrorCode.BIA_POSTURE_LOST
                BiaErrorReason.TIMEOUT -> if (err.drySkinLikely) KioskErrorCode.BIA_DRY_SKIN else KioskErrorCode.SENSOR_BUSY
                BiaErrorReason.HARDWARE_IO, BiaErrorReason.DECODE_FAILED -> KioskErrorCode.SENSOR_BUSY
            }
        }
    }
}
