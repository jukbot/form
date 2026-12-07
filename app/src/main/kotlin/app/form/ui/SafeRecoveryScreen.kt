package app.form.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.form.BuildConfig
import app.form.admin.AdminPinManager
import app.form.admin.BackupOpState
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.admin.AdminPinGateContent
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner

/**
 * Shown automatically when [app.form.power.KioskWatchdog] detects >3 crashes within 60 seconds,
 * preventing an infinite kiosk crash loop while gating sensitive staff actions (backup export,
 * Android Settings, crash-log clear) behind Admin PIN authentication.
 */
@Composable
fun SafeRecoveryScreen(
    isEn: Boolean,
    adminPinManager: AdminPinManager,
    recentCrashCount: Int,
    lastCrashLog: String?,
    backupOpState: BackupOpState,
    onRetryKiosk: () -> Unit,
    onExportBackup: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onClearCrashLog: () -> Unit,
) {
    var staffUnlocked by remember { mutableStateOf(adminPinManager.isSessionActive()) }
    var showPinGate by remember { mutableStateOf(false) }

    if (showPinGate && !staffUnlocked) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FormColors.CreamBg)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FormSecondaryButton(
                text = if (isEn) "← Back to Recovery" else "← กลับหน้ากู้คืนระบบ",
                onClick = { showPinGate = false },
                modifier = Modifier.fillMaxWidth(),
                minHeight = 52.dp,
            )
            Box(modifier = Modifier.weight(1f)) {
                AdminPinGateContent(
                    isEn = isEn,
                    adminPinManager = adminPinManager,
                    onUnlocked = {
                        staffUnlocked = true
                        showPinGate = false
                    },
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FormColors.CreamBg)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FormSurfaceCard(
            backgroundColor = FormColors.DangerSoft,
            cornerRadius = 24.dp,
            padding = PaddingValues(18.dp),
            borderStroke = BorderStroke(2.dp, FormColors.Danger),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(FormColors.Danger),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FormIcons.Warning,
                        contentDescription = null,
                        tint = FormColors.SurfaceWhite,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isEn) "Safe Recovery Mode" else "โหมดกู้คืนระบบฉุกเฉิน",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.Danger,
                    )
                    Text(
                        text = if (isEn) {
                            "FORM paused auto-start after $recentCrashCount crashes within 60s (v${BuildConfig.VERSION_NAME})."
                        } else {
                            "ระบบหยุดการเปิดอัตโนมัติชั่วคราวหลังพบข้อผิดพลาด $recentCrashCount ครั้งภายใน 60 วินาที (v${BuildConfig.VERSION_NAME})"
                        },
                        fontSize = 14.sp,
                        color = FormColors.CharcoalInk,
                    )
                }
            }
        }

        if (staffUnlocked) {
            when (backupOpState) {
                is BackupOpState.InProgress -> FormWarningBanner(
                    text = backupOpState.messageTh,
                    icon = FormIcons.Info,
                )
                is BackupOpState.ExportSuccess -> FormWarningBanner(
                    text = if (isEn) {
                        "Backup exported (${backupOpState.users} users, ${backupOpState.scans} scans). Recovery key: ${backupOpState.recoveryKey}"
                    } else {
                        "สำรองข้อมูลสำเร็จ (${backupOpState.users} ผู้ใช้, ${backupOpState.scans} รายการ) · Recovery Key: ${backupOpState.recoveryKey}"
                    },
                    icon = FormIcons.Check,
                )
                is BackupOpState.Error -> FormWarningBanner(
                    text = backupOpState.messageTh,
                    icon = FormIcons.Warning,
                )
                else -> Unit
            }
        }

        FormSurfaceCard(
            modifier = Modifier.weight(1f),
            cornerRadius = 22.dp,
            padding = PaddingValues(16.dp),
            borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isEn) "Recent Crash Trace (PII Scrubbed)" else "บันทึกล่าสุดของข้อผิดพลาด (ปิดบังเบอร์โทรแล้ว)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = "${BuildConfig.APPLICATION_ID}",
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    color = FormColors.InkMuted,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(FormColors.SurfaceMuted)
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = lastCrashLog ?: if (isEn) "No crash trace recorded." else "ไม่พบไฟล์บันทึกข้อผิดพลาด",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = FormColors.CharcoalInk,
                )
            }
        }

        FormPrimaryButton(
            text = if (isEn) "Reset Counter & Retry Kiosk" else "รีเซ็ตตัวนับและเปิด Kiosk อีกครั้ง",
            onClick = onRetryKiosk,
            icon = FormIcons.Check,
            minHeight = 68.dp,
        )

        if (!staffUnlocked) {
            FormSecondaryButton(
                text = if (isEn) "Unlock Staff Tools (Admin PIN)" else "ปลดล็อกเครื่องมือผู้ดูแล (ใส่รหัส PIN)",
                onClick = { showPinGate = true },
                icon = FormIcons.Admin,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 58.dp,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Export Backup" else "สำรองข้อมูลฉุกเฉิน",
                    onClick = onExportBackup,
                    modifier = Modifier.weight(1f),
                    minHeight = 58.dp,
                )
                FormSecondaryButton(
                    text = if (isEn) "Android Settings" else "ตั้งค่า Android",
                    onClick = onOpenAndroidSettings,
                    modifier = Modifier.weight(1f),
                    minHeight = 58.dp,
                )
            }

            if (lastCrashLog != null) {
                FormSecondaryButton(
                    text = if (isEn) "Clear Crash Log" else "ล้างบันทึกข้อผิดพลาด",
                    onClick = onClearCrashLog,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 52.dp,
                )
            }
        }
    }
}
