package app.form.ui.kiosk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.BuildConfig
import app.form.model.ScanMode
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormCautionBanner
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSplitButton
import app.form.ui.kit.FormSplitMenuItem
import app.form.ui.kit.FormSurfaceCard

/**
 * Kiosk Home / Standby screen (`K-01-A..D`), aligned 1:1 with `mock/index.html` (600x1024 mdpi).
 * Strictly ZERO infinite Compose animations so RK3566 GPU remains idle in Active/Dim standby.
 */
@Composable
fun KioskStandbyScreen(
    isEn: Boolean,
    onStartScan: (ScanMode) -> Unit,
    onOpenHistory: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 28.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                StandbyHeroCard(isEn = isEn)

                InstructionCard(
                    stepNumber = "1",
                    icon = FormIcons.NoShoes,
                    title = KioskCopy.standbyStep1(isEn),
                    subtitle = null,
                )

                InstructionCard(
                    stepNumber = "2",
                    icon = FormIcons.FootprintsPair,
                    title = KioskCopy.standbyStep2Title(isEn),
                    subtitle = KioskCopy.standbyStep2Sub(isEn),
                )
            }

            Spacer(Modifier.weight(1f))

            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FormSplitButton(
                    text = KioskCopy.standbyStartBtn(isEn),
                    onPrimaryClick = { onStartScan(ScanMode.FULL_BIA) },
                    icon = FormIcons.TouchApp,
                    isPrimary = true,
                    minHeight = 86.dp,
                    trailingWidth = 72.dp,
                    cornerRadius = 26.dp,
                    borderWidth = 2.5.dp,
                    shadowOffset = 5.dp,
                    fontSize = 26.sp,
                    iconSize = 34.dp,
                    iconGap = 10.dp,
                    trailingContentDescription = if (isEn) "Choose scan mode" else "เลือกโหมดการวัด",
                    menuItems = listOf(
                        FormSplitMenuItem(
                            label = if (isEn) "Weight Only" else "ชั่งน้ำหนักอย่างเดียว",
                            subtitle = if (isEn) {
                                "No electrical current · safe for pacemakers & pregnancy"
                            } else {
                                "ไม่ปล่อยกระแสไฟ · ปลอดภัยสำหรับผู้ติดเครื่องกระตุ้นหัวใจ/ตั้งครรภ์"
                            },
                            icon = FormIcons.Scale,
                            onClick = { onStartScan(ScanMode.WEIGHT_ONLY) },
                        ),
                        FormSplitMenuItem(
                            label = if (isEn) "Full Body Analysis (BIA)" else "วัดองค์ประกอบร่างกายครบชุด (BIA)",
                            subtitle = if (isEn) {
                                "Weight, muscle, body fat & segmental balance"
                            } else {
                                "น้ำหนัก มวลกล้ามเนื้อ ไขมัน และสมดุลรายส่วน"
                            },
                            icon = FormIcons.Bolt,
                            onClick = { onStartScan(ScanMode.FULL_BIA) },
                        ),
                    ),
                )

                FormSecondaryButton(
                    text = KioskCopy.standbyHistoryBtn(isEn),
                    onClick = onOpenHistory,
                    icon = FormIcons.History,
                    minHeight = 72.dp,
                    cornerRadius = 24.dp,
                    fontSize = if (isEn) 20.sp else 23.sp,
                    iconSize = 30.dp,
                    iconGap = 10.dp,
                    modifier = Modifier.fillMaxWidth(),
                )

                FormCautionBanner(text = KioskCopy.cautionText(isEn))
            }
        }

        Text(
            text = "FORM Kiosk v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            fontFamily = SpaceGrotesk,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.25.sp,
            fontWeight = FontWeight.Medium,
            color = VersionFooterColor,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
        )
    }
}

private val VersionFooterColor = Color(0xFF8A8470)

@Composable
private fun StandbyHeroCard(isEn: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(FormColors.YellowPrimary),
    ) {
        // Static concentric yellow rings matching `.hero-rings` SVG (viewBox 0 0 544 292, xMaxYMax slice).
        Canvas(modifier = Modifier.matchParentSize()) {
            val scale = maxOf(size.width / 544f, size.height / 292f)
            val offsetX = size.width - 544f * scale
            val offsetY = size.height - 292f * scale
            val center = Offset(offsetX + 486f * scale, offsetY + 250f * scale)
            val stroke = Stroke(width = 22f * scale)
            val ringColor = FormColors.YellowSoft.copy(alpha = 0.60f)
            for (r in HERO_RING_RADII) {
                drawCircle(
                    color = ringColor,
                    radius = r * scale,
                    center = center,
                    style = stroke,
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 22.dp, top = 20.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .align(Alignment.CenterVertically)
                        .padding(top = 8.dp, bottom = 26.dp),
                ) {
                    Text(
                        text = KioskCopy.standbyHeadline(isEn),
                        fontSize = 46.sp,
                        lineHeight = 56.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = KioskCopy.standbySub(isEn),
                        fontSize = 22.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Normal,
                        color = FormColors.CharcoalInk,
                    )
                }

                HeroEightPointFigure(
                    modifier = Modifier.size(width = 147.dp, height = 216.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FormColors.CharcoalInk)
                    .padding(horizontal = if (isEn) 22.dp else 28.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Bolt,
                    contentDescription = null,
                    tint = FormColors.YellowPrimary,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = KioskCopy.standbyTrustBar(isEn),
                    fontSize = if (isEn) 16.sp else 19.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FormColors.CreamBg,
                    maxLines = 1,
                )
            }
        }
    }
}

private val HERO_RING_RADII = floatArrayOf(78f, 128f, 178f, 228f, 278f, 328f)

/**
 * 8-point BIA standing figure with dual hand electrodes, footplate, and 8 yellow contact dots.
 * Coordinates mirror `.hero-fig` SVG (`viewBox="0 0 160 240"`).
 */
@Composable
private fun HeroEightPointFigure(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 160f
        val sy = size.height / 240f
        val s = minOf(sx, sy)
        val ink = FormColors.CharcoalInk

        // Left & right BIA hand electrodes
        val handleRadius = CornerRadius(9f * sx, 9f * sy)
        val handleStroke = Stroke(width = 3f * s)
        for (hx in floatArrayOf(20f, 122f)) {
            drawRoundRect(
                color = FormColors.CreamBg,
                topLeft = Offset(hx * sx, 104f * sy),
                size = Size(18f * sx, 62f * sy),
                cornerRadius = handleRadius,
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(hx * sx, 104f * sy),
                size = Size(18f * sx, 62f * sy),
                cornerRadius = handleRadius,
                style = handleStroke,
            )
        }

        // Head
        drawCircle(color = ink, radius = 18f * s, center = Offset(80f * sx, 24f * sy))

        // Tapered rounded-shoulder torso (M60 50 h40 a11 11 0 0 1 11 11 l-4 72 H53 l-4 -72 a11 11 0 0 1 11 -11 z)
        val torso = Path().apply {
            moveTo(60f * sx, 50f * sy)
            lineTo(100f * sx, 50f * sy)
            quadraticTo(111f * sx, 50f * sy, 111f * sx, 61f * sy)
            lineTo(107f * sx, 133f * sy)
            lineTo(53f * sx, 133f * sy)
            lineTo(49f * sx, 61f * sy)
            quadraticTo(49f * sx, 50f * sy, 60f * sx, 50f * sy)
            close()
        }
        drawPath(path = torso, color = ink)

        // Arms
        drawLine(
            color = ink,
            start = Offset(58f * sx, 62f * sy),
            end = Offset(33f * sx, 126f * sy),
            strokeWidth = 14f * s,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = ink,
            start = Offset(102f * sx, 62f * sy),
            end = Offset(127f * sx, 126f * sy),
            strokeWidth = 14f * s,
            cap = StrokeCap.Round,
        )

        // Legs
        drawLine(
            color = ink,
            start = Offset(70f * sx, 130f * sy),
            end = Offset(67f * sx, 210f * sy),
            strokeWidth = 16f * s,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = ink,
            start = Offset(90f * sx, 130f * sy),
            end = Offset(93f * sx, 210f * sy),
            strokeWidth = 16f * s,
            cap = StrokeCap.Round,
        )

        // Hands gripping handles
        drawCircle(color = ink, radius = 9f * s, center = Offset(31f * sx, 132f * sy))
        drawCircle(color = ink, radius = 9f * s, center = Offset(129f * sx, 132f * sy))

        // Footplate base (top rounded, bottom flush on dark trust strip)
        drawRoundRect(
            color = ink,
            topLeft = Offset(14f * sx, 216f * sy),
            size = Size(132f * sx, 24f * sy),
            cornerRadius = CornerRadius(8f * sx, 8f * sy),
        )
        drawRect(
            color = ink,
            topLeft = Offset(14f * sx, 228f * sy),
            size = Size(132f * sx, 12f * sy),
        )

        // 8 yellow electrode contact dots (4 hand + 4 foot)
        val dotRadius = 5.5f * s
        val dotStroke = Stroke(width = 2.5f * s)
        for (pt in HERO_ELECTRODE_DOTS) {
            val c = Offset(pt.x * sx, pt.y * sy)
            drawCircle(color = FormColors.YellowPrimary, radius = dotRadius, center = c)
            drawCircle(color = ink, radius = dotRadius, center = c, style = dotStroke)
        }
    }
}

private val HERO_ELECTRODE_DOTS = arrayOf(
    Offset(29f, 114f),
    Offset(29f, 156f),
    Offset(131f, 114f),
    Offset(131f, 156f),
    Offset(56f, 226f),
    Offset(74f, 226f),
    Offset(86f, 226f),
    Offset(104f, 226f),
)

@Composable
private fun InstructionCard(
    stepNumber: String,
    icon: ImageVector,
    title: String,
    subtitle: String?,
) {
    FormSurfaceCard(
        cornerRadius = 24.dp,
        padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(FormColors.YellowSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(54.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stepNumber,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        lineHeight = 26.sp,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = title,
                        fontSize = 25.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.CharcoalInk,
                    )
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        fontSize = 21.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Medium,
                        color = FormColors.InkSecondary,
                    )
                }
            }
        }
    }
}
