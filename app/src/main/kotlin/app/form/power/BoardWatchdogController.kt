package app.form.power

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicLong

enum class WatchdogRecoveryMode {
    /** Device Owner provisioned: calls standard `DevicePolicyManager.reboot()` on UI freeze. */
    DEVICE_OWNER_REBOOT,

    /** Non-Device-Owner fallback: terminates frozen process so HOME Launcher relaunches FORM. */
    PROCESS_RESTART,
}

data class BoardWatchdogStatus(
    val settingEnabled: Boolean = true,
    val isReleaseBuild: Boolean = false,
    val isArmed: Boolean = false,
    val feedCount: Long = 0L,
    val lastFeedEpochMs: Long? = null,
    val recoveryMode: WatchdogRecoveryMode = WatchdogRecoveryMode.PROCESS_RESTART,
    val kernelWatchdogPresent: Boolean = false,
    val freezeCount: Int = 0,
)

/**
 * Vendor-neutral Android Watchdog (AOSP / LineageOS / Emteria.OS / ZC-356) combining three
 * standard mechanisms with zero board-specific broadcasts:
 * 1. Main-thread ANR/freeze monitor: pings Main Looper every [pingIntervalMs] and triggers
 *    [onFreezeDetected] (Device Owner `DevicePolicyManager.reboot()` or process restart) if the
 *    UI thread stops responding for >= [freezeTimeoutMs].
 * 2. Default HOME Launcher + LockTask Mode (configured via [LockTaskController]) to auto-recover
 *    from crashes/restarts.
 * 3. Read-only probe for Linux kernel watchdog (`/dev/watchdog`, e.g., Pi 5 `dtparam=watchdog=on`).
 *
 * Safety invariant: NEVER arms on debug builds (`isReleaseBuild == false`) so ADB deploys or
 * debugger pauses during development cannot trigger unexpected reboots or process kills.
 */
class BoardWatchdogController(
    private val isReleaseBuild: Boolean,
    private val scope: CoroutineScope,
    private val postMainThreadPing: ((() -> Unit) -> Unit) = defaultMainThreadPoster(),
    private val checkDeviceOwnerRebootAvailable: () -> Boolean = { false },
    private val checkKernelWatchdogPresent: () -> Boolean = { runCatching { File("/dev/watchdog").exists() }.getOrDefault(false) },
    private val onFreezeDetected: (WatchdogRecoveryMode) -> Unit = {},
    private val pingIntervalMs: Long = DEFAULT_PING_INTERVAL_MS,
    private val freezeTimeoutMs: Long = DEFAULT_FREEZE_TIMEOUT_MS,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private var monitorJob: Job? = null
    private var armed: Boolean = false
    private var settingEnabled: Boolean = true
    private var formOwner: Boolean = true
    private var foregroundActive: Boolean = true
    private val lastAckMs = AtomicLong(0L)

    private val _status = MutableStateFlow(
        BoardWatchdogStatus(
            settingEnabled = true,
            isReleaseBuild = isReleaseBuild,
            isArmed = false,
            recoveryMode = currentRecoveryMode(),
            kernelWatchdogPresent = runCatching { checkKernelWatchdogPresent() }.getOrDefault(false),
        ),
    )
    val status: StateFlow<BoardWatchdogStatus> = _status.asStateFlow()

    fun updatePolicy(enabled: Boolean, isFormOwner: Boolean) {
        synchronized(lock) {
            settingEnabled = enabled
            formOwner = isFormOwner
        }
        reconcileMonitoringState()
    }

    /**
     * Pauses freeze monitoring while the activity is in the background (e.g., Android Settings,
     * SAF backup picker, PrintManager) so Android's background app freezer never triggers a false
     * reboot, and resumes immediately when the activity returns to the foreground.
     */
    fun setForegroundActive(active: Boolean) {
        synchronized(lock) {
            foregroundActive = active
        }
        reconcileMonitoringState()
    }

    private fun reconcileMonitoringState() {
        var shouldArm = false
        var startLoop = false
        var enabledSnapshot = true

        synchronized(lock) {
            enabledSnapshot = settingEnabled
            shouldArm = settingEnabled && isReleaseBuild && formOwner && foregroundActive
            if (shouldArm) {
                if (!armed) {
                    armed = true
                    lastAckMs.set(clockMs())
                    startLoop = true
                }
            } else {
                monitorJob?.cancel()
                monitorJob = null
                armed = false
            }
        }

        val mode = currentRecoveryMode()
        val kernelWd = runCatching { checkKernelWatchdogPresent() }.getOrDefault(false)
        _status.update {
            it.copy(
                settingEnabled = enabledSnapshot,
                isReleaseBuild = isReleaseBuild,
                isArmed = shouldArm,
                recoveryMode = mode,
                kernelWatchdogPresent = kernelWd,
            )
        }

        if (startLoop) {
            launchMonitorLoop()
        }
    }

    /**
     * Cleanly disarms the freeze monitor before shutdown, maintenance, or app handoff.
     */
    fun disarmForShutdown() {
        synchronized(lock) {
            monitorJob?.cancel()
            monitorJob = null
            armed = false
        }
        _status.update { it.copy(isArmed = false) }
    }

    private fun currentRecoveryMode(): WatchdogRecoveryMode =
        if (runCatching { checkDeviceOwnerRebootAvailable() }.getOrDefault(false)) {
            WatchdogRecoveryMode.DEVICE_OWNER_REBOOT
        } else {
            WatchdogRecoveryMode.PROCESS_RESTART
        }

    private fun launchMonitorLoop() {
        val job = scope.launch {
            while (isActive) {
                val pingSentAt = clockMs()
                runCatching {
                    postMainThreadPing {
                        val ackAt = clockMs()
                        lastAckMs.set(ackAt)
                        _status.update { cur ->
                            cur.copy(
                                feedCount = cur.feedCount + 1L,
                                lastFeedEpochMs = ackAt,
                                recoveryMode = currentRecoveryMode(),
                            )
                        }
                    }
                }

                delay(pingIntervalMs)

                val now = clockMs()
                val lastAck = lastAckMs.get()
                val silentMs = now - lastAck
                if (armed && lastAck > 0L && silentMs >= freezeTimeoutMs && now >= pingSentAt) {
                    val mode = currentRecoveryMode()
                    _status.update { cur ->
                        cur.copy(
                            freezeCount = cur.freezeCount + 1,
                            recoveryMode = mode,
                        )
                    }
                    lastAckMs.set(now)
                    runCatching { onFreezeDetected(mode) }
                }
            }
        }
        synchronized(lock) {
            if (armed) {
                monitorJob?.cancel()
                monitorJob = job
            } else {
                job.cancel()
            }
        }
    }

    companion object {
        const val DEFAULT_PING_INTERVAL_MS = 5_000L
        const val DEFAULT_FREEZE_TIMEOUT_MS = 30_000L

        fun defaultMainThreadPoster(): ((() -> Unit) -> Unit) = { task ->
            Handler(Looper.getMainLooper()).post(task)
        }

        fun createDefault(
            context: Context,
            isReleaseBuild: Boolean,
            scope: CoroutineScope,
        ): BoardWatchdogController {
            val appContext = context.applicationContext
            return BoardWatchdogController(
                isReleaseBuild = isReleaseBuild,
                scope = scope,
                postMainThreadPing = defaultMainThreadPoster(),
                checkDeviceOwnerRebootAvailable = {
                    LockTaskController.probeStatus(appContext).isDeviceOwner
                },
                checkKernelWatchdogPresent = {
                    runCatching { File("/dev/watchdog").exists() }.getOrDefault(false)
                },
                onFreezeDetected = { mode ->
                    if (mode == WatchdogRecoveryMode.DEVICE_OWNER_REBOOT) {
                        val rebooted = runCatching {
                            val dpm = appContext.getSystemService(DevicePolicyManager::class.java)
                            if (dpm != null && dpm.isDeviceOwnerApp(appContext.packageName)) {
                                dpm.reboot(FormDeviceAdminReceiver.componentName(appContext))
                                true
                            } else {
                                false
                            }
                        }.getOrDefault(false)
                        if (rebooted) return@BoardWatchdogController
                    }
                    // Fallback: terminate frozen process so HOME Launcher / LockTask relaunches FORM.
                    Process.killProcess(Process.myPid())
                },
            )
        }
    }
}
