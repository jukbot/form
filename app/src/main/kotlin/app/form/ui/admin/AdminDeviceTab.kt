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
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.power.PowerStatus
import app.form.power.PowerTier
import app.form.theme.FormColors
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.formOutlinedFieldColors

@Composable
fun AdminDeviceTab(
    isEn: Boolean,
    controller: AdminController,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKg: Double,
    powerStatus: PowerStatus,
    lastCrashLog: String?,
    hostIntents: AdminHostIntents,
    onOpenChangePin: () -> Unit,
) {
    val console by controller.state.collectAsState()
    var showTareConfirm by remember { mutableStateOf(false) }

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
            liveWeightKg = liveWeightKg,
            console = console,
        )

        AdminElectrodeSelfTestCard(
            isEn = isEn,
            console = console,
            onRunSelfTest = { controller.runElectrodeSelfTest(liveWeightKg, isEn) },
            onRequestTare = { showTareConfirm = true },
        )

        AdminPortHandoffCard(
            isEn = isEn,
            settings = settings,
            switchingToForm = console.switchingToForm,
            onSwitchToForm = { controller.switchToForm(hostIntents.onSwitchToForm) },
            onSwitchToLeka = hostIntents.onSwitchToLeka,
        )

        AdminScaleBiaCommandsCard(
            isEn = isEn,
            rtcSyncing = console.rtcSyncing,
            onScaleStart = controller::sendScaleStart,
            onScaleStop = controller::sendScaleStop,
            onBiaHandshake = controller::runBiaHandshakeAndFw,
            onClockCheck = { controller.runClockCheck(isEn) },
            onRtcSync = { controller.runRtcSync(isEn) },
            onOpenHardwareHarness = hostIntents.onOpenHardwareHarness,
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
            liveWeightKg = liveWeightKg,
            tareRunning = console.tareRunning,
            onDismiss = { showTareConfirm = false },
            onConfirmTare = {
                controller.runScaleTare(isEn) { showTareConfirm = false }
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
    liveWeightKg: Double,
    console: AdminConsoleState,
) {
    val usbCount = console.usbPrinters.size
    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
        Text(
            text = if (isEn) "Live Hardware Ports" else "สถานะพอร์ตฮาร์ดแวร์สด",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        PortHealthRow(
            title = if (isEn) "Weight Scale (/dev/ttyS9)" else "แท่นชั่งน้ำหนัก (/dev/ttyS9)",
            detail = if (standingOnScale) {
                "${if (isEn) "Standing" else "มีคนยืน"} · ${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)}"
            } else {
                "${if (isEn) "Idle" else "ว่าง"} · ${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)}"
            },
            badge = if (standingOnScale) "ACTIVE" else "READY",
            highlight = standingOnScale,
        )
        HorizontalDivider(color = FormColors.DividerWarm)
        PortHealthRow(
            title = if (isEn) "8-Point BIA (/dev/ttyS7)" else "โมดูลไขมัน 8 จุด (/dev/ttyS7)",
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
            detail = "/dev/ttyS5=${if (console.thermalReady == true) "OK" else "N/A"} · USB A4=$usbCount",
            badge = if (console.thermalReady == true || usbCount > 0) "DETECTED" else "NONE",
            highlight = console.thermalReady == true || usbCount > 0,
        )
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
    onSwitchToForm: () -> Unit,
    onSwitchToLeka: () -> Unit,
) {
    FormSurfaceCard(
        cornerRadius = 22.dp,
        padding = PaddingValues(18.dp),
        borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
    ) {
        Text(
            text = if (isEn) "Primary Kiosk App & Serial Ports" else "แอพหลัก & การควบคุมพอร์ต (FORM <-> LEKA)",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Text(
            text = if (isEn) {
                "Active Owner: ${settings.preferredOwner.name} · Setting FORM disables LEKA services, sets Default Launcher & auto-boot."
            } else {
                "เจ้าของปัจจุบัน: ${settings.preferredOwner.name} · ปุ่มใช้ FORM จะหยุดและปิด LEKA ตั้งเป็น Launcher หลัก และเปิดอัตโนมัติตอนเปิดเครื่อง"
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
            FormSecondaryButton(
                text = if (isEn) "Switch LEKA" else "สลับไป LEKA",
                enabled = !switchingToForm,
                modifier = Modifier.weight(0.9f),
                minHeight = 60.dp,
                onClick = onSwitchToLeka,
            )
        }
    }
}

@Composable
private fun AdminScaleBiaCommandsCard(
    isEn: Boolean,
    rtcSyncing: Boolean,
    onScaleStart: () -> Unit,
    onScaleStop: () -> Unit,
    onBiaHandshake: () -> Unit,
    onClockCheck: () -> Unit,
    onRtcSync: () -> Unit,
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
            text = if (isEn) "Open Hardware Harness" else "เปิด Hardware Harness",
            icon = FormIcons.Device,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 54.dp,
            onClick = onOpenHardwareHarness,
        )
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
            text = "Tier: ${powerStatus.tier.labelTh} · Brightness ${(powerStatus.appliedBrightnessFraction * 100).toInt()}% · Dim ${powerStatus.dimTimeoutSec}s / Deep ${powerStatus.deepIdleTimeoutSec}s",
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
private fun AdminTareConfirmDialog(
    isEn: Boolean,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKg: Double,
    tareRunning: Boolean,
    onDismiss: () -> Unit,
    onConfirmTare: () -> Unit,
) {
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
