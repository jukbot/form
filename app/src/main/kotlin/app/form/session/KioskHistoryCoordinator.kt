package app.form.session

import app.form.model.CanonicalScan
import app.form.model.PhoneNormalizer
import app.form.model.ScanRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Internal module owning Standby history lookup, 60-second PII auto-clear timer,
 * and PDPA self-delete orchestration behind [KioskFlowController].
 * Updates flow state synchronously via [updateFlow] so callers and tests observe transitions immediately.
 */
internal class KioskHistoryCoordinator(
    private val repository: ScanRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val idleTimeoutMs: Long = 60_000L,
    private val currentFlow: () -> KioskFlowState,
    private val updateFlow: ((KioskFlowState) -> KioskFlowState) -> Unit,
    private val isStandbyStage: () -> Boolean,
    private val onActivity: (String) -> Unit,
    private val onSoundEvent: (SessionSoundEvent) -> Unit,
    private val onMeasureFinishedSound: () -> Unit,
    private val onDeleteUserReports: (List<String>) -> Unit,
) {
    private var lookupJob: Job? = null
    private var deleteJob: Job? = null
    private var idleJob: Job? = null

    fun openLookup() {
        onActivity("Open history lookup")
        updateFlow {
            it.copy(
                standbyRoute = StandbyRoute.HISTORY_PHONE,
                history = HistoryFlowState(),
            )
        }
        armIdleTimer()
    }

    fun submitPhone(rawPhone: String) {
        onActivity("History phone lookup")
        val normalized = PhoneNormalizer.normalize(rawPhone)
        if (normalized == null) {
            onSoundEvent(SessionSoundEvent.UserError)
            updateFlow {
                it.copy(history = it.history.copy(errorMessageTh = "กรุณากรอกเบอร์มือถือให้ครบ 10 หลัก"))
            }
            armIdleTimer()
            return
        }
        lookupJob?.cancel()
        updateFlow {
            it.copy(
                standbyRoute = StandbyRoute.HISTORY_VIEW,
                history = HistoryFlowState(
                    phoneMasked = PhoneNormalizer.mask(normalized),
                    isLoading = true,
                ),
            )
        }
        armIdleTimer()
        lookupJob = scope.launch {
            val found = repository.findUserByPhone(normalized)
            val scans: List<CanonicalScan> = if (found != null) {
                repository.getScansForUser(found.profile.userUuid, KioskFlowController.MAX_HISTORY_RECORDS)
            } else {
                emptyList()
            }
            updateFlow { cur ->
                if (cur.standbyRoute == StandbyRoute.HOME) {
                    cur
                } else {
                    cur.copy(
                        history = cur.history.copy(
                            userUuid = found?.profile?.userUuid,
                            scansDesc = scans,
                            selectedIndex = 0,
                            isLoading = false,
                        ),
                    )
                }
            }
        }
    }

    fun selectScan(indexDesc: Int) {
        onActivity("Select history scan #$indexDesc")
        updateFlow { cur ->
            val maxIdx = (cur.history.scansDesc.size - 1).coerceAtLeast(0)
            cur.copy(history = cur.history.copy(selectedIndex = indexDesc.coerceIn(0, maxIdx)))
        }
        armIdleTimer()
    }

    fun openDetail(indexDesc: Int) {
        onActivity("Open history detail #$indexDesc")
        updateFlow { cur ->
            val scans = cur.history.scansDesc
            if (scans.isEmpty()) {
                cur
            } else {
                cur.copy(
                    standbyRoute = StandbyRoute.HISTORY_DETAIL,
                    history = cur.history.copy(selectedIndex = indexDesc.coerceIn(0, scans.lastIndex)),
                )
            }
        }
        armIdleTimer()
    }

    fun navigateOlder() {
        onActivity("History detail older")
        updateFlow { cur ->
            val next = (cur.history.selectedIndex + 1).coerceAtMost((cur.history.scansDesc.size - 1).coerceAtLeast(0))
            cur.copy(history = cur.history.copy(selectedIndex = next))
        }
        armIdleTimer()
    }

    fun navigateNewer() {
        onActivity("History detail newer")
        updateFlow { cur ->
            val next = (cur.history.selectedIndex - 1).coerceAtLeast(0)
            cur.copy(history = cur.history.copy(selectedIndex = next))
        }
        armIdleTimer()
    }

    fun backFromDetail() {
        onActivity("History detail back")
        updateFlow { it.copy(standbyRoute = StandbyRoute.HISTORY_VIEW) }
        armIdleTimer()
    }

    fun deleteUserData() {
        val currentHistory = currentFlow().history
        val targetUuid = currentHistory.userUuid ?: return
        if (currentHistory.isDeleting) return
        onActivity("Delete all user data")
        armIdleTimer()
        updateFlow { it.copy(history = it.history.copy(isDeleting = true)) }
        deleteJob?.cancel()
        deleteJob = scope.launch {
            try {
                val deletedScanUuids = repository.deleteUserAndScans(
                    userUuid = targetUuid,
                    nowEpochMs = clockMs(),
                )
                withContext(ioDispatcher) {
                    onDeleteUserReports(deletedScanUuids)
                }
                updateFlow { cur ->
                    cur.copy(
                        history = cur.history.copy(
                            userUuid = null,
                            scansDesc = emptyList(),
                            selectedIndex = 0,
                            isDeleting = false,
                            deletedBanner = true,
                        ),
                    )
                }
                onMeasureFinishedSound()
            } catch (_: Throwable) {
                updateFlow { cur ->
                    cur.copy(history = cur.history.copy(isDeleting = false))
                }
                onSoundEvent(SessionSoundEvent.HardwareError)
            }
        }
    }

    fun clearAndGoHome() {
        lookupJob?.cancel()
        lookupJob = null
        idleJob?.cancel()
        idleJob = null
        updateFlow {
            it.copy(
                standbyRoute = StandbyRoute.HOME,
                history = HistoryFlowState(),
            )
        }
    }

    fun dispose() {
        lookupJob?.cancel()
        deleteJob?.cancel()
        idleJob?.cancel()
    }

    private fun armIdleTimer() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(idleTimeoutMs)
            if (isStandbyStage() && currentFlow().standbyRoute != StandbyRoute.HOME) {
                clearAndGoHome()
            }
        }
    }
}
