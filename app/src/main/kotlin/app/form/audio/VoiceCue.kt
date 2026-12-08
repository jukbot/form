package app.form.audio

import androidx.annotation.RawRes
import app.form.R
import app.form.model.KioskErrorCode

/**
 * Pre-recorded voice-over clips (see audio/voice-over/voice_over_scripts.md).
 * Explicit `R.raw` references keep the clips alive under `isShrinkResources = true`.
 * English clips are not recorded yet, so [enRes] is null and English mode stays silent.
 */
enum class VoiceCue(@RawRes val thRes: Int, @RawRes val enRes: Int? = null) {
    WELCOME_STANDBY(R.raw.vo_welcome_standby_th),
    ENTER_PHONE(R.raw.vo_enter_phone_th),
    CONFIRM_MEMBER(R.raw.vo_confirm_member_th),
    ENTER_PROFILE(R.raw.vo_enter_profile_th),
    HISTORY_VIEW(R.raw.vo_history_view_th),
    WEIGH_START(R.raw.vo_weigh_start_th),
    WEIGH_LOCKED(R.raw.vo_weigh_locked_th),
    BIA_HOLD_HANDLES(R.raw.vo_bia_hold_handles_th),
    BIA_SCANNING(R.raw.vo_bia_scanning_th),
    BIA_COMPUTING(R.raw.vo_bia_computing_th),
    RESULT_READY(R.raw.vo_result_ready_th),
    RESULT_DETAIL(R.raw.vo_result_detail_th),
    PLAUSIBILITY_WARN(R.raw.vo_plausibility_warn_th),
    SAVE_CHOICE(R.raw.vo_save_choice_th),
    PDPA_CONSENT(R.raw.vo_pdpa_consent_th),
    PRINT_PICK(R.raw.vo_print_pick_th),
    A4_PREVIEW(R.raw.vo_a4_preview_th),
    PRINTING(R.raw.vo_printing_th),
    DONE_GOODBYE(R.raw.vo_done_goodbye_th),
    ERR_NO_WEIGHT(R.raw.vo_err_no_weight_th),
    ERR_UNSTABLE(R.raw.vo_err_unstable_th),
    ERR_STEPPED_OFF(R.raw.vo_err_stepped_off_th),
    ERR_OVERWEIGHT(R.raw.vo_err_overweight_th),
    ERR_FEET_CONTACT(R.raw.vo_err_feet_contact_th),
    ERR_HAND_DRY(R.raw.vo_err_hand_dry_th),
    ERR_HANDS_MOVED(R.raw.vo_err_hands_moved_th),
    ERR_BIA_FAILED_3X(R.raw.vo_err_bia_failed_3x_th),
    ERR_PROFILE_RANGE(R.raw.vo_err_profile_range_th),
    ERR_LIMB_READING(R.raw.vo_err_limb_reading_th),
    ERR_PRINTER(R.raw.vo_err_printer_th),
    ERR_IDLE_TIMEOUT(R.raw.vo_err_idle_timeout_th),
    ;

    companion object {
        fun forErrorCode(code: KioskErrorCode): VoiceCue? = when (code) {
            KioskErrorCode.WEIGHING_NO_WEIGHT -> ERR_NO_WEIGHT
            KioskErrorCode.WEIGHING_UNSTABLE -> ERR_UNSTABLE
            KioskErrorCode.WEIGHING_STEPPED_OFF -> ERR_STEPPED_OFF
            KioskErrorCode.WEIGHING_OVER_LIMIT -> ERR_OVERWEIGHT
            KioskErrorCode.BIA_CONTACT_INCOMPLETE -> ERR_FEET_CONTACT
            KioskErrorCode.BIA_DRY_SKIN -> ERR_HAND_DRY
            KioskErrorCode.BIA_POSTURE_LOST -> ERR_HANDS_MOVED
            KioskErrorCode.BIA_FAILED_3X -> ERR_BIA_FAILED_3X
            KioskErrorCode.PROFILE_OUT_OF_RANGE -> ERR_PROFILE_RANGE
            KioskErrorCode.LIMB_INCOMPLETE -> ERR_LIMB_READING
            KioskErrorCode.PRINTER_UNAVAILABLE -> ERR_PRINTER
            KioskErrorCode.IDLE_TIMEOUT -> ERR_IDLE_TIMEOUT
            KioskErrorCode.OFFLINE_MODE,
            KioskErrorCode.INVALID_PHONE,
            KioskErrorCode.SENSOR_BUSY -> null
        }
    }
}
