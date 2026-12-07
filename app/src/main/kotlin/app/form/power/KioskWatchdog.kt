package app.form.power

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight crash persistence, crash-loop circuit breaker (>3 crashes in 60s -> Safe Recovery),
 * and optional Device Owner LockTask enforcement for unmanned ZC-356 kiosks.
 */
object KioskWatchdog {
    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val MAX_CRASH_FILE_BYTES = 16 * 1024
    private const val WATCHDOG_PREFS = "form_watchdog_prefs"
    private const val KEY_CRASH_TIMESTAMPS = "crash_timestamps_ms"
    internal const val CRASH_LOOP_WINDOW_MS = 60_000L
    internal const val CRASH_LOOP_THRESHOLD = 3
    private val THAI_PHONE_REGEX = Regex("\\b0\\d{2}[-\\s]?\\d{3}[-\\s]?\\d{4}\\b")

    internal fun scrubPii(raw: String): String =
        THAI_PHONE_REGEX.replace(raw, "0XX-XXX-XXXX")

    internal fun parseCrashTimestamps(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',').mapNotNull { it.trim().toLongOrNull() }
    }

    internal fun appendCrashTimestamp(
        existing: List<Long>,
        nowMs: Long,
        windowMs: Long = CRASH_LOOP_WINDOW_MS,
    ): List<Long> = (existing.filter { nowMs - it in 0L..windowMs } + nowMs).takeLast(12)

    internal fun evaluateCrashLoop(
        timestampsMs: List<Long>,
        nowMs: Long,
        windowMs: Long = CRASH_LOOP_WINDOW_MS,
        maxCrashes: Int = CRASH_LOOP_THRESHOLD,
    ): Boolean = timestampsMs.count { nowMs - it in 0L..windowMs } > maxCrashes

    @Volatile
    private var installed = false

    fun installCrashLogger(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val now = System.currentTimeMillis()
                recordCrashTimestampSync(appContext, now)
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(now))
                val trace = scrubPii(Log.getStackTraceString(throwable))
                val entry = buildString {
                    appendLine("=== $stamp [thread=${thread.name}] ===")
                    appendLine(trace)
                }
                val file = File(appContext.filesDir, CRASH_FILE_NAME)
                val combined = if (file.exists()) {
                    val existing = file.readText()
                    (entry + existing).take(MAX_CRASH_FILE_BYTES)
                } else {
                    entry.take(MAX_CRASH_FILE_BYTES)
                }
                file.writeText(combined)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun recordCrashTimestampSync(appContext: Context, nowMs: Long) {
        val prefs = appContext.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
        val existing = parseCrashTimestamps(prefs.getString(KEY_CRASH_TIMESTAMPS, null))
        val updated = appendCrashTimestamp(existing, nowMs)
        // Use synchronous commit() because the process is about to terminate.
        prefs.edit().putString(KEY_CRASH_TIMESTAMPS, updated.joinToString(",")).commit()
    }

    fun recentCrashCount(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
        val prefs = context.applicationContext.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
        val stamps = parseCrashTimestamps(prefs.getString(KEY_CRASH_TIMESTAMPS, null))
        return stamps.count { nowMs - it in 0L..CRASH_LOOP_WINDOW_MS }
    }

    fun isSafeRecoveryRequired(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
        val stamps = parseCrashTimestamps(prefs.getString(KEY_CRASH_TIMESTAMPS, null))
        return evaluateCrashLoop(stamps, nowMs)
    }

    fun clearSafeRecovery(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_CRASH_TIMESTAMPS).commit()
    }

    fun readLastCrash(context: Context): String? {
        val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
        if (!file.exists()) return null
        return runCatching { file.readText().takeIf { it.isNotBlank() } }.getOrNull()
    }

    fun clearLastCrash(context: Context) {
        val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
        if (file.exists()) file.delete()
    }

    fun tryStartLockTaskIfAllowed(activity: Activity): Boolean = runCatching {
        val dpm = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isLockTaskPermitted(activity.packageName)) {
            activity.startLockTask()
            true
        } else {
            false
        }
    }.getOrDefault(false)
}
