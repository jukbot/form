package app.form.audio

import androidx.annotation.RawRes
import app.form.R
import app.form.model.KioskErrorCode

/**
 * Pre-recorded TH & EN voice-over clips (see audio/voice-over/voice_over_scripts.md).
 * Explicit `R.raw` references keep the clips alive under `isShrinkResources = true`.
 */
enum class VoiceCue(@RawRes val thRes: Int, @RawRes val enRes: Int) {
    ENTER_PHONE(R.raw.vo_enter_phone_th, R.raw.vo_enter_phone_en),
    ENTER_PHONE_TO_VIEW_HISTORY(
        R.raw.vo_enter_phone_to_view_history_th,
        R.raw.vo_enter_phone_to_view_history_en,
    ),
    CONFIRM_MEMBER(R.raw.vo_confirm_member_th, R.raw.vo_confirm_member_en),
    ENTER_PROFILE(R.raw.vo_enter_profile_th, R.raw.vo_enter_profile_en),
    WEIGH_START(R.raw.vo_weigh_start_th, R.raw.vo_weigh_start_en),
    BIA_HOLD_HANDLES(R.raw.vo_bia_hold_handles_th, R.raw.vo_bia_hold_handles_en),
    BIA_SCANNING(R.raw.vo_bia_scanning_th, R.raw.vo_bia_scanning_en),
    RESULT_READY(R.raw.vo_result_ready_th, R.raw.vo_result_ready_en),
    PLAUSIBILITY_WARN(R.raw.vo_plausibility_warn_th, R.raw.vo_plausibility_warn_en),
    DONE_GOODBYE(R.raw.vo_done_goodbye_th, R.raw.vo_done_goodbye_en),
    ERR_NO_WEIGHT(R.raw.vo_err_no_weight_th, R.raw.vo_err_no_weight_en),
    ERR_UNSTABLE(R.raw.vo_err_unstable_th, R.raw.vo_err_unstable_en),
    ERR_STEPPED_OFF(R.raw.vo_err_stepped_off_th, R.raw.vo_err_stepped_off_en),
    ERR_OVERWEIGHT(R.raw.vo_err_overweight_th, R.raw.vo_err_overweight_en),
    ERR_FEET_CONTACT(R.raw.vo_err_feet_contact_th, R.raw.vo_err_feet_contact_en),
    ERR_HAND_DRY(R.raw.vo_err_hand_dry_th, R.raw.vo_err_hand_dry_en),
    ERR_HANDS_MOVED(R.raw.vo_err_hands_moved_th, R.raw.vo_err_hands_moved_en),
    ERR_BIA_FAILED_3X(R.raw.vo_err_bia_failed_3x_th, R.raw.vo_err_bia_failed_3x_en),
    ERR_PROFILE_RANGE(R.raw.vo_err_profile_range_th, R.raw.vo_err_profile_range_en),
    ERR_LIMB_READING(R.raw.vo_err_limb_reading_th, R.raw.vo_err_limb_reading_en),
    ERR_PRINTER(R.raw.vo_err_printer_th, R.raw.vo_err_printer_en),
    ERR_IDLE_TIMEOUT(R.raw.vo_err_idle_timeout_th, R.raw.vo_err_idle_timeout_en),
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
