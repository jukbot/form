package app.form.ui

import app.form.audio.VoiceCue
import app.form.model.KioskErrorCode
import app.form.session.BiaScanPhase
import app.form.session.KioskFlowState
import app.form.session.ResultSubRoute
import app.form.session.ScanSessionState
import app.form.session.SessionStage
import app.form.session.StandbyRoute
import app.form.ui.kiosk.resolveKioskVoiceCue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class KioskVoiceCueTest {

    @Test
    fun `VoiceCue defines all 22 pre-recorded TH and EN clips`() {
        assertEquals(22, VoiceCue.entries.size)
        VoiceCue.entries.forEach { cue ->
            assert(cue.thRes != 0)
            assert(cue.enRes != 0)
            assert(cue.thRes != cue.enRes)
        }
    }

    @Test
    fun `VoiceCue forErrorCode maps all 15 KioskErrorCode values accurately`() {
        assertEquals(VoiceCue.ERR_NO_WEIGHT, VoiceCue.forErrorCode(KioskErrorCode.WEIGHING_NO_WEIGHT))
        assertEquals(VoiceCue.ERR_UNSTABLE, VoiceCue.forErrorCode(KioskErrorCode.WEIGHING_UNSTABLE))
        assertEquals(VoiceCue.ERR_STEPPED_OFF, VoiceCue.forErrorCode(KioskErrorCode.WEIGHING_STEPPED_OFF))
        assertEquals(VoiceCue.ERR_OVERWEIGHT, VoiceCue.forErrorCode(KioskErrorCode.WEIGHING_OVER_LIMIT))
        assertEquals(VoiceCue.ERR_FEET_CONTACT, VoiceCue.forErrorCode(KioskErrorCode.BIA_CONTACT_INCOMPLETE))
        assertEquals(VoiceCue.ERR_HAND_DRY, VoiceCue.forErrorCode(KioskErrorCode.BIA_DRY_SKIN))
        assertEquals(VoiceCue.ERR_HANDS_MOVED, VoiceCue.forErrorCode(KioskErrorCode.BIA_POSTURE_LOST))
        assertEquals(VoiceCue.ERR_BIA_FAILED_3X, VoiceCue.forErrorCode(KioskErrorCode.BIA_FAILED_3X))
        assertEquals(VoiceCue.ERR_PROFILE_RANGE, VoiceCue.forErrorCode(KioskErrorCode.PROFILE_OUT_OF_RANGE))
        assertEquals(VoiceCue.ERR_LIMB_READING, VoiceCue.forErrorCode(KioskErrorCode.LIMB_INCOMPLETE))
        assertEquals(VoiceCue.ERR_PRINTER, VoiceCue.forErrorCode(KioskErrorCode.PRINTER_UNAVAILABLE))
        assertEquals(VoiceCue.ERR_IDLE_TIMEOUT, VoiceCue.forErrorCode(KioskErrorCode.IDLE_TIMEOUT))
        assertNull(VoiceCue.forErrorCode(KioskErrorCode.OFFLINE_MODE))
        assertNull(VoiceCue.forErrorCode(KioskErrorCode.INVALID_PHONE))
        assertNull(VoiceCue.forErrorCode(KioskErrorCode.SENSOR_BUSY))
    }

    @Test
    fun `resolveKioskVoiceCue maps stages, phases, sub-routes, and overlay priority`() {
        assertNull(
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.STANDBY),
                KioskFlowState(standbyRoute = StandbyRoute.HOME),
            ),
        )
        assertEquals(
            VoiceCue.ENTER_PHONE_TO_VIEW_HISTORY,
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.STANDBY),
                KioskFlowState(standbyRoute = StandbyRoute.HISTORY_PHONE),
            ),
        )
        assertEquals(
            VoiceCue.ENTER_PHONE,
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.IDENTIFY),
                KioskFlowState(),
            ),
        )
        assertEquals(
            VoiceCue.WEIGH_START,
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.WEIGHING, lockedWeightKg = null),
                KioskFlowState(),
            ),
        )
        assertNull(
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.WEIGHING, lockedWeightKg = 68.5),
                KioskFlowState(),
            ),
        )
        assertEquals(
            VoiceCue.BIA_SCANNING,
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.BIA_SCANNING, biaPhase = BiaScanPhase.MEASURING_20KHZ),
                KioskFlowState(),
            ),
        )
        assertEquals(
            VoiceCue.BIA_SCANNING,
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.BIA_SCANNING, biaPhase = BiaScanPhase.MEASURING_100KHZ),
                KioskFlowState(),
            ),
        )
        assertNull(
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.RESULT),
                KioskFlowState(resultRoute = ResultSubRoute.SAVE_CHOICE),
            ),
        )
        assertEquals(
            VoiceCue.DONE_GOODBYE,
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.RESULT),
                KioskFlowState(resultRoute = ResultSubRoute.DONE),
            ),
        )
        assertEquals(
            VoiceCue.ERR_IDLE_TIMEOUT,
            resolveKioskVoiceCue(
                ScanSessionState(stage = SessionStage.RESULT, showCountdownBanner = true),
                KioskFlowState(resultRoute = ResultSubRoute.SUMMARY),
            ),
        )
    }
}
