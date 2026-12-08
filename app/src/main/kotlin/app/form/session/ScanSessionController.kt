package app.form.session

import app.form.hal.BiaDevice
import app.form.hal.BiaErrorReason
import app.form.hal.BiaEvent
import app.form.hal.BiaPhase
import app.form.hal.ScaleDevice
import app.form.hal.ScaleEvent
import app.form.model.CanonicalScan
import app.form.model.ConsistencyMilestone
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.GuidanceResult
import app.form.model.KioskErrorCode
import app.form.model.PhoneNormalizer
import app.form.model.PlausibilityGuard
import app.form.model.PlausibilityOutcome
import app.form.model.RawImpedanceCache
import app.form.model.ScanHistoryRules
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.model.UserLookupResult
import app.form.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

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

/**
 * Offline-first scan session state machine owning scale/BIA sequencing, weighing timeout policy
 * (E-W01..E-W04), BIA 3-strike fallback (E-B04), plausibility override, and local DB commits.
 * High-frequency readouts (`liveWeightKg`, `inactivityRemainingSec`) are emitted on dedicated
 * flows so 1 Hz countdown and 5-20 Hz scale frames do not recompose the full kiosk tree.
 */
class ScanSessionController(
    private val scaleDevice: ScaleDevice,
    private val biaDevice: BiaDevice,
    private val repository: ScanRepository,
    private val scope: CoroutineScope,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val tzOffsetMs: () -> Long = { TimeZone.getDefault().getOffset(clockMs()).toLong() },
    private val sessionTimeoutSec: Int = 180,
    private val onMusicActiveChanged: (Boolean) -> Unit = {},
    private val onSoundEvent: (SessionSoundEvent) -> Unit = {},
    private val onStandbyReset: () -> Unit = {},
    private val shouldAutoReconnectScale: () -> Boolean = { false },
    private val scaleReconnectDelayMs: Long = 1_500L,
) {
    private val _state = MutableStateFlow(ScanSessionState())
    val state: StateFlow<ScanSessionState> = _state.asStateFlow()

    private val _liveWeightKg = MutableStateFlow(0.0)
    val liveWeightKg: StateFlow<Double> = _liveWeightKg.asStateFlow()

    private val _inactivityRemainingSec = MutableStateFlow(sessionTimeoutSec)
    val inactivityRemainingSec: StateFlow<Int> = _inactivityRemainingSec.asStateFlow()

    private val commitMutex = Mutex()
    private var scaleJob: Job? = null
    private var scanJob: Job? = null
    private var weighStartJob: Job? = null
    private var weighWatchJob: Job? = null
    private var lookupJob: Job? = null
    private var commitJob: Job? = null
    private var inactivityJob: Job? = null
    @Volatile
    private var lastLiveWeightFrameSeq: Long = 0L
    private var resultTokenCounter: Long = 0L

    fun startStandbyListening() {
        if (scaleJob?.isActive == true) return
        scaleJob = scope.launch {
            while (isActive) {
                var hadError = false
                scaleDevice.events()
                    .catch { e ->
                        hadError = true
                        onSoundEvent(SessionSoundEvent.HardwareError)
                        _state.update { it.copy(errorMessageTh = "Scale error: ${e.message}") }
                    }
                    .collect { ev ->
                        handleScaleEvent(ev)
                    }
                if (!isActive || !shouldAutoReconnectScale()) break
                delay(if (hadError) scaleReconnectDelayMs else SCALE_REOPEN_DELAY_MS)
            }
        }
    }

    fun restartStandbyListening() {
        scaleJob?.cancel()
        scaleJob = null
        startStandbyListening()
    }

    fun beginScan(mode: ScanMode) {
        startStandbyListening()
        weighWatchJob?.cancel()
        lookupJob?.cancel()
        commitJob?.cancel()
        _state.update {
            it.copy(
                stage = SessionStage.IDENTIFY,
                scanMode = mode,
                reportViewMode = ReportViewMode.NORMAL,
                isGuest = false,
                enteredPhone = "",
                lookupResult = null,
                activeProfile = null,
                biaError = null,
                biaFailureCount = 0,
                weighingErrorCode = null,
                plausibilityWarning = null,
                pendingScan = null,
                savedCommitCompleted = false,
                errorMessageTh = null,
            )
        }
    }

    fun submitPhone(rawPhone: String) {
        val normalized = PhoneNormalizer.normalize(rawPhone)
        if (normalized == null) {
            onSoundEvent(SessionSoundEvent.UserError)
            _state.update { it.copy(errorMessageTh = "กรุณากรอกเบอร์มือถือให้ครบ 10 หลัก") }
            return
        }
        lookupJob?.cancel()
        lookupJob = scope.launch {
            val lookup = repository.findUserByPhone(normalized)
            _state.update { cur ->
                if (cur.stage != SessionStage.IDENTIFY) {
                    cur
                } else if (lookup != null) {
                    cur.copy(
                        stage = SessionStage.IDENTIFY,
                        isGuest = false,
                        enteredPhone = normalized,
                        lookupResult = lookup,
                        errorMessageTh = null,
                    )
                } else {
                    cur.copy(
                        stage = SessionStage.PROFILE_INPUT,
                        isGuest = false,
                        enteredPhone = normalized,
                        lookupResult = null,
                        errorMessageTh = null,
                    )
                }
            }
        }
    }

    fun confirmExistingUser() {
        val profile = _state.value.lookupResult?.profile ?: return
        startWeighingWithProfile(profile, isGuest = false)
    }

    fun editExistingUserProfile() {
        val lookup = _state.value.lookupResult ?: return
        _state.update {
            it.copy(
                stage = SessionStage.PROFILE_INPUT,
                isGuest = false,
                enteredPhone = lookup.profile.phoneNormalized,
                activeProfile = lookup.profile,
                errorMessageTh = null,
            )
        }
    }

    fun editProfileFromError() {
        val st = _state.value
        val profile = st.activeProfile ?: st.lookupResult?.profile ?: return
        scanJob?.cancel()
        inactivityJob?.cancel()
        onMusicActiveChanged(false)
        _state.update {
            it.copy(
                stage = SessionStage.PROFILE_INPUT,
                activeProfile = profile,
                lockedWeightKg = null,
                biaError = null,
                biaFailureCount = 0,
                weighingErrorCode = null,
                errorMessageTh = null,
                showCountdownBanner = false,
            )
        }
    }

    fun rejectExistingUser() {
        _state.update {
            it.copy(
                stage = SessionStage.IDENTIFY,
                enteredPhone = "",
                lookupResult = null,
                errorMessageTh = null,
            )
        }
    }

    fun selectGuestMode() {
        _state.update {
            it.copy(
                stage = SessionStage.PROFILE_INPUT,
                isGuest = true,
                enteredPhone = "",
                lookupResult = null,
                errorMessageTh = null,
            )
        }
    }

    fun submitProfile(gender: Gender, age: Int, heightCm: Int) {
        if (age !in 6..99 || heightCm !in 90..220) {
            onSoundEvent(SessionSoundEvent.UserError)
            _state.update { it.copy(errorMessageTh = "กรุณาระบุอายุ 6–99 ปี และส่วนสูง 90–220 ซม.") }
            return
        }
        val current = _state.value
        val userUuid = if (current.isGuest) {
            "guest-${UUID.randomUUID()}"
        } else {
            current.lookupResult?.profile?.userUuid ?: UUID.randomUUID().toString()
        }
        val phone = if (current.isGuest) "0000000000" else current.enteredPhone
        val profile = UserProfile(
            userUuid = userUuid,
            phoneNormalized = phone,
            gender = gender,
            age = age,
            heightCm = heightCm,
            pdpaAcceptedAtEpochMs = if (current.isGuest) null else current.lookupResult?.profile?.pdpaAcceptedAtEpochMs,
        )
        startWeighingWithProfile(profile, isGuest = current.isGuest)
    }

    fun retryWeighingMonitor() {
        if (_state.value.stage != SessionStage.WEIGHING) return
        _liveWeightKg.value = 0.0
        lastLiveWeightFrameSeq = 0L
        _state.update { it.copy(weighingErrorCode = null, lockedWeightKg = null) }
        startWeighingWatchdog()
        launchWeighingStartSequence()
    }

    fun retryBiaOnly() {
        val st = _state.value
        val profile = st.activeProfile ?: return
        val weightKg = st.lockedWeightKg ?: return
        launchBiaMeasurement(profile, weightKg)
    }

    fun fallbackToWeightOnlyResult() {
        val st = _state.value
        val profile = st.activeProfile ?: return
        val weightKg = st.lockedWeightKg ?: return
        emitWeightOnlyScanResult(profile = profile, weightKg = weightKg, isGuest = st.isGuest)
    }

    fun fallbackToWeightOnlyFromOverweight() {
        val st = _state.value
        val profile = st.activeProfile ?: return
        val weightKg = (_liveWeightKg.value.takeIf { it >= 10.0 } ?: st.lockedWeightKg) ?: return
        weighStartJob?.cancel()
        weighStartJob = null
        weighWatchJob?.cancel()
        weighWatchJob = null
        scope.launch { runCatching { scaleDevice.stopWeighing() } }
        _state.update {
            it.copy(
                scanMode = ScanMode.WEIGHT_ONLY,
                lockedWeightKg = weightKg,
                weighingErrorCode = null,
            )
        }
        emitWeightOnlyScanResult(profile = profile, weightKg = weightKg, isGuest = st.isGuest)
    }

    private fun emitWeightOnlyScanResult(
        profile: UserProfile,
        weightKg: Double,
        isGuest: Boolean,
    ) {
        val now = clockMs()
        val hm = profile.heightCm / 100.0
        val bmi = ((weightKg / (hm * hm)) * 10.0).roundToInt() / 10.0
        val scan = CanonicalScan(
            scanUuid = UUID.randomUUID().toString(),
            userUuid = profile.userUuid,
            measuredAtEpochMs = now,
            localMinuteOfDay = computeLocalMinuteOfDay(now, tzOffsetMs()),
            scanMode = ScanMode.WEIGHT_ONLY,
            sexAtScan = profile.gender,
            ageAtScan = profile.age,
            heightCmAtScan = profile.heightCm,
            weightKg = weightKg,
            bmi = bmi,
        )
        _state.update { it.copy(scanMode = ScanMode.WEIGHT_ONLY, biaError = null, weighingErrorCode = null) }
        scanJob?.cancel()
        scanJob = scope.launch {
            evaluateAndShowResult(
                scan = scan,
                profile = profile,
                isGuest = isGuest,
                impedanceCache = null,
                allowPlausibilityPrompt = !isGuest,
                playCompletionAudio = false,
            )
        }
    }

    fun acceptPlausibleOverride() {
        if (_state.value.stage != SessionStage.PLAUSIBILITY_CONFIRM) return
        _state.update { cur ->
            if (cur.stage != SessionStage.PLAUSIBILITY_CONFIRM) cur
            else cur.copy(stage = SessionStage.RESULT, plausibilityWarning = null)
        }
        startInactivityTimer()
    }

    fun rebindPhoneAndRecalculate(newRawPhone: String) {
        val normalized = PhoneNormalizer.normalize(newRawPhone)
        if (normalized == null) {
            onSoundEvent(SessionSoundEvent.UserError)
            _state.update { it.copy(errorMessageTh = "กรุณากรอกเบอร์มือถือให้ครบ 10 หลัก") }
            return
        }
        val st = _state.value
        val currentScan = st.pendingScan ?: return
        if (st.savedCommitCompleted) return

        lookupJob?.cancel()
        lookupJob = scope.launch {
            val lookup = repository.findUserByPhone(normalized)
            val newProfile = lookup?.profile ?: UserProfile(
                userUuid = UUID.randomUUID().toString(),
                phoneNormalized = normalized,
                gender = currentScan.sexAtScan,
                age = currentScan.ageAtScan,
                heightCm = currentScan.heightCmAtScan,
            )

            val demographicsChanged =
                newProfile.gender != currentScan.sexAtScan ||
                    newProfile.age != currentScan.ageAtScan ||
                    newProfile.heightCm != currentScan.heightCmAtScan
            val hm = newProfile.heightCm / 100.0
            val recomputedBmi = ((currentScan.weightKg / (hm * hm)) * 10.0).roundToInt() / 10.0

            val updatedScan = if (st.scanMode == ScanMode.FULL_BIA && st.cachedImpedance != null) {
                val now = clockMs()
                val recalculated = biaDevice.recalculateOnChip(
                    userUuid = newProfile.userUuid,
                    gender = newProfile.gender,
                    heightCm = newProfile.heightCm,
                    age = newProfile.age,
                    cache = st.cachedImpedance,
                    measuredAtEpochMs = now,
                    localMinuteOfDay = computeLocalMinuteOfDay(now, tzOffsetMs()),
                    scanUuid = currentScan.scanUuid,
                )
                if (recalculated != null) {
                    recalculated
                } else if (demographicsChanged) {
                    CanonicalScan(
                        scanUuid = currentScan.scanUuid,
                        userUuid = newProfile.userUuid,
                        measuredAtEpochMs = currentScan.measuredAtEpochMs,
                        localMinuteOfDay = currentScan.localMinuteOfDay,
                        scanMode = ScanMode.WEIGHT_ONLY,
                        sexAtScan = newProfile.gender,
                        ageAtScan = newProfile.age,
                        heightCmAtScan = newProfile.heightCm,
                        weightKg = currentScan.weightKg,
                        bmi = recomputedBmi,
                    )
                } else {
                    currentScan.copy(userUuid = newProfile.userUuid)
                }
            } else {
                currentScan.copy(
                    userUuid = newProfile.userUuid,
                    sexAtScan = newProfile.gender,
                    ageAtScan = newProfile.age,
                    heightCmAtScan = newProfile.heightCm,
                    bmi = recomputedBmi,
                )
            }

            evaluateAndShowResult(
                scan = updatedScan,
                profile = newProfile,
                isGuest = false,
                impedanceCache = st.cachedImpedance,
                allowPlausibilityPrompt = false,
                playCompletionAudio = false,
            )
        }
    }

    fun commitPendingScan(
        overwriteRecent: Boolean = false,
        pdfLocalPath: String? = null,
    ) {
        val st = _state.value
        if (st.pendingScan == null || st.activeProfile == null || st.isGuest || st.savedCommitCompleted || commitJob?.isActive == true) {
            return
        }
        commitJob = scope.launch {
            commitPendingScanAndAwait(overwriteRecent = overwriteRecent, pdfLocalPath = pdfLocalPath)
        }
    }

    suspend fun commitPendingScanAndAwait(
        overwriteRecent: Boolean = false,
        pdfLocalPath: String? = null,
        recordPdpaConsent: Boolean = false,
    ): Boolean = commitMutex.withLock {
        val st = _state.value
        val scan = st.pendingScan ?: return false
        val profile = st.activeProfile ?: return false
        if (st.isGuest) return false
        if (st.savedCommitCompleted) return true

        val now = clockMs()
        val persistedProfile = if (recordPdpaConsent && profile.pdpaAcceptedAtEpochMs == null) {
            profile.copy(pdpaAcceptedAtEpochMs = now)
        } else {
            profile
        }
        val overwriteUuid = if (overwriteRecent) st.recentScanWithin10Min?.scanUuid else null
        persistScanUnderLock(
            scan = scan,
            profile = persistedProfile,
            shouldUpsertUser = true,
            overwriteScanUuid = overwriteUuid,
            pdfLocalPath = pdfLocalPath,
            nowEpochMs = now,
        )
    }

    suspend fun commitGuestUpgradeScan(
        normalizedPhone: String,
        overwriteRecent: Boolean,
        recordPdpaConsent: Boolean = true,
    ): Boolean = commitMutex.withLock {
        val st = _state.value
        val scan = st.pendingScan ?: return false
        if (st.savedCommitCompleted) return true
        val now = clockMs()
        val existing = repository.findUserByPhone(normalizedPhone)
        val baseUser = existing?.profile ?: UserProfile(
            userUuid = UUID.randomUUID().toString(),
            phoneNormalized = normalizedPhone,
            gender = scan.sexAtScan,
            age = scan.ageAtScan,
            heightCm = scan.heightCmAtScan,
        )
        val user = if (recordPdpaConsent && baseUser.pdpaAcceptedAtEpochMs == null) {
            baseUser.copy(pdpaAcceptedAtEpochMs = now)
        } else {
            baseUser
        }
        val shouldUpsert = existing == null || user.pdpaAcceptedAtEpochMs != existing.profile.pdpaAcceptedAtEpochMs
        val recentCheck = ScanHistoryRules.checkSameDay(
            scansDesc = repository.getScansForUser(user.userUuid, 5),
            nowEpochMs = now,
            tzOffsetMs = tzOffsetMs(),
        )
        val overwriteId = if (overwriteRecent) recentCheck.recentScanWithin10Min?.scanUuid else null
        persistScanUnderLock(
            scan = scan.copy(userUuid = user.userUuid),
            profile = user,
            shouldUpsertUser = shouldUpsert,
            overwriteScanUuid = overwriteId,
            pdfLocalPath = null,
            nowEpochMs = now,
        )
    }

    // Single commit chokepoint (Phase II: enqueue R2 cloud sync markers here).
    private suspend fun persistScanUnderLock(
        scan: CanonicalScan,
        profile: UserProfile,
        shouldUpsertUser: Boolean,
        overwriteScanUuid: String?,
        pdfLocalPath: String?,
        nowEpochMs: Long,
    ): Boolean {
        if (shouldUpsertUser) {
            repository.upsertUser(profile, nowEpochMs)
        }
        val saved = repository.saveScan(
            scan = scan,
            overwriteScanUuid = overwriteScanUuid,
            pdfLocalPath = pdfLocalPath,
        )
        val history = repository.getScansForUser(profile.userUuid, limit = 30)
        val milestone = ScanHistoryRules.computeMilestone(history, nowEpochMs)
        _state.update { cur ->
            if (cur.stage == SessionStage.STANDBY) {
                cur
            } else {
                cur.copy(
                    isGuest = false,
                    activeProfile = profile,
                    pendingScan = saved,
                    recentScans = history,
                    milestone = milestone,
                    savedCommitCompleted = true,
                )
            }
        }
        touchActivity()
        return true
    }

    fun toggleReportViewMode(mode: ReportViewMode) {
        _state.update { it.copy(reportViewMode = mode) }
        touchActivity()
    }

    fun touchActivity() {
        val cur = _state.value
        if (cur.stage in TIMEOUT_ELIGIBLE_STAGES) {
            _inactivityRemainingSec.value = sessionTimeoutSec
            if (cur.showCountdownBanner) {
                _state.update { st ->
                    if (st.stage in TIMEOUT_ELIGIBLE_STAGES) {
                        st.copy(showCountdownBanner = false)
                    } else {
                        st
                    }
                }
            }
        }
    }

    fun extendTimeout(extraSec: Int = 60) {
        val extended = (_inactivityRemainingSec.value + extraSec).coerceAtLeast(extraSec)
        _inactivityRemainingSec.value = extended
        _state.update { st ->
            st.copy(showCountdownBanner = extended <= COUNTDOWN_BANNER_THRESHOLD_SEC)
        }
    }

    fun resetToStandby() {
        val wasWeighing = _state.value.stage == SessionStage.WEIGHING
        weighStartJob?.cancel()
        weighStartJob = null
        weighWatchJob?.cancel()
        weighWatchJob = null
        scanJob?.cancel()
        scanJob = null
        lookupJob?.cancel()
        lookupJob = null
        commitJob?.cancel()
        commitJob = null
        inactivityJob?.cancel()
        inactivityJob = null
        onMusicActiveChanged(false)
        _liveWeightKg.value = 0.0
        lastLiveWeightFrameSeq = 0L
        _inactivityRemainingSec.value = sessionTimeoutSec
        _state.value = ScanSessionState(
            stage = SessionStage.STANDBY,
            standingOnScale = false,
            reportViewMode = ReportViewMode.NORMAL,
        )
        onStandbyReset()
        if (wasWeighing) {
            // Stop active A70 weighing mode so the scale MCU never idles in a beeping wait loop.
            scope.launch { runCatching { scaleDevice.stopWeighing() } }
        }
    }

    fun dispose() {
        resetToStandby()
        scaleJob?.cancel()
        scaleJob = null
    }

    private fun startWeighingWithProfile(profile: UserProfile, isGuest: Boolean) {
        startStandbyListening()
        inactivityJob?.cancel()
        inactivityJob = null
        scanJob?.cancel()
        scanJob = null
        lookupJob?.cancel()
        lookupJob = null
        onMusicActiveChanged(true)
        _liveWeightKg.value = 0.0
        lastLiveWeightFrameSeq = 0L

        _state.update {
            it.copy(
                stage = SessionStage.WEIGHING,
                isGuest = isGuest,
                activeProfile = profile,
                lockedWeightKg = null,
                biaError = null,
                biaFailureCount = 0,
                weighingErrorCode = null,
                plausibilityWarning = null,
                pendingScan = null,
                savedCommitCompleted = false,
                errorMessageTh = null,
            )
        }
        startWeighingWatchdog()
        launchWeighingStartSequence()
    }

    private fun isAwaitingFirstWeight(): Boolean =
        _state.value.stage == SessionStage.WEIGHING &&
            _state.value.lockedWeightKg == null &&
            _liveWeightKg.value < 1.0

    private fun launchWeighingStartSequence() {
        weighStartJob?.cancel()
        weighStartJob = scope.launch {
            val started = scaleDevice.startWeighingWithRecovery {
                isActive && isAwaitingFirstWeight()
            }
            if (!started) {
                onSoundEvent(SessionSoundEvent.HardwareError)
            }
        }
    }

    private fun startWeighingWatchdog() {
        weighWatchJob?.cancel()
        weighWatchJob = scope.launch {
            val pollMs = 250L
            var elapsedMs = 0L
            var firstWeightAt = -1L
            var sawWeight = false
            var droppedSince = -1L
            var stableAnchorKg: Double? = null
            var stableSinceMs = -1L
            var lastSeenSeq = lastLiveWeightFrameSeq
            var lastFreshFrameMs = -1L
            var framesObserved = 0
            while (isActive && _state.value.stage == SessionStage.WEIGHING) {
                val st = _state.value
                if (st.lockedWeightKg != null) {
                    if (st.weighingErrorCode != null) {
                        _state.update { it.copy(weighingErrorCode = null) }
                    }
                    break
                }
                if (st.weighingErrorCode != null) {
                    break
                }
                val curSeq = lastLiveWeightFrameSeq
                if (curSeq != lastSeenSeq) {
                    framesObserved += (curSeq - lastSeenSeq).toInt().coerceAtLeast(1)
                    lastSeenSeq = curSeq
                    lastFreshFrameMs = elapsedMs
                }
                // Require at least 2 live frames and recent UART activity (<= 3s) so a single
                // stray reading followed by UART disconnect cannot false-lock.
                val hasFreshFrames = framesObserved >= 2 &&
                    lastFreshFrameMs >= 0L &&
                    (elapsedMs - lastFreshFrameMs) <= 3_000L
                val w = _liveWeightKg.value
                if (w in 10.0..200.0 && hasFreshFrames) {
                    val anchor = stableAnchorKg
                    if (anchor == null || abs(w - anchor) > 0.101) {
                        stableAnchorKg = w
                        stableSinceMs = elapsedMs
                    } else if (elapsedMs - stableSinceMs >= 2_500L) {
                        onWeightLocked(w)
                        break
                    }
                } else {
                    stableAnchorKg = null
                    stableSinceMs = -1L
                }
                val triggered = when {
                    w > 200.0 -> KioskErrorCode.WEIGHING_OVER_LIMIT
                    w >= 10.0 -> {
                        sawWeight = true
                        droppedSince = -1L
                        if (firstWeightAt < 0L) firstWeightAt = elapsedMs
                        if (elapsedMs - firstWeightAt >= 12_000L) KioskErrorCode.WEIGHING_UNSTABLE else null
                    }
                    w < 2.0 && sawWeight -> {
                        if (droppedSince < 0L) droppedSince = elapsedMs
                        if (elapsedMs - droppedSince >= 1_500L) KioskErrorCode.WEIGHING_STEPPED_OFF else null
                    }
                    !sawWeight && elapsedMs >= 15_000L -> KioskErrorCode.WEIGHING_NO_WEIGHT
                    else -> null
                }
                if (triggered != null) {
                    _state.update { it.copy(weighingErrorCode = triggered) }
                    onSoundEvent(SessionSoundEvent.KioskError(triggered))
                    break
                }
                delay(pollMs)
                elapsedMs += pollMs
            }
        }
    }

    private fun handleScaleEvent(ev: ScaleEvent) {
        when (ev) {
            is ScaleEvent.StandOnDetected -> {
                if (!_state.value.standingOnScale) {
                    _state.update { it.copy(standingOnScale = true) }
                }
            }
            is ScaleEvent.LiveWeight -> {
                if (_state.value.stage == SessionStage.WEIGHING) {
                    _liveWeightKg.value = ev.weightKg
                    lastLiveWeightFrameSeq += 1L
                    val standing = ev.weightKg >= 5.0
                    if (_state.value.standingOnScale != standing) {
                        _state.update { it.copy(standingOnScale = standing) }
                    }
                }
            }
            is ScaleEvent.WeightLocked -> handleHardwareWeightLock(ev.weightKg)
            is ScaleEvent.WeighingComplete -> handleHardwareWeightLock(ev.finalWeightKg)
            else -> Unit
        }
    }

    private fun handleHardwareWeightLock(weightKg: Double) {
        val cur = _state.value
        if (cur.stage != SessionStage.WEIGHING || cur.lockedWeightKg != null) return
        when {
            weightKg > 200.0 -> {
                _liveWeightKg.value = weightKg
                _state.update { it.copy(weighingErrorCode = KioskErrorCode.WEIGHING_OVER_LIMIT) }
                onSoundEvent(SessionSoundEvent.KioskError(KioskErrorCode.WEIGHING_OVER_LIMIT))
            }
            weightKg >= 10.0 -> onWeightLocked(weightKg)
        }
    }

    private fun onWeightLocked(weightKg: Double) {
        var claimed = false
        var claimedState: ScanSessionState? = null
        _state.update { cur ->
            if (cur.stage == SessionStage.WEIGHING && cur.lockedWeightKg == null && cur.activeProfile != null) {
                claimed = true
                cur.copy(
                    lockedWeightKg = weightKg,
                    weighingErrorCode = null,
                ).also { claimedState = it }
            } else {
                cur
            }
        }
        val st = claimedState
        val profile = st?.activeProfile
        if (!claimed || st == null || profile == null) return

        weighStartJob?.cancel()
        weighStartJob = null
        weighWatchJob?.cancel()
        weighWatchJob = null
        _liveWeightKg.value = weightKg
        onSoundEvent(SessionSoundEvent.WeightLocked)
        // Exit A70 weighing mode cleanly once locked (mirrors LEKA A70.onPause -> 0016)
        // so the MCU returns to idle ready for the next scan.
        scope.launch { runCatching { scaleDevice.stopWeighing() } }

        if (st.scanMode == ScanMode.WEIGHT_ONLY) {
            emitWeightOnlyScanResult(profile = profile, weightKg = weightKg, isGuest = st.isGuest)
        } else {
            launchBiaMeasurement(profile, weightKg)
        }
    }

    private fun launchBiaMeasurement(profile: UserProfile, weightKg: Double) {
        scanJob?.cancel()
        onMusicActiveChanged(true)
        _state.update {
            it.copy(
                stage = SessionStage.BIA_SCANNING,
                biaPhase = BiaScanPhase.WAITING_FOR_GRIP,
                biaError = null,
                biaStatusMessageTh = "รอจับมือจับทั้ง 2 ข้าง · เครื่องจะเริ่มวัดเอง",
            )
        }
        scanJob = scope.launch {
            var terminalEmitted = false
            val startedAtMs = clockMs()
            biaDevice.measure(
                gender = profile.gender,
                heightCm = profile.heightCm,
                age = profile.age,
                weightKg = weightKg,
                userUuid = profile.userUuid,
                measuredAtEpochMs = startedAtMs,
                localMinuteOfDay = computeLocalMinuteOfDay(startedAtMs, tzOffsetMs()),
            ).catch { e ->
                terminalEmitted = true
                val err = BiaEvent.Error(
                    reason = BiaErrorReason.HARDWARE_IO,
                    code = -1,
                    drySkinLikely = false,
                    messageTh = "BIA exception: ${e.message}",
                )
                transitionToBiaRetry(err)
            }.collect { ev ->
                when (ev) {
                    is BiaEvent.Status -> {
                        val candidatePhase = when (ev.phase) {
                            BiaPhase.WAITING_FOR_GRIP -> BiaScanPhase.WAITING_FOR_GRIP
                            BiaPhase.MEASURING_20KHZ -> BiaScanPhase.MEASURING_20KHZ
                            BiaPhase.MEASURING_100KHZ -> BiaScanPhase.MEASURING_100KHZ
                            BiaPhase.COMPUTING -> BiaScanPhase.COMPUTING
                        }
                        _state.update { cur ->
                            val resolvedPhase = if (candidatePhase.ordinal > cur.biaPhase.ordinal) {
                                candidatePhase
                            } else {
                                cur.biaPhase
                            }
                            cur.copy(
                                biaPhase = resolvedPhase,
                                biaStatusMessageTh = ev.messageTh,
                            )
                        }
                    }
                    is BiaEvent.Error -> {
                        terminalEmitted = true
                        if (ev.reason == BiaErrorReason.DECODE_FAILED) {
                            onSoundEvent(SessionSoundEvent.SystemError)
                            transitionToBiaRetry(ev, emitErrorSound = false)
                        } else {
                            transitionToBiaRetry(ev)
                        }
                    }
                    is BiaEvent.Completed -> {
                        terminalEmitted = true
                        val now = clockMs()
                        val scan = ev.scan.copy(
                            userUuid = profile.userUuid,
                            measuredAtEpochMs = now,
                            localMinuteOfDay = computeLocalMinuteOfDay(now, tzOffsetMs()),
                        )
                        evaluateAndShowResult(
                            scan = scan,
                            profile = profile,
                            isGuest = _state.value.isGuest,
                            impedanceCache = ev.impedance,
                            allowPlausibilityPrompt = !_state.value.isGuest,
                            playCompletionAudio = true,
                        )
                    }
                    is BiaEvent.RawPacket -> Unit
                }
            }
            if (isActive && !terminalEmitted && _state.value.stage == SessionStage.BIA_SCANNING) {
                transitionToBiaRetry(
                    BiaEvent.Error(
                        reason = BiaErrorReason.HARDWARE_IO,
                        code = -4,
                        drySkinLikely = false,
                        messageTh = "การเชื่อมต่อเซนเซอร์ BIA สิ้นสุดก่อนได้ผลลัพธ์",
                    ),
                )
            }
        }
    }

    private fun transitionToBiaRetry(error: BiaEvent.Error, emitErrorSound: Boolean = true) {
        onMusicActiveChanged(false)
        var resolvedCode = KioskErrorCode.SENSOR_BUSY
        _state.update { cur ->
            val updated = cur.copy(
                stage = SessionStage.BIA_RETRY,
                biaError = error,
                biaFailureCount = cur.biaFailureCount + 1,
                biaStatusMessageTh = error.messageTh,
            )
            resolvedCode = updated.resolveBiaErrorCode()
            updated
        }
        if (emitErrorSound) {
            onSoundEvent(SessionSoundEvent.KioskError(resolvedCode))
        }
        startInactivityTimer()
    }

    private suspend fun evaluateAndShowResult(
        scan: CanonicalScan,
        profile: UserProfile,
        isGuest: Boolean,
        impedanceCache: RawImpedanceCache?,
        allowPlausibilityPrompt: Boolean,
        playCompletionAudio: Boolean,
    ) {
        onMusicActiveChanged(false)
        val now = scan.measuredAtEpochMs
        val offset = tzOffsetMs()
        val history = if (isGuest) emptyList() else repository.getScansForUser(profile.userUuid, limit = 30)
        val sameDay = ScanHistoryRules.checkSameDay(history, now, offset)
        val previousDayBaseline = if (isGuest) {
            null
        } else {
            ScanHistoryRules.findPreviousDayScanFor(scan, history, offset)
        }
        val latestScan = history.firstOrNull()
        val plausibility = if (allowPlausibilityPrompt) {
            PlausibilityGuard.check(
                newWeightKg = scan.weightKg,
                newEpochMs = now,
                previousWeightKg = latestScan?.weightKg,
                previousEpochMs = latestScan?.measuredAtEpochMs,
            )
        } else {
            PlausibilityOutcome.Plausible
        }

        val guidance = GuidanceEngine.evaluate(scan, previousDayBaseline)
        val milestone = if (isGuest) {
            null
        } else {
            ScanHistoryRules.computeMilestone(listOf(scan) + history, now)
        }

        val suspicious = plausibility as? PlausibilityOutcome.SuspiciousWeightJump
        val nextStage = if (suspicious != null) {
            SessionStage.PLAUSIBILITY_CONFIRM
        } else {
            SessionStage.RESULT
        }

        var transitioned = false
        _state.update { cur ->
            if (cur.stage == SessionStage.STANDBY) {
                cur
            } else {
                transitioned = true
                resultTokenCounter += 1L
                cur.copy(
                    stage = nextStage,
                    isGuest = isGuest,
                    activeProfile = profile,
                    cachedImpedance = impedanceCache,
                    plausibilityWarning = suspicious,
                    pendingScan = scan,
                    resultSessionToken = resultTokenCounter,
                    previousDayScan = previousDayBaseline,
                    recentScanWithin10Min = sameDay.recentScanWithin10Min,
                    recentScans = history,
                    guidance = guidance,
                    milestone = milestone,
                    errorMessageTh = null,
                )
            }
        }
        if (transitioned) {
            if (suspicious != null) {
                onSoundEvent(SessionSoundEvent.UserError)
            } else if (playCompletionAudio) {
                onSoundEvent(SessionSoundEvent.ScanCompleted(scan))
            }
            startInactivityTimer()
        }
    }

    private fun startInactivityTimer() {
        inactivityJob?.cancel()
        _inactivityRemainingSec.value = sessionTimeoutSec
        _state.update {
            it.copy(showCountdownBanner = false)
        }
        inactivityJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val current = _state.value
                if (current.stage !in TIMEOUT_ELIGIBLE_STAGES) break
                val next = _inactivityRemainingSec.value - 1
                if (next <= 0) {
                    resetToStandby()
                    break
                }
                _inactivityRemainingSec.value = next
                val wantBanner = next <= COUNTDOWN_BANNER_THRESHOLD_SEC
                if (wantBanner != current.showCountdownBanner) {
                    if (wantBanner) onSoundEvent(SessionSoundEvent.KioskError(KioskErrorCode.IDLE_TIMEOUT))
                    _state.update { st ->
                        if (st.stage !in TIMEOUT_ELIGIBLE_STAGES) st
                        else st.copy(showCountdownBanner = wantBanner)
                    }
                }
            }
        }
    }

    private fun computeLocalMinuteOfDay(epochMs: Long, tzOffsetMs: Long): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochMs + tzOffsetMs
        }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    companion object {
        const val COUNTDOWN_BANNER_THRESHOLD_SEC = 20
        private const val SCALE_REOPEN_DELAY_MS = 500L
        private val TIMEOUT_ELIGIBLE_STAGES = setOf(
            SessionStage.RESULT,
            SessionStage.PLAUSIBILITY_CONFIRM,
            SessionStage.BIA_RETRY,
        )
    }
}
