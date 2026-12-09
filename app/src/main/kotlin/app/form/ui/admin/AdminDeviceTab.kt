package app.form.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import app.form.BuildConfig
import app.form.admin.AdminController
import app.form.admin.AppSettings
import app.form.admin.DeviceHardwareInfo
import app.form.power.BoardWatchdogStatus
import app.form.power.KioskSystemController
import app.form.power.LockTaskStatus
import app.form.power.PowerStatus
import app.form.power.PowerTier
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
        hostIntents.onRefreshLockTaskStatus().let {}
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
            onRequestDeviceOwner = hostIntents.onRequestDeviceOwner,
            onRefreshLockTaskStatus = hostIntents.onRefreshLockTaskStatus,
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
            onTestDim = { hostIntents.onForcePowerTier(PowerTier.DIM, "Admin test dim") },
            onWake = { hostIntents.onWakeDisplay("Admin wake") },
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
