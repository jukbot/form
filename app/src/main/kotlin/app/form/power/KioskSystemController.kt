package app.form.power

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import app.form.FormAppContainer
import app.form.admin.PortOwnerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

fun interface ShellExecutor {
    fun run(command: String): Pair<Boolean, String>
}

data class KioskTakeoverResult(
    val rootApplied: Boolean,
    val lekaStoppedAndDisabled: Boolean,
    val launcherSetToForm: Boolean,
    val bootAutoStartConfigured: Boolean,
    val detail: String,
    val deviceOwnerApplied: Boolean = false,
)

data class KioskFormHandoffResult(
    val takeover: KioskTakeoverResult,
    val scaleOk: Boolean,
    val biaOk: Boolean,
    val summaryText: String,
)

/**
 * Manages kiosk takeover and FORM <-> LEKA hardware handoff:
 * 1. Primary standard path: Android Device Owner (`dpm.addPersistentPreferredActivity` + LockTask),
 *    works across AOSP / LineageOS / Emteria.OS (e.g. Raspberry Pi 5) and ZC-356 without root.
 * 2. Fallback path (ZC-356 boards only): rooted `su 0` script with `persist.zc.*` properties and
 *    LEKA package teardown.
 */
object KioskSystemController {

    val LEKA_PACKAGES: List<String> = listOf(
        "yzhua.guanggao",
        "yzhua.common.lekaapps",
    )

    private const val FORM_HOME_COMPONENT = "app.form.kiosk/app.form.MainActivity"

    val DefaultSuShellExecutor: ShellExecutor = ShellExecutor { command ->
        runCatching {
            val proc = ProcessBuilder("su", "0", "sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(8, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return@runCatching false to "timeout"
            }
            val out = proc.inputStream.bufferedReader().use { it.readText().trim() }
            (proc.exitValue() == 0) to out
        }.getOrElse { e ->
            false to (e.message ?: "exec failed")
        }
    }

    fun isLekaInstalled(context: Context): Boolean = runCatching {
        context.applicationContext.packageManager.getPackageInfo(FormAppContainer.LEKA_PACKAGE, 0) != null
    }.getOrDefault(false)

    internal fun installedLekaPackages(context: Context?): List<String> {
        val pm = context?.applicationContext?.packageManager ?: return emptyList()
        return LEKA_PACKAGES.filter { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) != null }.getOrDefault(false)
        }
    }

    internal fun isZcBoardHardware(context: Context? = null): Boolean {
        val hwSig = listOf(
            runCatching { Build.MODEL.orEmpty() }.getOrDefault(""),
            runCatching { Build.BOARD.orEmpty() }.getOrDefault(""),
            runCatching { Build.PRODUCT.orEmpty() }.getOrDefault(""),
            runCatching { Build.HARDWARE.orEmpty() }.getOrDefault(""),
        ).joinToString(" ").lowercase()

        if (hwSig.contains("zc") || hwSig.contains("rk356")) return true

        return installedLekaPackages(context).isNotEmpty()
    }

    suspend fun claimKioskAsPrimary(
        context: Context? = null,
        shell: ShellExecutor = DefaultSuShellExecutor,
        deviceOwnerClaimer: (Context) -> Boolean = LockTaskController::setPersistentHomeAndLockTaskIfDeviceOwner,
        isZcBoard: () -> Boolean = { isZcBoardHardware(context) },
        installedLekaProvider: () -> List<String> = { installedLekaPackages(context) },
    ): KioskTakeoverResult = withContext(Dispatchers.IO) {
        val installedLeka = runCatching { installedLekaProvider() }.getOrDefault(emptyList())
        if (installedLeka.isNotEmpty()) {
            val am = runCatching { context?.applicationContext?.getSystemService(ActivityManager::class.java) }.getOrNull()
            for (pkg in installedLeka) {
                runCatching { am?.killBackgroundProcesses(pkg) }
            }
        }

        // 1. Standard Android Device Owner path (vendor-neutral: Pi 5, AOSP, LineageOS, Emteria, ZC-356).
        val deviceOwnerOk = context != null && runCatching { deviceOwnerClaimer(context) }.getOrDefault(false)
        val zcBoard = runCatching { isZcBoard() }.getOrDefault(false)

        if (deviceOwnerOk) {
            var lekaDisabled = false
            if (installedLeka.isNotEmpty()) {
                val disableCmds = installedLeka.joinToString("; ") { pkg ->
                    "am force-stop $pkg 2>/dev/null; pm disable-user --user 0 $pkg 2>/dev/null"
                }
                val (ok, _) = shell.run("$disableCmds; echo LEKA_OFF_OK")
                lekaDisabled = ok
            }
            return@withContext KioskTakeoverResult(
                rootApplied = false,
                deviceOwnerApplied = true,
                lekaStoppedAndDisabled = lekaDisabled,
                launcherSetToForm = true,
                bootAutoStartConfigured = true,
                detail = if (lekaDisabled) {
                    "ตั้ง FORM เป็น HOME Launcher ถาวร + ล็อก Kiosk (Device Owner) และปิดบริการ LEKA แล้ว"
                } else {
                    "ตั้ง FORM เป็น HOME Launcher ถาวร + ล็อก Kiosk ผ่านมาตรฐาน Android Device Owner แล้ว"
                },
            )
        }

        // 2. ZC-356 fallback path (rooted su 0 + persist.zc.*).
        if (!zcBoard) {
            return@withContext KioskTakeoverResult(
                rootApplied = false,
                deviceOwnerApplied = false,
                lekaStoppedAndDisabled = false,
                launcherSetToForm = false,
                bootAutoStartConfigured = false,
                detail = "ยังไม่ได้ตั้งสิทธิ์ Device Owner — กรุณารัน dpm set-device-owner หรือตั้ง FORM เป็น Home App ใน Settings",
            )
        }

        val disableCmds = installedLeka.joinToString("; ") { pkg ->
            "am force-stop $pkg 2>/dev/null; pm disable-user --user 0 $pkg 2>/dev/null"
        }
        val script = buildString {
            if (disableCmds.isNotEmpty()) {
                append(disableCmds)
                append("; ")
            }
            append("cmd package set-home-activity $FORM_HOME_COMPONENT 2>/dev/null")
            append("; setprop persist.zc.enableAutoOpenApp true 2>/dev/null")
            append("; setprop persist.zc.autoOpenAppName app.form.kiosk 2>/dev/null")
            append("; setprop persist.zc.autoOpenAppClazzName app.form.MainActivity 2>/dev/null")
            append("; setprop persist.sys.zcGuardEnable false 2>/dev/null")
            append("; setprop persist.sys.zcBootAutoEnable false 2>/dev/null")
            append("; echo FORM_TAKEOVER_OK")
        }

        val rootResult = shell.run(script)
        val ok = rootResult.first && rootResult.second.contains("FORM_TAKEOVER_OK")
        KioskTakeoverResult(
            rootApplied = ok,
            deviceOwnerApplied = false,
            lekaStoppedAndDisabled = ok && installedLeka.isNotEmpty(),
            launcherSetToForm = ok,
            bootAutoStartConfigured = ok,
            detail = if (ok) {
                if (installedLeka.isNotEmpty()) {
                    "ปิดบริการ LEKA ที่พบ + ตั้ง FORM เป็น Launcher หลักและเปิดอัตโนมัติ (Fallback บอร์ด ZC-356)"
                } else {
                    "ตั้ง FORM เป็น Launcher หลักและเปิดอัตโนมัติ (Fallback บอร์ด ZC-356)"
                }
            } else {
                "ไม่พบสิทธิ์ Device Owner หรือ su 0 (${rootResult.second.take(120)})"
            },
        )
    }

    suspend fun restoreLekaForSwitch(
        context: Context? = null,
        shell: ShellExecutor = DefaultSuShellExecutor,
        installedLekaProvider: () -> List<String> = {
            if (context != null) installedLekaPackages(context) else LEKA_PACKAGES
        },
    ): Boolean = withContext(Dispatchers.IO) {
        val targets = runCatching { installedLekaProvider() }.getOrDefault(emptyList())
        if (targets.isEmpty()) return@withContext false
        val script = buildString {
            targets.forEachIndexed { idx, pkg ->
                if (idx > 0) append("; ")
                append("pm enable $pkg 2>/dev/null")
            }
            append("; echo LEKA_ENABLED_OK")
        }
        val (ok, out) = shell.run(script)
        ok && out.contains("LEKA_ENABLED_OK")
    }

    suspend fun switchToFormAndClaimPorts(
        context: Context,
        container: FormAppContainer,
        onPortsReady: suspend () -> Unit = {},
        shell: ShellExecutor = DefaultSuShellExecutor,
    ): KioskFormHandoffResult = withContext(Dispatchers.IO) {
        container.settingsStore.update {
            it.copy(
                preferredOwner = PortOwnerApp.FORM,
                lockTaskModeEnabled = true,
            )
        }
        val takeover = claimKioskAsPrimary(context, shell)
        container.closeAllHardwareForHandoff()

        val scaleOk = container.scaleDevice.resetStandby()
        val biaOk = container.biaDevice.resetHandshake()
        onPortsReady()

        if ((takeover.deviceOwnerApplied || takeover.rootApplied) && scaleOk && biaOk) {
            container.soundManager.playMeasureFinished()
        } else if (!scaleOk || !biaOk) {
            container.soundManager.playHardwareError()
        }

        val summary = "${takeover.detail} | Scale: ${if (scaleOk) "OK" else "FAIL"} · BIA: ${if (biaOk) "OK" else "FAIL"}"
        KioskFormHandoffResult(
            takeover = takeover,
            scaleOk = scaleOk,
            biaOk = biaOk,
            summaryText = summary,
        )
    }

    suspend fun switchToLekaCleanly(
        container: FormAppContainer,
        context: Context? = null,
        shell: ShellExecutor = DefaultSuShellExecutor,
    ): Boolean {
        container.boardWatchdog.disarmForShutdown()
        container.music.stop()
        container.soundManager.stopEffect()
        container.settingsStore.update {
            it.copy(
                preferredOwner = PortOwnerApp.LEKA,
                lockTaskModeEnabled = false,
            )
        }
        if (context != null) {
            LockTaskController.clearPersistentHomeIfDeviceOwner(context)
        }
        container.closeAllHardwareForHandoff()
        return restoreLekaForSwitch(context = context, shell = shell)
    }
}
