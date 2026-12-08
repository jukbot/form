package app.form.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AppSettings
import app.form.audio.BodyTypeEffect
import app.form.audio.LocalFormSound
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormVoiceCaptionBar
import kotlinx.coroutines.launch

@Composable
fun AdminAudioTab(
    isEn: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onAudioVolumePreview: (Int) -> Unit,
    onTestAudioPulse: suspend (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sound = LocalFormSound.current
    val sliderState = rememberSliderState(value = settings.audioVolumePct / 100f)
    LaunchedEffect(settings.audioVolumePct) {
        if (!sliderState.isDragging) {
            sliderState.value = settings.audioVolumePct / 100f
        }
    }
    val sliderPct = (sliderState.value * 100f).roundToInt().coerceIn(0, 100)
    var previewCaption by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Audio & Sound Effects" else "ตั้งค่าเสียงและเอฟเฟกต์",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )

            AdminSwitchRow(
                title = if (isEn) "Waiting Music During Measurement" else "เพลงบรรเลงขณะชั่งน้ำหนักและสแกน",
                subtitle = if (isEn) "Plays waiting music during weighing & BIA scan" else "เล่นเพลงระหว่างรอล็อกน้ำหนักและสแกน 8 จุด",
                checked = settings.bgmEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(bgmEnabled = it)) },
            )
            HorizontalDivider(color = FormColors.DividerWarm)
            AdminSwitchRow(
                title = if (isEn) "Alert Sounds" else "เสียง Alert เตือน",
                subtitle = if (isEn) "Weight lock, scan completed, hardware & error alerts" else "แจ้งเตือนเมื่อชั่งนิ่ง วัด BIA สำเร็จ หรือพบข้อผิดพลาด",
                checked = settings.alertSoundEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(alertSoundEnabled = it)) },
            )
            HorizontalDivider(color = FormColors.DividerWarm)
            AdminSwitchRow(
                title = if (isEn) "Button Feedback Sounds" else "เสียง Feedback ปุ่มกด",
                subtitle = if (isEn) "Tactile tap sound on buttons, tabs, and keypad" else "เสียงแตะปุ่มกด แท็บเมนู และแป้นตัวเลข",
                checked = settings.feedbackSoundEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(feedbackSoundEnabled = it)) },
            )
            HorizontalDivider(color = FormColors.DividerWarm)
            AdminSwitchRow(
                title = if (isEn) "Result Effect Sounds" else "เสียง Effect ผลลัพธ์",
                subtitle = if (isEn) "Playful reaction sound based on BIA body type" else "เสียงเอฟเฟกต์ตามประเภทรูปร่างหลังวัด BIA สำเร็จ",
                checked = settings.effectSoundEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(effectSoundEnabled = it)) },
            )
            HorizontalDivider(color = FormColors.DividerWarm)

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = if (isEn) "Master Volume" else "ระดับความดังเสียง",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = "$sliderPct%",
                        fontFamily = SpaceGrotesk,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
                Slider(
                    state = sliderState,
                    onValueChange = { frac ->
                        sliderState.value = frac
                        val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                        onAudioVolumePreview(pct)
                    },
                    onValueChangeFinished = {
                        val pct = (sliderState.value * 100f).roundToInt().coerceIn(0, 100)
                        if (pct != settings.audioVolumePct) {
                            onUpdateSettings(settings.copy(audioVolumePct = pct))
                        }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = FormColors.CharcoalInk,
                        activeTrackColor = FormColors.YellowPrimary,
                    ),
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormSecondaryButton(
                    text = if (isEn) "Test BGM" else "ทดสอบเพลงรอ",
                    modifier = Modifier.weight(1f),
                    minHeight = 52.dp,
                    onClick = {
                        previewCaption = if (isEn) "Playing waiting music preview..." else "กำลังทดสอบเพลงบรรเลงขณะรอวัด..."
                        scope.launch { onTestAudioPulse(isEn) }
                    },
                )
                FormSecondaryButton(
                    text = if (isEn) "Test Alert" else "ทดสอบ Alert",
                    modifier = Modifier.weight(1f),
                    minHeight = 52.dp,
                    onClick = {
                        previewCaption = if (isEn) "Played scan completed alert." else "เล่นเสียงแจ้งเตือนวัดสำเร็จแล้ว"
                        sound.playScanCompleted()
                    },
                )
                FormSecondaryButton(
                    text = if (isEn) "Test Effect" else "ทดสอบ Effect",
                    modifier = Modifier.weight(1f),
                    minHeight = 52.dp,
                    onClick = {
                        previewCaption = if (isEn) "Played body-type effect sound." else "เล่นเสียงเอฟเฟกต์ผลลัพธ์แล้ว"
                        sound.playBodyTypeEffect(BodyTypeEffect.AWW)
                    },
                )
            }

            previewCaption?.let { msg ->
                FormVoiceCaptionBar(text = msg)
            }
        }
    }
}
