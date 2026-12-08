package app.form.ui.kiosk

import app.form.audio.VoiceCue
import app.form.session.BiaScanPhase
import app.form.session.KioskFlowState
import app.form.session.ResultSubRoute
import app.form.session.ScanSessionState
import app.form.session.SessionStage
import app.form.session.StandbyRoute

/**
 * Maps the visible kiosk screen (including blocking overlays) to its voice-over clip.
 * Standby HOME returns null: the welcome clip is triggered by a touch in [KioskRootScreen].
 */
internal fun resolveKioskVoiceCue(state: ScanSessionState, flow: KioskFlowState): VoiceCue? {
    val stage = state.stage
    if (stage != SessionStage.STANDBY && state.showCountdownBanner) return VoiceCue.ERR_IDLE_TIMEOUT
    if (stage == SessionStage.RESULT) {
        flow.printErrorCode?.let { return VoiceCue.forErrorCode(it) }
    }
    if (stage == SessionStage.WEIGHING) {
        state.weighingErrorCode?.let { return VoiceCue.forErrorCode(it) }
    }
    return when (stage) {
        SessionStage.STANDBY -> when (flow.standbyRoute) {
            StandbyRoute.HOME -> null
            StandbyRoute.HISTORY_PHONE -> VoiceCue.ENTER_PHONE
            StandbyRoute.HISTORY_VIEW -> VoiceCue.HISTORY_VIEW
            StandbyRoute.HISTORY_DETAIL -> VoiceCue.RESULT_DETAIL
        }
        SessionStage.IDENTIFY -> if (state.lookupResult != null) VoiceCue.CONFIRM_MEMBER else VoiceCue.ENTER_PHONE
        SessionStage.PROFILE_INPUT -> VoiceCue.ENTER_PROFILE
        SessionStage.WEIGHING -> if (state.lockedWeightKg == null) VoiceCue.WEIGH_START else VoiceCue.WEIGH_LOCKED
        SessionStage.BIA_SCANNING -> when (state.biaPhase) {
            BiaScanPhase.WAITING_FOR_GRIP -> VoiceCue.BIA_HOLD_HANDLES
            BiaScanPhase.MEASURING_20KHZ,
            BiaScanPhase.MEASURING_100KHZ -> VoiceCue.BIA_SCANNING
            BiaScanPhase.COMPUTING -> VoiceCue.BIA_COMPUTING
        }
        SessionStage.BIA_RETRY -> VoiceCue.forErrorCode(state.resolveBiaErrorCode())
        SessionStage.PLAUSIBILITY_CONFIRM ->
            if (state.plausibilityWarning != null) VoiceCue.PLAUSIBILITY_WARN else null
        SessionStage.RESULT -> when (flow.resultRoute) {
            ResultSubRoute.SUMMARY -> VoiceCue.RESULT_READY
            ResultSubRoute.DETAIL -> VoiceCue.RESULT_DETAIL
            ResultSubRoute.SAVE_CHOICE -> VoiceCue.SAVE_CHOICE
            ResultSubRoute.GUEST_SAVE_PHONE -> VoiceCue.ENTER_PHONE
            ResultSubRoute.PDPA_CONSENT -> VoiceCue.PDPA_CONSENT
            ResultSubRoute.PRINT_PICK -> VoiceCue.PRINT_PICK
            ResultSubRoute.A4_PREVIEW -> VoiceCue.A4_PREVIEW
            ResultSubRoute.PRINTING -> VoiceCue.PRINTING
            ResultSubRoute.DONE -> VoiceCue.DONE_GOODBYE
        }
    }
}
