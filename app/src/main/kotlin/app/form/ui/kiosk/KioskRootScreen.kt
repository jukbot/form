package app.form.ui.kiosk

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import app.form.admin.AppSettings
import app.form.audio.LocalFormSound
import app.form.audio.VoiceCue
import app.form.model.Gender
import app.form.model.KioskErrorCode
import app.form.model.ScanHistoryRules
import app.form.session.KioskFlowController
import app.form.session.KioskFlowState
import app.form.session.ResultSubRoute
import app.form.session.ScanSessionState
import app.form.session.SessionStage
import app.form.session.StandbyRoute
import app.form.theme.FormColors
import app.form.ui.kit.FormMotion
import app.form.ui.kit.rememberReducedMotion
import kotlinx.coroutines.delay
import java.util.TimeZone

private const val VOICE_START_DELAY_MS = 150L
private const val WELCOME_REPLAY_INTERVAL_MS = 15_000L

private data class KioskRouteKey(
    val stage: SessionStage,
    val standbyRoute: StandbyRoute,
    val resultRoute: ResultSubRoute,
    val memberConfirmVisible: Boolean,
)

private fun routeRank(key: KioskRouteKey): Int = when (key.stage) {
    SessionStage.STANDBY -> when (key.standbyRoute) {
        StandbyRoute.HOME -> 0
        StandbyRoute.HISTORY_PHONE -> 1
        StandbyRoute.HISTORY_VIEW -> 2
        StandbyRoute.HISTORY_DETAIL -> 3
    }
    SessionStage.IDENTIFY -> if (key.memberConfirmVisible) 4 else 3
    SessionStage.PROFILE_INPUT -> 5
    SessionStage.WEIGHING -> 6
    SessionStage.BIA_SCANNING -> 7
    SessionStage.BIA_RETRY -> 8
    SessionStage.PLAUSIBILITY_CONFIRM -> 9
    SessionStage.RESULT -> 10 + when (key.resultRoute) {
        ResultSubRoute.SUMMARY -> 0
        ResultSubRoute.DETAIL -> 1
        ResultSubRoute.SAVE_CHOICE -> 2
        ResultSubRoute.GUEST_SAVE_PHONE -> 3
        ResultSubRoute.PDPA_CONSENT -> 4
        ResultSubRoute.PRINT_PICK -> 5
        ResultSubRoute.A4_PREVIEW -> 6
        ResultSubRoute.PRINTING -> 7
        ResultSubRoute.DONE -> 8
    }
}

/**
 * Pure declarative kiosk renderer backed by a single deep [KioskFlowController].
 * Owns zero business coroutines, database calls, or shadow workflow flags.
 */
@Composable
fun KioskRootScreen(
    flowController: KioskFlowController,
    settings: AppSettings,
    isEn: Boolean,
    onToggleLang: () -> Unit,
    onOpenAdmin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by flowController.sessionState.collectAsState()
    val flow by flowController.flowState.collectAsState()
    val reduceMotion = rememberReducedMotion()

    LaunchedEffect(settings.preferredOwner) {
        flowController.onPreferredOwnerChanged(settings.preferredOwner)
    }

    val isStandbyVisible = state.stage == SessionStage.STANDBY && flow.standbyRoute == StandbyRoute.HOME
    val stepNumber = when {
        state.stage == SessionStage.IDENTIFY || state.stage == SessionStage.PROFILE_INPUT -> 1
        state.stage == SessionStage.WEIGHING -> 2
        state.stage == SessionStage.BIA_SCANNING || state.stage == SessionStage.BIA_RETRY -> 3
        state.stage == SessionStage.PLAUSIBILITY_CONFIRM -> 4
        state.stage == SessionStage.RESULT && (flow.resultRoute == ResultSubRoute.SUMMARY || flow.resultRoute == ResultSubRoute.DETAIL) -> 4
        state.stage == SessionStage.RESULT -> 5
        else -> 1
    }

    val routeKey = KioskRouteKey(
        stage = state.stage,
        standbyRoute = if (state.stage == SessionStage.STANDBY) flow.standbyRoute else StandbyRoute.HOME,
        resultRoute = if (state.stage == SessionStage.RESULT) flow.resultRoute else ResultSubRoute.SUMMARY,
        memberConfirmVisible = state.stage == SessionStage.IDENTIFY && state.lookupResult != null,
    )

    // Voice-over: one clip per visible screen. Key changes cancel the pending delay and stop the
    // previous clip immediately, so fast tap-through only voices the screen the user lands on.
    val sound = LocalFormSound.current
    var welcomeTick by remember { mutableIntStateOf(0) }
    var lastWelcomeMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isStandbyVisible) {
        if (!isStandbyVisible) welcomeTick = 0
    }
    val baseCue = resolveKioskVoiceCue(state, flow)
    val voiceCue = if (isStandbyVisible && welcomeTick > 0) VoiceCue.WELCOME_STANDBY else baseCue
    val voiceToken = if (voiceCue == VoiceCue.WELCOME_STANDBY) welcomeTick else 0
    LaunchedEffect(voiceCue, voiceToken, settings.voiceOverEnabled, isEn) {
        sound.stopVoiceOver()
        if (voiceCue != null && settings.voiceOverEnabled) {
            delay(VOICE_START_DELAY_MS)
            sound.playVoiceOver(voiceCue)
        }
    }
    DisposableEffect(Unit) {
        onDispose { sound.stopVoiceOver() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FormColors.CreamBg)
            .pointerInput(isStandbyVisible) {
                if (!isStandbyVisible) return@pointerInput
                // Stepping on the scale auto-starts a scan, so the welcome clip plays on touch instead.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val now = SystemClock.uptimeMillis()
                    if (lastWelcomeMs == 0L || now - lastWelcomeMs >= WELCOME_REPLAY_INTERVAL_MS) {
                        lastWelcomeMs = now
                        welcomeTick++
                    }
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            KioskTopBar(
                isStandby = isStandbyVisible,
                stepNumber = stepNumber,
                isEn = isEn,
                isGuest = state.isGuest && flow.guestUpgradePhone == null,
                isExistingMember = state.lookupResult != null,
                onToggleLang = onToggleLang,
                onLogoSingleTap = flowController::onTopLogoTap,
                onOpenAdminSecret = onOpenAdmin,
            )

            AnimatedContent(
                targetState = routeKey,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    FormMotion.directionalSlideSpec(
                        reduceMotion = reduceMotion,
                        forward = routeRank(targetState) >= routeRank(initialState),
                        slideDivisor = 16,
                    )
                },
                label = "kiosk_route_transition",
            ) { currentRoute ->
                when (currentRoute.stage) {
                    SessionStage.STANDBY -> StandbyRouteContent(
                        route = currentRoute.standbyRoute,
                        flow = flow,
                        flowController = flowController,
                        settings = settings,
                        isEn = isEn,
                    )

                    SessionStage.IDENTIFY -> IdentifyRouteContent(
                        memberConfirmVisible = currentRoute.memberConfirmVisible,
                        state = state,
                        flowController = flowController,
                        settings = settings,
                        isEn = isEn,
                    )

                    SessionStage.PROFILE_INPUT -> {
                        val prefill = state.activeProfile ?: state.lookupResult?.profile
                        KioskProfileScreen(
                            isEn = isEn,
                            isGuest = state.isGuest,
                            unitSystem = settings.unitSystem,
                            initialGender = prefill?.gender ?: Gender.FEMALE,
                            initialAge = prefill?.age ?: 30,
                            initialHeightCm = prefill?.heightCm ?: 170,
                            errorMessageTh = state.errorMessageTh,
                            onBack = flowController::resetToStandby,
                            onSubmitProfile = flowController::submitProfile,
                        )
                    }

                    SessionStage.WEIGHING -> KioskWeighingScreen(
                        isEn = isEn,
                        liveWeightFlow = flowController.liveWeightKg,
                        lockedWeightKg = state.lockedWeightKg,
                        unitSystem = settings.unitSystem,
                        previousScan = state.previousDayScan,
                        heightCm = state.activeProfile?.heightCm,
                        scanMode = state.scanMode,
                    )

                    SessionStage.BIA_SCANNING -> KioskBiaScanScreen(
                        isEn = isEn,
                        lockedWeightKg = state.lockedWeightKg,
                        unitSystem = settings.unitSystem,
                        biaPhase = state.biaPhase,
                    )

                    SessionStage.BIA_RETRY -> {
                        val code = state.resolveBiaErrorCode()
                        val spec = KioskCopy.errorSpec(code, isEn, state.scanMode)
                        KioskErrorOverlay(
                            spec = spec,
                            countdownSec = 0,
                            isEn = isEn,
                            onPrimaryAction = flowController::handleBiaErrorPrimary,
                            onSecondaryAction = spec.secondaryLabel?.let { flowController::handleBiaErrorSecondary },
                        )
                    }

                    SessionStage.PLAUSIBILITY_CONFIRM -> {
                        val scan = state.pendingScan
                        if (scan != null) {
                            KioskResultScreen(
                                scan = scan,
                                previousScan = state.previousDayScan,
                                guidance = state.guidance,
                                milestone = state.milestone,
                                isEn = isEn,
                                unitSystem = settings.unitSystem,
                                inactivityRemainingFlow = flowController.inactivityRemainingSec,
                                onOpenDetail = {},
                                onContinueNext = {},
                            )
                        }
                    }

                    SessionStage.RESULT -> ResultRouteContent(
                        route = currentRoute.resultRoute,
                        state = state,
                        flow = flow,
                        flowController = flowController,
                        settings = settings,
                        isEn = isEn,
                    )
                }
            }
        }

        KioskGlobalOverlays(
            state = state,
            flow = flow,
            flowController = flowController,
            settings = settings,
            isEn = isEn,
        )
    }
}

@Composable
private fun StandbyRouteContent(
    route: StandbyRoute,
    flow: KioskFlowState,
    flowController: KioskFlowController,
    settings: AppSettings,
    isEn: Boolean,
) {
    when (route) {
        StandbyRoute.HOME -> KioskStandbyScreen(
            isEn = isEn,
            onStartScan = flowController::startScan,
            onOpenHistory = flowController::openHistoryLookup,
        )

        StandbyRoute.HISTORY_PHONE -> KioskPhoneScreen(
            isEn = isEn,
            historyMode = true,
            pendingSaveMode = false,
            errorMessageTh = flow.history.errorMessageTh,
            onSubmitPhone = flowController::submitHistoryPhone,
            onSelectGuest = {},
            onBack = flowController::clearHistoryAndGoHome,
        )

        StandbyRoute.HISTORY_VIEW -> KioskHistoryScreen(
            phoneMasked = flow.history.phoneMasked,
            scansDesc = flow.history.scansDesc,
            isLoading = flow.history.isLoading,
            isEn = isEn,
            unitSystem = settings.unitSystem,
            selectedIndexDesc = flow.history.selectedIndex,
            onSelectIndexDesc = flowController::selectHistoryScan,
            onOpenDetail = flowController::openHistoryDetail,
            canDeleteData = flow.history.userUuid != null && !flow.history.isLoading && !flow.history.deletedBanner,
            isDeleting = flow.history.isDeleting,
            deletedSuccessfully = flow.history.deletedBanner,
            onDeleteAllMyData = flowController::deleteHistoryUserData,
            onBackHome = flowController::clearHistoryAndGoHome,
            onStartNewScan = { flowController.startScan(app.form.model.ScanMode.FULL_BIA) },
        )

        StandbyRoute.HISTORY_DETAIL -> {
            val scans = flow.history.scansDesc
            val selectedIdx = flow.history.selectedIndex
            val targetScan = scans.getOrNull(selectedIdx)
            if (targetScan == null) {
                LaunchedEffect(Unit) { flowController.backFromHistoryDetail() }
            } else {
                val tzOffsetMs = remember(targetScan.scanUuid) {
                    TimeZone.getDefault().getOffset(targetScan.measuredAtEpochMs).toLong()
                }
                val comparisonScan = remember(targetScan.scanUuid, scans) {
                    ScanHistoryRules.findPreviousDayScanFor(targetScan, scans, tzOffsetMs)
                }
                val hasOlder = selectedIdx < scans.lastIndex
                val hasNewer = selectedIdx > 0
                val olderLabel = scans.getOrNull(selectedIdx + 1)?.let {
                    formatKioskShortDate(it.measuredAtEpochMs, isEn, includeYear = false)
                }
                val newerLabel = scans.getOrNull(selectedIdx - 1)?.let {
                    formatKioskShortDate(it.measuredAtEpochMs, isEn, includeYear = false)
                }
                KioskDetailScreen(
                    scan = targetScan,
                    comparisonScan = comparisonScan,
                    isEn = isEn,
                    unitSystem = settings.unitSystem,
                    historyNav = HistoryDetailNav(
                        olderDateLabel = olderLabel,
                        newerDateLabel = newerLabel,
                        onOpenOlder = if (hasOlder) flowController::navigateHistoryOlder else null,
                        onOpenNewer = if (hasNewer) flowController::navigateHistoryNewer else null,
                    ),
                    onBack = flowController::backFromHistoryDetail,
                    onContinueNext = flowController::backFromHistoryDetail,
                )
            }
        }
    }
}

@Composable
private fun IdentifyRouteContent(
    memberConfirmVisible: Boolean,
    state: ScanSessionState,
    flowController: KioskFlowController,
    settings: AppSettings,
    isEn: Boolean,
) {
    val lookup = state.lookupResult
    if (memberConfirmVisible && lookup != null) {
        KioskConfirmMemberScreen(
            profile = lookup.profile,
            unitSystem = settings.unitSystem,
            isEn = isEn,
            onConfirmStart = flowController::confirmExistingUser,
            onEditProfile = flowController::editExistingUserProfile,
        )
    } else {
        KioskPhoneScreen(
            isEn = isEn,
            historyMode = false,
            pendingSaveMode = false,
            errorMessageTh = state.errorMessageTh,
            onSubmitPhone = flowController::submitPhone,
            onSelectGuest = flowController::selectGuestMode,
            onBack = flowController::resetToStandby,
        )
    }
}

@Composable
private fun ResultRouteContent(
    route: ResultSubRoute,
    state: ScanSessionState,
    flow: KioskFlowState,
    flowController: KioskFlowController,
    settings: AppSettings,
    isEn: Boolean,
) {
    val scan = state.pendingScan ?: return
    val bothPrintersOff = flowController.isBothPrintersOff()
    when (route) {
        ResultSubRoute.SUMMARY -> KioskResultScreen(
            scan = scan,
            previousScan = state.previousDayScan,
            guidance = state.guidance,
            milestone = state.milestone,
            isEn = isEn,
            unitSystem = settings.unitSystem,
            inactivityRemainingFlow = flowController.inactivityRemainingSec,
            onOpenDetail = flowController::openResultDetail,
            onContinueNext = flowController::openSaveChoice,
        )

        ResultSubRoute.DETAIL -> KioskDetailScreen(
            scan = scan,
            comparisonScan = state.previousDayScan,
            isEn = isEn,
            unitSystem = settings.unitSystem,
            onBack = flowController::backToResultSummary,
            onContinueNext = flowController::openSaveChoice,
        )

        ResultSubRoute.SAVE_CHOICE -> KioskSaveChoiceScreen(
            isEn = isEn,
            isGuest = state.isGuest && flow.guestUpgradePhone == null,
            phoneNormalized = flow.guestUpgradePhone ?: state.activeProfile?.phoneNormalized,
            hasRecentWithin10Min = state.recentScanWithin10Min != null,
            savedAlready = state.savedCommitCompleted || flow.guestSavedConfirmed,
            cloudR2Connected = settings.isCloudR2Connected,
            pdpaAlreadyAccepted = !state.isGuest && state.activeProfile?.pdpaAcceptedAtEpochMs != null,
            saveLoading = flow.isCommittingScan,
            onSaveLocalAndContinue = flowController::chooseLocalSave,
            onPrintOnlyWithoutSave = flowController::choosePrintWithoutSave,
            onDoneWithoutSave = flowController::chooseDoneWithoutSave,
        )

        ResultSubRoute.GUEST_SAVE_PHONE -> KioskPhoneScreen(
            isEn = isEn,
            historyMode = false,
            pendingSaveMode = true,
            errorMessageTh = null,
            onSubmitPhone = flowController::submitGuestSavePhone,
            onSelectGuest = flowController::cancelGuestSavePhone,
            onBack = flowController::cancelGuestSavePhone,
        )

        ResultSubRoute.PDPA_CONSENT -> KioskPdpaConsentScreen(
            isEn = isEn,
            phoneNormalized = flow.guestUpgradePhone ?: state.activeProfile?.phoneNormalized,
            acceptLoading = flow.isCommittingScan,
            onDecline = flowController::declinePdpaConsent,
            onAccept = flowController::acceptPdpaConsent,
        )

        ResultSubRoute.PRINT_PICK -> KioskPrintPickScreen(
            isEn = isEn,
            enable58mm = settings.enable58mmPrinter,
            enableA4 = settings.enableA4Printer,
            onPick58mm = flowController::pickPrint58mm,
            onPickA4Preview = flowController::openA4Preview,
            onSkipPrint = flowController::skipPrint,
        )

        ResultSubRoute.A4_PREVIEW -> KioskA4PreviewScreen(
            isEn = isEn,
            enableA4 = settings.enableA4Printer,
            loadPreviewPage = { pageIdx -> flowController.renderA4PreviewPage(scan, pageIdx, isEn) },
            onDisposePreview = flowController::clearPreviewCacheAsync,
            onBack = flowController::backFromA4Preview,
            onConfirmPrintA4 = flowController::confirmPrintA4,
        )

        ResultSubRoute.PRINTING -> KioskPrintingScreen(
            isEn = isEn,
            printLabel = flow.printStatusLabel,
        )

        ResultSubRoute.DONE -> KioskDoneScreen(
            isEn = isEn,
            savedSuccessfully = state.savedCommitCompleted || flow.guestSavedConfirmed,
            printSummary = flow.printSummaryText,
            milestone = state.milestone,
            onPreviewA4 = if (bothPrintersOff) flowController::openA4Preview else null,
            onFinishNow = flowController::resetToStandby,
        )
    }
}

@Composable
private fun KioskGlobalOverlays(
    state: ScanSessionState,
    flow: KioskFlowState,
    flowController: KioskFlowController,
    settings: AppSettings,
    isEn: Boolean,
) {
    val activeWeighCode = state.weighingErrorCode
    if (state.stage == SessionStage.WEIGHING && activeWeighCode != null) {
        val weighSpec = KioskCopy.errorSpec(activeWeighCode, isEn, state.scanMode)
        KioskErrorOverlay(
            spec = weighSpec,
            countdownSec = 0,
            isEn = isEn,
            onPrimaryAction = flowController::handleWeighErrorPrimary,
            onSecondaryAction = weighSpec.secondaryLabel?.let { flowController::handleWeighErrorSecondary },
        )
    }

    val plausWarning = state.plausibilityWarning
    if (state.stage == SessionStage.PLAUSIBILITY_CONFIRM && plausWarning != null) {
        PlausibilityConfirmDialog(
            warning = plausWarning,
            unitSystem = settings.unitSystem,
            isEn = isEn,
            errorMessageTh = state.errorMessageTh,
            onAcceptOverride = flowController::acceptPlausibleOverride,
            onRebindPhone = flowController::rebindPhoneAndRecalculate,
        )
    }

    val printErrCode = flow.printErrorCode
    if (state.stage == SessionStage.RESULT && printErrCode != null) {
        KioskErrorOverlay(
            spec = KioskCopy.errorSpec(printErrCode, isEn, state.scanMode),
            countdownSec = 0,
            isEn = isEn,
            onPrimaryAction = flowController::dismissPrintError,
        )
    }

    if (flow.showCancelDialog) {
        CancelMeasurementDialog(
            isEn = isEn,
            onKeepMeasuring = flowController::dismissCancelDialog,
            onConfirmCancel = flowController::confirmCancelToStandby,
        )
    }

    // Scope 1 Hz countdown collection inside this branch so ticks never recompose KioskRootScreen.
    if (state.stage != SessionStage.STANDBY && state.showCountdownBanner) {
        val remainingSec by flowController.inactivityRemainingSec.collectAsState()
        KioskErrorOverlay(
            spec = KioskCopy.errorSpec(KioskErrorCode.IDLE_TIMEOUT, isEn, state.scanMode),
            countdownSec = remainingSec,
            isEn = isEn,
            onPrimaryAction = { flowController.extendIdleTimeout(60) },
            onSecondaryAction = flowController::resetToStandby,
        )
    }
}
