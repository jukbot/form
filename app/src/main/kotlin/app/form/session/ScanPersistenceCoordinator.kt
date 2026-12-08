package app.form.session

import app.form.hal.BiaDevice
import app.form.model.CanonicalScan
import app.form.model.ConsistencyMilestone
import app.form.model.RawImpedanceCache
import app.form.model.ScanHistoryRules
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.model.UserProfile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.math.roundToInt

internal data class ReboundScanResult(
    val updatedScan: CanonicalScan,
    val profile: UserProfile,
)

internal data class PersistedScanResult(
    val profile: UserProfile,
    val savedScan: CanonicalScan,
    val recentScans: List<CanonicalScan>,
    val milestone: ConsistencyMilestone?,
)

/**
 * Serializes local SQLCipher scan commits ([commitPendingScan] and [commitGuestUpgrade]) behind
 * one [Mutex] so concurrent triggers cannot double-write scans, and encapsulates phone-rebind
 * profile lookup / chip recalculation ([rebindAndRecalculate], unlocked) while
 * [ScanSessionController] retains sole ownership of [ScanSessionState].
 */
internal class ScanPersistenceCoordinator(
    private val repository: ScanRepository,
    private val biaDevice: BiaDevice,
    private val clockMs: () -> Long,
    private val tzOffsetMs: () -> Long,
    private val localMinuteOfDay: (epochMs: Long, tzOffsetMs: Long) -> Int,
) {
    private val commitMutex = Mutex()

    suspend fun rebindAndRecalculate(
        normalizedPhone: String,
        currentScan: CanonicalScan,
        scanMode: ScanMode,
        cachedImpedance: RawImpedanceCache?,
    ): ReboundScanResult {
        val lookup = repository.findUserByPhone(normalizedPhone)
        val newProfile = lookup?.profile ?: UserProfile(
            userUuid = UUID.randomUUID().toString(),
            phoneNormalized = normalizedPhone,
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

        val updatedScan = if (scanMode == ScanMode.FULL_BIA && cachedImpedance != null) {
            val now = clockMs()
            val recalculated = biaDevice.recalculateOnChip(
                userUuid = newProfile.userUuid,
                gender = newProfile.gender,
                heightCm = newProfile.heightCm,
                age = newProfile.age,
                cache = cachedImpedance,
                measuredAtEpochMs = now,
                localMinuteOfDay = localMinuteOfDay(now, tzOffsetMs()),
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

        return ReboundScanResult(updatedScan = updatedScan, profile = newProfile)
    }

    suspend fun commitPendingScan(
        stateProvider: () -> ScanSessionState,
        overwriteRecent: Boolean,
        pdfLocalPath: String?,
        recordPdpaConsent: Boolean,
        onCommitted: (PersistedScanResult) -> Unit,
    ): Boolean = commitMutex.withLock {
        val st = stateProvider()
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
        val persisted = persistScanUnderLock(
            scan = scan,
            profile = persistedProfile,
            shouldUpsertUser = true,
            overwriteScanUuid = overwriteUuid,
            pdfLocalPath = pdfLocalPath,
            nowEpochMs = now,
        )
        onCommitted(persisted)
        true
    }

    suspend fun commitGuestUpgrade(
        stateProvider: () -> ScanSessionState,
        normalizedPhone: String,
        overwriteRecent: Boolean,
        recordPdpaConsent: Boolean,
        onCommitted: (PersistedScanResult) -> Unit,
    ): Boolean = commitMutex.withLock {
        val st = stateProvider()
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
        val persisted = persistScanUnderLock(
            scan = scan.copy(userUuid = user.userUuid),
            profile = user,
            shouldUpsertUser = shouldUpsert,
            overwriteScanUuid = overwriteId,
            pdfLocalPath = null,
            nowEpochMs = now,
        )
        onCommitted(persisted)
        true
    }

    // Single commit chokepoint (Phase II: enqueue R2 cloud sync markers here).
    private suspend fun persistScanUnderLock(
        scan: CanonicalScan,
        profile: UserProfile,
        shouldUpsertUser: Boolean,
        overwriteScanUuid: String?,
        pdfLocalPath: String?,
        nowEpochMs: Long,
    ): PersistedScanResult {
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
        return PersistedScanResult(
            profile = profile,
            savedScan = saved,
            recentScans = history,
            milestone = milestone,
        )
    }
}
