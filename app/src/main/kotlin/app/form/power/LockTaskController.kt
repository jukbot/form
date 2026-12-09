package app.form.power

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import app.form.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class DeviceOwnerProvisionOutcome {
    /** Device Owner is active (either newly provisioned via root or already provisioned). */
    PROVISIONED,

    /** Root shell (`su 0`) is unavailable or denied on this device. */
    NO_ROOT,

    /** Root shell ran `dpm`, but Android rejected provisioning (e.g. existing accounts/users). */
    REJECTED_BY_OS,
}

data class DeviceOwnerProvisionResult(
    val outcome: DeviceOwnerProvisionOutcome,
    val detail: String = "",
)

enum class LockTaskAvailability {
    /** OS/ROM lacks `android.software.device_admin` or `DevicePolicyManager`. */
    OS_UNSUPPORTED,

    /** OS supports Device Admin, but FORM is not yet provisioned as Device Owner / allowlisted. */
    NEEDS_DEVICE_OWNER,

    /** Ready to enter LockTask Mode (Device Owner or LockTask-permitted). */
    READY,
}

enum class LockTaskRuntimeState {
    NONE,
    PINNED,
    LOCKED,
}

data class LockTaskStatus(
    val availability: LockTaskAvailability = LockTaskAvailability.OS_UNSUPPORTED,
    val osSupportsDeviceAdmin: Boolean = false,
    val isDeviceOwner: Boolean = false,
    val isLockTaskPermitted: Boolean = false,
    val runtimeState: LockTaskRuntimeState = LockTaskRuntimeState.NONE,
    val apiLevel: Int = Build.VERSION.SDK_INT,
) {
    val isActive: Boolean
        get() = runtimeState != LockTaskRuntimeState.NONE

    val canControlLockTask: Boolean
        get() = availability == LockTaskAvailability.READY
}

/**
 * Standard Android LockTask Mode (Dedicated Device / Kiosk Lock) controller.
 * Probes OS capability (`FEATURE_DEVICE_ADMIN` + `DevicePolicyManager`), configures
 * Device Owner LockTask policy when provisioned, and safely starts/stops LockTask
 * without crashing on ROMs that strip device admin support.
 */
object LockTaskController {

    const val PROVISION_DPM_COMMAND =
        "dpm set-device-owner app.form.kiosk/app.form.power.FormDeviceAdminReceiver"

    const val PROVISION_ADB_COMMAND =
        "adb shell $PROVISION_DPM_COMMAND"

    /**
     * Attempts one-time Device Owner provisioning directly from the app on rooted boards (`su 0`).
     * Returns [DeviceOwnerProvisionOutcome.NO_ROOT] when `su 0` is unavailable so the UI can show
     * the manual ADB command modal instead, or [DeviceOwnerProvisionOutcome.REJECTED_BY_OS] when
     * `dpm` ran as root but Android rejected it (e.g. existing accounts on device).
     */
    suspend fun provisionDeviceOwnerViaRoot(
        context: Context? = null,
        shell: ShellExecutor = KioskSystemController.DefaultSuShellExecutor,
        isDeviceOwnerChecker: () -> Boolean = { context != null && probeStatus(context).isDeviceOwner },
        lockTaskConfigurer: () -> Boolean = { context != null && configureLockTaskIfDeviceOwner(context) },
    ): DeviceOwnerProvisionResult = withContext(Dispatchers.IO) {
        if (runCatching { isDeviceOwnerChecker() }.getOrDefault(false)) {
            try {
                lockTaskConfigurer()
            } catch (_: Throwable) {
                // Best-effort policy refresh.
            }
            return@withContext DeviceOwnerProvisionResult(
                outcome = DeviceOwnerProvisionOutcome.PROVISIONED,
                detail = "Already Device Owner",
            )
        }

        val (idOk, idOut) = runCatching { shell.run("id -u") }.getOrElse { false to (it.message ?: "") }
        if (!idOk || idOut.trim() != "0") {
            return@withContext DeviceOwnerProvisionResult(
                outcome = DeviceOwnerProvisionOutcome.NO_ROOT,
                detail = idOut.trim().take(160),
            )
        }

        val (dpmOk, dpmOut) = runCatching { shell.run(PROVISION_DPM_COMMAND) }
            .getOrElse { false to (it.message ?: "exec failed") }
        val provisioned = runCatching { isDeviceOwnerChecker() }.getOrDefault(false)
        if (provisioned) {
            try {
                lockTaskConfigurer()
            } catch (_: Throwable) {
                // Best-effort policy refresh.
            }
            DeviceOwnerProvisionResult(
                outcome = DeviceOwnerProvisionOutcome.PROVISIONED,
                detail = dpmOut.trim().take(160),
            )
        } else {
            val detail = dpmOut.trim().ifEmpty {
                if (dpmOk) "Device Owner status did not activate" else "dpm command failed"
            }
            DeviceOwnerProvisionResult(
                outcome = DeviceOwnerProvisionOutcome.REJECTED_BY_OS,
                detail = detail.take(240),
            )
        }
    }

    internal fun evaluateStatus(
        hasDeviceAdminFeature: Boolean,
        hasDevicePolicyService: Boolean,
        isDeviceOwner: Boolean,
        isLockTaskPermitted: Boolean,
        lockTaskModeState: Int,
        apiLevel: Int = Build.VERSION.SDK_INT,
    ): LockTaskStatus {
        val osSupported = hasDeviceAdminFeature && hasDevicePolicyService
        val runtime = when (lockTaskModeState) {
            ActivityManager.LOCK_TASK_MODE_LOCKED -> LockTaskRuntimeState.LOCKED
            ActivityManager.LOCK_TASK_MODE_PINNED -> LockTaskRuntimeState.PINNED
            else -> LockTaskRuntimeState.NONE
        }
        val availability = when {
            !osSupported -> LockTaskAvailability.OS_UNSUPPORTED
            isDeviceOwner || isLockTaskPermitted -> LockTaskAvailability.READY
            else -> LockTaskAvailability.NEEDS_DEVICE_OWNER
        }
        return LockTaskStatus(
            availability = availability,
            osSupportsDeviceAdmin = osSupported,
            isDeviceOwner = isDeviceOwner,
            isLockTaskPermitted = isLockTaskPermitted,
            runtimeState = runtime,
            apiLevel = apiLevel,
        )
    }

    fun probeStatus(context: Context): LockTaskStatus = runCatching {
        val appContext = context.applicationContext
        val hasFeature = runCatching {
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN)
        }.getOrDefault(false)
        val dpm = runCatching {
            appContext.getSystemService(DevicePolicyManager::class.java)
        }.getOrNull()
        val am = runCatching {
            appContext.getSystemService(ActivityManager::class.java)
        }.getOrNull()

        val pkg = appContext.packageName
        val isDeviceOwner = runCatching { dpm?.isDeviceOwnerApp(pkg) == true }.getOrDefault(false)
        val isPermitted = runCatching { dpm?.isLockTaskPermitted(pkg) == true }.getOrDefault(false)
        val modeState = runCatching { am?.lockTaskModeState ?: ActivityManager.LOCK_TASK_MODE_NONE }
            .getOrDefault(ActivityManager.LOCK_TASK_MODE_NONE)

        evaluateStatus(
            hasDeviceAdminFeature = hasFeature,
            hasDevicePolicyService = dpm != null,
            isDeviceOwner = isDeviceOwner,
            isLockTaskPermitted = isPermitted,
            lockTaskModeState = modeState,
        )
    }.getOrElse {
        LockTaskStatus(availability = LockTaskAvailability.OS_UNSUPPORTED)
    }

    /**
     * When FORM is provisioned as Device Owner, allowlists our package for LockTask and hides
     * system bars/notifications/power menu while locked. Safe no-op when not Device Owner.
     */
    fun configureLockTaskIfDeviceOwner(context: Context): Boolean = runCatching {
        val appContext = context.applicationContext
        val dpm = appContext.getSystemService(DevicePolicyManager::class.java) ?: return false
        if (!dpm.isDeviceOwnerApp(appContext.packageName)) return false

        val admin = FormDeviceAdminReceiver.componentName(appContext)
        dpm.setLockTaskPackages(admin, arrayOf(appContext.packageName))
        dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
        true
    }.getOrDefault(false)

    /**
     * Synchronizes the activity's LockTask state with the user's [enabled] preference.
     * Never invokes screen pinning prompts on non-Device-Owner devices.
     */
    fun applyLockTaskPolicy(activity: Activity, enabled: Boolean): LockTaskStatus {
        val statusBefore = probeStatus(activity)
        if (!statusBefore.canControlLockTask) {
            return statusBefore
        }

        if (enabled) {
            if (statusBefore.isDeviceOwner) {
                configureLockTaskIfDeviceOwner(activity)
            }
            if (!statusBefore.isActive) {
                runCatching { activity.startLockTask() }
            }
        } else if (statusBefore.isActive) {
            runCatching { activity.stopLockTask() }
        }
        return probeStatus(activity)
    }

    /**
     * When FORM is provisioned as Device Owner, sets FORM as the permanent HOME launcher via
     * `dpm.addPersistentPreferredActivity` and configures LockTask policy.
     */
    fun setPersistentHomeAndLockTaskIfDeviceOwner(context: Context): Boolean = runCatching {
        val appContext = context.applicationContext
        val dpm = appContext.getSystemService(DevicePolicyManager::class.java) ?: return false
        if (!dpm.isDeviceOwnerApp(appContext.packageName)) return false

        val admin = FormDeviceAdminReceiver.componentName(appContext)
        val homeFilter = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        val mainComponent = ComponentName(appContext, MainActivity::class.java)
        dpm.addPersistentPreferredActivity(admin, homeFilter, mainComponent)
        configureLockTaskIfDeviceOwner(appContext)
    }.getOrDefault(false)

    /**
     * Clears FORM's persistent HOME launcher binding when provisioned as Device Owner so an admin
     * exiting to Android can use the system launcher normally.
     */
    fun clearPersistentHomeIfDeviceOwner(context: Context): Boolean = runCatching {
        val appContext = context.applicationContext
        val dpm = appContext.getSystemService(DevicePolicyManager::class.java) ?: return false
        if (!dpm.isDeviceOwnerApp(appContext.packageName)) return false

        val admin = FormDeviceAdminReceiver.componentName(appContext)
        dpm.clearPackagePersistentPreferredActivities(admin, appContext.packageName)
        true
    }.getOrDefault(false)

    /**
     * Resolves a non-FORM system HOME launcher so Admin can exit directly to Android desktop,
     * falling back to Android Settings if no alternate launcher is installed.
     */
    fun buildExitToAndroidIntent(context: Context): Intent {
        val appContext = context.applicationContext
        val homeQuery = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val altHome = runCatching {
            appContext.packageManager
                .queryIntentActivities(homeQuery, PackageManager.MATCH_DEFAULT_ONLY)
                .firstOrNull { info ->
                    val pkg = info.activityInfo?.packageName
                    !pkg.isNullOrBlank() && pkg != appContext.packageName
                }
        }.getOrNull()

        return if (altHome?.activityInfo != null) {
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                component = ComponentName(altHome.activityInfo.packageName, altHome.activityInfo.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Temporarily exits LockTask so external activities (Android Settings, LEKA handoff, SAF
     * document pickers, PrintManager) can open cleanly without being blocked.
     */
    fun stopLockTaskIfActive(activity: Activity): LockTaskStatus {
        val statusBefore = probeStatus(activity)
        if (statusBefore.isActive) {
            runCatching { activity.stopLockTask() }
        }
        return probeStatus(activity)
    }
}
