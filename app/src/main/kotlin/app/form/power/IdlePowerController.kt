package app.form.power

import android.app.Activity
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.view.WindowManager
import app.form.admin.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.Calendar
import java.util.concurrent.atomic.AtomicLong

enum class PowerTier(val labelTh: String) {
    ACTIVE("Active Standby (100%)"),
    DIM("Dim Mode"),
    DEEP_IDLE("Deep Idle (1% + Partial WakeLock)"),
}

data class PowerStatus(
    val tier: PowerTier = PowerTier.ACTIVE,
    val appliedBrightnessFraction: Float = 1.0f,
    val lastWakeReason: String = "App launch",
    val lastWakeLatencyMs: Long? = null,
    val dimTimeoutSec: Int = 60,
    val dimBrightnessPct: Int = 50,
    val deepIdleTimeoutSec: Int = 900,
    val nightScheduleEnabled: Boolean = true,
    val nightStartHour: Int = 22,
    val nightEndHour: Int = 6,
)

interface DisplayPowerSink {
    fun apply(tier: PowerTier, brightnessFraction: Float)
    fun release()
}

private class ActivityDisplayPowerSink(activity: Activity) : DisplayPowerSink {
    private val activityRef = WeakReference(activity)
    private val powerManager = activity.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val partialWakeLock: PowerManager.WakeLock =
        powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "form:uart_listener")

    override fun apply(tier: PowerTier, brightnessFraction: Float) {
        val act = activityRef.get() ?: return
        if (act.isFinishing || act.isDestroyed) return
        act.runOnUiThread {
            if (act.isFinishing || act.isDestroyed) return@runOnUiThread
            val lp = act.window.attributes
            if (lp.screenBrightness != brightnessFraction) {
                lp.screenBrightness = brightnessFraction
                act.window.attributes = lp
            }
            when (tier) {
                PowerTier.ACTIVE, PowerTier.DIM -> {
                    act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    if (partialWakeLock.isHeld) partialWakeLock.release()
                }
                PowerTier.DEEP_IDLE -> {
                    if (!partialWakeLock.isHeld) partialWakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)
                    act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    override fun release() {
        if (partialWakeLock.isHeld) partialWakeLock.release()
        activityRef.clear()
    }

    private companion object {
        const val WAKE_LOCK_TIMEOUT_MS = 12L * 60L * 60L * 1000L
    }
}

/**
 * Controls the 3-tier idle power budget on ZC-356 (Active 100%, Dim, Deep Idle 1%).
 */
class IdlePowerController(
    private val sink: DisplayPowerSink,
    private val scope: CoroutineScope,
    private val localHourProvider: () -> Int = { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) },
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val isPersonStanding: () -> Boolean = { false },
) {
    constructor(
        activity: Activity,
        scope: CoroutineScope,
        localHourProvider: () -> Int = { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) },
        isPersonStanding: () -> Boolean = { false },
    ) : this(
        sink = ActivityDisplayPowerSink(activity),
        scope = scope,
        localHourProvider = localHourProvider,
        isPersonStanding = isPersonStanding,
    )

    private val _status = MutableStateFlow(PowerStatus())
    val status: StateFlow<PowerStatus> = _status.asStateFlow()

    private val lastActivityElapsedMs = AtomicLong(clockMs())
    private var timerJob: Job? = null

    fun start(settings: AppSettings? = null) {
        if (settings != null) applySettingsToState(settings)
        lastActivityElapsedMs.set(clockMs())
        applyTier(PowerTier.ACTIVE, reason = "Controller start", wakeLatencyMs = null)
        ensureTimerLoopRunning()
    }

    fun updateConfig(settings: AppSettings) {
        applySettingsToState(settings)
        val cfg = _status.value
        val current = cfg.tier
        if (cfg.dimTimeoutSec <= 0) {
            timerJob?.cancel()
            timerJob = null
            if (current != PowerTier.ACTIVE) {
                applyTier(PowerTier.ACTIVE, reason = "Auto-dim disabled", wakeLatencyMs = null)
            }
            return
        }
        if (current == PowerTier.DIM) {
            applyTier(PowerTier.DIM, reason = "Updated Dim ${cfg.dimBrightnessPct}%", wakeLatencyMs = null)
        }
        if (current != PowerTier.DEEP_IDLE) {
            timerJob?.cancel()
            timerJob = null
            ensureTimerLoopRunning()
        }
    }

    fun onUserActivity(reason: String, eventTimestampMs: Long = clockMs()) {
        lastActivityElapsedMs.set(eventTimestampMs)
        if (_status.value.tier == PowerTier.ACTIVE) return
        val latency = (clockMs() - eventTimestampMs).coerceAtLeast(0L)
        applyTier(PowerTier.ACTIVE, reason = reason, wakeLatencyMs = latency)
        // Restart timer loop so a long pending deep-idle delay does not postpone the next auto-dim cycle.
        timerJob?.cancel()
        timerJob = null
        ensureTimerLoopRunning()
    }

    fun forceTier(tier: PowerTier, reason: String) {
        timerJob?.cancel()
        timerJob = null
        applyTier(tier, reason = reason, wakeLatencyMs = null)
    }

    fun release() {
        timerJob?.cancel()
        timerJob = null
        sink.release()
    }

    private fun applySettingsToState(settings: AppSettings) {
        val safeDimSec = if (settings.dimTimeoutSec <= 0) 0 else settings.dimTimeoutSec.coerceIn(10, 3600)
        val safeDeepSec = if (safeDimSec <= 0) {
            0
        } else {
            settings.deepIdleTimeoutSec.coerceAtLeast(safeDimSec + 300)
        }
        val safeDimPct = settings.dimBrightnessPct.coerceIn(10, 100)
        _status.value = _status.value.copy(
            dimTimeoutSec = safeDimSec,
            dimBrightnessPct = safeDimPct,
            deepIdleTimeoutSec = safeDeepSec,
            nightScheduleEnabled = settings.nightScheduleEnabled,
            nightStartHour = settings.nightStartHour.coerceIn(0, 23),
            nightEndHour = settings.nightEndHour.coerceIn(0, 23),
        )
    }

    private fun ensureTimerLoopRunning() {
        if (_status.value.dimTimeoutSec <= 0) return
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive) {
                val cfg = _status.value
                if (cfg.dimTimeoutSec <= 0) break
                val now = clockMs()
                if (isPersonStanding()) {
                    lastActivityElapsedMs.set(now)
                    if (_status.value.tier != PowerTier.ACTIVE) {
                        applyTier(PowerTier.ACTIVE, reason = "Person standing on scale", wakeLatencyMs = 0L)
                    }
                    delay(STANDING_RECHECK_MS)
                    continue
                }
                val idleMs = now - lastActivityElapsedMs.get()
                val inNight = cfg.nightScheduleEnabled &&
                    isInNightWindow(localHourProvider(), cfg.nightStartHour, cfg.nightEndHour)
                val dimMs = cfg.dimTimeoutSec * 1_000L
                val deepMs = if (inNight) minOf(dimMs, NIGHT_DEEP_IDLE_MS) else cfg.deepIdleTimeoutSec * 1_000L

                when {
                    idleMs >= deepMs -> {
                        if (_status.value.tier != PowerTier.DEEP_IDLE) {
                            val reason = if (inNight) "Night schedule (${cfg.nightStartHour}:00–${cfg.nightEndHour}:00)" else "Idle ${cfg.deepIdleTimeoutSec}s"
                            applyTier(PowerTier.DEEP_IDLE, reason = reason, wakeLatencyMs = null)
                        }
                        break
                    }
                    idleMs < dimMs -> delay((minOf(dimMs, deepMs) - idleMs).coerceAtLeast(100L))
                    else -> {
                        if (_status.value.tier != PowerTier.DIM) {
                            applyTier(PowerTier.DIM, reason = "Idle ${cfg.dimTimeoutSec}s", wakeLatencyMs = null)
                        }
                        delay((deepMs - idleMs).coerceAtLeast(100L))
                    }
                }
            }
        }
    }

    private fun applyTier(tier: PowerTier, reason: String, wakeLatencyMs: Long?) {
        val brightness = when (tier) {
            PowerTier.ACTIVE -> 1.0f
            PowerTier.DIM -> (_status.value.dimBrightnessPct.coerceIn(10, 100) / 100f)
            PowerTier.DEEP_IDLE -> 0.01f
        }
        sink.apply(tier, brightness)
        _status.value = _status.value.copy(
            tier = tier,
            appliedBrightnessFraction = brightness,
            lastWakeReason = reason,
            lastWakeLatencyMs = wakeLatencyMs ?: _status.value.lastWakeLatencyMs,
        )
    }

    companion object {
        private const val NIGHT_DEEP_IDLE_MS = 60_000L
        private const val STANDING_RECHECK_MS = 5_000L

        fun isInNightWindow(hourOfDay: Int, startHour: Int, endHour: Int): Boolean {
            if (startHour == endHour) return false
            return if (startHour < endHour) {
                hourOfDay in startHour until endHour
            } else {
                hourOfDay >= startHour || hourOfDay < endHour
            }
        }
    }
}
