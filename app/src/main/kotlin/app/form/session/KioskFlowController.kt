package app.form.session

import androidx.compose.runtime.Stable
import app.form.admin.AppSettings
import app.form.admin.PortOwnerApp
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.KioskErrorCode
import app.form.model.PhoneNormalizer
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    val isCommittingScan: Boolean = false,
    val isLookingUpGuestPhone: Boolean = false,
    val printStatusLabel: String = "",
    val printSummaryText: String? = null,
    val printErrorCode: KioskErrorCode? = null,
    val history: HistoryFlowState = HistoryFlowState(),
)

/**
 * Single atomic snapshot of a kiosk visit combining [ScanSessionState] and [KioskFlowState]
 * with single-source-of-truth derived helpers so callers never duplicate guest/save checks.
 */
data class KioskUiState(
    val session: ScanSessionState = ScanSessionState(),
    val flow: KioskFlowState = KioskFlowState(),
) {
    val isStandbyHome: Boolean
        get() = session.stage == SessionStage.STANDBY && flow.standbyRoute == StandbyRoute.HOME

    val isEffectiveGuest: Boolean
        get() = session.isGuest && flow.guestUpgradePhone == null

    val effectivePhone: String?
        get() = flow.guestUpgradePhone ?: session.activeProfile?.phoneNormalized?.takeUnless { session.isGuest }

    val isSaved: Boolean
        get() = session.savedCommitCompleted
}

/**
 * Deep Kiosk workflow coordinator owning the full end-to-end user journey:
 * standby auto-start, history lookup & PDPA self-delete, post-scan save/PDPA/print flow,
 * and unified [uiState] projection over [ScanSessionController].
 */
@Stable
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

    private val _uiState = MutableStateFlow(KioskUiState(session = sessionState.value, flow = _flowState.value))
    val uiState: StateFlow<KioskUiState> = _uiState.asStateFlow()

    private val historyCoordinator = KioskHistoryCoordinator(
        repository = repository,
        scope = scope,
        ioDispatcher = ioDispatcher,
        clockMs = clockMs,
        idleTimeoutMs = historyIdleTimeoutMs,
        currentFlow = { _flowState.value },
        updateFlow = ::updateFlowState,
        isStandbyStage = { sessionState.value.stage == SessionStage.STANDBY },
        onActivity = ::recordActivity,
        onSoundEvent = onSoundEvent,
        onMeasureFinishedSound = onMeasureFinishedSound,
        onDeleteUserReports = onDeleteUserReports,
    )

    private var sessionObserverJob: Job? = null
    private var commitJob: Job? = null
    private var guestLookupJob: Job? = null
    private var printJob: Job? = null

    init {
        startObservingSession()
    }

    private fun updateFlowState(transform: (KioskFlowState) -> KioskFlowState) {
        val nextFlow = _flowState.updateAndGetCompat(transform)
        _uiState.value = KioskUiState(session = sessionState.value, flow = nextFlow)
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
                _uiState.value = KioskUiState(session = st, flow = _flowState.value)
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
                updateFlowState {
                    it.copy(
                        showCancelDialog = false,
                        printErrorCode = null,
                        isCommittingScan = false,
                        isLookingUpGuestPhone = false,
                    )
                }
            }
            SessionStage.IDENTIFY -> historyCoordinator.clearAndGoHome()
            SessionStage.RESULT -> {
                updateFlowState {
                    it.copy(
                        resultRoute = ResultSubRoute.SUMMARY,
                        pendingOverwriteRecent = false,
                        guestUpgradePhone = null,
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
            historyCoordinator.clearAndGoHome()
        } else {
            updateFlowState { it.copy(showCancelDialog = true) }
        }
    }

    fun dismissCancelDialog() {
        recordActivity("Keep measuring")
        updateFlowState { it.copy(showCancelDialog = false) }
    }

    fun confirmCancelToStandby() {
        recordActivity("Confirm cancel")
        updateFlowState { it.copy(showCancelDialog = false) }
        sessionController.resetToStandby()
    }

    fun startScan(mode: ScanMode) {
        recordActivity("Start $mode")
        historyCoordinator.clearAndGoHome()
        sessionController.beginScan(mode)
    }

    // --- Standby History & PDPA Self-Delete (delegated to KioskHistoryCoordinator) ---

    fun openHistoryLookup() = historyCoordinator.openLookup()
    fun submitHistoryPhone(rawPhone: String) = historyCoordinator.submitPhone(rawPhone)
    fun selectHistoryScan(indexDesc: Int) = historyCoordinator.selectScan(indexDesc)
    fun openHistoryDetail(indexDesc: Int) = historyCoordinator.openDetail(indexDesc)
    fun navigateHistoryOlder() = historyCoordinator.navigateOlder()
    fun navigateHistoryNewer() = historyCoordinator.navigateNewer()
    fun backFromHistoryDetail() = historyCoordinator.backFromDetail()
    fun deleteHistoryUserData() = historyCoordinator.deleteUserData()
    fun clearHistoryAndGoHome() = historyCoordinator.clearAndGoHome()

    // --- Identify, Profile, Weighing & BIA Error Delegates ---

    fun submitPhone(rawPhone: String) = runWithActivity("Submit phone") { sessionController.submitPhone(rawPhone) }
    fun confirmExistingUser() = runWithActivity("Confirm member") { sessionController.confirmExistingUser() }
    fun editExistingUserProfile() = runWithActivity("Edit member profile") { sessionController.editExistingUserProfile() }
    fun selectGuestMode() = runWithActivity("Guest selected") { sessionController.selectGuestMode() }
    fun submitProfile(gender: Gender, age: Int, heightCm: Int) =
        runWithActivity("Submit profile") { sessionController.submitProfile(gender, age, heightCm) }
    fun acceptPlausibleOverride() = runWithActivity("Plausibility override") { sessionController.acceptPlausibleOverride() }
    fun rebindPhoneAndRecalculate(newPhone: String) =
        runWithActivity("Plausibility rebind phone") { sessionController.rebindPhoneAndRecalculate(newPhone) }
    fun extendIdleTimeout(extraSec: Int = 60) =
        runWithActivity("Extend idle timeout") { sessionController.extendTimeout(extraSec) }
    fun resetToStandby() = runWithActivity("Reset to standby") { sessionController.resetToStandby() }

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

    // --- Post-Scan Result, PDPA, Save & Print Flow ---

    fun openResultDetail() = navigateResult("Open detail", ResultSubRoute.DETAIL)
    fun backToResultSummary() = navigateResult("Detail back", ResultSubRoute.SUMMARY)
    fun openSaveChoice() = navigateResult("Continue to save choice", ResultSubRoute.SAVE_CHOICE)
    fun choosePrintWithoutSave() = navigateResult("Print without save", routeAfterSave())
    fun chooseDoneWithoutSave() = navigateResult("Done without save", ResultSubRoute.DONE)
    fun openA4Preview() = navigateResult("Open A4 preview", ResultSubRoute.A4_PREVIEW)
    fun backFromA4Preview() = navigateResult("A4 preview back", routeAfterSave())
    fun cancelGuestSavePhone() {
        updateFlowState { it.copy(resultRoute = ResultSubRoute.SAVE_CHOICE) }
    }

    fun chooseLocalSave(overwrite: Boolean) {
        val cur = _flowState.value
        val st = sessionState.value
        if (cur.isCommittingScan) return
        recordActivity("Choose local save")
        updateFlowState { it.copy(pendingOverwriteRecent = overwrite) }

        when {
            st.savedCommitCompleted -> updateFlowState { it.copy(resultRoute = routeAfterSave()) }
            st.isGuest && cur.guestUpgradePhone == null ->
                updateFlowState { it.copy(resultRoute = ResultSubRoute.GUEST_SAVE_PHONE) }
            !st.isGuest && st.activeProfile?.pdpaAcceptedAtEpochMs != null ->
                commitCurrentScan(overwrite = overwrite, guestPhone = null, recordPdpaConsent = false)
            else -> updateFlowState { it.copy(resultRoute = ResultSubRoute.PDPA_CONSENT) }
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
        updateFlowState { it.copy(guestUpgradePhone = norm, isLookingUpGuestPhone = true) }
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
                    updateFlowState { it.copy(resultRoute = ResultSubRoute.PDPA_CONSENT) }
                }
            } finally {
                updateFlowState { it.copy(isLookingUpGuestPhone = false) }
            }
        }
    }

    fun declinePdpaConsent() {
        if (_flowState.value.isCommittingScan) return
        recordActivity("PDPA decline")
        updateFlowState {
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

    fun pickPrint58mm() {
        val scan = sessionState.value.pendingScan ?: return
        recordActivity("Print 58mm")
        dispatchPrint(PrintTarget.THERMAL_58MM, scan)
    }

    fun confirmPrintA4() {
        val scan = sessionState.value.pendingScan ?: return
        recordActivity("Confirm A4 print")
        dispatchPrint(PrintTarget.A4, scan)
    }

    fun skipPrint() {
        recordActivity("Skip print")
        updateFlowState {
            it.copy(
                printSummaryText = null,
                resultRoute = ResultSubRoute.DONE,
            )
        }
    }

    fun dismissPrintError() {
        updateFlowState {
            it.copy(
                printErrorCode = null,
                resultRoute = ResultSubRoute.DONE,
            )
        }
    }

    suspend fun renderA4PreviewPage(scan: CanonicalScan, pageIndex: Int, isEn: Boolean): Result<PreviewPageResult> {
        val pipeline = reportPipeline
            ?: return Result.failure(IllegalStateException("ReportPipeline is not configured"))
        val ui = uiState.value
        return pipeline.renderPreviewPage(
            scan = scan,
            phoneNormalized = ui.effectivePhone,
            historyDesc = ui.session.recentScans,
            guidance = ui.session.guidance ?: GuidanceEngine.evaluate(scan, ui.session.previousDayScan),
            viewMode = ui.session.reportViewMode,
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
        historyCoordinator.dispose()
        commitJob?.cancel()
        guestLookupJob?.cancel()
        printJob?.cancel()
    }

    private fun routeAfterSave(): ResultSubRoute =
        if (isBothPrintersOff()) ResultSubRoute.DONE else ResultSubRoute.PRINT_PICK

    private fun navigateResult(reason: String, route: ResultSubRoute) {
        recordActivity(reason)
        updateFlowState { it.copy(resultRoute = route) }
    }

    private inline fun runWithActivity(reason: String, block: () -> Unit) {
        recordActivity(reason)
        block()
    }

    private fun commitCurrentScan(
        overwrite: Boolean,
        guestPhone: String?,
        recordPdpaConsent: Boolean,
    ) {
        if (_flowState.value.isCommittingScan) return
        updateFlowState { it.copy(isCommittingScan = true) }
        commitJob?.cancel()
        commitJob = scope.launch {
            try {
                val st = sessionState.value
                val committed = if (st.isGuest && guestPhone != null) {
                    sessionController.commitGuestUpgradeScan(
                        normalizedPhone = guestPhone,
                        overwriteRecent = overwrite,
                        recordPdpaConsent = recordPdpaConsent,
                    )
                } else {
                    sessionController.commitPendingScanAndAwait(
                        overwriteRecent = overwrite,
                        recordPdpaConsent = recordPdpaConsent,
                    )
                }
                if (committed) {
                    onMeasureFinishedSound()
                    updateFlowState { it.copy(resultRoute = routeAfterSave()) }
                } else {
                    onSoundEvent(SessionSoundEvent.HardwareError)
                }
            } finally {
                updateFlowState { it.copy(isCommittingScan = false) }
            }
        }
    }

    private fun dispatchPrint(target: PrintTarget, scan: CanonicalScan) {
        val ui = uiState.value
        val st = ui.session
        val isEn = settingsProvider().isEnglish
        val guidance = st.guidance ?: GuidanceEngine.evaluate(scan, st.previousDayScan)
        val statusLabel = when (target) {
            PrintTarget.THERMAL_58MM -> if (isEn) "58mm Thermal Slip" else "ใบเสร็จความร้อน 58 มม."
            else -> if (isEn) "Full A4 Report" else "รายงานขนาด A4"
        }
        updateFlowState {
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
                    phoneNormalized = ui.effectivePhone,
                    historyDesc = st.recentScans,
                    guidance = guidance,
                    viewMode = st.reportViewMode,
                    isGuest = ui.isEffectiveGuest,
                    target = target,
                ),
            )
            if (sessionState.value.stage != SessionStage.RESULT) return@launch
            when (outcome) {
                is PrintOutcome.Printed -> {
                    updateFlowState {
                        it.copy(
                            printSummaryText = if (isEn) "Printed via ${outcome.channel}" else "พิมพ์เรียบร้อย (${outcome.channel})",
                            resultRoute = ResultSubRoute.DONE,
                        )
                    }
                }
                is PrintOutcome.Disabled -> {
                    updateFlowState {
                        it.copy(
                            printSummaryText = outcome.reasonTh,
                            resultRoute = ResultSubRoute.DONE,
                        )
                    }
                }
                is PrintOutcome.Failed -> {
                    onSoundEvent(SessionSoundEvent.HardwareError)
                    updateFlowState {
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

    private inline fun MutableStateFlow<KioskFlowState>.updateAndGetCompat(
        transform: (KioskFlowState) -> KioskFlowState,
    ): KioskFlowState {
        update(transform)
        return value
    }

    companion object {
        const val MAX_HISTORY_RECORDS = 365
    }
}
