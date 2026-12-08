package app.form.admin

import android.content.Context
import android.os.Build
import app.form.hal.bia.Bmh05108Device
import app.form.hal.printer.EscPos58mmPrinter
import app.form.hal.scale.A70ScaleDevice
import app.form.model.UnitSystem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object DeviceHardwareInfo {
    const val DEFAULT_KIOSK_MODEL = "ZC-356"

    fun currentDeviceModel(): String {
        val raw = runCatching { Build.MODEL?.trim().orEmpty() }.getOrDefault("")
        return if (raw.isBlank() || raw.equals("unknown", ignoreCase = true) || raw.equals("robolectric", ignoreCase = true)) {
            DEFAULT_KIOSK_MODEL
        } else {
            raw
        }
    }

    fun currentManufacturer(): String = runCatching { Build.MANUFACTURER?.trim().orEmpty() }.getOrDefault("")

    fun currentAndroidSummary(): String = runCatching {
        val rel = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "11"
        val sdk = Build.VERSION.SDK_INT
        if (sdk > 0) "Android $rel (API $sdk)" else "Android $rel"
    }.getOrDefault("Android")

    fun formatReportHardwareTag(deviceModel: String, bmhFirmwareVersion: String): String {
        val model = deviceModel.trim()
        val fw = bmhFirmwareVersion.trim()
        val bia = if (fw.isNotEmpty()) "BMH05108 $fw" else "BMH05108"
        return if (model.isNotEmpty()) "$model · $bia" else bia
    }
}

enum class PortOwnerApp {
    FORM,
    LEKA,
}

data class AppSettings(
    val enable58mmPrinter: Boolean = false,
    // Phase II: Wire automatic 58mm thermal printing on scan completion.
    val autoPrint58mm: Boolean = false,
    val enableA4Printer: Boolean = false,
    // Phase II: Wire automatic A4 printing on scan completion.
    val autoPrintA4: Boolean = false,
    val a4ColorMode: String = "COLOR",
    val lanA4Host: String = "",
    val lanA4Port: Int = 631,
    val lanA4RawTcp: Boolean = false,
    val lockedUsbVendorId: Int? = null,
    val lockedUsbProductId: Int? = null,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val languageCode: String = "th",
    val bgmEnabled: Boolean = true,
    val alertSoundEnabled: Boolean = true,
    val feedbackSoundEnabled: Boolean = true,
    val effectSoundEnabled: Boolean = true,
    val voiceOverEnabled: Boolean = true,
    val audioVolumePct: Int = 70,
    val dimTimeoutSec: Int = 60,
    val dimBrightnessPct: Int = 50,
    val deepIdleTimeoutSec: Int = 900,
    val nightScheduleEnabled: Boolean = true,
    val nightStartHour: Int = 22,
    val nightEndHour: Int = 6,
    val preferredOwner: PortOwnerApp = PortOwnerApp.FORM,
    val r2Endpoint: String = "",
    val r2Bucket: String = "",
    val r2PublicDomain: String = "",
    val r2Connected: Boolean = false,
    val gymName: String = "",
    val branchName: String = "",
    val kioskCode: String = "",
    val bmhFirmwareVersion: String = "",
    val hardwareWatchdogEnabled: Boolean = true,
    val lockTaskModeEnabled: Boolean = true,
    val scalePortPath: String = A70ScaleDevice.DEFAULT_PORT_PATH,
    val biaPortPath: String = Bmh05108Device.DEFAULT_PORT_PATH,
    /** Empty string means no 58mm thermal slip printer is attached on this kiosk. */
    val thermalPortPath: String = EscPos58mmPrinter.DEFAULT_PORT_PATH,
) {
    val isEnglish: Boolean
        get() = languageCode == "en"

    val hasThermalPort: Boolean
        get() = thermalPortPath.isNotBlank()

    val effectiveScalePort: String
        get() = scalePortPath.trim().ifEmpty { A70ScaleDevice.DEFAULT_PORT_PATH }

    val effectiveBiaPort: String
        get() = biaPortPath.trim().ifEmpty { Bmh05108Device.DEFAULT_PORT_PATH }

    val effectiveThermalPort: String
        get() = thermalPortPath.trim()

    val isCloudR2Connected: Boolean
        get() = r2Connected && r2Endpoint.isNotBlank() && r2Bucket.isNotBlank()

    val gymHeaderLabel: String
        get() = listOf(gymName.trim(), branchName.trim()).filter { it.isNotEmpty() }.joinToString(" · ")

    val kioskCodeTag: String
        get() {
            val clean = kioskCode.trim()
            if (clean.isEmpty()) return ""
            return if (clean.startsWith("#")) clean else "#$clean"
        }
}

/**
 * Single reactive source of truth for kiosk preferences (`MODE_PRIVATE`).
 * Both 58mm thermal and A4 printers default to OFF so standalone kiosks print only when configured.
 */
class AppSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        migrateLegacyUiPrefsIfNeeded()
        migratePowerSaveDefaultsV2IfNeeded()
    }

    private val _settings = MutableStateFlow(readFromPrefs())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun load(): AppSettings = _settings.value

    fun save(settings: AppSettings) {
        val sanitized = settings.copy(audioVolumePct = settings.audioVolumePct.coerceIn(0, 100))
        writeToPrefs(sanitized)
        _settings.value = sanitized
    }

    fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        val next = transform(_settings.value)
        save(next)
        return next
    }

    private fun migrateLegacyUiPrefsIfNeeded() {
        if (prefs.getBoolean(KEY_LEGACY_UI_MIGRATED, false)) return
        val legacy = appContext.getSharedPreferences(LEGACY_UI_PREFS_NAME, Context.MODE_PRIVATE)
        if (legacy.all.isNotEmpty()) {
            val editor = prefs.edit()
            if (!prefs.contains(KEY_LANG) && legacy.contains("is_english")) {
                editor.putString(KEY_LANG, if (legacy.getBoolean("is_english", false)) "en" else "th")
            }
            if (!prefs.contains(KEY_BGM_ENABLED) && legacy.contains("bgm_enabled")) {
                editor.putBoolean(KEY_BGM_ENABLED, legacy.getBoolean("bgm_enabled", true))
            }
            if (!prefs.contains(KEY_AUDIO_VOL) && legacy.contains("audio_volume_pct")) {
                editor.putInt(KEY_AUDIO_VOL, legacy.getInt("audio_volume_pct", 70).coerceIn(0, 100))
            }
            editor.putBoolean(KEY_LEGACY_UI_MIGRATED, true).apply()
        } else {
            prefs.edit().putBoolean(KEY_LEGACY_UI_MIGRATED, true).apply()
        }
    }

    private fun migratePowerSaveDefaultsV2IfNeeded() {
        if (prefs.getBoolean(KEY_POWER_SAVE_V2_MIGRATED, false)) return
        val editor = prefs.edit()
        val oldDimSec = prefs.getInt(KEY_DIM_SEC, 60)
        val oldDimPct = prefs.getInt(KEY_DIM_PCT, 50)
        if (oldDimSec == 300 && oldDimPct == 80) {
            editor.putInt(KEY_DIM_SEC, 60)
            editor.putInt(KEY_DIM_PCT, 50)
        }
        editor.putBoolean(KEY_POWER_SAVE_V2_MIGRATED, true).apply()
    }

    private fun readFromPrefs(): AppSettings {
        val vid = prefs.getInt(KEY_USB_LOCK_VID, -1).takeIf { it >= 0 }
        val pid = prefs.getInt(KEY_USB_LOCK_PID, -1).takeIf { it >= 0 }
        return AppSettings(
            enable58mmPrinter = prefs.getBoolean(KEY_ENABLE_58MM, false),
            autoPrint58mm = prefs.getBoolean(KEY_AUTO_PRINT_58MM, false),
            enableA4Printer = prefs.getBoolean(KEY_ENABLE_A4, false),
            autoPrintA4 = prefs.getBoolean(KEY_AUTO_PRINT_A4, false),
            a4ColorMode = prefs.getString(KEY_A4_COLOR_MODE, "COLOR") ?: "COLOR",
            lanA4Host = prefs.getString(KEY_LAN_A4_HOST, "").orEmpty(),
            lanA4Port = prefs.getInt(KEY_LAN_A4_PORT, 631),
            lanA4RawTcp = prefs.getBoolean(KEY_LAN_A4_RAW_TCP, false),
            lockedUsbVendorId = vid,
            lockedUsbProductId = pid,
            unitSystem = runCatching {
                UnitSystem.valueOf(prefs.getString(KEY_UNIT_SYSTEM, UnitSystem.METRIC.name) ?: UnitSystem.METRIC.name)
            }.getOrDefault(UnitSystem.METRIC),
            languageCode = prefs.getString(KEY_LANG, "th") ?: "th",
            bgmEnabled = prefs.getBoolean(KEY_BGM_ENABLED, true),
            alertSoundEnabled = prefs.getBoolean(KEY_ALERT_SOUND_ENABLED, true),
            feedbackSoundEnabled = prefs.getBoolean(KEY_FEEDBACK_SOUND_ENABLED, true),
            effectSoundEnabled = prefs.getBoolean(KEY_EFFECT_SOUND_ENABLED, true),
            voiceOverEnabled = prefs.getBoolean(KEY_VOICE_OVER_ENABLED, true),
            audioVolumePct = prefs.getInt(KEY_AUDIO_VOL, 70).coerceIn(0, 100),
            dimTimeoutSec = prefs.getInt(KEY_DIM_SEC, 60),
            dimBrightnessPct = prefs.getInt(KEY_DIM_PCT, 50),
            deepIdleTimeoutSec = prefs.getInt(KEY_DEEP_IDLE_SEC, 900),
            nightScheduleEnabled = prefs.getBoolean(KEY_NIGHT_ENABLED, true),
            nightStartHour = prefs.getInt(KEY_NIGHT_START_HOUR, 22),
            nightEndHour = prefs.getInt(KEY_NIGHT_END_HOUR, 6),
            preferredOwner = runCatching {
                PortOwnerApp.valueOf(prefs.getString(KEY_PORT_OWNER, PortOwnerApp.FORM.name) ?: PortOwnerApp.FORM.name)
            }.getOrDefault(PortOwnerApp.FORM),
            r2Endpoint = prefs.getString(KEY_R2_ENDPOINT, "").orEmpty(),
            r2Bucket = prefs.getString(KEY_R2_BUCKET, "").orEmpty(),
            r2PublicDomain = prefs.getString(KEY_R2_DOMAIN, "").orEmpty(),
            r2Connected = prefs.getBoolean(KEY_R2_CONNECTED, false),
            gymName = prefs.getString(KEY_GYM_NAME, "").orEmpty(),
            branchName = prefs.getString(KEY_BRANCH_NAME, "").orEmpty(),
            kioskCode = prefs.getString(KEY_KIOSK_CODE, "").orEmpty(),
            bmhFirmwareVersion = prefs.getString(KEY_BMH_FW_VERSION, "").orEmpty(),
            hardwareWatchdogEnabled = prefs.getBoolean(KEY_HARDWARE_WATCHDOG_ENABLED, true),
            lockTaskModeEnabled = prefs.getBoolean(KEY_LOCK_TASK_MODE_ENABLED, true),
            scalePortPath = prefs.getString(KEY_SCALE_PORT_PATH, A70ScaleDevice.DEFAULT_PORT_PATH)
                ?.trim().orEmpty().ifEmpty { A70ScaleDevice.DEFAULT_PORT_PATH },
            biaPortPath = prefs.getString(KEY_BIA_PORT_PATH, Bmh05108Device.DEFAULT_PORT_PATH)
                ?.trim().orEmpty().ifEmpty { Bmh05108Device.DEFAULT_PORT_PATH },
            thermalPortPath = prefs.getString(KEY_THERMAL_PORT_PATH, EscPos58mmPrinter.DEFAULT_PORT_PATH)
                ?.trim().orEmpty(),
        )
    }

    private fun writeToPrefs(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLE_58MM, settings.enable58mmPrinter)
            .putBoolean(KEY_AUTO_PRINT_58MM, settings.autoPrint58mm)
            .putBoolean(KEY_ENABLE_A4, settings.enableA4Printer)
            .putBoolean(KEY_AUTO_PRINT_A4, settings.autoPrintA4)
            .putString(KEY_A4_COLOR_MODE, settings.a4ColorMode)
            .putString(KEY_LAN_A4_HOST, settings.lanA4Host)
            .putInt(KEY_LAN_A4_PORT, settings.lanA4Port)
            .putBoolean(KEY_LAN_A4_RAW_TCP, settings.lanA4RawTcp)
            .putInt(KEY_USB_LOCK_VID, settings.lockedUsbVendorId ?: -1)
            .putInt(KEY_USB_LOCK_PID, settings.lockedUsbProductId ?: -1)
            .putString(KEY_UNIT_SYSTEM, settings.unitSystem.name)
            .putString(KEY_LANG, settings.languageCode)
            .putBoolean(KEY_BGM_ENABLED, settings.bgmEnabled)
            .putBoolean(KEY_ALERT_SOUND_ENABLED, settings.alertSoundEnabled)
            .putBoolean(KEY_FEEDBACK_SOUND_ENABLED, settings.feedbackSoundEnabled)
            .putBoolean(KEY_EFFECT_SOUND_ENABLED, settings.effectSoundEnabled)
            .putBoolean(KEY_VOICE_OVER_ENABLED, settings.voiceOverEnabled)
            .putInt(KEY_AUDIO_VOL, settings.audioVolumePct.coerceIn(0, 100))
            .putInt(KEY_DIM_SEC, settings.dimTimeoutSec)
            .putInt(KEY_DIM_PCT, settings.dimBrightnessPct)
            .putInt(KEY_DEEP_IDLE_SEC, settings.deepIdleTimeoutSec)
            .putBoolean(KEY_NIGHT_ENABLED, settings.nightScheduleEnabled)
            .putInt(KEY_NIGHT_START_HOUR, settings.nightStartHour)
            .putInt(KEY_NIGHT_END_HOUR, settings.nightEndHour)
            .putString(KEY_PORT_OWNER, settings.preferredOwner.name)
            .putString(KEY_R2_ENDPOINT, settings.r2Endpoint)
            .putString(KEY_R2_BUCKET, settings.r2Bucket)
            .putString(KEY_R2_DOMAIN, settings.r2PublicDomain)
            .putBoolean(KEY_R2_CONNECTED, settings.r2Connected)
            .putString(KEY_GYM_NAME, settings.gymName)
            .putString(KEY_BRANCH_NAME, settings.branchName)
            .putString(KEY_KIOSK_CODE, settings.kioskCode)
            .putString(KEY_BMH_FW_VERSION, settings.bmhFirmwareVersion)
            .putBoolean(KEY_HARDWARE_WATCHDOG_ENABLED, settings.hardwareWatchdogEnabled)
            .putBoolean(KEY_LOCK_TASK_MODE_ENABLED, settings.lockTaskModeEnabled)
            .putString(KEY_SCALE_PORT_PATH, settings.effectiveScalePort)
            .putString(KEY_BIA_PORT_PATH, settings.effectiveBiaPort)
            .putString(KEY_THERMAL_PORT_PATH, settings.effectiveThermalPort)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "form_app_settings"
        private const val LEGACY_UI_PREFS_NAME = "form_kiosk_ui_prefs"
        private const val KEY_LEGACY_UI_MIGRATED = "legacy_ui_prefs_migrated"
        private const val KEY_POWER_SAVE_V2_MIGRATED = "power_save_defaults_v2_migrated"
        private const val KEY_ENABLE_58MM = "enable_58mm_printer"
        private const val KEY_AUTO_PRINT_58MM = "auto_print_58mm"
        private const val KEY_ENABLE_A4 = "enable_a4_printer"
        private const val KEY_AUTO_PRINT_A4 = "auto_print_a4"
        private const val KEY_A4_COLOR_MODE = "a4_color_mode"
        private const val KEY_LAN_A4_HOST = "lan_a4_host"
        private const val KEY_LAN_A4_PORT = "lan_a4_port"
        private const val KEY_LAN_A4_RAW_TCP = "lan_a4_raw_tcp"
        private const val KEY_USB_LOCK_VID = "usb_lock_vid"
        private const val KEY_USB_LOCK_PID = "usb_lock_pid"
        private const val KEY_UNIT_SYSTEM = "unit_system"
        private const val KEY_LANG = "language_code"
        private const val KEY_BGM_ENABLED = "bgm_enabled"
        private const val KEY_ALERT_SOUND_ENABLED = "alert_sound_enabled"
        private const val KEY_FEEDBACK_SOUND_ENABLED = "feedback_sound_enabled"
        private const val KEY_EFFECT_SOUND_ENABLED = "effect_sound_enabled"
        private const val KEY_VOICE_OVER_ENABLED = "voice_over_enabled"
        private const val KEY_AUDIO_VOL = "audio_volume_pct"
        private const val KEY_DIM_SEC = "dim_timeout_sec"
        private const val KEY_DIM_PCT = "dim_brightness_pct"
        private const val KEY_DEEP_IDLE_SEC = "deep_idle_timeout_sec"
        private const val KEY_NIGHT_ENABLED = "night_schedule_enabled"
        private const val KEY_NIGHT_START_HOUR = "night_start_hour"
        private const val KEY_NIGHT_END_HOUR = "night_end_hour"
        private const val KEY_PORT_OWNER = "preferred_port_owner"
        private const val KEY_R2_ENDPOINT = "r2_endpoint"
        private const val KEY_R2_BUCKET = "r2_bucket"
        private const val KEY_R2_DOMAIN = "r2_public_domain"
        private const val KEY_R2_CONNECTED = "r2_connected"
        private const val KEY_GYM_NAME = "gym_name"
        private const val KEY_BRANCH_NAME = "branch_name"
        private const val KEY_KIOSK_CODE = "kiosk_code"
        private const val KEY_BMH_FW_VERSION = "bmh_firmware_version"
        private const val KEY_HARDWARE_WATCHDOG_ENABLED = "hardware_watchdog_enabled"
        private const val KEY_LOCK_TASK_MODE_ENABLED = "lock_task_mode_enabled"
        private const val KEY_SCALE_PORT_PATH = "scale_port_path"
        private const val KEY_BIA_PORT_PATH = "bia_port_path"
        private const val KEY_THERMAL_PORT_PATH = "thermal_port_path"
    }
}
