package app.form.power

import android.app.ActivityManager
import android.content.Context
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
)

data class KioskFormHandoffResult(
    val takeover: KioskTakeoverResult,
    val scaleOk: Boolean,
    val biaOk: Boolean,
    val summaryText: String,
)

/**
 * Manages kiosk takeover and FORM <-> LEKA hardware handoff on rooted ZC-356 hardware
 * behind a testable [ShellExecutor] seam with graceful non-root fallback.
 */
object KioskSystemController {

    val LEKA_PACKAGES: List<String> = listOf(
        "yzhua.guanggao",
        "yzhua.common.lekaapps",
        "com.yzhua.lang",
        "com.yzhua.lang2",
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

    suspend fun claimKioskAsPrimary(
        context: Context? = null,
        shell: ShellExecutor = DefaultSuShellExecutor,
    ): KioskTakeoverResult = withContext(Dispatchers.IO) {
        val am = runCatching { context?.applicationContext?.getSystemService(ActivityManager::class.java) }.getOrNull()
        for (pkg in LEKA_PACKAGES) {
            runCatching { am?.killBackgroundProcesses(pkg) }
        }

        val disableCmds = LEKA_PACKAGES.joinToString("; ") { pkg ->
            "am force-stop $pkg 2>/dev/null; pm disable-user --user 0 $pkg 2>/dev/null"
        }
        val script = buildString {
            append(disableCmds)
            append("; cmd package set-home-activity $FORM_HOME_COMPONENT 2>/dev/null")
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
            lekaStoppedAndDisabled = ok,
            launcherSetToForm = ok,
            bootAutoStartConfigured = ok,
            detail = if (ok) {
                "ปิดบริการ LEKA ทั้งหมด + ตั้ง FORM เป็น Launcher หลักและเปิดอัตโนมัติเมื่อเปิดเครื่องแล้ว"
            } else {
                "หยุด LEKA พื้นหลังแล้ว (ไม่พบสิทธิ์ su 0: ${rootResult.second.take(120)})"
            },
        )
    }

    suspend fun restoreLekaForSwitch(
        shell: ShellExecutor = DefaultSuShellExecutor,
    ): Boolean = withContext(Dispatchers.IO) {
        val script = buildString {
            LEKA_PACKAGES.forEachIndexed { idx, pkg ->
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
        container.settingsStore.update { it.copy(preferredOwner = PortOwnerApp.FORM) }
        val takeover = claimKioskAsPrimary(context, shell)
        container.closeAllHardwareForHandoff()

        val scaleOk = container.scaleDevice.resetStandby()
        val biaOk = container.biaDevice.resetHandshake()
        onPortsReady()

        if (takeover.rootApplied && scaleOk && biaOk) {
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
        shell: ShellExecutor = DefaultSuShellExecutor,
    ): Boolean {
        container.music.stop()
        container.soundManager.stopEffect()
        container.settingsStore.update { it.copy(preferredOwner = PortOwnerApp.LEKA) }
        container.closeAllHardwareForHandoff()
        return restoreLekaForSwitch(shell)
    }
}
