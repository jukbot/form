package app.form.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AppSettings
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormSurfaceCard

@Composable
fun AdminUnitsTab(
    isEn: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Display Measurement Units" else "หน่วยวัดที่แสดงบนจอและรายงาน",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            UnitOptionRow(
                title = if (isEn) "Metric (kg / cm)" else "เมตริก (kg / cm)",
                preview = "${UnitFormatter.formatWeight(68.4, UnitSystem.METRIC)} · ${UnitFormatter.formatHeight(172, UnitSystem.METRIC)}",
                selected = settings.unitSystem == UnitSystem.METRIC,
                onClick = { onUpdateSettings(settings.copy(unitSystem = UnitSystem.METRIC)) },
            )
            UnitOptionRow(
                title = if (isEn) "Imperial (lb / ft-in)" else "อิมพีเรียล (lb / ft-in)",
                preview = "${UnitFormatter.formatWeight(68.4, UnitSystem.IMPERIAL)} · ${UnitFormatter.formatHeight(172, UnitSystem.IMPERIAL)}",
                selected = settings.unitSystem == UnitSystem.IMPERIAL,
                onClick = { onUpdateSettings(settings.copy(unitSystem = UnitSystem.IMPERIAL)) },
            )
        }
    }
}

@Composable
fun AdminLanguageTab(
    isEn: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Default Kiosk Language" else "ภาษาเริ่มต้นของเครื่อง Kiosk",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            UnitOptionRow(
                title = "ภาษาไทย (Thai Default)",
                preview = "เช็กร่างกายใน 45 วินาที · PDPA ไทย พ.ศ. 2562",
                selected = !settings.isEnglish,
                onClick = { onUpdateSettings(settings.copy(languageCode = "th")) },
            )
            UnitOptionRow(
                title = "English (International)",
                preview = "Body check in 45 seconds · English kiosk prompts",
                selected = settings.isEnglish,
                onClick = { onUpdateSettings(settings.copy(languageCode = "en")) },
            )
        }
    }
}

@Composable
private fun UnitOptionRow(
    title: String,
    preview: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val sound = LocalFormSound.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) FormColors.YellowPrimary else FormColors.CreamSoft)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) FormColors.CharcoalInk else FormColors.YellowBorder, RoundedCornerShape(18.dp))
            .clickable {
                sound.playButtonTap()
                onClick()
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
            Text(preview, fontFamily = SpaceGrotesk, fontSize = 14.sp, color = FormColors.InkSecondary)
        }
        if (selected) {
            Icon(FormIcons.Check, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(26.dp))
        }
    }
}
