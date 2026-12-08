package app.form.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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

@Composable
internal fun PowerSaveTimeoutSelector(
    isEn: Boolean,
    dimTimeoutSec: Int,
    dimBrightnessPct: Int,
    onSelectTimeoutSec: (Int) -> Unit,
) {
    val activeLabel = when {
        dimTimeoutSec <= 0 -> if (isEn) "Off (No Auto-Dim)" else "ปิด (ไม่ Auto-Dim)"
        dimTimeoutSec < 60 -> if (isEn) "${dimTimeoutSec}s" else "$dimTimeoutSec วิ"
        else -> {
            val mins = dimTimeoutSec / 60
            if (isEn) "$mins min" else "$mins นาที"
        }
    }
    Text(
        text = if (isEn) "Power Save Timeout: $activeLabel" else "Power Save Timeout (หรี่จออัตโนมัติ): $activeLabel",
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = FormColors.CharcoalInk,
    )
    Text(
        text = if (dimTimeoutSec <= 0) {
            if (isEn) {
                "Auto-dim is disabled — screen stays at 100% brightness continuously."
            } else {
                "ปิดการหรี่จออัตโนมัติ — หน้าจอจะสว่าง 100% ตลอดเวลา"
            }
        } else {
            if (isEn) {
                "Dims brightness to $dimBrightnessPct% after $activeLabel with nobody standing or touching the screen. Wakes to 100% instantly on touch or step-on."
            } else {
                "ลดความสว่างลงเหลือ $dimBrightnessPct% เมื่อไม่มีคนยืนหรือแตะจอครบ $activeLabel และสว่าง 100% ทันทีเมื่อแตะจอหรือขึ้นยืน"
            }
        },
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        color = FormColors.InkMuted,
    )
    OptionChipRow(
        options = listOf(60, 300, 900),
        selected = dimTimeoutSec,
        labelOf = { sec ->
            val mins = sec / 60
            if (isEn) "$mins min" else "$mins นาที"
        },
        onSelect = onSelectTimeoutSec,
    )
    OptionChipRow(
        options = listOf(1800, 3600, 0),
        selected = dimTimeoutSec,
        labelOf = { sec ->
            if (sec == 0) {
                if (isEn) "Off" else "ปิด"
            } else {
                val mins = sec / 60
                if (isEn) "$mins min" else "$mins นาที"
            }
        },
        onSelect = onSelectTimeoutSec,
    )
}
