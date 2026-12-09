package app.form.ui.admin

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.runtime.rememberCoroutineScope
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
import app.form.admin.AdminConsoleState
import app.form.admin.AppSettings
import app.form.admin.PortOwnerApp
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.power.BoardWatchdogStatus
import app.form.power.DeviceOwnerProvisionOutcome
import app.form.power.DeviceOwnerProvisionResult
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
import kotlinx.coroutines.launch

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
    onRequestDeviceOwner: suspend () -> DeviceOwnerProvisionResult = {
        DeviceOwnerProvisionResult(DeviceOwnerProvisionOutcome.NO_ROOT)
    },
    onRefreshLockTaskStatus: () -> LockTaskStatus = { LockTaskStatus() },
) {
    val scope = rememberCoroutineScope()
    var requestingDeviceOwner by remember { mutableStateOf(false) }
    var adbModalResult by remember { mutableStateOf<DeviceOwnerProvisionResult?>(null) }
    var lockTaskNotice by remember { mutableStateOf<String?>(null) }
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
                lekaInstalled && isEn -> "Kiosk Lock & Auto-Recovery (FORM <-> LEKA)"
                lekaInstalled -> "ระบบล็อกหน้าตู้และการกู้คืน (FORM <-> LEKA)"
                isEn -> "Kiosk Lock & Auto-Recovery"
                else -> "ระบบล็อกหน้าตู้และการกู้คืน"
            },
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Text(
            text = when {
                lekaInstalled && isEn ->
                    "Active Primary App: ${settings.preferredOwner.name} · Setting FORM stops LEKA, sets the home screen & enables Kiosk Screen Lock."
                lekaInstalled ->
                    "แอปหลักปัจจุบัน: ${settings.preferredOwner.name} · ปุ่มใช้ FORM จะหยุด LEKA ตั้งเป็นหน้าจอหลัก และเปิดล็อกหน้าจอตู้"
                isEn ->
                    "Active Primary App: ${settings.preferredOwner.name} · Sets FORM as the permanent home screen and locks the kiosk screen."
                else ->
                    "แอปหลักปัจจุบัน: ${settings.preferredOwner.name} · ตั้ง FORM เป็นหน้าจอหลักถาวรและล็อกหน้าจอไม่ให้ผู้ใช้ออกจากแอป"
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
                "Temporarily pauses Kiosk Screen Lock and Freeze Auto-Recovery for safe servicing, updates, or setup"
            } else {
                "พักการล็อกหน้าจอและระบบกู้คืนเมื่อค้างชั่วคราว เพื่อให้ซ่อมบำรุง อัปเดตแอป หรือตั้งค่าเครื่องได้อย่างปลอดภัย"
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
                text = if (isEn) "Kiosk Screen Lock" else "ล็อกหน้าจอตู้ (Kiosk Lock)",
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
                "System-level kiosk lock is not supported on this ROM — using full-screen home launcher instead."
            } else {
                "เครื่องนี้ไม่รองรับการล็อกหน้าจอระดับระบบ — จะใช้โหมดเต็มจอและตั้งเป็นหน้าจอหลักแทน"
            }
            LockTaskAvailability.NEEDS_DEVICE_OWNER -> if (isEn) {
                "Supported on this device (API ${lockTaskStatus.apiLevel}), but Device Owner permission is not granted yet. Tap Request below or refresh after ADB."
            } else {
                "เครื่องนี้รองรับการล็อกหน้าจอ (API ${lockTaskStatus.apiLevel}) แต่ยังไม่ได้รับสิทธิ์ควบคุมเครื่อง (Device Owner) — กดขอสิทธิ์ด้านล่าง หรือรีเฟรชหลังรัน ADB"
            }
            LockTaskAvailability.READY -> if (lockTaskStatus.isActive) {
                if (isEn) {
                    "Screen locked · Automatically pauses when opening Android Settings, Backup picker, or Print."
                } else {
                    "ล็อกหน้าจออยู่ · จะปลดล็อกชั่วคราวให้อัตโนมัติเมื่อเปิดตั้งค่า Android, สำรองข้อมูล หรือพิมพ์"
                }
            } else {
                if (isEn) {
                    "Ready to lock · Turn OFF Maintenance Mode above to engage Kiosk Screen Lock."
                } else {
                    "พร้อมล็อกหน้าจอแล้ว · ปิดโหมดซ่อมบำรุงด้านบนเพื่อเริ่มล็อกหน้าตู้"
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FormPrimaryButton(
                    text = when {
                        requestingDeviceOwner && isEn -> "Requesting..."
                        requestingDeviceOwner -> "กำลังขอสิทธิ์..."
                        isEn -> "Request Device Owner"
                        else -> "ขอสิทธิ์ Device Owner"
                    },
                    icon = FormIcons.Shield,
                    enabled = !requestingDeviceOwner,
                    loading = requestingDeviceOwner,
                    modifier = Modifier.weight(1.35f),
                    minHeight = 52.dp,
                    fontSize = 15.sp,
                    iconSize = 20.dp,
                    onClick = {
                        if (requestingDeviceOwner) return@FormPrimaryButton
                        requestingDeviceOwner = true
                        lockTaskNotice = null
                        scope.launch {
                            val result = onRequestDeviceOwner()
                            requestingDeviceOwner = false
                            if (result.outcome == DeviceOwnerProvisionOutcome.PROVISIONED) {
                                lockTaskNotice = if (isEn) {
                                    "Device Owner permission granted."
                                } else {
                                    "ตั้งสิทธิ์ Device Owner สำเร็จแล้ว"
                                }
                            } else {
                                adbModalResult = result
                            }
                        }
                    },
                )
                FormSecondaryButton(
                    text = if (isEn) "Refresh" else "รีเฟรชสถานะ",
                    icon = FormIcons.Reset,
                    enabled = !requestingDeviceOwner,
                    modifier = Modifier.weight(0.95f),
                    minHeight = 52.dp,
                    fontSize = 15.sp,
                    iconSize = 20.dp,
                    onClick = {
                        val updated = onRefreshLockTaskStatus()
                        lockTaskNotice = when (updated.availability) {
                            LockTaskAvailability.READY -> if (isEn) {
                                "Status refreshed: Device Owner is ready."
                            } else {
                                "รีเฟรชแล้ว: พร้อมใช้งาน (Device Owner)"
                            }
                            LockTaskAvailability.NEEDS_DEVICE_OWNER -> if (isEn) {
                                "Status refreshed: Device Owner is not set yet."
                            } else {
                                "รีเฟรชแล้ว: ยังไม่ได้ตั้ง Device Owner"
                            }
                            LockTaskAvailability.OS_UNSUPPORTED -> if (isEn) {
                                "Status refreshed: OS does not support Device Admin."
                            } else {
                                "รีเฟรชแล้ว: OS ไม่รองรับ Device Admin"
                            }
                        }
                    },
                )
            }
        } else {
            FormSecondaryButton(
                text = if (isEn) "Refresh Lock Status" else "รีเฟรชสถานะการล็อก",
                icon = FormIcons.Reset,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 46.dp,
                fontSize = 14.5.sp,
                iconSize = 18.dp,
                onClick = {
                    val updated = onRefreshLockTaskStatus()
                    lockTaskNotice = when {
                        updated.isActive -> if (isEn) {
                            "Status refreshed: Kiosk screen lock is active."
                        } else {
                            "รีเฟรชแล้ว: ล็อกหน้าจอตู้ทำงานอยู่"
                        }
                        updated.availability == LockTaskAvailability.READY -> if (isEn) {
                            "Status refreshed: Ready to lock (Device Owner granted)."
                        } else {
                            "รีเฟรชแล้ว: พร้อมล็อกหน้าจอ (ได้รับสิทธิ์ Device Owner แล้ว)"
                        }
                        updated.availability == LockTaskAvailability.NEEDS_DEVICE_OWNER -> if (isEn) {
                            "Status refreshed: Needs Device Owner permission."
                        } else {
                            "รีเฟรชแล้ว: ยังไม่ได้รับสิทธิ์ Device Owner"
                        }
                        else -> if (isEn) {
                            "Status refreshed: Not supported on this ROM."
                        } else {
                            "รีเฟรชแล้ว: เครื่องนี้ไม่รองรับการล็อกระดับระบบ"
                        }
                    }
                },
            )
        }

        lockTaskNotice?.let { notice ->
            Text(
                text = notice,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (lockTaskStatus.availability == LockTaskAvailability.READY) {
                    FormColors.SuccessGreen
                } else {
                    FormColors.InkSecondary
                },
            )
        }

        adbModalResult?.let { modalResult ->
            DeviceOwnerAdbModal(
                isEn = isEn,
                result = modalResult,
                onRefreshStatus = {
                    val updated = onRefreshLockTaskStatus()
                    if (updated.availability == LockTaskAvailability.READY) {
                        adbModalResult = null
                        lockTaskNotice = if (isEn) {
                            "Device Owner detected and configured."
                        } else {
                            "ตรวจพบสิทธิ์ Device Owner และตั้งค่าเรียบร้อยแล้ว"
                        }
                    }
                    updated
                },
                onDismiss = { adbModalResult = null },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isEn) "Freeze Auto-Recovery" else "กู้คืนอัตโนมัติเมื่อค้าง (Watchdog)",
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
                if (isEn) "Auto Reboot" else "รีบูตเครื่องอัตโนมัติ"
            WatchdogRecoveryMode.PROCESS_RESTART ->
                if (isEn) "Auto App Restart" else "รีสตาร์ตแอปอัตโนมัติ"
        }
        val kernelLabel = if (watchdogStatus.kernelWatchdogPresent) {
            if (isEn) "/dev/watchdog OK" else "พบ /dev/watchdog"
        } else {
            if (isEn) "no /dev/watchdog" else "ไม่พบ /dev/watchdog"
        }
        val wdDetailText = when {
            isMaintenanceMode || !settings.hardwareWatchdogEnabled -> if (isEn) {
                "Paused for maintenance · Recovery: $recoveryLabel · $kernelLabel"
            } else {
                "พักการทำงานชั่วคราว (โหมดซ่อมบำรุง) · วิธีแก้เมื่อค้าง: $recoveryLabel · $kernelLabel"
            }
            !watchdogStatus.isReleaseBuild -> if (isEn) {
                "Standby in Debug build (never reboots during ADB) · Recovery: $recoveryLabel · $kernelLabel"
            } else {
                "พักอัตโนมัติในโหมดทดสอบ (Debug) · วิธีแก้เมื่อค้าง: $recoveryLabel · $kernelLabel"
            }
            watchdogStatus.isArmed -> if (isEn) {
                "Health check every 5s (ok: ${watchdogStatus.feedCount}, recovers if frozen >30s) · $recoveryLabel · $kernelLabel"
            } else {
                "ตรวจการทำงานทุก 5 วิ (ปกติ ${watchdogStatus.feedCount} ครั้ง, กู้คืนเมื่อค้าง >30 วิ) · $recoveryLabel · $kernelLabel"
            }
            else -> if (isEn) {
                "Auto-paused in background · Recovery: $recoveryLabel · $kernelLabel"
            } else {
                "พักอัตโนมัติเมื่อแอปอยู่เบื้องหลัง · วิธีแก้เมื่อค้าง: $recoveryLabel · $kernelLabel"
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

@Composable
private fun DeviceOwnerAdbModal(
    isEn: Boolean,
    result: DeviceOwnerProvisionResult,
    onRefreshStatus: () -> LockTaskStatus,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    var refreshFeedback by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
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
                    imageVector = FormIcons.Shield,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = if (isEn) "Provision Device Owner via ADB" else "ตั้งค่า Device Owner ผ่าน ADB",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            val reasonText = when (result.outcome) {
                DeviceOwnerProvisionOutcome.NO_ROOT -> if (isEn) {
                    "Root access (su) is not available on this device, so the app cannot grant Device Owner directly. Connect ADB and run the command below once:"
                } else {
                    "เครื่องนี้ไม่มีสิทธิ์ Root (su) จึงไม่สามารถตั้งค่าจากในแอปได้โดยตรง กรุณาเชื่อมต่อ ADB แล้วรันคำสั่งด้านล่างครั้งเดียว:"
                }
                DeviceOwnerProvisionOutcome.REJECTED_BY_OS -> if (isEn) {
                    "Root ran dpm, but Android rejected provisioning (usually due to existing accounts/users or another Device Owner). Remove accounts first or run via ADB:"
                } else {
                    "รันคำสั่งผ่าน Root แล้วแต่ Android ปฏิเสธ (มักเกิดจากมีบัญชีผู้ใช้ค้างในเครื่อง หรือมี Device Owner เดิมอยู่) กรุณาลบบัญชีออกก่อนแล้วรันคำสั่งด้านล่าง:"
                }
                DeviceOwnerProvisionOutcome.PROVISIONED -> ""
            }
            if (reasonText.isNotEmpty()) {
                Text(
                    text = reasonText,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = FormColors.InkSecondary,
                )
            }

            if (result.outcome == DeviceOwnerProvisionOutcome.REJECTED_BY_OS && result.detail.isNotBlank()) {
                FormWarningBanner(text = result.detail)
            }

            Text(
                text = LockTaskController.PROVISION_ADB_COMMAND,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = FormColors.CharcoalInk,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(FormColors.CreamSoft)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )

            Text(
                text = if (isEn) {
                    "Note: Remove all accounts in Android Settings > Accounts before running this command. Once done, tap Refresh Status below."
                } else {
                    "หมายเหตุ: ต้องลบบัญชีทั้งหมดใน Settings > Accounts ออกก่อนรันคำสั่ง เมื่อรันเสร็จแล้วกด \"รีเฟรชสถานะ\" ด้านล่าง"
                },
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = FormColors.InkMuted,
            )

            refreshFeedback?.let { feedback ->
                Text(
                    text = feedback,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = FormColors.Danger,
                )
            }

            FormSecondaryButton(
                text = when {
                    copied && isEn -> "Copied ADB Command"
                    copied -> "คัดลอกคำสั่งแล้ว"
                    isEn -> "Copy Command"
                    else -> "คัดลอกคำสั่ง"
                },
                icon = if (copied) FormIcons.Check else null,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 48.dp,
                fontSize = 15.sp,
                iconSize = 18.dp,
                onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(
                        ClipData.newPlainText("ADB Command", LockTaskController.PROVISION_ADB_COMMAND),
                    )
                    copied = true
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Close" else "ปิด",
                    modifier = Modifier.weight(0.9f),
                    minHeight = 54.dp,
                    fontSize = 15.sp,
                    onClick = onDismiss,
                )
                FormPrimaryButton(
                    text = if (isEn) "Refresh Status" else "รีเฟรชสถานะ",
                    icon = FormIcons.Reset,
                    modifier = Modifier.weight(1.3f),
                    minHeight = 54.dp,
                    fontSize = 15.sp,
                    iconSize = 20.dp,
                    onClick = {
                        val updated = onRefreshStatus()
                        if (updated.availability != LockTaskAvailability.READY) {
                            refreshFeedback = if (isEn) {
                                "Still not provisioned as Device Owner yet."
                            } else {
                                "ยังไม่พบสิทธิ์ Device Owner — กรุณารันคำสั่ง ADB แล้วลองรีเฟรชอีกครั้ง"
                            }
                        }
                    },
                )
            }
        }
    }
}
