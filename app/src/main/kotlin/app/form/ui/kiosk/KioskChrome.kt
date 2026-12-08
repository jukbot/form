package app.form.ui.kiosk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.model.PlausibilityOutcome
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormModalScrim
import app.form.ui.kit.FormNumericKeypad
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormVoiceCaptionBar
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.KeypadMode
import app.form.ui.kit.formOutlinedFieldColors

@Composable
fun KioskTopBar(
    isStandby: Boolean,
    stepNumber: Int,
    isEn: Boolean,
    isGuest: Boolean,
    isExistingMember: Boolean,
    onToggleLang: () -> Unit,
    onLogoSingleTap: () -> Unit,
    onOpenAdminSecret: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sound = LocalFormSound.current
    val tapTimestamps = remember { mutableStateListOf<Long>() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .padding(horizontal = 22.dp),
    ) {
        // Logo tap: 6 taps within 3s opens Admin gate; single tap acts as Home / Cancel.
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    sound.playButtonTap()
                    val now = System.currentTimeMillis()
                    tapTimestamps.removeAll { now - it >= 3_000L }
                    tapTimestamps.add(now)
                    if (tapTimestamps.size >= 6) {
                        tapTimestamps.clear()
                        onOpenAdminSecret()
                    } else {
                        onLogoSingleTap()
                    }
                }
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FormColors.YellowPrimary)
                    .border(2.5.dp, FormColors.CharcoalInk, RoundedCornerShape(10.dp)),
            )
            Text(
                text = "FORM",
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                letterSpacing = 2.sp,
                color = FormColors.CharcoalInk,
            )
        }

        if (isStandby) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(FormColors.SurfaceWhite)
                    .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(FormColors.CharcoalInk),
                )
                Text(
                    text = KioskCopy.readyBadge(isEn),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(FormColors.SurfaceWhite)
                    .border(2.dp, FormColors.CharcoalInk, CircleShape)
                    .clickable {
                        sound.playButtonTap()
                        onToggleLang()
                    }
                    .padding(start = 10.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Language,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier
                        .padding(end = 3.dp)
                        .size(24.dp),
                )
                LangChip(text = "ไทย", active = !isEn)
                LangChip(text = "EN", active = isEn)
            }
        } else {
            if (stepNumber in 1..5) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = KioskCopy.stepLabel(isEn, stepNumber),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.CharcoalInk,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 1..5) {
                            Box(
                                modifier = Modifier
                                    .size(width = 22.dp, height = 7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (i <= stepNumber) FormColors.CharcoalInk else FormColors.DividerWarm),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clip(CircleShape)
                    .background(FormColors.SurfaceWhite)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(FormIcons.Person, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(18.dp))
                Text(
                    text = KioskCopy.modeLabel(isEn, isGuest, isExistingMember),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FormColors.CharcoalInk,
                )
            }
        }
    }
}

@Composable
private fun LangChip(text: String, active: Boolean) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(if (active) FormColors.CharcoalInk else androidx.compose.ui.graphics.Color.Transparent)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) FormColors.YellowPrimary else FormColors.CharcoalInk,
        )
    }
}

@Composable
fun CancelMeasurementDialog(
    isEn: Boolean,
    onKeepMeasuring: () -> Unit,
    onConfirmCancel: () -> Unit,
) {
    val sound = LocalFormSound.current
    LaunchedEffect(Unit) {
        sound.playUserError()
    }
    FormModalScrim(
        scrimAlpha = 0.42f,
        contentAlignment = Alignment.Center,
        onDismiss = {
            sound.playButtonTap()
            onKeepMeasuring()
        },
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(28.dp),
            color = FormColors.SurfaceWhite,
            border = androidx.compose.foundation.BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(FormIcons.Warning, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(52.dp))
                Text(
                    text = if (isEn) "Cancel measurement?" else "ยกเลิกการวัด?",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = if (isEn) {
                        "This scan will be discarded and return to home."
                    } else {
                        "ผลที่กำลังวัดจะหายไป และกลับไปหน้าแรก"
                    },
                    fontSize = 18.sp,
                    color = FormColors.InkSecondary,
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FormSecondaryButton(
                        text = if (isEn) "Keep going" else "วัดต่อ",
                        onClick = onKeepMeasuring,
                        modifier = Modifier.weight(1f),
                    )
                    FormPrimaryButton(
                        text = if (isEn) "Cancel" else "ยกเลิก",
                        onClick = onConfirmCancel,
                        modifier = Modifier.weight(1f),
                        minHeight = 68.dp,
                    )
                }
            }
        }
    }
}

@Composable
fun NumericImeSheet(
    label: String,
    unit: String,
    minVal: Int,
    maxVal: Int,
    maxDigits: Int,
    initialValue: Int,
    isEn: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val sound = LocalFormSound.current
    var draft by remember { mutableStateOf("") }
    var invalidRange by remember { mutableStateOf(false) }

    FormModalScrim(
        scrimAlpha = 0.38f,
        contentAlignment = Alignment.BottomCenter,
        onDismiss = {
            sound.playButtonTap()
            onDismiss()
        },
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = FormColors.ImeTrayBg,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(FormColors.SurfaceWhite)
                        .border(2.5.dp, FormColors.CharcoalInk, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = FormColors.CharcoalInk)
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = draft.ifEmpty { initialValue.toString() },
                        style = FormNumericTypography.stepperValue,
                        color = if (draft.isEmpty()) FormColors.DisabledBorder else FormColors.CharcoalInk,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(unit, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                }

                val hint = if (invalidRange) {
                    if (isEn) "Allowed range: $minVal–$maxVal $unit" else "ใส่ได้ $minVal–$maxVal $unit ลองใหม่อีกครั้ง"
                } else {
                    if (isEn) "Range: $minVal–$maxVal $unit · Tap ✓" else "ช่วงที่ใช้ได้ $minVal–$maxVal $unit · กด ✓ เพื่อยืนยัน"
                }

                if (invalidRange) {
                    FormWarningBanner(text = hint)
                } else {
                    Text(hint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = FormColors.InkSecondary)
                }

                FormNumericKeypad(
                    mode = KeypadMode.IME,
                    onDigit = { ch ->
                        if (draft.length < maxDigits) {
                            draft = (draft + ch).trimStart('0').ifEmpty { "" }
                            invalidRange = false
                        }
                    },
                    onBackspace = {
                        if (draft.isNotEmpty()) draft = draft.dropLast(1)
                        invalidRange = false
                    },
                    onClearOrConfirm = {
                        if (draft.isEmpty()) {
                            onDismiss()
                        } else {
                            val parsed = draft.toIntOrNull()
                            if (parsed == null || parsed !in minVal..maxVal) {
                                sound.playUserError()
                                invalidRange = true
                            } else {
                                onConfirm(parsed)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun PlausibilityConfirmDialog(
    warning: PlausibilityOutcome.SuspiciousWeightJump,
    unitSystem: UnitSystem,
    isEn: Boolean,
    errorMessageTh: String?,
    onAcceptOverride: () -> Unit,
    onRebindPhone: (String) -> Unit,
) {
    val sound = LocalFormSound.current
    LaunchedEffect(Unit) {
        sound.playUserError()
    }
    var phone by remember { mutableStateOf("") }

    FormModalScrim(
        scrimAlpha = 0.45f,
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = FormColors.SurfaceWhite,
            border = androidx.compose.foundation.BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(FormIcons.Warning, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(34.dp))
                    Text(
                        text = if (isEn) "Large weight change detected" else "พบน้ำหนักเปลี่ยนแปลงผิดปกติ",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
                Text(
                    text = if (isEn) {
                        "Weight changed ${UnitFormatter.formatWeightDelta(warning.deltaKg, unitSystem)} in ${warning.daysBetween} days. Confirm this is you or switch phone number:"
                    } else {
                        "น้ำหนักเปลี่ยน ${UnitFormatter.formatWeightDelta(warning.deltaKg, unitSystem)} ภายใน ${warning.daysBetween} วัน ยืนยันว่าเป็นคุณเอง หรือเปลี่ยนเป็นเบอร์อื่น (คำนวณผลใหม่โดยไม่ต้องชั่งซ้ำ):"
                    },
                    fontSize = 16.sp,
                    color = FormColors.InkSecondary,
                )

                FormPrimaryButton(
                    text = if (isEn) "Confirm my measurement" else "ยืนยัน เป็นข้อมูลของฉัน",
                    onClick = onAcceptOverride,
                    icon = FormIcons.Check,
                    minHeight = 68.dp,
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(if (isEn) "Or enter another 10-digit phone" else "หรือกรอกเบอร์มือถืออื่น 10 หลัก") },
                    colors = formOutlinedFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                errorMessageTh?.let {
                    Text(it, color = FormColors.Danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                FormSecondaryButton(
                    text = if (isEn) "Switch phone & recalculate" else "ใช้เบอร์นี้และคำนวณผลใหม่",
                    onClick = { onRebindPhone(phone) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = phone.filter { it.isDigit() }.length >= 10,
                )
            }
        }
    }
}

@Composable
fun KioskErrorOverlay(
    spec: KioskErrorSpec,
    countdownSec: Int,
    isEn: Boolean,
    onPrimaryAction: () -> Unit,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FormColors.CreamBg),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
            color = FormColors.YellowPrimary,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(FormColors.SurfaceWhite)
                        .border(3.dp, FormColors.CharcoalInk, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (spec.isCountdown) {
                        Text(
                            text = countdownSec.toString(),
                            style = FormNumericTypography.countdownBig,
                            color = FormColors.CharcoalInk,
                        )
                    } else {
                        Icon(spec.icon, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(62.dp))
                    }
                }
                Text(
                    text = spec.title,
                    fontSize = 30.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = spec.message,
                fontSize = 23.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Medium,
                color = FormColors.CharcoalInk,
            )
            FormVoiceCaptionBar(text = "“${spec.voiceCaption}”")
            Spacer(Modifier.weight(1f))
            FormPrimaryButton(text = spec.primaryLabel, onClick = onPrimaryAction)
            if (spec.secondaryLabel != null && onSecondaryAction != null) {
                FormSecondaryButton(
                    text = spec.secondaryLabel,
                    onClick = onSecondaryAction,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isEn) "For staff: ${spec.code}" else "สำหรับเจ้าหน้าที่: ${spec.code}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.InkSecondary,
                )
                Text(
                    text = spec.signal,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = FormColors.InkSecondary,
                )
            }
        }
    }
}
