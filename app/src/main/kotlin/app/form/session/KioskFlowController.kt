package app.form.session

import app.form.admin.AppSettings
import app.form.admin.PortOwnerApp
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.KioskErrorCode
import app.form.model.PhoneNormalizer
import app.form.model.ScanHistoryRules
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.report.PreviewPageResult
import app.form.report.PrintOutcome
import app.form.report.PrintRequest
import app.form.report.PrintTarget
import app.form.report.ReportPipeline
import app.form.report.ReportPrintCoordinator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

enum class StandbyRoute {
    HOME,
    HISTORY_PHONE,
    HISTORY_VIEW,
    HISTORY_DETAIL,
}

enum class ResultSubRoute {
    SUMMARY,
    DETAIL,
    SAVE_CHOICE,
    GUEST_SAVE_PHONE,
    PDPA_CONSENT,
    PRINT_PICK,
    A4_PREVIEW,
    PRINTING,
    DONE,
}

data class HistoryFlowState(
    val phoneMasked: String = "",
    val userUuid: String? = null,
    val scansDesc: List<CanonicalScan> = emptyList(),
    val selectedIndex: Int = 0,
    val isLoading: Boolean = false,
    val isDeleting: Boolean = false,
    val deletedBanner: Boolean = false,
    val errorMessageTh: String? = null,
)

data class KioskFlowState(
    val standbyRoute: StandbyRoute = StandbyRoute.HOME,
    val resultRoute: ResultSubRoute = ResultSubRoute.SUMMARY,
    val showCancelDialog: Boolean = false,
    val pendingOverwriteRecent: Boolean = false,
    val guestUpgradePhone: String? = null,
    val guestSavedConfirmed: Boolean = false,
    val isCommittingScan: Boolean = false,
    val isLookingUpGuestPhone: Boolean = false,
    val printStatusLabel: String = "",
    val printSummaryText: String? = null,
    val printErrorCode: KioskErrorCode? = null,
    val history: HistoryFlowState = HistoryFlowState(),
)

/**
 * Unified deep kiosk workflow module owning the full user journey from standby & history
 * lookup/PDPA deletion through scan capture, PDPA gating, guest phone upgrade, print dispatch,
 * and completion reset.
 *
 * Keeps [KioskRootScreen] as a pure declarative renderer and exposes one testable interface
 * for both UI and unit tests (local-substitutable seam).
 */
class KioskFlowController(
    private val sessionController: ScanSessionController,
    private val repository: ScanRepository,
    private val printCoordinator: ReportPrintCoordinator,
    private val settingsProvider: () -> AppSettings,
    private val scope: CoroutineScope,
    private val reportPipeline: ReportPipeline? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val historyIdleTimeoutMs: Long = 60_000L,
    private val onUserActivity: (String) -> Unit = {},
    private val onSoundEvent: (SessionSoundEvent) -> Unit = {},
    private val onMeasureFinishedSound: () -> Unit = {},
    private val onDeleteUserReports: (List<String>) -> Unit = {},
) {
    val sessionState: StateFlow<ScanSessionState> = sessionController.state
    val liveWeightKg: StateFlow<Double> = sessionController.liveWeightKg
    val inactivityRemainingSec: StateFlow<Int> = sessionController.inactivityRemainingSec

    private val _flowState = MutableStateFlow(KioskFlowState())
    val flowState: StateFlow<KioskFlowState> = _flowState.asStateFlow()

    private var sessionObserverJob: Job? = null
    private var historyLookupJob: Job? = null
    private var historyDeleteJob: Job? = null
    private var historyIdleJob: Job? = null
    private var commitJob: Job? = null
    private var guestLookupJob: Job? = null
    private var printJob: Job? = null

    init {
        startObservingSession()
    }

    private fun startObservingSession() {
        var wasStandingOnScale = sessionController.state.value.standingOnScale
        var lastStage = sessionController.state.value.stage
        var lastResultToken = sessionController.state.value.resultSessionToken

        sessionObserverJob = scope.launch {
            sessionController.state.collect { st ->
                val steppedOnNow = !wasStandingOnScale && st.standingOnScale
                wasStandingOnScale = st.standingOnScale
                if (st.standingOnScale) {
                    onUserActivity("Standby Scale 0063")
                }
                if (steppedOnNow && st.stage == SessionStage.STANDBY && _flowState.value.standbyRoute == StandbyRoute.HOME) {
                    sessionController.beginScan(ScanMode.FULL_BIA)
                }

                if (st.stage != lastStage || st.resultSessionToken != lastResultToken) {
                    lastStage = st.stage
                    lastResultToken = st.resultSessionToken
                    onSessionStageChanged(st.stage)
                }
            }
        }
    }

    private fun onSessionStageChanged(stage: SessionStage) {
        when (stage) {
            SessionStage.STANDBY -> {
                printJob?.cancel()
                printJob = null
                guestLookupJob?.cancel()
                guestLookupJob = null
                _flowState.update {
                    it.copy(
                        showCancelDialog = false,
                        printErrorCode = null,
                        isCommittingScan = false,
                        isLookingUpGuestPhone = false,
                    )
                }
            }
            SessionStage.IDENTIFY -> {
                clearHistoryAndGoHome()
            }
            SessionStage.RESULT -> {
                _flowState.update {
                    it.copy(
                        resultRoute = ResultSubRoute.SUMMARY,
                        pendingOverwriteRecent = false,
                        guestUpgradePhone = null,
                        guestSavedConfirmed = false,
                        isLookingUpGuestPhone = false,
                        printErrorCode = null,
                        printSummaryText = null,
                    )
                }
            }
            else -> Unit
        }
    }

    fun onPreferredOwnerChanged(owner: PortOwnerApp) {
        if (owner == PortOwnerApp.FORM) {
            sessionController.startStandbyListening()
        }
    }

    fun onTopLogoTap() {
        recordActivity("Top logo tap")
        if (sessionState.value.stage == SessionStage.STANDBY) {
            clearHistoryAndGoHome()
        } else {
            _flowState.update { it.copy(showCancelDialog = true) }
        }
    }

    fun dismissCancelDialog() {
        recordActivity("Keep measuring")
        _flowState.update { it.copy(showCancelDialog = false) }
    }

    fun confirmCancelToStandby() {
        recordActivity("Confirm cancel")
        _flowState.update { it.copy(showCancelDialog = false) }
        sessionController.resetToStandby()
    }

    fun startScan(mode: ScanMode) {
        recordActivity("Start $mode")
        clearHistoryAndGoHome()
        sessionController.beginScan(mode)
    }

    // --- Standby History & PDPA Self-Delete ---

    fun openHistoryLookup() {
        recordActivity("Open history lookup")
        _flowState.update {
            it.copy(
                standbyRoute = StandbyRoute.HISTORY_PHONE,
                history = HistoryFlowState(),
            )
        }
        armHistoryIdleTimer()
    }

    fun submitHistoryPhone(rawPhone: String) {
        recordActivity("History phone lookup")
        val normalized = PhoneNormalizer.normalize(rawPhone)
        if (normalized == null) {
            onSoundEvent(SessionSoundEvent.UserError)
            _flowState.update {
                it.copy(history = it.history.copy(errorMessageTh = "กรุณากรอกเบอร์มือถือให้ครบ 10 หลัก"))
            }
            armHistoryIdleTimer()
            return
        }
        historyLookupJob?.cancel()
        _flowState.update {
            it.copy(
                standbyRoute = StandbyRoute.HISTORY_VIEW,
                history = HistoryFlowState(
                    phoneMasked = PhoneNormalizer.mask(normalized),
                    isLoading = true,
                ),
            )
        }
        armHistoryIdleTimer()
        historyLookupJob = scope.launch {
            val found = repository.findUserByPhone(normalized)
            val scans = if (found != null) {
                repository.getScansForUser(found.profile.userUuid, MAX_HISTORY_RECORDS)
            } else {
                emptyList()
            }
            _flowState.update { cur ->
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

    fun selectHistoryScan(indexDesc: Int) {
        recordActivity("Select history scan #$indexDesc")
        _flowState.update { cur ->
            val maxIdx = (cur.history.scansDesc.size - 1).coerceAtLeast(0)
            cur.copy(history = cur.history.copy(selectedIndex = indexDesc.coerceIn(0, maxIdx)))
        }
        armHistoryIdleTimer()
    }

    fun openHistoryDetail(indexDesc: Int) {
        recordActivity("Open history detail #$indexDesc")
        _flowState.update { cur ->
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
        armHistoryIdleTimer()
    }

    fun navigateHistoryOlder() {
        recordActivity("History detail older")
        _flowState.update { cur ->
            val next = (cur.history.selectedIndex + 1).coerceAtMost((cur.history.scansDesc.size - 1).coerceAtLeast(0))
            cur.copy(history = cur.history.copy(selectedIndex = next))
        }
        armHistoryIdleTimer()
    }

    fun navigateHistoryNewer() {
        recordActivity("History detail newer")
        _flowState.update { cur ->
            val next = (cur.history.selectedIndex - 1).coerceAtLeast(0)
            cur.copy(history = cur.history.copy(selectedIndex = next))
        }
        armHistoryIdleTimer()
    }

    fun backFromHistoryDetail() {
        recordActivity("History detail back")
        _flowState.update { it.copy(standbyRoute = StandbyRoute.HISTORY_VIEW) }
        armHistoryIdleTimer()
    }

    fun deleteHistoryUserData() {
        val currentHistory = _flowState.value.history
        val targetUuid = currentHistory.userUuid ?: return
        if (currentHistory.isDeleting) return
        recordActivity("Delete all user data")
        armHistoryIdleTimer()
        _flowState.update { it.copy(history = it.history.copy(isDeleting = true)) }
        historyDeleteJob?.cancel()
        historyDeleteJob = scope.launch {
            try {
                val deletedScanUuids = repository.deleteUserAndScans(
                    userUuid = targetUuid,
                    nowEpochMs = clockMs(),
                )
                withContext(ioDispatcher) {
                    onDeleteUserReports(deletedScanUuids)
                }
                _flowState.update { cur ->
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
                _flowState.update { cur ->
                    cur.copy(history = cur.history.copy(isDeleting = false))
                }
                onSoundEvent(SessionSoundEvent.HardwareError)
            }
        }
    }

    fun clearHistoryAndGoHome() {
        historyLookupJob?.cancel()
        historyLookupJob = null
        historyIdleJob?.cancel()
        historyIdleJob = null
        _flowState.update {
            it.copy(
                standbyRoute = StandbyRoute.HOME,
                history = HistoryFlowState(),
            )
        }
    }

    private fun armHistoryIdleTimer() {
        historyIdleJob?.cancel()
        historyIdleJob = scope.launch {
            delay(historyIdleTimeoutMs)
            if (sessionState.value.stage == SessionStage.STANDBY && _flowState.value.standbyRoute != StandbyRoute.HOME) {
                clearHistoryAndGoHome()
            }
        }
    }

    // --- Identify, Profile, Weighing & BIA Error Delegates ---

    fun submitPhone(rawPhone: String) {
        recordActivity("Submit phone")
        sessionController.submitPhone(rawPhone)
    }

    fun confirmExistingUser() {
        recordActivity("Confirm member")
        sessionController.confirmExistingUser()
    }

    fun editExistingUserProfile() {
        recordActivity("Edit member profile")
        sessionController.editExistingUserProfile()
    }

    fun selectGuestMode() {
        recordActivity("Guest selected")
        sessionController.selectGuestMode()
    }

    fun submitProfile(gender: Gender, age: Int, heightCm: Int) {
        recordActivity("Submit profile")
        sessionController.submitProfile(gender, age, heightCm)
    }

    fun handleBiaErrorPrimary() {
        val code = sessionState.value.resolveBiaErrorCode()
        recordActivity("BIA retry primary (${code.code})")
        when (code) {
            KioskErrorCode.BIA_FAILED_3X -> sessionController.fallbackToWeightOnlyResult()
            KioskErrorCode.PROFILE_OUT_OF_RANGE -> sessionController.editProfileFromError()
            else -> sessionController.retryBiaOnly()
        }
    }

    fun handleBiaErrorSecondary() {
        val code = sessionState.value.resolveBiaErrorCode()
        recordActivity("BIA retry secondary (${code.code})")
        when (code) {
            KioskErrorCode.BIA_CONTACT_INCOMPLETE,
            KioskErrorCode.BIA_DRY_SKIN,
            KioskErrorCode.LIMB_INCOMPLETE,
            KioskErrorCode.SENSOR_BUSY -> sessionController.fallbackToWeightOnlyResult()
            else -> sessionController.resetToStandby()
        }
    }

    fun handleWeighErrorPrimary() {
        val code = sessionState.value.weighingErrorCode ?: return
        recordActivity("Weigh error primary (${code.code})")
        if (code == KioskErrorCode.WEIGHING_OVER_LIMIT) {
            sessionController.fallbackToWeightOnlyFromOverweight()
        } else {
            sessionController.retryWeighingMonitor()
        }
    }

    fun handleWeighErrorSecondary() {
        val code = sessionState.value.weighingErrorCode
        recordActivity("Weigh error secondary (${code?.code})")
        sessionController.resetToStandby()
    }

    fun acceptPlausibleOverride() {
        recordActivity("Plausibility override")
        sessionController.acceptPlausibleOverride()
    }

    fun rebindPhoneAndRecalculate(newPhone: String) {
        recordActivity("Plausibility rebind phone")
        sessionController.rebindPhoneAndRecalculate(newPhone)
    }

    fun extendIdleTimeout(extraSec: Int = 60) {
        recordActivity("Extend idle timeout")
        sessionController.extendTimeout(extraSec)
    }

    fun resetToStandby() {
        recordActivity("Reset to standby")
        sessionController.resetToStandby()
    }

    // --- Post-Scan Result, PDPA, Save & Print Flow ---

    fun openResultDetail() {
        recordActivity("Open detail")
        _flowState.update { it.copy(resultRoute = ResultSubRoute.DETAIL) }
    }

    fun backToResultSummary() {
        recordActivity("Detail back")
        _flowState.update { it.copy(resultRoute = ResultSubRoute.SUMMARY) }
    }

    fun openSaveChoice() {
        recordActivity("Continue to save choice")
        _flowState.update { it.copy(resultRoute = ResultSubRoute.SAVE_CHOICE) }
    }

    fun chooseLocalSave(overwrite: Boolean) {
        val cur = _flowState.value
        val st = sessionState.value
        if (cur.isCommittingScan) return
        recordActivity("Choose local save")
        _flowState.update { it.copy(pendingOverwriteRecent = overwrite) }

        when {
            st.savedCommitCompleted || cur.guestSavedConfirmed -> {
                _flowState.update { it.copy(resultRoute = routeAfterSave()) }
            }
            st.isGuest && cur.guestUpgradePhone == null -> {
                _flowState.update { it.copy(resultRoute = ResultSubRoute.GUEST_SAVE_PHONE) }
            }
            !st.isGuest && st.activeProfile?.pdpaAcceptedAtEpochMs != null -> {
                commitCurrentScan(overwrite = overwrite, guestPhone = null, recordPdpaConsent = false)
            }
            else -> {
                _flowState.update { it.copy(resultRoute = ResultSubRoute.PDPA_CONSENT) }
            }
        }
    }

    fun submitGuestSavePhone(rawPhone: String) {
        val cur = _flowState.value
        if (cur.isCommittingScan || cur.isLookingUpGuestPhone) return
        recordActivity("Guest save phone entered")
        val norm = PhoneNormalizer.normalize(rawPhone)
        if (norm == null) {
            onSoundEvent(SessionSoundEvent.UserError)
            return
        }
        _flowState.update { it.copy(guestUpgradePhone = norm, isLookingUpGuestPhone = true) }
        guestLookupJob?.cancel()
        guestLookupJob = scope.launch {
            try {
                val existing = repository.findUserByPhone(norm)
                if (existing?.profile?.pdpaAcceptedAtEpochMs != null) {
                    commitCurrentScan(
                        overwrite = _flowState.value.pendingOverwriteRecent,
                        guestPhone = norm,
                        recordPdpaConsent = false,
                    )
                } else {
                    _flowState.update { it.copy(resultRoute = ResultSubRoute.PDPA_CONSENT) }
                }
            } finally {
                _flowState.update { it.copy(isLookingUpGuestPhone = false) }
            }
        }
    }

    fun cancelGuestSavePhone() {
        _flowState.update { it.copy(resultRoute = ResultSubRoute.SAVE_CHOICE) }
    }

    fun declinePdpaConsent() {
        if (_flowState.value.isCommittingScan) return
        recordActivity("PDPA decline")
        _flowState.update {
            it.copy(
                guestUpgradePhone = null,
                resultRoute = ResultSubRoute.SAVE_CHOICE,
            )
        }
    }

    fun acceptPdpaConsent() {
        val cur = _flowState.value
        if (cur.isCommittingScan) return
        recordActivity("PDPA accept")
        commitCurrentScan(
            overwrite = cur.pendingOverwriteRecent,
            guestPhone = cur.guestUpgradePhone,
            recordPdpaConsent = true,
        )
    }

    fun choosePrintWithoutSave() {
        recordActivity("Print without save")
        _flowState.update { it.copy(resultRoute = routeAfterSave()) }
    }

    fun chooseDoneWithoutSave() {
        recordActivity("Done without save")
        _flowState.update { it.copy(resultRoute = ResultSubRoute.DONE) }
    }

    fun pickPrint58mm() {
        val scan = sessionState.value.pendingScan ?: return
        recordActivity("Print 58mm")
        dispatchPrint(PrintTarget.THERMAL_58MM, scan)
    }

    fun openA4Preview() {
        recordActivity("Open A4 preview")
        _flowState.update { it.copy(resultRoute = ResultSubRoute.A4_PREVIEW) }
    }

    fun backFromA4Preview() {
        recordActivity("A4 preview back")
        _flowState.update { it.copy(resultRoute = routeAfterSave()) }
    }

    fun confirmPrintA4() {
        val scan = sessionState.value.pendingScan ?: return
        recordActivity("Confirm A4 print")
        dispatchPrint(PrintTarget.A4, scan)
    }

    fun skipPrint() {
        recordActivity("Skip print")
        _flowState.update {
            it.copy(
                printSummaryText = null,
                resultRoute = ResultSubRoute.DONE,
            )
        }
    }

    fun dismissPrintError() {
        _flowState.update {
            it.copy(
                printErrorCode = null,
                resultRoute = ResultSubRoute.DONE,
            )
        }
    }

    suspend fun renderA4PreviewPage(scan: CanonicalScan, pageIndex: Int, isEn: Boolean): Result<PreviewPageResult> {
        val pipeline = reportPipeline
            ?: return Result.failure(IllegalStateException("ReportPipeline is not configured"))
        val st = sessionState.value
        val cur = _flowState.value
        val effectivePhone = cur.guestUpgradePhone
            ?: st.activeProfile?.phoneNormalized?.takeUnless { st.isGuest }
        return pipeline.renderPreviewPage(
            scan = scan,
            phoneNormalized = effectivePhone,
            historyDesc = st.recentScans,
            guidance = st.guidance ?: GuidanceEngine.evaluate(scan, st.previousDayScan),
            viewMode = st.reportViewMode,
            pageIndex = pageIndex,
            preferSavedFile = false,
            isEn = isEn,
        )
    }

    fun clearPreviewCacheAsync() {
        val pipeline = reportPipeline ?: return
        scope.launch(ioDispatcher) { pipeline.clearPreviewCache() }
    }

    fun isBothPrintersOff(): Boolean {
        val s = settingsProvider()
        return !s.enable58mmPrinter && !s.enableA4Printer
    }

    fun dispose() {
        sessionObserverJob?.cancel()
        historyLookupJob?.cancel()
        historyDeleteJob?.cancel()
        historyIdleJob?.cancel()
        commitJob?.cancel()
        guestLookupJob?.cancel()
        printJob?.cancel()
    }

    private fun routeAfterSave(): ResultSubRoute =
        if (isBothPrintersOff()) ResultSubRoute.DONE else ResultSubRoute.PRINT_PICK

    private fun commitCurrentScan(
        overwrite: Boolean,
        guestPhone: String?,
        recordPdpaConsent: Boolean,
    ) {
        if (_flowState.value.isCommittingScan) return
        _flowState.update { it.copy(isCommittingScan = true) }
        commitJob?.cancel()
        commitJob = scope.launch {
            try {
                val st = sessionState.value
                val committed = if (st.isGuest && guestPhone != null) {
                    sessionController.commitGuestUpgradeScan(
                        normalizedPhone = guestPhone,
                        overwriteRecent = overwrite,
                        recordPdpaConsent = recordPdpaConsent,
                    ).also { ok ->
                        if (ok) _flowState.update { it.copy(guestSavedConfirmed = true) }
                    }
                } else {
                    sessionController.commitPendingScanAndAwait(
                        overwriteRecent = overwrite,
                        recordPdpaConsent = recordPdpaConsent,
                    )
                }
                if (committed) {
                    onMeasureFinishedSound()
                    _flowState.update { it.copy(resultRoute = routeAfterSave()) }
                } else {
                    onSoundEvent(SessionSoundEvent.HardwareError)
                }
            } finally {
                _flowState.update { it.copy(isCommittingScan = false) }
            }
        }
    }

    private fun dispatchPrint(target: PrintTarget, scan: CanonicalScan) {
        val st = sessionState.value
        val cur = _flowState.value
        val isEn = settingsProvider().isEnglish
        val effectivePhone = cur.guestUpgradePhone
            ?: st.activeProfile?.phoneNormalized?.takeUnless { st.isGuest }
        val guidance = st.guidance ?: GuidanceEngine.evaluate(scan, st.previousDayScan)
        val statusLabel = when (target) {
            PrintTarget.THERMAL_58MM -> if (isEn) "58mm Thermal Slip" else "ใบเสร็จความร้อน 58 มม."
            else -> if (isEn) "Full A4 Report" else "รายงานขนาด A4"
        }
        _flowState.update {
            it.copy(
                printErrorCode = null,
                printStatusLabel = statusLabel,
                resultRoute = ResultSubRoute.PRINTING,
            )
        }
        printJob?.cancel()
        printJob = scope.launch {
            val outcome = printCoordinator.print(
                PrintRequest(
                    scan = scan,
                    phoneNormalized = effectivePhone,
                    historyDesc = st.recentScans,
                    guidance = guidance,
                    viewMode = st.reportViewMode,
                    isGuest = st.isGuest && cur.guestUpgradePhone == null,
                    target = target,
                ),
            )
            if (sessionState.value.stage != SessionStage.RESULT) return@launch
            when (outcome) {
                is PrintOutcome.Printed -> {
                    _flowState.update {
                        it.copy(
                            printSummaryText = if (isEn) "Printed via ${outcome.channel}" else "พิมพ์เรียบร้อย (${outcome.channel})",
                            resultRoute = ResultSubRoute.DONE,
                        )
                    }
                }
                is PrintOutcome.Disabled -> {
                    _flowState.update {
                        it.copy(
                            printSummaryText = outcome.reasonTh,
                            resultRoute = ResultSubRoute.DONE,
                        )
                    }
                }
                is PrintOutcome.Failed -> {
                    onSoundEvent(SessionSoundEvent.HardwareError)
                    _flowState.update {
                        it.copy(
                            printSummaryText = outcome.reasonTh,
                            printErrorCode = KioskErrorCode.PRINTER_UNAVAILABLE,
                        )
                    }
                }
            }
        }
    }

    private fun recordActivity(reason: String) {
        onUserActivity(reason)
        sessionController.touchActivity()
    }

    companion object {
        const val MAX_HISTORY_RECORDS = 365
    }
}
