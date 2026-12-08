package app.form.harness

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.form.admin.AppSettings
import app.form.audio.MeasureMusic
import app.form.hal.ScaleEvent
import app.form.hal.bia.Bmh05108Device
import app.form.hal.printer.EscPos58mmPrinter
import app.form.hal.printer.UsbIppA4Printer
import app.form.hal.scale.A70ScaleDevice
import app.form.model.UnitFormatter
import app.form.power.IdlePowerController
import app.form.power.KioskSystemController
import app.form.report.ReportPrintCoordinator
import app.form.session.ScanSessionController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch

@Composable
fun HardwareHarnessScreen(
    scaleDevice: A70ScaleDevice,
    biaDevice: Bmh05108Device,
    thermalPrinter: EscPos58mmPrinter,
    usbA4Printer: UsbIppA4Printer,
    powerController: IdlePowerController,
    settings: AppSettings,
    sessionController: ScanSessionController,
    printCoordinator: ReportPrintCoordinator,
    onRequestUsbPermission: () -> Unit,
    onSwitchToLeka: () -> Unit,
    music: MeasureMusic,
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }

    var biaRunning by remember { mutableStateOf(false) }

    // Elevator song channel for bench harness (independent from sessionController channel).
    var personOnScale by remember { mutableStateOf(false) }
    LaunchedEffect(personOnScale, biaRunning) {
        music.setChannelActive("harness", personOnScale || biaRunning)
    }

    // Shared Scale state (also drives Gate 1A-5 wake on 0063)
    var scaleRunning by remember { mutableStateOf(false) }
    var scaleStatus by remember { mutableStateOf("Idle (/dev/ttyS9)") }
    var liveWeightKg by remember { mutableDoubleStateOf(0.0) }
    val scaleLogs = remember { mutableStateListOf<LogEntry>() }
    var nextScaleLogId by remember { mutableLongStateOf(0L) }
    var scaleJob by remember { mutableStateOf<Job?>(null) }

    fun appendScaleLog(line: String) {
        scaleLogs.add(0, LogEntry(nextScaleLogId++, line))
        if (scaleLogs.size > 80) scaleLogs.removeAt(scaleLogs.lastIndex)
    }

    fun startScaleListener() {
        scaleJob?.cancel()
        scaleRunning = true
        scaleStatus = "Listening /dev/ttyS9 @ 19200..."
        scaleJob = scope.launch {
            scaleDevice.events()
                .onCompletion { cause ->
                    personOnScale = false
                    if (cause == null) {
                        scaleStatus = "Port released (/dev/ttyS9)"
                        scaleRunning = false
                    }
                }
                .catch { e ->
                    scaleStatus = "Error: ${e.message}"
                    scaleRunning = false
                }
                .collect { ev ->
                    when (ev) {
                        is ScaleEvent.StandOnDetected -> {
                            personOnScale = true
                            val ts = SystemClock.elapsedRealtime()
                            powerController.onUserActivity("UART 0063 Stand-On", ts)
                            scaleStatus = "Stand-On Detected (0063)"
                            appendScaleLog("[EVENT] Stand-On (0063)")
                        }
                        is ScaleEvent.WeighingInProgress -> {
                            scaleStatus = "Weighing in progress (0022)"
                            appendScaleLog("[EVENT] Weighing in progress")
                        }
                        is ScaleEvent.LiveWeight -> {
                            liveWeightKg = ev.weightKg
                            if (ev.weightKg == 0.0) personOnScale = false
                            scaleStatus = "Live: ${UnitFormatter.formatOneDecimal(ev.weightKg)} kg"
                        }
                        is ScaleEvent.WeightLocked -> {
                            liveWeightKg = ev.weightKg
                            val formatted = UnitFormatter.formatOneDecimal(ev.weightKg)
                            scaleStatus = "LOCKED: $formatted kg"
                            appendScaleLog("[EVENT] Weight Locked = $formatted kg")
                        }
                        is ScaleEvent.WeighingComplete -> {
                            liveWeightKg = ev.finalWeightKg
                            val formatted = UnitFormatter.formatOneDecimal(ev.finalWeightKg)
                            scaleStatus = "COMPLETE: $formatted kg"
                            appendScaleLog("[EVENT] Complete = $formatted kg")
                        }
                        is ScaleEvent.Countdown -> {
                            appendScaleLog("[COUNTDOWN] ${ev.seconds}s")
                        }
                        is ScaleEvent.RawFrame -> {
                            appendScaleLog("RX: ${ev.hex}")
                        }
                    }
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            scaleJob?.cancel()
            music.setChannelActive("harness", false)
        }
    }

    val ink = MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = ink,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("FORM — Phase 1 Harness", style = MaterialTheme.typography.headlineSmall, color = ink)
                    Text(
                        "Hardware Gates 1A-1..5 + Core Session & Admin",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val harnessContext = LocalContext.current
                if (remember(harnessContext) { KioskSystemController.isLekaInstalled(harnessContext) }) {
                    OutlinedButton(
                        onClick = onSwitchToLeka,
                        colors = harnessOutlinedButtonColors(),
                    ) {
                        Text("Switch to LEKA")
                    }
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp,
                contentColor = ink,
            ) {
                HarnessTab.entries.forEachIndexed { idx, tab ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = {
                            powerController.onUserActivity("Tab ${tab.label}")
                            selectedTab = idx
                        },
                        text = { Text(tab.label) },
                    )
                }
            }

            when (HarnessTab.entries[selectedTab]) {
                HarnessTab.SCALE -> ScaleGateTab(
                    scaleDevice = scaleDevice,
                    running = scaleRunning,
                    status = scaleStatus,
                    liveWeightKg = liveWeightKg,
                    logs = scaleLogs,
                    onStartListening = { startScaleListener() },
                    onStopListening = {
                        scaleJob?.cancel()
                        scaleRunning = false
                        scaleStatus = "Stopped"
                    },
                    onSendStart = {
                        scope.launch {
                            val ok = scaleDevice.startWeighing()
                            appendScaleLog("TX Start (A3) -> $ok")
                        }
                    },
                    onSendStop = {
                        scope.launch {
                            val ok = scaleDevice.stopWeighing()
                            appendScaleLog("TX Stop (16) -> $ok")
                        }
                    },
                    onSendReset = {
                        scope.launch {
                            val ok = scaleDevice.resetStandby()
                            appendScaleLog("TX Reset (DD) -> $ok")
                        }
                    },
                    onSendMcuRestart = {
                        scope.launch {
                            val ok = scaleDevice.restartMcu()
                            appendScaleLog("TX Reset MCU (00FF) -> $ok (wait ~8-10s)")
                        }
                    },
                )

                HarnessTab.BIA -> BiaGateTab(
                    scaleDevice = scaleDevice,
                    biaDevice = biaDevice,
                    defaultWeightKg = if (liveWeightKg > 10.0) liveWeightKg else 70.0,
                    isStandingOnScale = liveWeightKg >= 10.0,
                    onRunningChange = { biaRunning = it },
                )

                HarnessTab.THERMAL -> ThermalGateTab(
                    thermalPrinter = thermalPrinter,
                    printerEnabled = settings.enable58mmPrinter,
                )

                HarnessTab.USB_A4 -> UsbA4GateTab(
                    usbA4Printer = usbA4Printer,
                    printerEnabled = settings.enableA4Printer,
                    onRequestUsbPermission = onRequestUsbPermission,
                )

                HarnessTab.POWER -> PowerGateTab(
                    powerController = powerController,
                    scaleRunning = scaleRunning,
                    onEnsureScaleListening = { if (!scaleRunning) startScaleListener() },
                )

                HarnessTab.SESSION -> SessionDebugTab(
                    controller = sessionController,
                    printCoordinator = printCoordinator,
                    powerController = powerController,
                    settings = settings,
                )
            }
        }
    }
}
