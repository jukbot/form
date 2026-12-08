package app.form.ui.kiosk

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.model.ConsistencyMilestone
import app.form.model.PhoneNormalizer
import app.form.report.PreviewPageResult
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.ui.kit.FormCircularWavyProgress
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPdfPreviewPane
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormToggleSwitch
import app.form.ui.kit.FormVoiceCaptionBar
import app.form.ui.kit.FormWarningBanner
import kotlinx.coroutines.delay

/**
 * `K-SAVE-01`: Offline-first save choice card with optional 10-minute overwrite toggle
 * and Phase-2 Cloud informational row.
 */
@Composable
fun KioskSaveChoiceScreen(
    isEn: Boolean,
    isGuest: Boolean,
    phoneNormalized: String?,
    hasRecentWithin10Min: Boolean,
    savedAlready: Boolean,
    cloudR2Connected: Boolean = false,
    pdpaAlreadyAccepted: Boolean = false,
    saveLoading: Boolean = false,
    onSaveLocalAndContinue: (overwriteRecent: Boolean) -> Unit,
    onPrintOnlyWithoutSave: () -> Unit,
    onDoneWithoutSave: () -> Unit,
) {
    var overwriteRecent by remember(hasRecentWithin10Min) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(
                text = if (isEn) "Save your results?" else "เก็บผลการวัดไว้ดูครั้งหน้าไหม?",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            Text(
                text = phoneNormalized?.let {
                    if (isEn) "Phone: ${PhoneNormalizer.mask(it)}" else "เบอร์ ${PhoneNormalizer.mask(it)}"
                } ?: if (isEn) "You measured as Guest (no phone entered yet)" else "คุณวัดในโหมด Guest (ยังไม่ได้ใส่เบอร์)",
                fontSize = 18.sp,
                color = FormColors.InkSecondary,
            )
        }

        // Option 1: Encrypted Offline Local DB (Recommended) — CreamSoft container so YellowPrimary CTA stays focal
        FormSurfaceCard(
            backgroundColor = FormColors.CreamSoft,
            cornerRadius = 26.dp,
            padding = PaddingValues(16.dp),
            borderStroke = BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FormColors.SurfaceWhite)
                        .border(2.dp, FormColors.CharcoalInk, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FormIcons.Database, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(26.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isGuest && isEn -> "Save with mobile number"
                            isGuest -> "ใส่เบอร์มือถือเพื่อบันทึกไว้ในเครื่อง"
                            isEn -> "Save in this kiosk (Recommended)"
                            else -> "บันทึกไว้ในเครื่องนี้ (แนะนำ)"
                        },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = when {
                            !isGuest && pdpaAlreadyAccepted && isEn ->
                                "PDPA already accepted · saves immediately without asking again"
                            !isGuest && pdpaAlreadyAccepted ->
                                "ยอมรับ PDPA แล้ว · บันทึกได้ทันทีโดยไม่ต้องกดยินยอมซ้ำ"
                            isEn ->
                                "Offline encrypted SQLite storage · compare trends next visit"
                            else ->
                                "เข้ารหัสปลอดภัยแบบออฟไลน์ ดูกราฟเทียบย้อนหลังครั้งหน้าได้"
                        },
                        fontSize = 14.sp,
                        color = FormColors.InkSecondary,
                    )
                }
            }

            if (hasRecentWithin10Min && !isGuest) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FormColors.SurfaceWhite)
                        .border(1.5.dp, FormColors.YellowBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEn) "Replace scan from <10 mins ago" else "เขียนทับผลล่าสุดภายใน 10 นาที",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                        Text(
                            text = if (isEn) "Prevents duplicate entries" else "ป้องกันข้อมูลซ้ำในวันเดียวกัน",
                            fontSize = 13.sp,
                            color = FormColors.InkMuted,
                        )
                    }
                    FormToggleSwitch(checked = overwriteRecent, onCheckedChange = { overwriteRecent = it })
                }
            }

            FormPrimaryButton(
                text = when {
                    savedAlready -> if (isEn) "Saved · Continue" else "บันทึกแล้ว · ไปต่อ"
                    isGuest -> if (isEn) "Enter phone & save" else "กรอกเบอร์และบันทึก"
                    else -> if (isEn) "Save on this machine" else "บันทึกไว้ในเครื่องนี้"
                },
                onClick = { onSaveLocalAndContinue(overwriteRecent) },
                icon = FormIcons.Check,
                loading = saveLoading,
                enabled = !saveLoading,
                minHeight = 72.dp,
            )
        }

        // Cloud QR & Mobile Link card is hidden unless Cloudflare R2 is connected in Admin.
        if (cloudR2Connected) {
            FormSurfaceCard(
                backgroundColor = FormColors.CreamSoft,
                cornerRadius = 22.dp,
                padding = PaddingValues(16.dp),
                borderStroke = BorderStroke(1.5.dp, FormColors.CharcoalInk),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(FormIcons.Cloud, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEn) "Cloudflare R2 & Member QR Ready" else "เชื่อมต่อ Cloudflare R2 & QR มือถือแล้ว",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                        Text(
                            text = if (isEn) {
                                "Reports include QR link · Cloud user sync arriving next"
                            } else {
                                "รายงานพร้อมลิงก์ QR · ระบบซิงค์ผู้ใช้ขึ้น Cloud จะตามมาเร็วๆ นี้"
                            },
                            fontSize = 14.sp,
                            color = FormColors.InkSecondary,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        FormSecondaryButton(
            text = if (isEn) "Print without saving" else "ไม่บันทึก แต่พิมพ์รายงาน",
            onClick = onPrintOnlyWithoutSave,
            icon = FormIcons.Print,
            modifier = Modifier.fillMaxWidth(),
        )
        FormSecondaryButton(
            text = if (isEn) "Do not save · Finish" else "ไม่บันทึก และจบการทำงาน",
            onClick = onDoneWithoutSave,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 56.dp,
        )

        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "save"))
    }
}

/**
 * `K-08D`: Thai PDPA B.E. 2562 full scrollable consent screen.
 */
@Composable
fun KioskPdpaConsentScreen(
    isEn: Boolean,
    phoneNormalized: String?,
    acceptLoading: Boolean = false,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
) {
    val sections = remember(isEn) { KioskCopy.pdpaSections(isEn) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(FormIcons.Shield, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(32.dp))
            Column {
                Text(
                    text = if (isEn) "Privacy & PDPA Notice" else "ข้อตกลงการคุ้มครองข้อมูล (PDPA)",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                phoneNormalized?.let {
                    Text(
                        text = if (isEn) "For ${PhoneNormalizer.mask(it)}" else "สำหรับเบอร์ ${PhoneNormalizer.mask(it)}",
                        fontSize = 15.sp,
                        color = FormColors.InkSecondary,
                    )
                }
            }
        }

        FormSurfaceCard(
            modifier = Modifier.weight(1f),
            cornerRadius = 24.dp,
            padding = PaddingValues(18.dp),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                sections.forEachIndexed { idx, clause ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(clause.heading, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                        Text(clause.body, fontSize = 15.sp, lineHeight = 22.sp, color = FormColors.InkSecondary)
                    }
                    if (idx < sections.lastIndex) {
                        HorizontalDivider(color = FormColors.DividerWarm)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FormSecondaryButton(
                text = if (isEn) "Don't save" else "ไม่เก็บ",
                enabled = !acceptLoading,
                onClick = onDecline,
                modifier = Modifier.weight(1f),
                minHeight = 76.dp,
            )
            FormPrimaryButton(
                text = if (isEn) "Accept terms" else "ยอมรับและบันทึก",
                loading = acceptLoading,
                onClick = onAccept,
                icon = FormIcons.Check,
                modifier = Modifier.weight(1.5f),
                minHeight = 76.dp,
            )
        }

        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "consent"))
    }
}

/**
 * `K-08`: Print target chooser respecting Admin `enable58mmPrinter` / `enableA4Printer` locks.
 */
@Composable
fun KioskPrintPickScreen(
    isEn: Boolean,
    enable58mm: Boolean,
    enableA4: Boolean,
    onPick58mm: () -> Unit,
    onPickA4Preview: () -> Unit,
    onSkipPrint: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (isEn) "Print a copy?" else "พิมพ์ใบรายงานผลไหม?",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )

        if (!enable58mm && !enableA4) {
            FormWarningBanner(
                text = if (isEn) {
                    "Printers are turned OFF in Admin settings. You can still preview A4 or finish now."
                } else {
                    "เครื่องพิมพ์ถูกปิดไว้ในตั้งค่าแอดมิน (58mm / A4) — สามารถดูตัวอย่าง A4 หรือจบรายการได้เลย"
                },
            )
        }

        // 58mm Receipt Option
        PrintOptionCard(
            title = if (isEn) "58mm Thermal Slip" else "ใบเสร็จความร้อน 58 มม.",
            subtitle = if (enable58mm) {
                if (isEn) "Fast compact summary strip" else "สลิปสรุปค่าสำคัญ รวดเร็ว (~2 วินาที)"
            } else {
                if (isEn) "Disabled in Admin Print settings" else "ปิดใช้งานอยู่ในการตั้งค่าพิมพ์"
            },
            icon = FormIcons.Receipt,
            enabled = enable58mm,
            onClick = onPick58mm,
        )

        // A4 Full Report Option (preview stays accessible even when physical print is disabled)
        PrintOptionCard(
            title = if (isEn) "Full A4 Report" else "รายงานขนาด A4 ฉบับเต็ม",
            subtitle = if (enableA4) {
                if (isEn) "Preview and print via USB / LAN printer" else "ดูตัวอย่าง 5 ส่วน + คำแนะนำ + พิมพ์ A4"
            } else {
                if (isEn) "Preview available · printing disabled in Admin" else "ดูตัวอย่างรายงานได้ (ปุ่มพิมพ์จริงปิดอยู่)"
            },
            icon = FormIcons.Print,
            enabled = true,
            muted = !enableA4,
            onClick = onPickA4Preview,
        )

        Spacer(Modifier.weight(1f))

        FormPrimaryButton(
            text = if (isEn) "No print · Finish" else "ไม่ต้องพิมพ์ · เสร็จสิ้น",
            onClick = onSkipPrint,
            icon = FormIcons.Check,
        )

        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "printpick"))
    }
}

@Composable
private fun PrintOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    muted: Boolean = !enabled,
    onClick: () -> Unit,
) {
    val sound = LocalFormSound.current
    FormSurfaceCard(
        modifier = Modifier.clip(RoundedCornerShape(24.dp)).clickable(enabled = enabled) {
            sound.playButtonTap()
            onClick()
        },
        backgroundColor = if (muted) FormColors.DisabledBg else FormColors.SurfaceWhite,
        cornerRadius = 24.dp,
        padding = PaddingValues(18.dp),
        borderStroke = BorderStroke(2.dp, if (muted) FormColors.DisabledBorder else FormColors.CharcoalInk),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (muted) FormColors.SurfaceMuted else FormColors.YellowPrimary)
                    .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = if (muted) FormColors.InkMuted else FormColors.CharcoalInk, modifier = Modifier.size(30.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = if (muted) FormColors.InkMuted else FormColors.CharcoalInk)
                Text(subtitle, fontSize = 15.sp, color = if (muted) FormColors.InkMuted else FormColors.InkSecondary)
            }
            Icon(FormIcons.ArrowForward, contentDescription = null, tint = if (muted) FormColors.InkMuted else FormColors.CharcoalInk, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
fun KioskA4PreviewScreen(
    isEn: Boolean,
    enableA4: Boolean,
    loadPreviewPage: suspend (Int) -> Result<PreviewPageResult>,
    onDisposePreview: () -> Unit,
    onBack: () -> Unit,
    onConfirmPrintA4: () -> Unit,
) {
    var selectedPage by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(1) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var renderError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedPage) {
        renderError = null
        loadPreviewPage(selectedPage).fold(
            onSuccess = { pageRes ->
                pageCount = pageRes.rendered.pageCount
                if (selectedPage >= pageRes.rendered.pageCount) selectedPage = 0
                previewBitmap = pageRes.rendered.bitmap
            },
            onFailure = { t ->
                renderError = t.message ?: "PDF preview error"
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap = null
            onDisposePreview()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (isEn) "A4 Report Preview" else "ตัวอย่างรายงาน A4",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )

        FormPdfPreviewPane(
            isEn = isEn,
            pageCount = pageCount,
            selectedPage = selectedPage,
            onSelectPage = { selectedPage = it },
            bitmap = previewBitmap,
            errorMessage = renderError,
            modifier = Modifier.weight(1f),
            previewBoxModifier = Modifier.weight(1f),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FormSecondaryButton(
                text = if (isEn) "Back" else "ย้อนกลับ",
                onClick = onBack,
                icon = FormIcons.ArrowBack,
                modifier = Modifier.weight(1f),
                minHeight = 76.dp,
            )
            FormPrimaryButton(
                text = if (enableA4) {
                    if (isEn) "Print A4 now" else "ยืนยัน พิมพ์ A4"
                } else {
                    if (isEn) "A4 Printer Off" else "เครื่องพิมพ์ A4 ปิดอยู่"
                },
                onClick = onConfirmPrintA4,
                enabled = enableA4,
                icon = FormIcons.Print,
                modifier = Modifier.weight(1.5f),
                minHeight = 76.dp,
            )
        }

        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "a4"))
    }
}

/**
 * `K-09-A..D`: Active print dispatch waiting screen.
 */
@Composable
fun KioskPrintingScreen(
    isEn: Boolean,
    printLabel: String,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        FormSurfaceCard(
            cornerRadius = 28.dp,
            padding = PaddingValues(28.dp),
            borderStroke = BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier.size(116.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FormCircularWavyProgress(
                        modifier = Modifier.size(116.dp),
                        color = FormColors.CharcoalInk,
                        trackColor = FormColors.YellowSoft,
                        strokeWidth = 4.5.dp,
                        wavelength = 24.dp,
                    )
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(FormColors.YellowPrimary)
                            .border(2.5.dp, FormColors.CharcoalInk, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(FormIcons.Print, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(42.dp))
                    }
                }
                Text(
                    text = if (isEn) "Sending to printer..." else "กำลังพิมพ์รายงาน...",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = printLabel,
                    fontSize = 18.sp,
                    color = FormColors.InkSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.size(20.dp))
        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "print"))
    }
}

/**
 * `K-10-A..D`: Scan complete goodbye card with 10-second deterministic reset ring.
 */
@Composable
fun KioskDoneScreen(
    isEn: Boolean,
    savedSuccessfully: Boolean,
    printSummary: String?,
    milestone: ConsistencyMilestone?,
    onPreviewA4: (() -> Unit)? = null,
    onFinishNow: () -> Unit,
) {
    var secondsLeft by remember { mutableIntStateOf(10) }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft -= 1
        }
        onFinishNow()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FormSurfaceCard(
            backgroundColor = FormColors.CharcoalInk,
            cornerRadius = 28.dp,
            padding = PaddingValues(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (isEn) "ALL DONE" else "เสร็จสิ้นแล้ว",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.YellowPrimary,
                    )
                    Text(
                        text = if (isEn) "You can step off now" else "ลงจากแท่นได้เลย\nขอบคุณครับ",
                        fontSize = 30.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.SurfaceWhite,
                    )
                }

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(92.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sw = 8.dp.toPx()
                        val inset = sw / 2f
                        drawArc(
                            color = Color(0xFF3E3A2E),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - sw, size.height - sw),
                            style = Stroke(sw),
                        )
                        drawArc(
                            color = FormColors.YellowPrimary,
                            startAngle = -90f,
                            sweepAngle = (secondsLeft / 10f) * 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - sw, size.height - sw),
                            style = Stroke(sw, cap = StrokeCap.Round),
                        )
                    }
                    Text(
                        text = secondsLeft.toString(),
                        style = FormNumericTypography.metricLarge,
                        color = FormColors.YellowPrimary,
                    )
                }
            }
        }

        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(FormIcons.Check, contentDescription = null, tint = FormColors.SuccessGreen, modifier = Modifier.size(24.dp))
                Text(
                    text = if (savedSuccessfully) {
                        if (isEn) "Results saved securely on this kiosk" else "บันทึกผลลงฐานข้อมูลเข้ารหัสในเครื่องแล้ว"
                    } else {
                        if (isEn) "Guest session cleared for privacy" else "ไม่ได้บันทึกข้อมูล (โหมดส่วนตัว)"
                    },
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }
            printSummary?.let { summary ->
                Text(summary, fontSize = 16.sp, color = FormColors.InkSecondary)
            }
            milestone?.let { m ->
                Text(
                    text = if (isEn) m.badgeEn else m.badgeTh,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FormColors.InkSecondary,
                )
            }
        }

        Spacer(Modifier.weight(1f))

        if (onPreviewA4 != null) {
            FormSecondaryButton(
                text = if (isEn) "Preview A4 Report" else "ดูตัวอย่างรายงาน A4",
                onClick = onPreviewA4,
                icon = FormIcons.Print,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 60.dp,
            )
        }

        FormPrimaryButton(
            text = if (isEn) "Back to home now" else "กลับหน้าแรกเลย",
            onClick = onFinishNow,
            icon = FormIcons.Home,
        )

        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, "done"))
    }
}
