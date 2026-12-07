package app.form.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AdminPinManager
import app.form.admin.PinVerifyResult
import app.form.audio.LocalFormSound
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormNumericKeypad
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.KeypadMode
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ChangePinStep {
    VERIFY_CURRENT,
    ENTER_NEW,
    CONFIRM_NEW,
    DONE,
}

@Composable
fun AdminChangePinScreen(
    isEn: Boolean,
    adminPinManager: AdminPinManager,
    onDoneBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val sound = LocalFormSound.current
    var step by remember { mutableStateOf(ChangePinStep.VERIFY_CURRENT) }
    var digits by remember { mutableStateOf("") }
    var newPinCandidate by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var lockoutRemainingSec by rememberLockoutCountdownSec(adminPinManager)
    var armFactoryPinReset by remember { mutableStateOf(false) }

    val stepTitle = when (step) {
        ChangePinStep.VERIFY_CURRENT -> if (isEn) "1. Verify Current PIN" else "1. ยืนยันรหัส PIN ปัจจุบัน"
        ChangePinStep.ENTER_NEW -> if (isEn) "2. Enter New PIN (6–8 digits)" else "2. ตั้งรหัส PIN ใหม่ (6–8 หลัก)"
        ChangePinStep.CONFIRM_NEW -> if (isEn) "3. Confirm New PIN" else "3. ยืนยันรหัส PIN ใหม่อีกครั้ง"
        ChangePinStep.DONE -> if (isEn) "PIN Updated" else "เปลี่ยนรหัส PIN เรียบร้อย"
    }

    val stepSub = when (step) {
        ChangePinStep.VERIFY_CURRENT -> if (adminPinManager.isDefaultPin()) {
            if (isEn) "Default PIN is currently 0000" else "ขณะนี้ยังใช้รหัสเริ่มต้น 0000"
        } else {
            if (isEn) "Enter current admin PIN (4–8 digits)" else "ใส่รหัสผู้ดูแลเดิม (4–8 หลัก)"
        }
        ChangePinStep.ENTER_NEW -> if (isEn) "6–8 digits recommended (min 4)" else "แนะนำ 6–8 หลัก (ขั้นต่ำ 4 หลัก)"
        ChangePinStep.CONFIRM_NEW -> if (isEn) "Re-enter the exact new PIN" else "กดรหัสใหม่ซ้ำให้ตรงกัน"
        ChangePinStep.DONE -> if (isEn) "New PIN is active immediately." else "รหัสใหม่มีผลใช้งานทันที"
    }

    fun submitCurrentStep() {
        if (isProcessing) return
        when (step) {
            ChangePinStep.VERIFY_CURRENT -> {
                if (digits.length !in 4..8) {
                    sound.playUserError()
                    errorMsg = if (isEn) "Enter 4–8 digits." else "กรุณาใส่รหัส 4–8 หลัก"
                    return
                }
                val candidate = digits
                isProcessing = true
                scope.launch {
                    val res = adminPinManager.verifyAsync(candidate)
                    isProcessing = false
                    when (res) {
                        PinVerifyResult.Success -> {
                            errorMsg = null
                            digits = ""
                            step = ChangePinStep.ENTER_NEW
                        }
                        is PinVerifyResult.Invalid -> {
                            sound.playUserError()
                            digits = ""
                            errorMsg = if (isEn) {
                                "Incorrect PIN (${res.attemptsRemaining} tries left)"
                            } else {
                                "รหัสเดิมไม่ถูกต้อง (เหลืออีก ${res.attemptsRemaining} ครั้ง)"
                            }
                        }
                        is PinVerifyResult.LockedOut -> {
                            sound.playUserError()
                            digits = ""
                            lockoutRemainingSec = ((res.remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                            errorMsg = null
                        }
                    }
                }
            }
            ChangePinStep.ENTER_NEW -> {
                if (digits.length !in 4..8) {
                    sound.playUserError()
                    errorMsg = if (isEn) "Choose 4–8 digits." else "กรุณาตั้งรหัส 4–8 หลัก"
                    return
                }
                newPinCandidate = digits
                digits = ""
                errorMsg = null
                step = ChangePinStep.CONFIRM_NEW
            }
            ChangePinStep.CONFIRM_NEW -> {
                if (digits != newPinCandidate) {
                    sound.playUserError()
                    digits = ""
                    errorMsg = if (isEn) "PINs do not match. Re-enter." else "รหัสไม่ตรงกัน กรุณาลองใหม่"
                    return
                }
                val finalPin = newPinCandidate
                isProcessing = true
                scope.launch {
                    adminPinManager.setPinAsync(finalPin)
                    isProcessing = false
                    digits = ""
                    newPinCandidate = ""
                    errorMsg = null
                    step = ChangePinStep.DONE
                }
            }
            ChangePinStep.DONE -> onDoneBack()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FormColors.CreamBg)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(FormIcons.Lock, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(30.dp))
                Column {
                    Text(stepTitle, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                    Text(stepSub, fontSize = 15.sp, color = FormColors.InkSecondary)
                }
            }
            FormSecondaryButton(
                text = if (isEn) "Close" else "ปิด",
                onClick = onDoneBack,
                minHeight = 48.dp,
            )
        }

        if (step == ChangePinStep.DONE) {
            Spacer(Modifier.weight(1f))
            FormSurfaceCard(
                backgroundColor = FormColors.YellowPrimary,
                cornerRadius = 28.dp,
                padding = PaddingValues(28.dp),
                borderStroke = BorderStroke(2.5.dp, FormColors.CharcoalInk),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(FormColors.SurfaceWhite)
                            .border(2.dp, FormColors.CharcoalInk, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(FormIcons.Check, contentDescription = null, tint = FormColors.SuccessGreen, modifier = Modifier.size(40.dp))
                    }
                    Text(
                        text = if (isEn) "Admin PIN saved securely (PBKDF2)" else "บันทึกรหัส PIN ใหม่แบบเข้ารหัสแล้ว",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            FormPrimaryButton(
                text = if (isEn) "Back to Admin" else "กลับแผงผู้ดูแล",
                onClick = onDoneBack,
                icon = FormIcons.Check,
            )
            return@Column
        }

        AdminPinDotsCard(
            digitCount = digits.length,
            subtitle = "${digits.length} / 6–8 ${if (isEn) "digits" else "หลัก"}",
        )

        if (lockoutRemainingSec > 0) {
            val mm = lockoutRemainingSec / 60
            val ss = lockoutRemainingSec % 60
            val mmss = String.format(Locale.US, "%02d:%02d", mm, ss)
            FormWarningBanner(
                text = if (isEn) "Locked out due to failed PIN attempts ($mmss)" else "ล็อกชั่วคราวเนื่องจากใส่รหัสผิดครบ 5 ครั้ง (รอ $mmss)",
                icon = FormIcons.Warning,
            )
        } else {
            errorMsg?.let { FormWarningBanner(text = it, icon = FormIcons.Warning) }
        }

        FormNumericKeypad(
            mode = KeypadMode.PIN,
            clearLabel = if (isEn) "Clear" else "ล้าง",
            onDigit = { ch ->
                if (!isProcessing && lockoutRemainingSec == 0 && digits.length < 8) {
                    digits += ch
                    errorMsg = null
                }
            },
            onBackspace = {
                if (!isProcessing && digits.isNotEmpty()) digits = digits.dropLast(1)
                errorMsg = null
            },
            onClearOrConfirm = {
                if (!isProcessing) {
                    digits = ""
                    errorMsg = null
                }
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FormSecondaryButton(
                text = if (step == ChangePinStep.VERIFY_CURRENT) {
                    if (isEn) "Cancel" else "ยกเลิก"
                } else {
                    if (isEn) "Start Over" else "เริ่มใหม่"
                },
                enabled = !isProcessing,
                onClick = {
                    if (step == ChangePinStep.VERIFY_CURRENT) {
                        onDoneBack()
                    } else {
                        digits = ""
                        newPinCandidate = ""
                        errorMsg = null
                        step = ChangePinStep.VERIFY_CURRENT
                    }
                },
                modifier = Modifier.weight(1f),
                minHeight = 68.dp,
            )
            FormPrimaryButton(
                text = when {
                    isProcessing && isEn -> "Verifying..."
                    isProcessing -> "กำลังตรวจสอบ..."
                    step == ChangePinStep.CONFIRM_NEW && isEn -> "Save PIN"
                    step == ChangePinStep.CONFIRM_NEW -> "บันทึกรหัส"
                    isEn -> "Confirm"
                    else -> "ยืนยัน"
                },
                enabled = lockoutRemainingSec == 0 && digits.length in 4..8,
                loading = isProcessing,
                onClick = { submitCurrentStep() },
                icon = FormIcons.Check,
                modifier = Modifier.weight(1.6f),
                minHeight = 68.dp,
            )
        }

        FormSecondaryButton(
            text = when {
                armFactoryPinReset && isEn -> "Tap again: Reset PIN to 0000"
                armFactoryPinReset -> "กดซ้ำ: ยืนยันรีเซ็ต PIN เป็น 0000"
                isEn -> "Forgot PIN? Reset to 0000 (2-step)"
                else -> "รีเซ็ตกลับเป็นรหัส 0000 (2 ขั้น)"
            },
            darkArmed = armFactoryPinReset,
            enabled = !isProcessing,
            icon = FormIcons.Reset,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 52.dp,
            onClick = {
                if (!armFactoryPinReset) {
                    armFactoryPinReset = true
                } else {
                    armFactoryPinReset = false
                    adminPinManager.resetPinOffline(keepSessionActive = true)
                    digits = ""
                    newPinCandidate = ""
                    lockoutRemainingSec = 0
                    errorMsg = if (isEn) "PIN reset to default 0000." else "รีเซ็ต PIN เป็น 0000 แล้ว"
                    step = ChangePinStep.VERIFY_CURRENT
                }
            },
        )
    }
}
