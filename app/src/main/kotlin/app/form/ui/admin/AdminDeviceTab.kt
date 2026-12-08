package app.form.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.form.BuildConfig
import app.form.admin.AdminConsoleState
import app.form.admin.AdminController
import app.form.admin.AppSettings
import app.form.admin.DeviceHardwareInfo
import app.form.admin.PortOwnerApp
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.power.BoardWatchdogStatus
import app.form.power.KioskSystemController
import app.form.power.LockTaskAvailability
import app.form.power.LockTaskController
import app.form.power.LockTaskStatus
import app.form.power.PowerStatus
import app.form.power.PowerTier
import app.form.power.WatchdogRecoveryMode
import app.form.theme.FormColors
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.formOutlinedFieldColors
import kotlinx.coroutines.flow.StateFlow

@Composable
fun AdminDeviceTab(
    isEn: Boolean,
    controller: AdminController,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKgFlow: StateFlow<Double>,
    powerStatus: PowerStatus,
    lastCrashLog: String?,
    hostIntents: AdminHostIntents,
    onOpenChangePin: () -> Unit,
    boardWatchdogStatus: BoardWatchdogStatus = BoardWatchdogStatus(isReleaseBuild = !BuildConfig.DEBUG),
    lockTaskStatus: LockTaskStatus = LockTaskStatus(),
) {
    val console by controller.state.collectAsState()
    var showTareConfirm by remember { mutableStateOf(false) }
    var showMcuRestartConfirm by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lekaInstalled = remember(context) { KioskSystemController.isLekaInstalled(context) }
    val deviceModel = remember { DeviceHardwareInfo.currentDeviceModel() }
    val manufacturer = remember { DeviceHardwareInfo.currentManufacturer() }
    val androidSummary = remember { DeviceHardwareInfo.currentAndroidSummary() }
    val effectiveBmhFw = console.detectedBmhFw.trim().ifEmpty { settings.bmhFirmwareVersion.trim() }
    val reportHardwareTag = DeviceHardwareInfo.formatReportHardwareTag(deviceModel, effectiveBmhFw)

    LaunchedEffect(Unit) {
        controller.refreshDeviceProbe()
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        console.diagFeedback?.let { FormWarningBanner(text = it) }

        AdminGymIdentityCard(
            isEn = isEn,
            settings = settings,
            deviceModel = deviceModel,
            reportHardwareTag = reportHardwareTag,
            onSaveSettings = controller::updateSettings,
        )

        AdminPinSecurityCard(
            isEn = isEn,
            isDefaultPin = controller.adminPinManager.isDefaultPin(),
            onOpenChangePin = onOpenChangePin,
        )

        AdminPortHealthCard(
            isEn = isEn,
            settings = settings,
            standingOnScale = standingOnScale,
            liveWeightKgFlow = liveWeightKgFlow,
            console = console,
            onAutoDetectPorts = { controller.autoDetectSerialPorts(isEn) },
            onSavePorts = { scale, bia, thermal ->
                controller.saveSerialPorts(scale, bia, thermal, isEn)
            },
        )

        AdminElectrodeSelfTestCard(
            isEn = isEn,
            console = console,
            onRunSelfTest = { controller.runElectrodeSelfTest(liveWeightKgFlow.value, isEn) },
            onRequestTare = { showTareConfirm = true },
        )

        AdminPortHandoffCard(
            isEn = isEn,
            settings = settings,
            switchingToForm = console.switchingToForm,
            lockTaskStatus = lockTaskStatus,
            watchdogStatus = boardWatchdogStatus,
            lekaInstalled = lekaInstalled,
            onSwitchToForm = { controller.switchToForm(hostIntents.onSwitchToForm) },
            onSwitchToLeka = hostIntents.onSwitchToLeka,
            onToggleMaintenanceMode = { maintenanceOn ->
                controller.updateSettings(
                    settings.copy(
                        lockTaskModeEnabled = !maintenanceOn,
                        hardwareWatchdogEnabled = !maintenanceOn,
                    ),
                )
            },
            onExitToAndroid = hostIntents.onExitToAndroid,
            onOpenAndroidSettings = hostIntents.onOpenAndroidSettings,
        )

        AdminScaleBiaCommandsCard(
            isEn = isEn,
            rtcSyncing = console.rtcSyncing,
            mcuRestarting = console.mcuRestarting,
            onScaleStart = controller::sendScaleStart,
            onScaleStop = controller::sendScaleStop,
            onBiaHandshake = controller::runBiaHandshakeAndFw,
            onClockCheck = { controller.runClockCheck(isEn) },
            onRtcSync = { controller.runRtcSync(isEn) },
            onRequestMcuRestart = { showMcuRestartConfirm = true },
            onOpenHardwareHarness = hostIntents.onOpenHardwareHarness,
        )

        AdminPowerSaveCard(
            isEn = isEn,
            settings = settings,
            powerStatus = powerStatus,
            onUpdateSettings = controller::updateSettings,
        )

        AdminAboutDeviceCard(
            isEn = isEn,
            settings = settings,
            deviceModel = deviceModel,
            manufacturer = manufacturer,
            androidSummary = androidSummary,
            effectiveBmhFw = effectiveBmhFw,
            reportHardwareTag = reportHardwareTag,
            bmhFwReading = console.bmhFwReading,
            powerStatus = powerStatus,
            lastCrashLog = lastCrashLog,
            onReadBmhFw = { controller.readBiaFirmware(isEn) },
            onTestDim = { controller.forcePowerTier(PowerTier.DIM, "Admin test dim") },
            onWake = { controller.wakeDisplay("Admin wake") },
            onClearLastCrash = hostIntents.onClearLastCrash,
            onOpenAndroidSettings = hostIntents.onOpenAndroidSettings,
        )
    }

    if (showTareConfirm) {
        AdminTareConfirmDialog(
            isEn = isEn,
            settings = settings,
            standingOnScale = standingOnScale,
            liveWeightKgFlow = liveWeightKgFlow,
            tareRunning = console.tareRunning,
            onDismiss = { showTareConfirm = false },
            onConfirmTare = {
                controller.runScaleTare(isEn) { showTareConfirm = false }
            },
        )
    }

    if (showMcuRestartConfirm) {
        AdminMcuRestartConfirmDialog(
            isEn = isEn,
            settings = settings,
            standingOnScale = standingOnScale,
            liveWeightKgFlow = liveWeightKgFlow,
            mcuRestarting = console.mcuRestarting,
            onDismiss = { showMcuRestartConfirm = false },
            onConfirmRestart = {
                controller.runScaleMcuRestart(isEn) { showMcuRestartConfirm = false }
            },
        )
    }
}

@Composable
private fun AdminGymIdentityCard(
    isEn: Boolean,
    settings: AppSettings,
    deviceModel: String,
    reportHardwareTag: String,
    onSaveSettings: (AppSettings) -> Unit,
) {
    var gymNameDraft by remember(settings.gymName) { mutableStateOf(settings.gymName) }
    var branchNameDraft by remember(settings.branchName) { mutableStateOf(settings.branchName) }
    var kioskCodeDraft by remember(settings.kioskCode) { mutableStateOf(settings.kioskCode) }
    var identitySavedMsg by remember { mutableStateOf<String?>(null) }

    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Text(
            text = if (isEn) "Gym, Branch & Kiosk ID (Printed on Reports)" else "ชื่อยิม / ชื่อสาขา / รหัสตู้ (แสดงบนใบรายงาน)",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Text(
            text = if (isEn) {
                "Displayed on A4 report headers, footers, and 58mm thermal slips."
            } else {
                "แสดงที่หัวกระดาษ/ฟุตเตอร์รายงาน A4 และสลิป 58mm (เว้นว่างได้ถ้าไม่ต้องการแสดง)"
            },
            fontSize = 13.sp,
            color = FormColors.InkMuted,
        )
        OutlinedTextField(
            value = gymNameDraft,
            onValueChange = {
                gymNameDraft = it
                identitySavedMsg = null
            },
            label = { Text(if (isEn) "Gym / Studio Name" else "ชื่อยิม / ฟิตเนส") },
            placeholder = { Text(if (isEn) "e.g. FORM Fitness" else "เช่น FORM Fitness") },
            colors = formOutlinedFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = branchNameDraft,
            onValueChange = {
                branchNameDraft = it
                identitySavedMsg = null
            },
            label = { Text(if (isEn) "Branch Name (optional)" else "ชื่อสาขา (ถ้ามี)") },
            placeholder = { Text(if (isEn) "e.g. Ari Branch" else "เช่น สาขาอารีย์") },
            colors = formOutlinedFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = kioskCodeDraft,
            onValueChange = {
                kioskCodeDraft = it
                identitySavedMsg = null
            },
            label = { Text(if (isEn) "Kiosk ID / Machine Code (optional)" else "รหัสตู้ / รหัสเครื่อง (ถ้ามี)") },
            placeholder = { Text("A70-0142") },
            colors = formOutlinedFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val previewSettings = settings.copy(
            gymName = gymNameDraft,
            branchName = branchNameDraft,
            kioskCode = kioskCodeDraft,
        )
        val previewHeader = if (previewSettings.gymHeaderLabel.isNotEmpty()) {
            "FORM · ${previewSettings.gymHeaderLabel}"
        } else {
            "FORM"
        }
        Text(
            text = if (isEn) {
                "Preview -> Header: $previewHeader   |   Footer: $reportHardwareTag"
            } else {
                "ตัวอย่าง -> หัวกระดาษ: $previewHeader   |   ฟุตเตอร์: $reportHardwareTag"
            },
            fontSize = 13.sp,
            color = FormColors.InkSecondary,
            fontWeight = FontWeight.Medium,
        )
        identitySavedMsg?.let { msg ->
            Text(
                text = msg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.SuccessGreen,
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormPrimaryButton(
                text = if (isEn) "Save Settings" else "บันทึกการตั้งค่า",
                modifier = Modifier.weight(1.3f),
                minHeight = 56.dp,
                onClick = {
                    onSaveSettings(
                        settings.copy(
                            gymName = gymNameDraft.trim(),
                            branchName = branchNameDraft.trim(),
                            kioskCode = kioskCodeDraft.trim(),
                        ),
                    )
                    identitySavedMsg = if (isEn) "Settings saved." else "บันทึกการตั้งค่าแล้ว"
                },
            )
            FormSecondaryButton(
                text = if (isEn) "Reset" else "รีเซ็ต",
                icon = FormIcons.Reset,
                minHeight = 56.dp,
                onClick = {
                    gymNameDraft = deviceModel
                    branchNameDraft = ""
                    kioskCodeDraft = ""
                    onSaveSettings(settings.copy(gymName = deviceModel, branchName = "", kioskCode = ""))
                    identitySavedMsg = if (isEn) "Reset gym name to $deviceModel." else "รีเซ็ตชื่อยิมเป็น $deviceModel แล้ว"
                },
            )
        }
    }
}

@Composable
private fun AdminPinSecurityCard(
    isEn: Boolean,
    isDefaultPin: Boolean,
    onOpenChangePin: () -> Unit,
) {
    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Text(
            text = if (isEn) "Admin Security & PIN" else "รหัส PIN ผู้ดูแล",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Text(
            text = if (isDefaultPin) {
                if (isEn) "Using default PIN 0000 (recommended: set 6–8 digits)" else "ขณะนี้ยังใช้รหัสเริ่มต้น 0000 (แนะนำตั้งรหัส 6–8 หลัก)"
            } else {
                if (isEn) "Custom PBKDF2-encrypted Admin PIN is active" else "ตั้งรหัส PIN แบบเข้ารหัสเรียบร้อยแล้ว"
            },
            fontSize = 14.sp,
            color = FormColors.InkSecondary,
        )
        FormSecondaryButton(
            text = if (isEn) "Change Admin PIN" else "เปลี่ยนรหัส PIN",
            icon = FormIcons.Lock,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 56.dp,
            onClick = onOpenChangePin,
        )
    }
}

@Composable
private fun AdminPortHealthCard(
    isEn: Boolean,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKgFlow: StateFlow<Double>,
    console: AdminConsoleState,
    onAutoDetectPorts: () -> Unit,
    onSavePorts: (scalePort: String, biaPort: String, thermalPort: String) -> Unit,
) {
    val usbCount = console.usbPrinters.size
    var showPortConfig by remember { mutableStateOf(false) }
    var scaleDraft by remember(settings.effectiveScalePort) { mutableStateOf(settings.effectiveScalePort) }
    var biaDraft by remember(settings.effectiveBiaPort) { mutableStateOf(settings.effectiveBiaPort) }
    var thermalDraft by remember(settings.effectiveThermalPort) { mutableStateOf(settings.effectiveThermalPort) }

    val thermalDisplay = settings.effectiveThermalPort.ifBlank {
        if (isEn) "None" else "ไม่มี"
    }

    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isEn) "Live Hardware Ports" else "สถานะพอร์ตฮาร์ดแวร์สด",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
                modifier = Modifier.weight(1f),
            )
            FormSecondaryButton(
                text = if (showPortConfig) {
                    if (isEn) "Hide Setup" else "ซ่อนตั้งค่า"
                } else {
                    if (isEn) "Configure" else "ตั้งค่าพอร์ต"
                },
                minHeight = 40.dp,
                onClick = { showPortConfig = !showPortConfig },
            )
        }
        LiveScalePortHealthRow(
            isEn = isEn,
            settings = settings,
            standingOnScale = standingOnScale,
            liveWeightKgFlow = liveWeightKgFlow,
        )
        HorizontalDivider(color = FormColors.DividerWarm)
        PortHealthRow(
            title = if (isEn) "8-Point BIA (${settings.effectiveBiaPort})" else "โมดูลไขมัน 8 จุด (${settings.effectiveBiaPort})",
            detail = when (console.biaHandshakeOk) {
                true -> "AA 05 B0 00 A1 OK"
                false -> if (isEn) "No ACK" else "ไม่ตอบสนอง"
                null -> if (isEn) "38400 8N1 · tap test below" else "38400 8N1 · กดทดสอบด้านล่าง"
            },
            badge = when (console.biaHandshakeOk) {
                true -> "PASS"
                false -> "FAIL"
                null -> "IDLE"
            },
            highlight = console.biaHandshakeOk == true,
        )
        HorizontalDivider(color = FormColors.DividerWarm)
        PortHealthRow(
            title = if (isEn) "Printers (58mm / USB A4)" else "เครื่องพิมพ์ (58mm / USB A4)",
            detail = if (settings.hasThermalPort) {
                "$thermalDisplay=${if (console.thermalReady == true) "OK" else "N/A"} · USB A4=$usbCount"
            } else {
                "${if (isEn) "58mm=None" else "สลิป 58mm=ไม่มี"} · USB A4=$usbCount"
            },
            badge = if (console.thermalReady == true || usbCount > 0) "DETECTED" else "NONE",
            highlight = console.thermalReady == true || usbCount > 0,
        )

        if (showPortConfig) {
            HorizontalDivider(color = FormColors.YellowBorder, modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = if (isEn) {
                    "Serial Port Mapping (ZC-356 / Raspberry Pi 5 / USB-Serial)"
                } else {
                    "ตั้งค่าพอร์ต Serial (รองรับ ZC-356 / Pi 5 / USB-Serial)"
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            val detectedSummary = if (console.detectedSerialPorts.isEmpty()) {
                if (isEn) "Detected /dev/tty*: none" else "พอร์ตที่พบในเครื่อง: ไม่พบ"
            } else {
                val prefix = if (isEn) "Detected: " else "พอร์ตที่พบ: "
                prefix + console.detectedSerialPorts.take(8).joinToString(", ")
            }
            Text(
                text = detectedSummary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                color = FormColors.InkMuted,
            )
            OutlinedTextField(
                value = scaleDraft,
                onValueChange = { scaleDraft = it },
                label = { Text(if (isEn) "Scale Port (e.g. /dev/ttyS9 or /dev/ttyUSB0)" else "พอร์ตตาชั่ง (เช่น /dev/ttyS9 หรือ /dev/ttyUSB0)") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = biaDraft,
                onValueChange = { biaDraft = it },
                label = { Text(if (isEn) "BIA Port (e.g. /dev/ttyS7 or /dev/ttyUSB1)" else "พอร์ต BIA (เช่น /dev/ttyS7 หรือ /dev/ttyUSB1)") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = thermalDraft,
                onValueChange = { thermalDraft = it },
                label = { Text(if (isEn) "58mm Thermal Port (leave blank if not installed)" else "พอร์ตเครื่องพิมพ์ 58mm (เว้นว่าง = ไม่มีเครื่องพิมพ์สลิป)") },
                placeholder = { Text(if (isEn) "None" else "ไม่มีเครื่องพิมพ์สลิป") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormSecondaryButton(
                    text = if (isEn) "Auto-Detect" else "ตรวจจับอัตโนมัติ",
                    modifier = Modifier.weight(1f),
                    minHeight = 52.dp,
                    onClick = onAutoDetectPorts,
                )
                FormSecondaryButton(
                    text = if (isEn) "No 58mm" else "ไม่มี 58mm",
                    modifier = Modifier.weight(0.9f),
                    minHeight = 52.dp,
                    onClick = {
                        thermalDraft = ""
                        onSavePorts(scaleDraft, biaDraft, "")
                    },
                )
                FormPrimaryButton(
                    text = if (isEn) "Save" else "บันทึก",
                    modifier = Modifier.weight(0.9f),
                    minHeight = 52.dp,
                    onClick = { onSavePorts(scaleDraft, biaDraft, thermalDraft) },
                )
            }
        }
    }
}

@Composable
private fun AdminElectrodeSelfTestCard(
    isEn: Boolean,
    console: AdminConsoleState,
    onRunSelfTest: () -> Unit,
    onRequestTare: () -> Unit,
) {
    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Text(
            text = if (isEn) "4-Corner Electrode Self-Test" else "ทดสอบขั้วไฟฟ้า 4 จุด & ตั้งศูนย์",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val labels = if (isEn) {
                listOf("L Hand", "R Hand", "L Foot", "R Foot")
            } else {
                listOf("มือซ้าย", "มือขวา", "เท้าซ้าย", "เท้าขวา")
            }
            labels.forEach { label ->
                ElectrodeNodeBadge(
                    label = label,
                    state = console.electrodeStatus,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormPrimaryButton(
                text = if (console.selfTestRunning) {
                    if (isEn) "Testing..." else "กำลังทดสอบ..."
                } else {
                    if (isEn) "Run 4-Point Test" else "เริ่มทดสอบ 4 จุด"
                },
                enabled = !console.selfTestRunning,
                modifier = Modifier.weight(1.3f),
                minHeight = 56.dp,
                onClick = onRunSelfTest,
            )
            FormSecondaryButton(
                text = if (isEn) "Tare / Zero" else "ตั้งศูนย์ (DD)",
                modifier = Modifier.weight(1f),
                minHeight = 56.dp,
                onClick = onRequestTare,
            )
        }
    }
}

@Composable
private fun AdminPortHandoffCard(
    isEn: Boolean,
    settings: AppSettings,
    switchingToForm: Boolean,
    lockTaskStatus: LockTaskStatus,
    watchdogStatus: BoardWatchdogStatus,
    lekaInstalled: Boolean,
    onSwitchToForm: () -> Unit,
    onSwitchToLeka: () -> Unit,
    onToggleMaintenanceMode: (Boolean) -> Unit,
    onExitToAndroid: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
) {
    val isMaintenanceMode = !settings.hardwareWatchdogEnabled &&
        (!lockTaskStatus.canControlLockTask || !settings.lockTaskModeEnabled)

    val lockBadgeText = when {
        lockTaskStatus.availability == LockTaskAvailability.OS_UNSUPPORTED ->
            if (isEn) "OS UNSUPPORTED" else "OS ไม่รองรับ"
        lockTaskStatus.availability == LockTaskAvailability.NEEDS_DEVICE_OWNER ->
            if (isEn) "NEEDS DEVICE OWNER" else "ยังไม่ตั้ง Device Owner"
        isMaintenanceMode ->
            if (isEn) "MAINTENANCE" else "พักซ่อมบำรุง"
        lockTaskStatus.isActive ->
            if (isEn) "LOCKED" else "ล็อกอยู่"
        settings.preferredOwner != PortOwnerApp.FORM ->
            if (isEn) "PAUSED (LEKA)" else "พักชั่วคราว (LEKA)"
        else ->
            if (isEn) "READY (OFF)" else "พร้อมใช้ (ปิดอยู่)"
    }
    val lockBadgeBg = when {
        lockTaskStatus.isActive -> FormColors.YellowPrimary
        isMaintenanceMode || lockTaskStatus.availability == LockTaskAvailability.NEEDS_DEVICE_OWNER -> FormColors.YellowSoft
        else -> FormColors.CreamSoft
    }
    val lockBadgeColor = when {
        lockTaskStatus.isActive -> FormColors.SuccessGreen
        lockTaskStatus.availability == LockTaskAvailability.OS_UNSUPPORTED -> FormColors.InkMuted
        else -> FormColors.CharcoalInk
    }

    val wdBadgeText = when {
        isMaintenanceMode || !settings.hardwareWatchdogEnabled ->
            if (isEn) "MAINTENANCE" else "พักซ่อมบำรุง"
        !watchdogStatus.isReleaseBuild ->
            if (isEn) "DEBUG STANDBY" else "รอโหมด RELEASE"
        settings.preferredOwner != PortOwnerApp.FORM ->
            if (isEn) "PAUSED (LEKA)" else "พักชั่วคราว (LEKA)"
        watchdogStatus.isArmed ->
            if (isEn) "ARMED (RELEASE)" else "ทำงานอยู่ (RELEASE)"
        else -> "STANDBY"
    }
    val wdBadgeBg = when {
        watchdogStatus.isArmed -> FormColors.YellowPrimary
        isMaintenanceMode || (settings.hardwareWatchdogEnabled && !watchdogStatus.isReleaseBuild) -> FormColors.YellowSoft
        else -> FormColors.CreamSoft
    }
    val wdBadgeColor = when {
        watchdogStatus.isArmed -> FormColors.SuccessGreen
        else -> FormColors.CharcoalInk
    }

    FormSurfaceCard(
        cornerRadius = 22.dp,
        padding = PaddingValues(18.dp),
        borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
    ) {
        Text(
            text = when {
                lekaInstalled && isEn -> "Kiosk Mode, LockTask & Watchdog (FORM <-> LEKA)"
                lekaInstalled -> "โหมด Kiosk, LockTask & Watchdog (FORM <-> LEKA)"
                isEn -> "Kiosk Mode, LockTask & Watchdog"
                else -> "โหมด Kiosk, LockTask & Watchdog"
            },
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Text(
            text = when {
                lekaInstalled && isEn ->
                    "Active Owner: ${settings.preferredOwner.name} · Setting FORM disables LEKA services, sets Default Launcher & enables Kiosk Lock."
                lekaInstalled ->
                    "เจ้าของปัจจุบัน: ${settings.preferredOwner.name} · ปุ่มใช้ FORM จะหยุดและปิด LEKA ตั้งเป็น Launcher หลัก และเปิดล็อกหน้าจอ Kiosk"
                isEn ->
                    "Active Owner: ${settings.preferredOwner.name} · Sets FORM as permanent HOME Launcher & enables LockTask Kiosk Lock."
                else ->
                    "เจ้าของปัจจุบัน: ${settings.preferredOwner.name} · ปุ่มใช้ FORM จะตั้งเป็น HOME Launcher ถาวร และเปิดล็อกหน้าจอ Kiosk"
            },
            fontSize = 13.sp,
            color = FormColors.InkSecondary,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormPrimaryButton(
                text = when {
                    switchingToForm && isEn -> "Applying..."
                    switchingToForm -> "กำลังตั้งค่า..."
                    isEn -> "Use FORM as Primary"
                    else -> "ใช้ FORM เป็นแอพหลัก"
                },
                enabled = !switchingToForm,
                loading = switchingToForm,
                modifier = Modifier.weight(1.3f),
                minHeight = 60.dp,
                onClick = onSwitchToForm,
            )
            if (lekaInstalled) {
                FormSecondaryButton(
                    text = if (isEn) "Switch LEKA" else "สลับไป LEKA",
                    enabled = !switchingToForm,
                    modifier = Modifier.weight(0.9f),
                    minHeight = 60.dp,
                    onClick = onSwitchToLeka,
                )
            }
        }

        HorizontalDivider(color = FormColors.YellowBorder, modifier = Modifier.padding(vertical = 4.dp))

        AdminSwitchRow(
            title = if (isEn) "Maintenance Mode" else "โหมดซ่อมบำรุง (Maintenance Mode)",
            subtitle = if (isEn) {
                "Pauses LockTask Kiosk Lock and Freeze Watchdog together for safe servicing, updates, or ADB testing"
            } else {
                "พักทั้ง LockTask และ Watchdog พร้อมกัน เพื่อซ่อมบำรุง อัปเดตแอป หรือตั้งค่าเครื่องได้อย่างปลอดภัย"
            },
            checked = isMaintenanceMode,
            onCheckedChange = onToggleMaintenanceMode,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isEn) "Android LockTask" else "Android LockTask (ล็อกหน้าตู้)",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = lockBadgeText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = lockBadgeColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(lockBadgeBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        val lockDetailText = when (lockTaskStatus.availability) {
            LockTaskAvailability.OS_UNSUPPORTED -> if (isEn) {
                "OS check: Not supported on this ROM (missing device_admin). Using Launcher + Immersive mode."
            } else {
                "ตรวจ OS แล้ว: ROM นี้ไม่รองรับ Device Admin / LockTask — ใช้ Default Launcher + โหมดเต็มจอแทน"
            }
            LockTaskAvailability.NEEDS_DEVICE_OWNER -> if (isEn) {
                "OS check: Supported (API ${lockTaskStatus.apiLevel}), needs one-time Device Owner provisioning:"
            } else {
                "ตรวจ OS แล้ว: รองรับ (API ${lockTaskStatus.apiLevel}) แต่ยังไม่ได้ตั้ง Device Owner — รันคำสั่งนี้ครั้งเดียว:"
            }
            LockTaskAvailability.READY -> if (lockTaskStatus.isActive) {
                if (isEn) {
                    "Locked · Auto-pauses when opening Android Settings, Backup picker, or Print."
                } else {
                    "ล็อกอยู่ · พักการล็อกให้อัตโนมัติเมื่อเปิด Android Settings, สำรองข้อมูล หรือพิมพ์"
                }
            } else {
                if (isEn) {
                    "Device Owner ready · Turn OFF Maintenance Mode above to engage Kiosk Lock."
                } else {
                    "พร้อมใช้งาน (Device Owner) · ปิดโหมดซ่อมบำรุงด้านบนเพื่อล็อกหน้าตู้"
                }
            }
        }
        Text(
            text = lockDetailText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = FormColors.InkMuted,
        )

        if (lockTaskStatus.availability == LockTaskAvailability.NEEDS_DEVICE_OWNER) {
            Text(
                text = LockTaskController.PROVISION_ADB_COMMAND,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = FormColors.CharcoalInk,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(FormColors.CreamSoft)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isEn) "Android Freeze Watchdog" else "Watchdog มาตรฐาน Android",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = wdBadgeText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = wdBadgeColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(wdBadgeBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        val recoveryLabel = when (watchdogStatus.recoveryMode) {
            WatchdogRecoveryMode.DEVICE_OWNER_REBOOT ->
                if (isEn) "Device Owner Reboot" else "รีบูตเครื่อง (Device Owner)"
            WatchdogRecoveryMode.PROCESS_RESTART ->
                if (isEn) "App Restart + HOME" else "รีสตาร์ตแอป + HOME"
        }
        val kernelLabel = if (watchdogStatus.kernelWatchdogPresent) {
            if (isEn) "/dev/watchdog OK" else "พบ /dev/watchdog"
        } else {
            if (isEn) "no /dev/watchdog" else "ไม่พบ /dev/watchdog"
        }
        val wdDetailText = when {
            isMaintenanceMode || !settings.hardwareWatchdogEnabled -> if (isEn) {
                "Paused for maintenance · Recovery: $recoveryLabel · Kernel: $kernelLabel."
            } else {
                "พักการทำงานชั่วคราว (โหมดซ่อมบำรุง) · กู้คืน: $recoveryLabel · $kernelLabel"
            }
            !watchdogStatus.isReleaseBuild -> if (isEn) {
                "Debug build standby (never reboots during ADB) · Recovery: $recoveryLabel · $kernelLabel."
            } else {
                "โหมด Debug พักอัตโนมัติ (ไม่รบกวน ADB) · กู้คืน: $recoveryLabel · $kernelLabel"
            }
            watchdogStatus.isArmed -> if (isEn) {
                "UI ping every 5s (ok: ${watchdogStatus.feedCount}, freeze >30s) · $recoveryLabel · $kernelLabel."
            } else {
                "เช็ก UI ทุก 5 วิ (ปกติ: ${watchdogStatus.feedCount}, ค้าง >30 วิ) · $recoveryLabel · $kernelLabel"
            }
            else -> if (isEn) {
                "Auto-paused in background · Recovery: $recoveryLabel · $kernelLabel."
            } else {
                "พักอัตโนมัติเมื่ออยู่เบื้องหลัง · กู้คืน: $recoveryLabel · $kernelLabel"
            }
        }
        Text(
            text = wdDetailText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = FormColors.InkMuted,
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormSecondaryButton(
                text = if (isEn) "Exit to Android" else "ออกสู่หน้า Android",
                icon = FormIcons.ExitDoor,
                modifier = Modifier.weight(1.1f),
                minHeight = 52.dp,
                onClick = onExitToAndroid,
            )
            FormSecondaryButton(
                text = if (isEn) "Android Settings" else "ตั้งค่า Android",
                icon = FormIcons.Tune,
                modifier = Modifier.weight(1f),
                minHeight = 52.dp,
                onClick = onOpenAndroidSettings,
            )
        }
    }
}

@Composable
private fun AdminScaleBiaCommandsCard(
    isEn: Boolean,
    rtcSyncing: Boolean,
    mcuRestarting: Boolean,
    onScaleStart: () -> Unit,
    onScaleStop: () -> Unit,
    onBiaHandshake: () -> Unit,
    onClockCheck: () -> Unit,
    onRtcSync: () -> Unit,
    onRequestMcuRestart: () -> Unit,
    onOpenHardwareHarness: () -> Unit,
) {
    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Text(
            text = if (isEn) "Scale & BIA Quick Commands" else "คำสั่งตรวจสอบตาชั่ง & BIA",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormSecondaryButton(
                text = "Scale A3",
                modifier = Modifier.weight(1f),
                minHeight = 52.dp,
                onClick = onScaleStart,
            )
            FormSecondaryButton(
                text = "Scale 16",
                modifier = Modifier.weight(1f),
                minHeight = 52.dp,
                onClick = onScaleStop,
            )
            FormSecondaryButton(
                text = "BIA 0xB0",
                modifier = Modifier.weight(1f),
                minHeight = 52.dp,
                onClick = onBiaHandshake,
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormSecondaryButton(
                text = if (isEn) "Clock Check" else "เช็กนาฬิกาเครื่อง",
                modifier = Modifier.weight(1f),
                minHeight = 54.dp,
                onClick = onClockCheck,
            )
            FormSecondaryButton(
                text = when {
                    rtcSyncing && isEn -> "Syncing RTC..."
                    rtcSyncing -> "กำลังซิงก์ RTC..."
                    isEn -> "Sync Timestamp RTC"
                    else -> "ซิงก์เวลา RTC ลง MCU"
                },
                enabled = !rtcSyncing,
                modifier = Modifier.weight(1.2f),
                minHeight = 54.dp,
                onClick = onRtcSync,
            )
        }
        FormSecondaryButton(
            text = when {
                mcuRestarting && isEn -> "Resetting Scale MCU (00FF)..."
                mcuRestarting -> "กำลังรีเซ็ตบอร์ดชั่ง (00FF)..."
                isEn -> "Reset Scale MCU (00FF)"
                else -> "รีเซ็ตบอร์ดชั่ง (Reset Scale MCU · 00FF)"
            },
            icon = FormIcons.Reset,
            enabled = !mcuRestarting,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 54.dp,
            onClick = onRequestMcuRestart,
        )
        Text(
            text = if (isEn) {
                "Watchdog heartbeat (00EE) runs every 6s; auto-recovery sends 00FF if MCU stays silent >60s on an empty platform."
            } else {
                "ระบบส่ง heartbeat (00EE) ทุก 6 วิ และใช้ 00FF เป็น auto-recovery อัตโนมัติเมื่อบอร์ดชั่งเงียบเกิน 60 วิ (เฉพาะตอนแท่นว่าง)"
            },
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            color = FormColors.InkMuted,
        )
        FormSecondaryButton(
            text = if (isEn) "Open Hardware Harness" else "เปิด Hardware Harness",
            icon = FormIcons.Device,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 54.dp,
            onClick = onOpenHardwareHarness,
        )
    }
}

@Composable
private fun AdminPowerSaveCard(
    isEn: Boolean,
    settings: AppSettings,
    powerStatus: PowerStatus,
    onUpdateSettings: (AppSettings) -> Unit,
) {
    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isEn) "Display Power Save & Night Schedule" else "ประหยัดพลังงานหน้าจอ & ตารางกลางคืน",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(powerStatus.appliedBrightnessFraction * 100).toInt()}%",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (settings.dimTimeoutSec > 0) FormColors.YellowSoft else FormColors.CreamSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        PowerSaveTimeoutSelector(
            isEn = isEn,
            dimTimeoutSec = settings.dimTimeoutSec,
            dimBrightnessPct = settings.dimBrightnessPct,
            onSelectTimeoutSec = { sec ->
                onUpdateSettings(
                    settings.copy(
                        dimTimeoutSec = sec,
                        deepIdleTimeoutSec = if (sec > 0) maxOf(settings.deepIdleTimeoutSec, sec + 300) else settings.deepIdleTimeoutSec,
                    ),
                )
            },
        )

        Text(
            text = if (isEn) "Dim Brightness: ${settings.dimBrightnessPct}%" else "ความสว่างช่วงพักจอ: ${settings.dimBrightnessPct}%",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = FormColors.CharcoalInk,
        )
        OptionChipRow(
            options = listOf(20, 50, 80),
            selected = settings.dimBrightnessPct,
            labelOf = { "$it%" },
            onSelect = { pct -> onUpdateSettings(settings.copy(dimBrightnessPct = pct)) },
        )

        if (settings.dimTimeoutSec > 0) {
            Text(
                text = if (isEn) "Deep Idle (1%) After: ${settings.deepIdleTimeoutSec / 60} min" else "เข้าโหมดหลับลึก (1%) หลัง: ${settings.deepIdleTimeoutSec / 60} นาที",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = FormColors.CharcoalInk,
            )
            OptionChipRow(
                options = listOf(300, 600, 900, 1800),
                selected = settings.deepIdleTimeoutSec,
                labelOf = { "${it / 60}m" },
                onSelect = { sec -> onUpdateSettings(settings.copy(deepIdleTimeoutSec = sec)) },
            )

            AdminSwitchRow(
                title = if (isEn) "Night Deep-Idle (${settings.nightStartHour}:00–${settings.nightEndHour}:00)" else "โหมดกลางคืนอัตโนมัติ (${settings.nightStartHour}:00–${settings.nightEndHour}:00)",
                subtitle = if (isEn) "Dims to 1% automatically during closed hours" else "หรี่หน้าจอเหลือ 1% นอกเวลาเปิดให้บริการ",
                checked = settings.nightScheduleEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(nightScheduleEnabled = it)) },
            )

            if (settings.nightScheduleEnabled) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HourStepperBox(
                        label = if (isEn) "Start" else "เริ่ม",
                        hour = settings.nightStartHour,
                        onMinus = { onUpdateSettings(settings.copy(nightStartHour = (settings.nightStartHour + 23) % 24)) },
                        onPlus = { onUpdateSettings(settings.copy(nightStartHour = (settings.nightStartHour + 1) % 24)) },
                        modifier = Modifier.weight(1f),
                    )
                    HourStepperBox(
                        label = if (isEn) "End" else "สิ้นสุด",
                        hour = settings.nightEndHour,
                        onMinus = { onUpdateSettings(settings.copy(nightEndHour = (settings.nightEndHour + 23) % 24)) },
                        onPlus = { onUpdateSettings(settings.copy(nightEndHour = (settings.nightEndHour + 1) % 24)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminAboutDeviceCard(
    isEn: Boolean,
    settings: AppSettings,
    deviceModel: String,
    manufacturer: String,
    androidSummary: String,
    effectiveBmhFw: String,
    reportHardwareTag: String,
    bmhFwReading: Boolean,
    powerStatus: PowerStatus,
    lastCrashLog: String?,
    onReadBmhFw: () -> Unit,
    onTestDim: () -> Unit,
    onWake: () -> Unit,
    onClearLastCrash: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
) {
    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Text(
            text = if (isEn) "About Device & Hardware" else "เกี่ยวกับเครื่อง (About Device)",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        AboutInfoRow(
            label = if (isEn) "Device Model" else "ชื่อรุ่นเครื่อง",
            value = if (manufacturer.isNotBlank() && !deviceModel.contains(manufacturer, ignoreCase = true)) {
                "$deviceModel ($manufacturer)"
            } else {
                deviceModel
            },
        )
        HorizontalDivider(color = FormColors.DividerWarm)
        AboutInfoRow(
            label = if (isEn) "BIA Module" else "โมดูล BIA",
            value = "BMH05108 · 8-Point 20/100 kHz (/dev/ttyS7)",
        )
        HorizontalDivider(color = FormColors.DividerWarm)
        AboutInfoRow(
            label = if (isEn) "BMH05108 Firmware" else "เวอร์ชัน Firmware BMH05108",
            value = effectiveBmhFw.ifEmpty {
                if (isEn) "Not detected (tap Read FW)" else "ยังไม่ได้อ่าน (กดปุ่มอ่านด้านล่าง)"
            },
        )
        HorizontalDivider(color = FormColors.DividerWarm)
        AboutInfoRow(
            label = if (isEn) "Report Footer Tag" else "ป้ายรุ่นบนรายงาน A4 / สลิป",
            value = reportHardwareTag,
        )
        if (settings.kioskCodeTag.isNotEmpty()) {
            HorizontalDivider(color = FormColors.DividerWarm)
            AboutInfoRow(
                label = if (isEn) "Kiosk ID" else "รหัสตู้",
                value = settings.kioskCodeTag,
            )
        }
        HorizontalDivider(color = FormColors.DividerWarm)
        AboutInfoRow(
            label = if (isEn) "App & OS" else "แอป & ระบบปฏิบัติการ",
            value = "FORM v${BuildConfig.VERSION_NAME} · $androidSummary",
        )

        FormSecondaryButton(
            text = when {
                bmhFwReading && isEn -> "Reading BMH05108 FW (0xE0)..."
                bmhFwReading -> "กำลังอ่าน Firmware BMH05108 (0xE0)..."
                isEn -> "Read BMH05108 Firmware (0xE0)"
                else -> "อ่าน Firmware BMH05108 (0xE0)"
            },
            enabled = !bmhFwReading,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 52.dp,
            onClick = onReadBmhFw,
        )

        HorizontalDivider(color = FormColors.DividerWarm)
        Text(
            text = "${BuildConfig.APPLICATION_ID} · v${BuildConfig.VERSION_NAME}",
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = FormColors.InkMuted,
        )
        Text(
            text = if (powerStatus.dimTimeoutSec <= 0) {
                "Tier: ${powerStatus.tier.labelTh} · Brightness ${(powerStatus.appliedBrightnessFraction * 100).toInt()}% · Auto-Dim OFF"
            } else {
                "Tier: ${powerStatus.tier.labelTh} · Brightness ${(powerStatus.appliedBrightnessFraction * 100).toInt()}% · Dim ${powerStatus.dimTimeoutSec}s (${powerStatus.dimBrightnessPct}%) / Deep ${powerStatus.deepIdleTimeoutSec}s"
            },
            fontSize = 14.sp,
            color = FormColors.InkSecondary,
        )
        Text(
            text = "Last Wake: ${powerStatus.lastWakeLatencyMs?.let { "$it ms" } ?: "—"} (${powerStatus.lastWakeReason})",
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = FormColors.InkMuted,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormSecondaryButton(
                text = "Test Dim",
                modifier = Modifier.weight(1f),
                minHeight = 48.dp,
                onClick = onTestDim,
            )
            FormSecondaryButton(
                text = "Wake 100%",
                modifier = Modifier.weight(1f),
                minHeight = 48.dp,
                onClick = onWake,
            )
        }

        if (!lastCrashLog.isNullOrBlank()) {
            Text(
                text = lastCrashLog.take(350),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = FormColors.Danger,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(FormColors.DangerSoft)
                    .padding(10.dp),
            )
            FormSecondaryButton(
                text = if (isEn) "Clear Crash Log" else "ล้างบันทึก Crash Log",
                modifier = Modifier.fillMaxWidth(),
                minHeight = 48.dp,
                onClick = onClearLastCrash,
            )
        }

        FormSecondaryButton(
            text = if (isEn) "Open Android System Settings" else "เปิดการตั้งค่าระบบ Android",
            icon = FormIcons.Tune,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 56.dp,
            onClick = onOpenAndroidSettings,
        )
    }
}

@Composable
private fun LiveScalePortHealthRow(
    isEn: Boolean,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKgFlow: StateFlow<Double>,
) {
    val liveWeightKg by liveWeightKgFlow.collectAsState()
    PortHealthRow(
        title = if (isEn) "Weight Scale (${settings.effectiveScalePort})" else "แท่นชั่งน้ำหนัก (${settings.effectiveScalePort})",
        detail = if (standingOnScale) {
            "${if (isEn) "Standing" else "มีคนยืน"} · ${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)}"
        } else {
            "${if (isEn) "Idle" else "ว่าง"} · ${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)}"
        },
        badge = if (standingOnScale) "ACTIVE" else "READY",
        highlight = standingOnScale,
    )
}

@Composable
private fun AdminTareConfirmDialog(
    isEn: Boolean,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKgFlow: StateFlow<Double>,
    tareRunning: Boolean,
    onDismiss: () -> Unit,
    onConfirmTare: () -> Unit,
) {
    val liveWeightKg by liveWeightKgFlow.collectAsState()
    val sound = LocalFormSound.current
    LaunchedEffect(Unit) {
        sound.playUserError()
    }
    Dialog(
        onDismissRequest = { if (!tareRunning) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FormSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(20.dp),
            borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Warning,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = if (isEn) "Confirm Scale Tare / Zero" else "ยืนยันการตั้งศูนย์ตาชั่ง (Tare)",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            FormWarningBanner(
                text = if (isEn) {
                    "Please clear all weight and objects off the scale platform (nobody standing on it) before starting Tare / Zero."
                } else {
                    "กรุณาเคลียร์น้ำหนักและสิ่งของทั้งหมดออกจากแท่นชั่ง (ห้ามมีคนยืนบนแท่น) ก่อนเริ่มต้นตั้งศูนย์ Tare เพื่อป้องกันค่าน้ำหนักเพี้ยน"
                },
                icon = FormIcons.Warning,
            )

            if (standingOnScale || liveWeightKg >= 1.0) {
                Text(
                    text = if (isEn) {
                        "Current load detected: ${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)} — please step off first."
                    } else {
                        "ตรวจพบน้ำหนักบนแท่นขณะนี้: ${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)} — กรุณาลงจากแท่นก่อน"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FormColors.Danger,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Cancel" else "ยกเลิก",
                    enabled = !tareRunning,
                    modifier = Modifier.weight(1f),
                    minHeight = 56.dp,
                    onClick = onDismiss,
                )
                FormPrimaryButton(
                    text = if (isEn) "Start Tare (DD)" else "เริ่มตั้งศูนย์ (DD)",
                    loading = tareRunning,
                    icon = FormIcons.Check,
                    modifier = Modifier.weight(1.3f),
                    minHeight = 56.dp,
                    onClick = onConfirmTare,
                )
            }
        }
    }
}

@Composable
private fun AdminMcuRestartConfirmDialog(
    isEn: Boolean,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKgFlow: StateFlow<Double>,
    mcuRestarting: Boolean,
    onDismiss: () -> Unit,
    onConfirmRestart: () -> Unit,
) {
    val liveWeightKg by liveWeightKgFlow.collectAsState()
    val sound = LocalFormSound.current
    LaunchedEffect(Unit) {
        sound.playUserError()
    }
    Dialog(
        onDismissRequest = { if (!mcuRestarting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FormSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(20.dp),
            borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = FormIcons.WarningFilled,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = if (isEn) "Reset Scale MCU (00FF)?" else "ยืนยันรีเซ็ตบอร์ดชั่ง (00FF)?",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            FormWarningBanner(
                text = if (isEn) {
                    "Command 5AA5 06 83 1000 01 00FF performs a full software reboot of the A70 scale MCU (/dev/ttyS9).\n" +
                        "• Takes ~8–10 seconds to reboot & auto-zero (1 buzzer beep expected).\n" +
                        "• Platform MUST be completely empty — standing on it during reboot will zero-tare the load incorrectly."
                } else {
                    "คำสั่ง 5AA5 06 83 1000 01 00FF จะสั่งรีบูตบอร์ดชั่งน้ำหนัก A70 MCU (/dev/ttyS9) ใหม่ทั้งหมด (ใช้เมื่อตาชั่งค้างหรือไม่ตอบสนอง)\n" +
                        "• บอร์ดจะใช้เวลาบูตและตั้งศูนย์ใหม่ ~8–10 วินาที และมีเสียงติ๊ด 1 ครั้ง (ระหว่างนี้จะชั่งไม่ได้)\n" +
                        "• ห้ามมีคนยืนหรือมีของวางบนแท่นชั่ง มิฉะนั้นบอร์ดจะจำน้ำหนักนั้นเป็น 0.0 kg"
                },
                icon = FormIcons.Warning,
            )

            if (standingOnScale || liveWeightKg >= 1.0) {
                Text(
                    text = if (isEn) {
                        "Load detected on scale (${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)}) — step off before resetting!"
                    } else {
                        "ตรวจพบน้ำหนักบนแท่นขณะนี้ (${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)}) — กรุณาเคลียร์แท่นให้ว่างก่อนกดรีเซ็ต!"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.Danger,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Cancel" else "ยกเลิก",
                    enabled = !mcuRestarting,
                    modifier = Modifier.weight(1f),
                    minHeight = 56.dp,
                    onClick = onDismiss,
                )
                FormPrimaryButton(
                    text = if (isEn) "Reset MCU (00FF)" else "รีเซ็ตบอร์ดชั่ง (00FF)",
                    loading = mcuRestarting,
                    icon = FormIcons.Reset,
                    modifier = Modifier.weight(1.3f),
                    minHeight = 56.dp,
                    onClick = onConfirmRestart,
                )
            }
        }
    }
}
