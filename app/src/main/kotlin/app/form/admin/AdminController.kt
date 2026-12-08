package app.form.admin

import androidx.compose.runtime.Stable
import app.form.audio.FormSoundPlayer
import app.form.audio.NoOpFormSoundPlayer
import app.form.hal.BiaDevice
import app.form.hal.BiaEvent
import app.form.hal.ScaleDevice
import app.form.hal.SerialPortDiscovery
import app.form.hal.printer.EscPos58mmPrinter
import app.form.hal.printer.EscPosBandEncoder
import app.form.hal.printer.LanA4Printer
import app.form.hal.printer.UsbIppA4Printer
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.ScanHistoryRules
import app.form.model.ScanRepository
import app.form.power.PowerTier
import app.form.report.PreviewPageResult
import app.form.report.PrintOutcome
import app.form.report.PrintTarget
import app.form.report.ReportFileManager
import app.form.report.ReportPipeline
import app.form.report.ReportPrintCoordinator
import app.form.report.TestPrintSampleFactory
import app.form.session.ReportViewMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ElectrodeTestState {
    IDLE,
    TESTING,
    PASS,
    FAIL,
}

data class AdminUsbPrinterItem(
    val deviceName: String,
    val productName: String?,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean,
)

/**
 * Narrow hardware printer diagnostic seam used by [AdminController] so admin logic stays
 * unit-testable and `app.form.ui.admin` never imports concrete HAL printer classes.
 */
interface AdminPrinterDiagnostics {
    suspend fun isThermalAvailable(): Boolean
    suspend fun printThermalDiagnosticPattern(): Result<Long>
    fun discoverUsbPrinters(): List<AdminUsbPrinterItem>
    suspend fun probeUsbIpp(): Result<String>
    fun isValidLanHost(candidate: String): Boolean = LanA4Printer.isValidLanHost(candidate)
}

class DefaultAdminPrinterDiagnostics(
    private val thermalPrinter: EscPos58mmPrinter,
    private val usbA4Printer: UsbIppA4Printer,
) : AdminPrinterDiagnostics {
    override suspend fun isThermalAvailable(): Boolean = thermalPrinter.isAvailable()

    override suspend fun printThermalDiagnosticPattern(): Result<Long> {
        val rows = EscPosBandEncoder.buildDiagnosticTestRows()
        val job = EscPosBandEncoder.encodeMonochromeRows(rows, maxBandRows = 16)
        return thermalPrinter.printEncodedJob(job)
    }

    override fun discoverUsbPrinters(): List<AdminUsbPrinterItem> =
        usbA4Printer.discoverPrinters().map { p ->
            AdminUsbPrinterItem(
                deviceName = p.deviceName,
                productName = p.productName,
                vendorId = p.vendorId,
                productId = p.productId,
                hasPermission = p.hasPermission,
            )
        }

    override suspend fun probeUsbIpp(): Result<String> =
        usbA4Printer.probeAttributes().map { res ->
            "IPP ${res.httpStatusLine} · PDF=${res.supportsPdf}"
        }
}

data class AdminConsoleState(
    val thermalReady: Boolean? = null,
    val detectedSerialPorts: List<String> = emptyList(),
    val usbPrinters: List<AdminUsbPrinterItem> = emptyList(),
    val biaHandshakeOk: Boolean? = null,
    val detectedBmhFw: String = "",
    val bmhFwReading: Boolean = false,
    val electrodeStatus: ElectrodeTestState = ElectrodeTestState.IDLE,
    val selfTestRunning: Boolean = false,
    val switchingToForm: Boolean = false,
    val tareRunning: Boolean = false,
    val mcuRestarting: Boolean = false,
    val rtcSyncing: Boolean = false,
    val diagFeedback: String? = null,
    val printStatusText: String? = null,
    val printingSlip: Boolean = false,
    val printingA4: Boolean = false,
)

/**
 * Deep Admin operations module owning hardware probes, electrode self-tests, printer diagnostics,
 * RTC/clock checks, settings mutations, and atomic DB+report deletion behind one testable seam.
 */
@Stable
class AdminController(
    val adminPinManager: AdminPinManager,
    val repository: ScanRepository,
    val printCoordinator: ReportPrintCoordinator,
    val reportFileManager: ReportFileManager,
    private val scaleDevice: ScaleDevice,
    private val biaDevice: BiaDevice,
    private val printerDiagnostics: AdminPrinterDiagnostics,
    private val settingsProvider: () -> AppSettings,
    private val saveSettings: (AppSettings) -> Unit,
    private val scope: CoroutineScope,
    private val reportPipeline: ReportPipeline? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val sound: FormSoundPlayer = NoOpFormSoundPlayer,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val buildTimeMs: Long = 0L,
    private val cachedFirmwareProvider: () -> String? = { null },
    private val onPreviewVolume: (Int) -> Unit = {},
    private val onTestAudioPulse: suspend (Boolean) -> Unit = {},
    private val onForcePowerTier: (PowerTier, String) -> Unit = { _, _ -> },
    private val onWakeDisplay: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow(
        AdminConsoleState(
            detectedBmhFw = cachedFirmwareProvider() ?: settingsProvider().bmhFirmwareVersion,
        ),
    )
    val state: StateFlow<AdminConsoleState> = _state.asStateFlow()

    private var selfTestJob: Job? = null

    fun updateSettings(updated: AppSettings) {
        saveSettings(updated)
    }

    fun resetSettingsToDefault() {
        saveSettings(AppSettings())
    }

    fun previewAudioVolume(pct: Int) {
        onPreviewVolume(pct)
    }

    suspend fun testAudioPulse(isEn: Boolean) {
        onTestAudioPulse(isEn)
    }

    fun forcePowerTier(tier: PowerTier, reason: String) {
        onForcePowerTier(tier, reason)
    }

    fun wakeDisplay(reason: String) {
        onWakeDisplay(reason)
    }

    fun refreshDeviceProbe() {
        scope.launch {
            val thermal = withContext(ioDispatcher) { printerDiagnostics.isThermalAvailable() }
            val usb = withContext(ioDispatcher) { printerDiagnostics.discoverUsbPrinters() }
            val serialPorts = withContext(ioDispatcher) { SerialPortDiscovery.listAvailablePorts() }
            _state.update {
                it.copy(
                    thermalReady = thermal,
                    detectedSerialPorts = serialPorts,
                    usbPrinters = usb,
                    detectedBmhFw = cachedFirmwareProvider()
                        ?.takeIf { fw -> fw.isNotBlank() }
                        ?: it.detectedBmhFw.ifBlank { settingsProvider().bmhFirmwareVersion },
                )
            }
            val latest = settingsProvider()
            val currentFw = _state.value.detectedBmhFw.trim()
            if (latest.preferredOwner == PortOwnerApp.FORM && currentFw.isEmpty()) {
                val fw = withContext(ioDispatcher) { biaDevice.queryFirmwareVersion() }
                if (!fw.isNullOrBlank()) {
                    _state.update { it.copy(detectedBmhFw = fw) }
                    saveSettings(settingsProvider().copy(bmhFirmwareVersion = fw))
                }
            }
        }
    }

    fun autoDetectSerialPorts(isEn: Boolean) {
        scope.launch {
            val detected = withContext(ioDispatcher) { SerialPortDiscovery.autoDetect() }
            val cur = settingsProvider()
            val hasThermal = detected.thermalPortPath.isNotBlank()
            saveSettings(
                cur.copy(
                    scalePortPath = detected.scalePortPath,
                    biaPortPath = detected.biaPortPath,
                    thermalPortPath = detected.thermalPortPath,
                    enable58mmPrinter = if (hasThermal) cur.enable58mmPrinter else false,
                    autoPrint58mm = if (hasThermal) cur.autoPrint58mm else false,
                ),
            )
            val thermal = withContext(ioDispatcher) { printerDiagnostics.isThermalAvailable() }
            val thermalLabel = detected.thermalPortPath.ifBlank { if (isEn) "None" else "ไม่มี" }
            _state.update {
                it.copy(
                    thermalReady = thermal,
                    detectedSerialPorts = detected.availablePorts,
                    diagFeedback = if (isEn) {
                        "Auto-detected ports · Scale=${detected.scalePortPath}, BIA=${detected.biaPortPath}, 58mm=$thermalLabel (${detected.availablePorts.size} /dev/tty* found)"
                    } else {
                        "ตรวจจับพอร์ตอัตโนมัติแล้ว · ตาชั่ง=${detected.scalePortPath}, BIA=${detected.biaPortPath}, สลิป 58mm=$thermalLabel (พบ ${detected.availablePorts.size} พอร์ต)"
                    },
                )
            }
        }
    }

    fun saveSerialPorts(
        scalePort: String,
        biaPort: String,
        thermalPort: String,
        isEn: Boolean,
    ) {
        scope.launch {
            val cur = settingsProvider()
            val cleanScale = scalePort.trim().ifEmpty { cur.effectiveScalePort }
            val cleanBia = biaPort.trim().ifEmpty { cur.effectiveBiaPort }
            val cleanThermal = thermalPort.trim()
            val hasThermal = cleanThermal.isNotBlank()
            saveSettings(
                cur.copy(
                    scalePortPath = cleanScale,
                    biaPortPath = cleanBia,
                    thermalPortPath = cleanThermal,
                    enable58mmPrinter = if (hasThermal) cur.enable58mmPrinter else false,
                    autoPrint58mm = if (hasThermal) cur.autoPrint58mm else false,
                ),
            )
            val thermal = withContext(ioDispatcher) { printerDiagnostics.isThermalAvailable() }
            val thermalLabel = cleanThermal.ifBlank { if (isEn) "None" else "ไม่มี" }
            _state.update {
                it.copy(
                    thermalReady = thermal,
                    diagFeedback = if (isEn) {
                        "Saved serial ports · Scale=$cleanScale, BIA=$cleanBia, 58mm=$thermalLabel"
                    } else {
                        "บันทึกพอร์ตแล้ว · ตาชั่ง=$cleanScale, BIA=$cleanBia, สลิป 58mm=$thermalLabel"
                    },
                )
            }
        }
    }

    fun refreshUsbPrinters(isEn: Boolean, showFeedback: Boolean = true) {
        scope.launch {
            val usb = withContext(ioDispatcher) { printerDiagnostics.discoverUsbPrinters() }
            _state.update {
                it.copy(
                    usbPrinters = usb,
                    printStatusText = if (showFeedback) {
                        if (isEn) "Found ${usb.size} USB printer(s)" else "พบเครื่องพิมพ์ USB ${usb.size} เครื่อง"
                    } else {
                        it.printStatusText
                    },
                )
            }
        }
    }

    fun saveLanHost(rawHost: String, isEn: Boolean) {
        val candidate = rawHost.trim()
        if (candidate.isNotEmpty() && !printerDiagnostics.isValidLanHost(candidate)) {
            sound.playUserError()
            _state.update {
                it.copy(
                    printStatusText = if (isEn) {
                        "Invalid LAN IP / hostname (use IPv4 or clean hostname without http:// or paths)."
                    } else {
                        "รูปแบบ IP หรือ Hostname ไม่ถูกต้อง (ใส่เฉพาะ IP เช่น 192.168.1.50 โดยไม่ต้องมี http:// หรือ /)"
                    },
                )
            }
            return
        }
        saveSettings(settingsProvider().copy(lanA4Host = candidate))
        _state.update {
            it.copy(
                printStatusText = if (isEn) {
                    if (candidate.isEmpty()) "Cleared LAN A4 IP" else "Saved LAN A4 IP"
                } else {
                    if (candidate.isEmpty()) "ล้างค่า IP แล้ว" else "บันทึก IP แล้ว"
                },
            )
        }
    }

    fun lockUsbPrinter(printer: AdminUsbPrinterItem) {
        saveSettings(
            settingsProvider().copy(
                lockedUsbVendorId = printer.vendorId,
                lockedUsbProductId = printer.productId,
            ),
        )
        _state.update {
            it.copy(printStatusText = "Locked ${printer.productName ?: printer.deviceName}")
        }
    }

    fun clearUsbPrinterLock() {
        saveSettings(
            settingsProvider().copy(
                lockedUsbVendorId = null,
                lockedUsbProductId = null,
            ),
        )
    }

    fun probeUsbIpp() {
        if (_state.value.printingA4) return
        scope.launch {
            val res = withContext(ioDispatcher) { printerDiagnostics.probeUsbIpp() }
            res.fold(
                onSuccess = { summary ->
                    _state.update { it.copy(printStatusText = summary) }
                },
                onFailure = { e ->
                    sound.playHardwareError()
                    _state.update { it.copy(printStatusText = "IPP failed: ${e.message}") }
                },
            )
        }
    }

    fun runTestPrint(target: PrintTarget, isEn: Boolean) {
        val isSlip = target == PrintTarget.THERMAL_58MM
        if (isSlip && _state.value.printingSlip) return
        if (!isSlip && _state.value.printingA4) return
        scope.launch {
            _state.update {
                it.copy(
                    printingSlip = if (isSlip) true else it.printingSlip,
                    printingA4 = if (!isSlip) true else it.printingA4,
                    printStatusText = when {
                        isSlip && isEn -> "Sending sample 58mm slip..."
                        isSlip -> "กำลังส่งสลิปตัวอย่างไปที่ 58mm..."
                        isEn -> "Rendering & sending 2-page A4 test report..."
                        else -> "กำลังสร้างและส่งรายงาน A4 ตัวอย่าง 2 หน้า..."
                    },
                )
            }
            val outcome = try {
                printCoordinator.print(TestPrintSampleFactory.buildTestRequest(target))
            } finally {
                _state.update {
                    it.copy(
                        printingSlip = if (isSlip) false else it.printingSlip,
                        printingA4 = if (!isSlip) false else it.printingA4,
                    )
                }
            }
            val statusMsg = when (outcome) {
                is PrintOutcome.Printed -> {
                    sound.playMeasureFinished()
                    if (isSlip) {
                        if (isEn) "Test 58mm slip printed (${outcome.channel})" else "ทดสอบพิมพ์สลิป 58mm สำเร็จ (${outcome.channel})"
                    } else {
                        if (isEn) "Test A4 report printed (${outcome.channel})" else "ทดสอบพิมพ์รายงาน A4 สำเร็จ (${outcome.channel})"
                    }
                }
                is PrintOutcome.Failed -> {
                    sound.playHardwareError()
                    if (isSlip) {
                        if (isEn) "58mm test failed: ${outcome.reasonTh}" else "พิมพ์สลิป 58mm ไม่สำเร็จ: ${outcome.reasonTh}"
                    } else {
                        if (isEn) "A4 test failed: ${outcome.reasonTh}" else "พิมพ์ A4 ไม่สำเร็จ: ${outcome.reasonTh}"
                    }
                }
                is PrintOutcome.Disabled -> outcome.reasonTh
            }
            _state.update { it.copy(printStatusText = statusMsg) }
        }
    }

    fun runThermalHeadPattern(isEn: Boolean) {
        if (_state.value.printingSlip) return
        scope.launch {
            _state.update { it.copy(printingSlip = true) }
            try {
                val available = withContext(ioDispatcher) { printerDiagnostics.isThermalAvailable() }
                if (!available) {
                    sound.playHardwareError()
                    _state.update {
                        it.copy(
                            printStatusText = if (isEn) "58mm port /dev/ttyS5 unavailable." else "ไม่พบพอร์ต /dev/ttyS5",
                        )
                    }
                    return@launch
                }
                val res = withContext(ioDispatcher) { printerDiagnostics.printThermalDiagnosticPattern() }
                val msg = res.fold(
                    onSuccess = { ms ->
                        sound.playMeasureFinished()
                        "58mm pattern printed in ${ms}ms"
                    },
                    onFailure = { e ->
                        sound.playHardwareError()
                        "58mm error: ${e.message}"
                    },
                )
                _state.update { it.copy(printStatusText = msg) }
            } finally {
                _state.update { it.copy(printingSlip = false) }
            }
        }
    }

    fun runElectrodeSelfTest(liveWeightKg: Double, isEn: Boolean) {
        if (_state.value.selfTestRunning) return
        selfTestJob?.cancel()
        selfTestJob = scope.launch {
            _state.update {
                it.copy(
                    selfTestRunning = true,
                    electrodeStatus = ElectrodeTestState.TESTING,
                    diagFeedback = if (isEn) {
                        "Hold both handles + stand barefoot..."
                    } else {
                        "จับมือจับ 2 ข้าง + ยืนเท้าเปล่า เพื่อทดสอบวงจร..."
                    },
                )
            }
            try {
                val testWeight = liveWeightKg.takeIf { it >= 20.0 } ?: 65.0
                biaDevice.measure(Gender.MALE, 170, 30, testWeight)
                    .catch { e ->
                        sound.playHardwareError()
                        _state.update {
                            it.copy(
                                electrodeStatus = ElectrodeTestState.FAIL,
                                diagFeedback = "Self-test error: ${e.message}",
                            )
                        }
                    }
                    .collect { ev ->
                        when (ev) {
                            is BiaEvent.Status -> _state.update { it.copy(diagFeedback = ev.messageTh) }
                            is BiaEvent.Completed -> {
                                sound.playScanCompleted()
                                _state.update {
                                    it.copy(
                                        electrodeStatus = ElectrodeTestState.PASS,
                                        biaHandshakeOk = true,
                                        diagFeedback = if (isEn) {
                                            "All 4 electrodes passed!"
                                        } else {
                                            "ผ่านทุกจุด! รับค่า impedance 20kHz/100kHz สมบูรณ์"
                                        },
                                    )
                                }
                            }
                            is BiaEvent.Error -> {
                                sound.playHardwareError()
                                _state.update {
                                    it.copy(
                                        electrodeStatus = ElectrodeTestState.FAIL,
                                        diagFeedback = "FAIL (${ev.code}): ${ev.messageTh}",
                                    )
                                }
                            }
                            is BiaEvent.RawPacket -> Unit
                        }
                    }
            } finally {
                _state.update { it.copy(selfTestRunning = false) }
            }
        }
    }

    fun sendScaleStart() {
        scope.launch {
            val ok = withContext(ioDispatcher) { scaleDevice.startWeighing() }
            _state.update { it.copy(diagFeedback = "Scale start (A3): $ok") }
        }
    }

    fun sendScaleStop() {
        scope.launch {
            val ok = withContext(ioDispatcher) { scaleDevice.stopWeighing() }
            _state.update { it.copy(diagFeedback = "Scale stop (16): $ok") }
        }
    }

    fun runScaleTare(isEn: Boolean, onCompleted: () -> Unit) {
        if (_state.value.tareRunning) return
        scope.launch {
            _state.update { it.copy(tareRunning = true) }
            try {
                val ok = withContext(ioDispatcher) { scaleDevice.resetStandby() }
                if (ok) sound.playMeasureFinished() else sound.playHardwareError()
                _state.update {
                    it.copy(
                        diagFeedback = if (ok) {
                            if (isEn) "Scale reset/tare (DD) completed." else "ส่งคำสั่งตั้งศูนย์ตาชั่ง (DD) สำเร็จ"
                        } else {
                            if (isEn) "Scale reset/tare (DD) failed — check /dev/ttyS9." else "ส่งคำสั่งตั้งศูนย์ (DD) ไม่สำเร็จ — ตรวจสอบพอร์ต /dev/ttyS9"
                        },
                    )
                }
                onCompleted()
            } finally {
                _state.update { it.copy(tareRunning = false) }
            }
        }
    }

    fun runScaleMcuRestart(isEn: Boolean, onCompleted: () -> Unit) {
        if (_state.value.mcuRestarting) return
        scope.launch {
            _state.update { it.copy(mcuRestarting = true) }
            try {
                val ok = withContext(ioDispatcher) { scaleDevice.restartMcu() }
                if (ok) sound.playMeasureFinished() else sound.playHardwareError()
                _state.update {
                    it.copy(
                        diagFeedback = if (ok) {
                            if (isEn) {
                                "Sent Scale MCU reboot (00FF) — allow ~8–10s to restart & re-zero (1 beep expected)."
                            } else {
                                "ส่งคำสั่งรีเซ็ตบอร์ดชั่ง (00FF) แล้ว — รอบอร์ดบูตและตั้งศูนย์ใหม่ ~8–10 วินาที (จะมีเสียงติ๊ด 1 ครั้ง)"
                            }
                        } else {
                            if (isEn) {
                                "Scale MCU reboot (00FF) failed — check /dev/ttyS9."
                            } else {
                                "ส่งคำสั่งรีเซ็ตบอร์ดชั่ง (00FF) ไม่สำเร็จ — ตรวจสอบพอร์ต /dev/ttyS9"
                            }
                        },
                    )
                }
                onCompleted()
            } finally {
                _state.update { it.copy(mcuRestarting = false) }
            }
        }
    }

    fun runBiaHandshakeAndFw() {
        scope.launch {
            val ok = withContext(ioDispatcher) { biaDevice.resetHandshake() }
            _state.update { it.copy(biaHandshakeOk = ok) }
            if (ok) {
                val fw = withContext(ioDispatcher) { biaDevice.queryFirmwareVersion() }
                if (!fw.isNullOrBlank()) {
                    _state.update { it.copy(detectedBmhFw = fw) }
                    saveSettings(settingsProvider().copy(bmhFirmwareVersion = fw))
                }
                sound.playMeasureFinished()
                _state.update {
                    it.copy(
                        diagFeedback = if (!fw.isNullOrBlank()) {
                            "BIA Handshake PASS (AA 05 B0 00 A1) · FW $fw"
                        } else {
                            "BIA Handshake PASS (AA 05 B0 00 A1)"
                        },
                    )
                }
            } else {
                sound.playHardwareError()
                _state.update { it.copy(diagFeedback = "BIA Handshake FAILED") }
            }
        }
    }

    fun readBiaFirmware(isEn: Boolean) {
        if (_state.value.bmhFwReading) return
        scope.launch {
            _state.update { it.copy(bmhFwReading = true) }
            try {
                val fw = withContext(ioDispatcher) { biaDevice.queryFirmwareVersion() }
                if (!fw.isNullOrBlank()) {
                    _state.update {
                        it.copy(
                            detectedBmhFw = fw,
                            diagFeedback = if (isEn) {
                                "BMH05108 firmware detected: $fw"
                            } else {
                                "อ่านเวอร์ชัน Firmware BMH05108 สำเร็จ: $fw"
                            },
                        )
                    }
                    saveSettings(settingsProvider().copy(bmhFirmwareVersion = fw))
                } else {
                    _state.update {
                        it.copy(
                            diagFeedback = if (isEn) {
                                "BMH05108 did not reply to 0xE0 version query (check /dev/ttyS7)."
                            } else {
                                "BMH05108 ไม่ตอบกลับคำสั่ง 0xE0 (ตรวจสอบการเชื่อมต่อ /dev/ttyS7)"
                            },
                        )
                    }
                }
            } finally {
                _state.update { it.copy(bmhFwReading = false) }
            }
        }
    }

    fun switchToForm(onSwitchToForm: suspend () -> String) {
        if (_state.value.switchingToForm) return
        scope.launch {
            _state.update { it.copy(switchingToForm = true) }
            try {
                val summary = onSwitchToForm()
                _state.update { it.copy(diagFeedback = summary) }
            } finally {
                _state.update { it.copy(switchingToForm = false) }
            }
        }
    }

    suspend fun isClockSuspicious(): Boolean {
        val latestScanMs = runCatching { repository.getLatestScanEpochMs() }.getOrNull()
        return ScanHistoryRules.isClockSuspicious(
            nowEpochMs = clockMs(),
            buildTimeMs = buildTimeMs,
            latestScanEpochMs = latestScanMs,
        )
    }

    fun runClockCheck(isEn: Boolean) {
        scope.launch {
            val suspicious = isClockSuspicious()
            if (suspicious) sound.playSystemError()
            _state.update {
                it.copy(
                    diagFeedback = if (suspicious) {
                        if (isEn) {
                            "Clock warning: device time appears behind build or latest scan!"
                        } else {
                            "คำเตือน: เวลาเครื่องย้อนหลัง กรุณาตั้งวันที่/เวลาใหม่"
                        }
                    } else {
                        if (isEn) "Device clock looks healthy." else "นาฬิกาเครื่องปกติ"
                    },
                )
            }
        }
    }

    fun runRtcSync(isEn: Boolean) {
        if (_state.value.rtcSyncing) return
        scope.launch {
            _state.update { it.copy(rtcSyncing = true) }
            try {
                val suspicious = isClockSuspicious()
                if (suspicious) {
                    sound.playSystemError()
                    _state.update {
                        it.copy(
                            diagFeedback = if (isEn) {
                                "Android clock appears invalid. Fix date/time in Android Settings before syncing RTC."
                            } else {
                                "เวลา Android ผิดปกติ/ย้อนหลัง กรุณาตั้งวันที่และเวลาใน Android Settings ก่อนซิงก์ RTC"
                            },
                        )
                    }
                } else {
                    val now = clockMs()
                    val ok = withContext(ioDispatcher) { scaleDevice.syncRtc(now) }
                    val formatted = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(now))
                    if (ok) sound.playMeasureFinished() else sound.playHardwareError()
                    _state.update {
                        it.copy(
                            diagFeedback = if (ok) {
                                if (isEn) "MCU RTC synced: $formatted" else "ซิงก์เวลา RTC ลงบอร์ด MCU สำเร็จ: $formatted"
                            } else {
                                if (isEn) "MCU RTC sync failed — check /dev/ttyS9." else "ซิงก์เวลา RTC ไม่สำเร็จ — ตรวจสอบพอร์ต /dev/ttyS9"
                            },
                        )
                    }
                }
            } finally {
                _state.update { it.copy(rtcSyncing = false) }
            }
        }
    }

    suspend fun deleteScansWithReports(scanUuids: Collection<String>): Int {
        val now = clockMs()
        var deletedCount = 0
        scanUuids.forEach { id ->
            if (repository.deleteScan(id, now)) deletedCount++
        }
        return deletedCount
    }

    suspend fun deleteAllDataWithReports() {
        repository.deleteAllData(clockMs())
    }

    suspend fun renderAdminPreviewPage(
        scan: CanonicalScan,
        phoneNormalized: String?,
        pageIndex: Int,
        isEn: Boolean,
    ): Result<PreviewPageResult> {
        val pipeline = reportPipeline
            ?: return Result.failure(IllegalStateException("ReportPipeline is not configured"))
        return pipeline.renderPreviewPage(
            scan = scan,
            phoneNormalized = phoneNormalized,
            historyDesc = emptyList(),
            guidance = GuidanceEngine.evaluate(scan, null),
            viewMode = ReportViewMode.ADVANCED,
            pageIndex = pageIndex,
            preferSavedFile = true,
            isEn = isEn,
        )
    }

    fun clearPreviewCacheAsync() {
        val pipeline = reportPipeline ?: return
        scope.launch(ioDispatcher) { pipeline.clearPreviewCache() }
    }

    fun dispose() {
        selfTestJob?.cancel()
        selfTestJob = null
    }
}
