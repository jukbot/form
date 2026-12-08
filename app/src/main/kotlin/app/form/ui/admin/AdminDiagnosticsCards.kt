package app.form.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AdminConsoleState
import app.form.theme.FormColors
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard

@Composable
internal fun AdminElectrodeSelfTestCard(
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
internal fun AdminScaleBiaCommandsCard(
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
