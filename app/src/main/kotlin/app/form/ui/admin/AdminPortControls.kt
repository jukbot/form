package app.form.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import app.form.admin.AdminConsoleState
import app.form.admin.AppSettings
import app.form.admin.PortOwnerApp
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.power.BoardWatchdogStatus
import app.form.power.LockTaskAvailability
import app.form.power.LockTaskController
import app.form.power.LockTaskStatus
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
internal fun AdminPortHealthCard(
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
internal fun AdminPortHandoffCard(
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
internal fun AdminTareConfirmDialog(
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
internal fun AdminMcuRestartConfirmDialog(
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
