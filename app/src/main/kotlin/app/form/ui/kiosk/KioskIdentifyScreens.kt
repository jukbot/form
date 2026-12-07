package app.form.ui.kiosk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.model.Gender
import app.form.model.PhoneNormalizer
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.model.UserProfile
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormNumericKeypad
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormVoiceCaptionBar
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.KeypadMode
import app.form.ui.kit.drawDashedRoundBorder

@Composable
fun KioskPhoneScreen(
    isEn: Boolean,
    historyMode: Boolean,
    pendingSaveMode: Boolean,
    errorMessageTh: String?,
    onSubmitPhone: (String) -> Unit,
    onSelectGuest: () -> Unit,
    onBack: () -> Unit,
) {
    var digits by remember(historyMode, pendingSaveMode) { mutableStateOf("") }
    val normalized = PhoneNormalizer.normalize(digits)
    val invalidPrefix = digits.isNotEmpty() && !digits.startsWith("0")

    val title = when {
        historyMode -> if (isEn) "Past results" else "ดูผลย้อนหลัง"
        pendingSaveMode -> if (isEn) "Enter number to save" else "ใส่เบอร์เพื่อบันทึก"
        else -> if (isEn) "Enter your mobile number" else "กรอกเบอร์มือถือ"
    }
    val sub = when {
        historyMode -> if (isEn) "Use the number you measured with before" else "ใส่เบอร์มือถือที่เคยใช้วัด"
        else -> if (isEn) "So you can see your results next time" else "เพื่อเก็บผลไว้ดูครั้งหน้า"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(FormIcons.Smartphone, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(44.dp))
            Column {
                Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                Text(sub, fontSize = 18.sp, color = FormColors.InkSecondary)
            }
        }

        val displayText = if (digits.isEmpty()) {
            if (isEn) "Tap numbers below" else "แตะตัวเลขด้านล่าง"
        } else {
            formatPhoneChunks(digits)
        }
        val boxShape = RoundedCornerShape(22.dp)
        val borderMod = if (digits.isEmpty()) {
            Modifier.drawDashedRoundBorder(22.dp, FormColors.InkMuted, 2.dp)
        } else {
            Modifier.border(2.5.dp, FormColors.CharcoalInk, boxShape)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(boxShape)
                .background(FormColors.SurfaceWhite)
                .then(borderMod)
                .padding(vertical = if (digits.isEmpty()) 22.dp else 14.dp, horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = displayText,
                style = if (digits.isEmpty()) androidx.compose.ui.text.TextStyle(fontSize = 23.sp, fontWeight = FontWeight.Medium) else FormNumericTypography.phoneDisplay,
                color = if (digits.isEmpty()) FormColors.InkMuted else FormColors.CharcoalInk,
                textAlign = TextAlign.Center,
            )
        }

        if (invalidPrefix) {
            FormWarningBanner(text = if (isEn) "Mobile numbers start with 0" else "เบอร์มือถือต้องขึ้นต้นด้วย 0")
        } else if (!errorMessageTh.isNullOrBlank()) {
            FormWarningBanner(text = errorMessageTh)
        }

        FormNumericKeypad(
            mode = KeypadMode.PHONE,
            backspaceActive = digits.isNotEmpty(),
            onDigit = { ch ->
                if (digits.length < 10) digits += ch
            },
            onBackspace = {
                if (digits.isNotEmpty()) digits = digits.dropLast(1)
            },
        )

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FormSecondaryButton(
                text = if (isEn) "Back" else "กลับ",
                onClick = onBack,
                icon = FormIcons.ArrowBack,
                modifier = Modifier.weight(1f),
                minHeight = 76.dp,
            )
            FormPrimaryButton(
                text = if (isEn) "Next" else "ถัดไป",
                onClick = { onSubmitPhone(digits) },
                trailingIcon = FormIcons.ArrowForward,
                enabled = normalized != null,
                modifier = Modifier.weight(2f),
                minHeight = 76.dp,
            )
        }

        if (!historyMode && !pendingSaveMode) {
            FormSecondaryButton(
                text = if (isEn) "Measure without saving (Guest)" else "วัดเลย ไม่บันทึก (Guest)",
                onClick = onSelectGuest,
                icon = FormIcons.Person,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, if (historyMode) "history" else "phone"))
    }
}

@Composable
fun KioskConfirmMemberScreen(
    profile: UserProfile,
    unitSystem: UnitSystem,
    isEn: Boolean,
    onConfirmStart: () -> Unit,
    onEditProfile: () -> Unit,
) {
    val sexLabel = when (profile.gender) {
        Gender.FEMALE -> if (isEn) "Female" else "หญิง"
        Gender.MALE -> if (isEn) "Male" else "ชาย"
    }
    val sexIcon = if (profile.gender == Gender.FEMALE) FormIcons.Female else FormIcons.Male

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                text = if (isEn) "Welcome back" else "ยินดีต้อนรับกลับมา",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            Text(
                text = if (isEn) "Are these details still right?" else "ข้อมูลของคุณยังถูกต้องไหม?",
                fontSize = 20.sp,
                color = FormColors.InkSecondary,
            )
        }

        FormSurfaceCard(cornerRadius = 26.dp, padding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
            ProfileSummaryRow(
                icon = sexIcon,
                label = if (isEn) "Sex" else "เพศ",
                valueText = sexLabel,
                numeric = false,
            )
            HorizontalDivider(color = FormColors.YellowBorder, thickness = 1.dp)
            ProfileSummaryRow(
                icon = FormIcons.Person,
                label = if (isEn) "Age" else "อายุ",
                valueText = if (isEn) "${profile.age} yrs" else "${profile.age} ปี",
                numeric = true,
            )
            HorizontalDivider(color = FormColors.YellowBorder, thickness = 1.dp)
            ProfileSummaryRow(
                icon = FormIcons.Accessibility,
                label = if (isEn) "Height" else "ส่วนสูง",
                valueText = UnitFormatter.formatHeight(profile.heightCm, unitSystem),
                numeric = true,
            )
        }

        Spacer(Modifier.weight(1f))

        FormPrimaryButton(
            text = if (isEn) "Yes, start scan" else "ถูกต้อง เริ่มวัดเลย",
            onClick = onConfirmStart,
            icon = FormIcons.Check,
        )
        FormSecondaryButton(
            text = if (isEn) "Edit details" else "แก้ไขข้อมูล",
            onClick = onEditProfile,
            icon = FormIcons.Edit,
            modifier = Modifier.fillMaxWidth(),
        )
        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "confirm"))
    }
}

@Composable
private fun ProfileSummaryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    valueText: String,
    numeric: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(30.dp))
        Text(label, fontSize = 22.sp, color = FormColors.CharcoalInk)
        Spacer(Modifier.weight(1f))
        Text(
            text = valueText,
            fontFamily = if (numeric) SpaceGrotesk else null,
            fontSize = if (numeric) 30.sp else 24.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
    }
}

private enum class ProfileImeField {
    AGE,
    HEIGHT,
}

@Composable
fun KioskProfileScreen(
    isEn: Boolean,
    isGuest: Boolean,
    unitSystem: UnitSystem,
    initialGender: Gender = Gender.FEMALE,
    initialAge: Int = 30,
    initialHeightCm: Int = 170,
    errorMessageTh: String?,
    onBack: () -> Unit,
    onSubmitProfile: (Gender, Int, Int) -> Unit,
) {
    var gender by remember { mutableStateOf(initialGender) }
    var age by remember { mutableIntStateOf(initialAge.coerceIn(6, 99)) }
    var heightCm by remember { mutableIntStateOf(initialHeightCm.coerceIn(90, 220)) }
    var activeImeField by remember { mutableStateOf<ProfileImeField?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text(
                    text = if (isEn) "About you" else "ข้อมูลร่างกาย",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = if (isGuest) {
                        if (isEn) "Used only for calculation. Not saved." else "ใช้คำนวณผลเท่านั้น ไม่เก็บไว้"
                    } else {
                        if (isEn) "Enter once. Pre-filled next time." else "กรอกครั้งเดียว ครั้งหน้าไม่ต้องกรอกอีก"
                    },
                    fontSize = 18.sp,
                    color = FormColors.InkSecondary,
                )
            }

            errorMessageTh?.let { FormWarningBanner(text = it) }

            // Sex Selector
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SexTileButton(
                    label = if (isEn) "Female" else "หญิง",
                    icon = FormIcons.Female,
                    selected = gender == Gender.FEMALE,
                    onClick = { gender = Gender.FEMALE },
                    modifier = Modifier.weight(1f),
                )
                SexTileButton(
                    label = if (isEn) "Male" else "ชาย",
                    icon = FormIcons.Male,
                    selected = gender == Gender.MALE,
                    onClick = { gender = Gender.MALE },
                    modifier = Modifier.weight(1f),
                )
            }

            // Age Stepper + Tap-to-Type
            NumericStepperCard(
                label = if (isEn) "Age" else "อายุ",
                valueText = age.toString(),
                unitText = if (isEn) "yrs" else "ปี",
                onMinus = { if (age > 6) age-- },
                onPlus = { if (age < 99) age++ },
                onTapValue = { activeImeField = ProfileImeField.AGE },
            )

            // Height Stepper + Tap-to-Type
            NumericStepperCard(
                label = if (isEn) "Height" else "ส่วนสูง",
                valueText = if (unitSystem == UnitSystem.IMPERIAL) UnitFormatter.formatHeight(heightCm, unitSystem) else heightCm.toString(),
                unitText = if (unitSystem == UnitSystem.IMPERIAL) "($heightCm cm)" else "cm",
                onMinus = { if (heightCm > 90) heightCm-- },
                onPlus = { if (heightCm < 220) heightCm++ },
                onTapValue = { activeImeField = ProfileImeField.HEIGHT },
            )

            Text(
                text = if (isEn) "Tap a number to type directly, or use − / +" else "แตะที่ตัวเลขเพื่อพิมพ์ หรือกด − / +",
                fontSize = 16.sp,
                color = FormColors.InkSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.weight(1f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FormSecondaryButton(
                    text = if (isEn) "Back" else "กลับ",
                    onClick = onBack,
                    icon = FormIcons.ArrowBack,
                    modifier = Modifier.weight(1f),
                    minHeight = 80.dp,
                )
                FormPrimaryButton(
                    text = if (isEn) "Confirm details" else "ยืนยันข้อมูล",
                    onClick = { onSubmitProfile(gender, age, heightCm) },
                    icon = FormIcons.Scale,
                    modifier = Modifier.weight(2f),
                    minHeight = 80.dp,
                )
            }

            FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "profile"))
        }

        when (activeImeField) {
            ProfileImeField.AGE -> NumericImeSheet(
                label = if (isEn) "Age" else "อายุ",
                unit = if (isEn) "yrs" else "ปี",
                minVal = 6,
                maxVal = 99,
                maxDigits = 2,
                initialValue = age,
                isEn = isEn,
                onDismiss = { activeImeField = null },
                onConfirm = { v ->
                    age = v
                    activeImeField = null
                },
            )
            ProfileImeField.HEIGHT -> NumericImeSheet(
                label = if (isEn) "Height" else "ส่วนสูง",
                unit = "cm",
                minVal = 90,
                maxVal = 220,
                maxDigits = 3,
                initialValue = heightCm,
                isEn = isEn,
                onDismiss = { activeImeField = null },
                onConfirm = { v ->
                    heightCm = v
                    activeImeField = null
                },
            )
            null -> Unit
        }
    }
}

@Composable
private fun SexTileButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sound = LocalFormSound.current
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .height(92.dp)
            .clip(shape)
            .background(if (selected) FormColors.YellowPrimary else FormColors.SurfaceWhite)
            .then(if (selected) Modifier.border(2.5.dp, FormColors.CharcoalInk, shape) else Modifier)
            .clickable {
                sound.playButtonTap()
                onClick()
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(38.dp))
        Spacer(Modifier.size(8.dp))
        Text(label, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
    }
}

@Composable
private fun NumericStepperCard(
    label: String,
    valueText: String,
    unitText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onTapValue: () -> Unit,
) {
    val sound = LocalFormSound.current
    FormSurfaceCard(cornerRadius = 24.dp, padding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = label,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = FormColors.CharcoalInk,
                modifier = Modifier.padding(start = 6.dp),
            )
            Spacer(Modifier.weight(0.2f))
            StepperSquareButton(icon = FormIcons.Minus, desc = "Decrease $label", onClick = onMinus)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(80.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(FormColors.CreamSoft)
                    .drawDashedRoundBorder(18.dp, FormColors.BorderDashed, 2.dp)
                    .clickable {
                        sound.playButtonTap()
                        onTapValue()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = valueText,
                        style = FormNumericTypography.stepperValue,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = unitText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.InkSecondary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Icon(
                    FormIcons.Edit,
                    contentDescription = null,
                    tint = FormColors.InkMuted,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(16.dp),
                )
            }
            StepperSquareButton(icon = FormIcons.Plus, desc = "Increase $label", onClick = onPlus)
        }
    }
}

@Composable
private fun StepperSquareButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit,
) {
    val sound = LocalFormSound.current
    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(FormColors.YellowSoft)
            .clickable {
                sound.playButtonTap()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = FormColors.CharcoalInk, modifier = Modifier.size(36.dp))
    }
}

private fun formatPhoneChunks(raw: String): String =
    buildList {
        if (raw.isNotEmpty()) add(raw.take(3))
        if (raw.length > 3) add(raw.drop(3).take(3))
        if (raw.length > 6) add(raw.drop(6).take(4))
    }.joinToString("-")
