package app.form.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AppSettings
import app.form.audio.LocalFormSound
import app.form.theme.FormColors
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner

@Composable
fun AdminResetTab(
    isEn: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onResetDefaults: () -> Unit,
    onLockAdmin: () -> Unit,
) {
    val sound = LocalFormSound.current
    var feedback by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        feedback?.let { FormWarningBanner(text = it) }

        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Admin Session" else "ล็อกแผงผู้ดูแล",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            FormSecondaryButton(
                text = if (isEn) "Lock Admin Now" else "ล็อกหน้าแอดมินตอนนี้",
                icon = FormIcons.Admin,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 54.dp,
                onClick = onLockAdmin,
            )
        }

        // Power & Night Dimming Schedule (full controls matching AppSettings)
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Idle Power & Night Schedule" else "ตั้งค่าพักจอ Idle & ตารางกลางคืน",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )

            Text(
                text = if (isEn) "Dim After: ${settings.dimTimeoutSec}s" else "หรี่หน้าจอหลังไม่มีคนแตะ: ${settings.dimTimeoutSec} วิ",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            OptionChipRow(
                options = listOf(60, 180, 300, 600),
                selected = settings.dimTimeoutSec,
                labelOf = { "${it}s" },
                onSelect = { sec ->
                    onUpdateSettings(settings.copy(dimTimeoutSec = sec, deepIdleTimeoutSec = maxOf(settings.deepIdleTimeoutSec, sec)))
                },
            )

            Text(
                text = if (isEn) "Dim Brightness: ${settings.dimBrightnessPct}%" else "ความสว่างช่วงพักจอ: ${settings.dimBrightnessPct}%",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            OptionChipRow(
                options = listOf(20, 50, 80),
                selected = settings.dimBrightnessPct,
                labelOf = { "$it%" },
                onSelect = { pct -> onUpdateSettings(settings.copy(dimBrightnessPct = pct)) },
            )

            Text(
                text = if (isEn) "Deep Idle After: ${settings.deepIdleTimeoutSec}s" else "เข้าโหมดหลับลึก (1%) หลัง: ${settings.deepIdleTimeoutSec} วิ",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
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

        // 2-step Settings Reset (keeps printers OFF by default)
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Reset App Preferences" else "คืนค่าตั้งค่าโรงงาน",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            Text(
                text = if (isEn) "Resets units, night schedule, and keeps 58mm/A4 printers OFF. Member records stay intact." else "คืนค่าหน่วยวัดและปิดเครื่องพิมพ์ 58mm/A4 เป็นค่าเริ่มต้น (ไม่ลบประวัติสมาชิก)",
                fontSize = 14.sp,
                color = FormColors.InkSecondary,
            )
            FormSecondaryButton(
                text = when {
                    confirmReset && isEn -> "Tap again: Confirm Settings Reset"
                    confirmReset -> "กดอีกครั้ง: ยืนยันรีเซ็ตตั้งค่า"
                    isEn -> "Reset Settings (2-step)"
                    else -> "รีเซ็ตการตั้งค่า (2 ขั้น)"
                },
                darkArmed = confirmReset,
                icon = FormIcons.Reset,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 60.dp,
                onClick = {
                    if (!confirmReset) {
                        sound.playUserError()
                        confirmReset = true
                    } else {
                        confirmReset = false
                        onResetDefaults()
                        sound.playMeasureFinished()
                        feedback = if (isEn) "Settings restored to defaults." else "คืนค่าเริ่มต้นเรียบร้อยแล้ว"
                    }
                },
            )
        }
    }
}
