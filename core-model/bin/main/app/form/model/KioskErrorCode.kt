package app.form.model

/**
 * Closed catalog of kiosk error codes shared across HAL adapters, session controllers,
 * audio cues, and UI error dialogs (replaces stringly-typed "E-*" literals).
 */
enum class KioskErrorCode(val code: String) {
    WEIGHING_NO_WEIGHT("E-W01"),
    WEIGHING_UNSTABLE("E-W02"),
    WEIGHING_STEPPED_OFF("E-W03"),
    WEIGHING_OVER_LIMIT("E-W04"),
    BIA_CONTACT_INCOMPLETE("E-B01"),
    BIA_DRY_SKIN("E-B02"),
    BIA_POSTURE_LOST("E-B03"),
    BIA_FAILED_3X("E-B04"),
    IDLE_TIMEOUT("E-I01"),
    PRINTER_UNAVAILABLE("E-R01"),
    PROFILE_OUT_OF_RANGE("E-P01"),
    LIMB_INCOMPLETE("E-P02"),

    // Phase II: Cloud R2 offline/network fallback notice.
    OFFLINE_MODE("E-N01"),
    INVALID_PHONE("E-U01"),
    SENSOR_BUSY("E-S01"),
    ;

    companion object {
        fun fromCode(code: String): KioskErrorCode =
            entries.firstOrNull { it.code == code } ?: SENSOR_BUSY
    }
}
