package app.form.hal

import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.RawImpedanceCache
import kotlinx.coroutines.flow.Flow
import java.util.TimeZone

sealed interface ScaleEvent {
    data object StandOnDetected : ScaleEvent
    data object WeighingInProgress : ScaleEvent
    data class Countdown(val seconds: Int) : ScaleEvent
    data class LiveWeight(val weightKg: Double) : ScaleEvent
    data class WeightLocked(val weightKg: Double) : ScaleEvent
    data class WeighingComplete(val finalWeightKg: Double) : ScaleEvent
    data class RawFrame(val hex: String) : ScaleEvent
}

interface ScaleDevice {
    fun events(): Flow<ScaleEvent>
    suspend fun startWeighing(): Boolean
    /**
     * Initiates weighing and encapsulates hardware-specific retry/MCU cooldown recovery while
     * [isAwaitingFirstWeight] remains true. Returns false if the initial command write failed.
     */
    suspend fun startWeighingWithRecovery(isAwaitingFirstWeight: () -> Boolean): Boolean =
        startWeighing()
    suspend fun stopWeighing(): Boolean
    suspend fun resetStandby(): Boolean
    /** Software reboot of the scale MCU (`5AA5068310000100FF`); requires empty platform (~8.3s boot). */
    suspend fun restartMcu(): Boolean = false
    suspend fun syncRtc(
        epochMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Boolean = false
    suspend fun closeForHandoff()
}

/** Hardware-agnostic BIA measurement lifecycle phase emitted across the [BiaDevice] seam. */
enum class BiaPhase {
    WAITING_FOR_GRIP,
    MEASURING_20KHZ,
    MEASURING_100KHZ,
    COMPUTING,
}

/** Typed BIA error classification mapped inside [BiaDevice] adapters (no vendor hex leakage). */
enum class BiaErrorReason {
    CONTACT_INCOMPLETE,
    DRY_SKIN,
    POSTURE_LOST,
    PROFILE_OUT_OF_RANGE,
    LIMB_INCOMPLETE,
    HARDWARE_IO,
    DECODE_FAILED,
    TIMEOUT,
}

sealed interface BiaEvent {
    data class Status(
        val phase: BiaPhase,
        val frequencyKhz: Int,
        val messageTh: String,
    ) : BiaEvent

    data class RawPacket(val tag: String, val hex: String) : BiaEvent

    data class Completed(
        val scan: CanonicalScan,
        val impedance: RawImpedanceCache,
        val packetCount: Int = 5,
    ) : BiaEvent

    data class Error(
        val reason: BiaErrorReason,
        val code: Int,
        val drySkinLikely: Boolean,
        val messageTh: String,
    ) : BiaEvent
}

interface BiaDevice {
    val cachedFirmwareVersion: String? get() = null
    suspend fun resetHandshake(): Boolean
    suspend fun queryFirmwareVersion(): String? = null
    fun measure(
        gender: Gender,
        heightCm: Int,
        age: Int,
        weightKg: Double,
        userUuid: String = "",
        measuredAtEpochMs: Long = System.currentTimeMillis(),
        localMinuteOfDay: Int = 0,
    ): Flow<BiaEvent>
    suspend fun recalculateOnChip(
        userUuid: String,
        gender: Gender,
        heightCm: Int,
        age: Int,
        cache: RawImpedanceCache,
        measuredAtEpochMs: Long,
        localMinuteOfDay: Int,
        scanUuid: String,
    ): CanonicalScan?
    suspend fun closeForHandoff()
}

interface ReportPrinter {
    val name: String
    suspend fun isAvailable(): Boolean
    suspend fun printBytes(payload: ByteArray): Result<Unit>
    suspend fun closeForHandoff()
}
