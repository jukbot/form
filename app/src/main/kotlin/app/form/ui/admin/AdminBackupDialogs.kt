package app.form.ui.admin

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.form.admin.AdminController
import app.form.admin.AppSettings
import app.form.admin.BackupCryptoManager
import app.form.admin.BackupOpState
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.theme.FormColors
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPdfPreviewPane
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSegmentedControl
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.formOutlinedFieldColors

@Composable
internal fun AdminBackupExportSetupDialog(
    isEn: Boolean,
    onDismiss: () -> Unit,
    onConfirmExport: (String) -> Unit,
) {
    val sound = LocalFormSound.current
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = Auto Recovery Key, 1 = Custom Password
    var autoKey by remember { mutableStateOf(BackupCryptoManager.generateRecoveryKey()) }
    var customPassword by remember { mutableStateOf("") }
    var customConfirm by remember { mutableStateOf("") }

    val trimmedCustom = customPassword.trim()
    val customError = when {
        modeIdx != 1 -> null
        trimmedCustom.isEmpty() -> null
        trimmedCustom.length < 6 -> if (isEn) "Password must be at least 6 characters" else "รหัสผ่านต้องมีอย่างน้อย 6 ตัวอักษร"
        customConfirm.isNotEmpty() && trimmedCustom != customConfirm.trim() -> if (isEn) "Passwords do not match" else "รหัสผ่านทั้งสองช่องไม่ตรงกัน"
        else -> null
    }
    val canProceed = when (modeIdx) {
        0 -> autoKey.length >= 6
        else -> trimmedCustom.length >= 6 && trimmedCustom == customConfirm.trim()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FormSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(20.dp),
            borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Lock,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = if (isEn) "Backup Encryption Key" else "ตั้งรหัสผ่านไฟล์สำรองข้อมูล (.zip)",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            FormSegmentedControl(
                options = if (isEn) {
                    listOf("Auto Key" to null, "Custom Password" to null)
                } else {
                    listOf("สุ่มคีย์อัตโนมัติ" to null, "ตั้งรหัสผ่านเอง" to null)
                },
                selectedIndex = modeIdx,
                onSelect = {
                    sound.playButtonTap()
                    modeIdx = it
                },
            )

            if (modeIdx == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(FormColors.YellowSoft)
                        .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (isEn) "Generated Recovery Key" else "Recovery Key ที่ระบบสุ่มให้",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.InkSecondary,
                    )
                    Text(
                        text = autoKey,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
                FormSecondaryButton(
                    text = if (isEn) "Generate New Key" else "สุ่มคีย์ใหม่",
                    icon = FormIcons.Reset,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp,
                    onClick = { autoKey = BackupCryptoManager.generateRecoveryKey() },
                )
            } else {
                OutlinedTextField(
                    value = customPassword,
                    onValueChange = { customPassword = it },
                    label = { Text(if (isEn) "Backup password (min 6 chars)" else "ตั้งรหัสผ่านไฟล์ Backup (อย่างน้อย 6 ตัว)") },
                    colors = formOutlinedFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customConfirm,
                    onValueChange = { customConfirm = it },
                    label = { Text(if (isEn) "Confirm password" else "ยืนยันรหัสผ่านอีกครั้ง") },
                    colors = formOutlinedFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                customError?.let { err ->
                    Text(
                        text = err,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.Danger,
                    )
                }
            }

            Text(
                text = if (isEn) {
                    "This password encrypts the .zip file (AES-256) and is NOT stored on the kiosk."
                } else {
                    "รหัสผ่านนี้ใช้เข้ารหัสไฟล์ .zip แบบ AES-256 และจะไม่ถูกบันทึกไว้ในเครื่อง กรุณาจดหรือจำไว้ใช้ตอนนำเข้า"
                },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = FormColors.InkMuted,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Cancel" else "ยกเลิก",
                    modifier = Modifier.weight(0.9f),
                    minHeight = 54.dp,
                    onClick = onDismiss,
                )
                FormPrimaryButton(
                    text = if (isEn) "Export (.zip)" else "เลือกที่เก็บ & ส่งออก",
                    enabled = canProceed,
                    icon = FormIcons.Database,
                    modifier = Modifier.weight(1.3f),
                    minHeight = 54.dp,
                    onClick = {
                        val chosen = if (modeIdx == 0) autoKey else trimmedCustom
                        onConfirmExport(chosen)
                    },
                )
            }
        }
    }
}

@Composable
internal fun AdminExportKeyConfirmDialog(
    isEn: Boolean,
    exportSuccess: BackupOpState.ExportSuccess,
    onConfirmed: () -> Unit,
) {
    val sound = LocalFormSound.current
    var savedChecked by remember(exportSuccess) { mutableStateOf(false) }

    LaunchedEffect(exportSuccess) {
        sound.playMeasureFinished()
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        FormSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(20.dp),
            borderStroke = BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Check,
                    contentDescription = null,
                    tint = FormColors.SuccessGreen,
                    modifier = Modifier.size(28.dp),
                )
                Column {
                    Text(
                        text = if (isEn) "Backup Exported!" else "ส่งออกไฟล์สำรองข้อมูลสำเร็จ!",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = if (isEn) {
                            "${exportSuccess.users} users · ${exportSuccess.scans} scans"
                        } else {
                            "${exportSuccess.users} สมาชิก · ${exportSuccess.scans} ผลสแกน"
                        },
                        fontSize = 14.sp,
                        color = FormColors.InkSecondary,
                    )
                }
            }

            FormWarningBanner(
                text = if (isEn) {
                    "Take a photo or write down this Recovery Key now. The kiosk does NOT save this key — without it, this backup .zip cannot be restored."
                } else {
                    "กรุณาถ่ายรูปหรือจดรหัสผ่านนี้เก็บไว้ทันที ระบบไม่ได้บันทึกรหัสนี้ลงเครื่อง หากทำหายจะไม่สามารถเปิดไฟล์ .zip นี้ได้"
                },
                icon = FormIcons.Warning,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FormColors.YellowSoft)
                    .border(2.dp, FormColors.CharcoalInk, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = if (isEn) "RECOVERY KEY / BACKUP PASSWORD" else "RECOVERY KEY / รหัสผ่านไฟล์สำรอง",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.InkSecondary,
                )
                Text(
                    text = exportSuccess.recoveryKey,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FormColors.CreamSoft)
                    .border(1.2.dp, FormColors.YellowBorder, RoundedCornerShape(14.dp))
                    .clickable {
                        sound.playButtonTap()
                        savedChecked = !savedChecked
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = savedChecked,
                    onCheckedChange = {
                        sound.playButtonTap()
                        savedChecked = it
                    },
                )
                Text(
                    text = if (isEn) {
                        "I have written down or photographed this key."
                    } else {
                        "ฉันได้จดหรือถ่ายรูปรหัสผ่านนี้เก็บไว้เรียบร้อยแล้ว"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FormColors.CharcoalInk,
                )
            }

            FormPrimaryButton(
                text = if (isEn) "Confirm & Close" else "ยืนยันและปิดหน้าต่าง",
                enabled = savedChecked,
                icon = FormIcons.Check,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 58.dp,
                onClick = onConfirmed,
            )
        }
    }
}

@Composable
internal fun AdminPdfPreviewDialog(
    row: AdminScanRow,
    settings: AppSettings,
    isEn: Boolean,
    controller: AdminController,
    onDismiss: () -> Unit,
) {
    var selectedPage by remember(row.scan.scanUuid) { mutableIntStateOf(0) }
    var pageCount by remember(row.scan.scanUuid) { mutableIntStateOf(1) }
    var bitmap by remember(row.scan.scanUuid) { mutableStateOf<Bitmap?>(null) }
    var sourceLabel by remember(row.scan.scanUuid) { mutableStateOf("") }
    var errMsg by remember(row.scan.scanUuid) { mutableStateOf<String?>(null) }

    LaunchedEffect(
        row.scan.scanUuid,
        selectedPage,
        settings.a4ColorMode,
        settings.unitSystem,
        settings.isCloudR2Connected,
        settings.gymHeaderLabel,
        settings.kioskCodeTag,
        isEn,
    ) {
        errMsg = null
        controller.renderAdminPreviewPage(
            scan = row.scan,
            phoneNormalized = row.phoneNormalized.takeUnless { it == "Guest" },
            pageIndex = selectedPage,
            isEn = isEn,
        ).fold(
            onSuccess = { pageRes ->
                sourceLabel = pageRes.sourceLabel
                pageCount = pageRes.rendered.pageCount
                if (selectedPage >= pageRes.rendered.pageCount) selectedPage = 0
                bitmap = pageRes.rendered.bitmap
            },
            onFailure = { e -> errMsg = e.message },
        )
    }

    // Do not call Bitmap.recycle() synchronously in DisposableEffect: Android RenderThread may still
    // draw the previous frame's ImageBitmap texture. Clearing state lets ART native GC collect safely.
    DisposableEffect(Unit) {
        onDispose {
            bitmap = null
            controller.clearPreviewCacheAsync()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FormSurfaceCard(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(16.dp),
            borderStroke = BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${row.phoneMasked} · ${UnitFormatter.formatWeight(row.scan.weightKg, settings.unitSystem)}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(sourceLabel, fontSize = 12.sp, color = FormColors.InkMuted)
                }
                FormSecondaryButton(
                    text = if (isEn) "Close" else "ปิด",
                    onClick = onDismiss,
                    minHeight = 44.dp,
                )
            }
            FormPdfPreviewPane(
                isEn = isEn,
                pageCount = pageCount,
                selectedPage = selectedPage,
                onSelectPage = { selectedPage = it },
                bitmap = bitmap,
                errorMessage = errMsg,
                loadingText = if (isEn) "Rendering PDF..." else "กำลังเปิดไฟล์ PDF...",
            )
        }
    }
}
