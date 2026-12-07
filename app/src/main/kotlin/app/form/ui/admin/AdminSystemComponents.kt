package app.form.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AdminPinManager
import app.form.admin.ElectrodeTestState
import app.form.audio.LocalFormSound
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormToggleSwitch
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun OptionChipRow(
    options: List<Int>,
    selected: Int,
    labelOf: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    val sound = LocalFormSound.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { value ->
            val active = selected == value
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) FormColors.YellowPrimary else FormColors.CreamSoft)
                    .border(if (active) 2.dp else 1.dp, FormColors.CharcoalInk, RoundedCornerShape(12.dp))
                    .clickable {
                        sound.playButtonTap()
                        onSelect(value)
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(labelOf(value), fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
            }
        }
    }
}

@Composable
internal fun HourStepperBox(
    label: String,
    hour: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(FormColors.CreamSoft)
            .border(1.5.dp, FormColors.YellowBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FormSecondaryButton(text = "−", onClick = onMinus, minHeight = 40.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 12.sp, color = FormColors.InkMuted)
            Text(
                text = String.format(Locale.US, "%02d:00", hour),
                fontFamily = SpaceGrotesk,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
        }
        FormSecondaryButton(text = "+", onClick = onPlus, minHeight = 40.dp)
    }
}

@Composable
internal fun AboutInfoRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = FormColors.InkSecondary,
            modifier = Modifier.weight(0.46f),
        )
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
            modifier = Modifier.weight(0.54f),
        )
    }
}

@Composable
internal fun PortHealthRow(
    title: String,
    detail: String,
    badge: String,
    highlight: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
            Text(detail, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = FormColors.InkSecondary)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (highlight) FormColors.YellowPrimary else FormColors.SurfaceMuted)
                .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(badge, fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
        }
    }
}

@Composable
internal fun ElectrodeNodeBadge(
    label: String,
    state: ElectrodeTestState,
    modifier: Modifier = Modifier,
) {
    val bg = when (state) {
        ElectrodeTestState.PASS -> FormColors.YellowPrimary
        ElectrodeTestState.TESTING -> FormColors.YellowSoft
        ElectrodeTestState.FAIL -> FormColors.DangerSoft
        ElectrodeTestState.IDLE -> FormColors.CreamSoft
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val statusMark = when (state) {
            ElectrodeTestState.PASS -> "✓"
            ElectrodeTestState.TESTING -> "…"
            ElectrodeTestState.FAIL -> "✕"
            ElectrodeTestState.IDLE -> "•"
        }
        Text(statusMark, fontFamily = SpaceGrotesk, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
    }
}

@Composable
internal fun AdminSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) FormColors.CharcoalInk else FormColors.InkMuted,
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = FormColors.InkMuted,
            )
        }
        FormToggleSwitch(
            checked = checked,
            onCheckedChange = { want -> if (enabled) onCheckedChange(want) },
        )
    }
}

@Composable
internal fun rememberLockoutCountdownSec(adminPinManager: AdminPinManager): MutableIntState {
    val state = remember(adminPinManager) {
        mutableIntStateOf(((adminPinManager.currentLockoutRemainingMs() + 999L) / 1000L).toInt())
    }
    LaunchedEffect(state.intValue) {
        if (state.intValue > 0) {
            delay(1_000L)
            state.intValue -= 1
        }
    }
    return state
}

@Composable
internal fun AdminPinDotsCard(
    digitCount: Int,
    subtitle: String? = null,
) {
    val dotSlots = maxOf(6, digitCount)
    FormSurfaceCard(
        cornerRadius = 22.dp,
        padding = PaddingValues(vertical = 18.dp, horizontal = 16.dp),
        borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until dotSlots) {
                val filled = i < digitCount
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (filled) FormColors.CharcoalInk else FormColors.SurfaceMuted)
                        .border(2.dp, FormColors.CharcoalInk, CircleShape),
                )
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                fontFamily = SpaceGrotesk,
                fontSize = 13.sp,
                color = FormColors.InkMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}
