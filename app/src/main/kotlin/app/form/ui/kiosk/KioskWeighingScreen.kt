package app.form.ui.kiosk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.model.CanonicalScan
import app.form.model.ScanMode
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormStatusPill
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.FormWavyProgressBar
import app.form.ui.kit.MetricStatus
import app.form.ui.kit.rememberReducedMotion
import kotlin.math.pow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun KioskWeighingScreen(
    isEn: Boolean,
    liveWeightFlow: StateFlow<Double>,
    lockedWeightKg: Double?,
    unitSystem: UnitSystem,
    previousScan: CanonicalScan? = null,
    heightCm: Int? = null,
    scanMode: ScanMode = ScanMode.FULL_BIA,
) {
    val reduceMotion = rememberReducedMotion()
    val isLocked = lockedWeightKg != null
    // Derive coarse thresholds from the high-rate scale stream so KioskWeighingScreen only
    // recomposes on coarse state transitions, while the animated 96.sp digits stay isolated in
    // WeighingLiveReadout below.
    val hasScaleActivity by remember(liveWeightFlow) {
        liveWeightFlow.map { it > 0.5 }.distinctUntilChanged()
    }.collectAsState(initial = liveWeightFlow.value > 0.5)
    val hasPersonWeight by remember(liveWeightFlow) {
        liveWeightFlow.map { it > 2.0 }.distinctUntilChanged()
    }.collectAsState(initial = liveWeightFlow.value > 2.0)
    val popEnter = remember(reduceMotion) {
        if (reduceMotion) {
            fadeIn(tween(140))
        } else {
            fadeIn(tween(FormMotion.DURATION_ENTER_MS, easing = FormMotion.EaseOutStrong)) +
                scaleIn(tween(FormMotion.DURATION_ENTER_MS, easing = FormMotion.EaseOutStrong), initialScale = 0.94f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (isEn) "Step onto the scale" else "ขึ้นยืนชั่งน้ำหนัก",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            Text(
                text = if (isEn) "Keep your arms relaxed at your sides" else "ยืนตรงนิ่งๆ ปล่อยแขนข้างลำตัวสักครู่",
                fontSize = 18.sp,
                color = FormColors.InkSecondary,
            )
        }

        FormSurfaceCard(
            cornerRadius = 28.dp,
            padding = PaddingValues(horizontal = 22.dp, vertical = 22.dp),
            borderStroke = androidx.compose.foundation.BorderStroke(
                width = 2.5.dp,
                color = if (isLocked) FormColors.CharcoalInk else FormColors.YellowBorder,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isLocked) FormIcons.Check else FormIcons.Scale,
                        contentDescription = null,
                        tint = if (isLocked) FormColors.SuccessGreen else FormColors.CharcoalInk,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = when {
                            isLocked && isEn -> "Weight locked"
                            isLocked -> "ล็อกน้ำหนักแล้ว"
                            !hasScaleActivity && isEn -> "Waiting for weight..."
                            !hasScaleActivity -> "รอขึ้นยืนบนแท่น..."
                            isEn -> "Stabilizing..."
                            else -> "กำลังตรวจค่านิ่ง..."
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isLocked) FormColors.SuccessGreen else FormColors.CharcoalInk,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isLocked) FormColors.YellowPrimary else FormColors.CreamSoft)
                        .border(1.5.dp, FormColors.CharcoalInk, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (isLocked) "LOCKED" else "LIVE",
                        fontFamily = SpaceGrotesk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
            }

            WeighingLiveReadout(
                liveWeightFlow = liveWeightFlow,
                lockedWeightKg = lockedWeightKg,
                unitSystem = unitSystem,
                reduceMotion = reduceMotion,
            )

            // Fixed-height wave/lock stability strip (zero layout shift; smooth 160ms crossfade;
            // zero infinite animation when waiting or locked)
            val stripState = when {
                isLocked -> 2
                hasScaleActivity -> 1
                else -> 0
            }
            Crossfade(
                targetState = stripState,
                animationSpec = if (reduceMotion) snap() else tween(FormMotion.DURATION_TOGGLE_MS, easing = FormMotion.EaseOutStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
                label = "weighing_stability_strip",
            ) { state ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    when (state) {
                        2 -> FormWavyProgressBar(
                            progress = { 1f },
                            amplitude = 0f,
                            color = FormColors.SuccessGreen,
                            trackColor = FormColors.YellowSoft,
                            strokeWidth = 4.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        1 -> FormWavyProgressBar(
                            color = FormColors.CharcoalInk,
                            trackColor = FormColors.YellowSoft,
                            strokeWidth = 4.dp,
                            wavelength = 28.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        else -> FormWavyProgressBar(
                            progress = { 0f },
                            amplitude = 0f,
                            color = FormColors.CharcoalInk,
                            trackColor = FormColors.YellowBorder.copy(alpha = 0.45f),
                            strokeWidth = 3.5.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isLocked && previousScan != null,
                enter = popEnter,
                exit = fadeOut(tween(100)),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                previousScan?.let { prev ->
                    val deltaKg = (lockedWeightKg ?: 0.0) - prev.weightKg
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(FormColors.YellowHighlight)
                            .border(1.5.dp, FormColors.CharcoalInk, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (isEn) {
                                "vs previous: ${UnitFormatter.formatWeightDelta(deltaKg, unitSystem)}"
                            } else {
                                "เทียบครั้งก่อน ${UnitFormatter.formatWeightDelta(deltaKg, unitSystem)}"
                            },
                            fontFamily = SpaceGrotesk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                    }
                }
            }
        }

        // K-05-C: Quick BMI Preview Card after weight locks
        AnimatedVisibility(
            visible = isLocked && heightCm != null && heightCm > 0,
            enter = popEnter,
            exit = fadeOut(tween(100)),
        ) {
            val safeHeight = (heightCm ?: 0).coerceAtLeast(1)
            val bmi = (lockedWeightKg ?: 0.0) / (safeHeight / 100.0).pow(2)
            val bmiStatus = when {
                bmi < 18.5 -> MetricStatus.LOW
                bmi > 22.9 -> MetricStatus.HIGH
                else -> MetricStatus.NORMAL
            }
            val bmiLabel = when (bmiStatus) {
                MetricStatus.NORMAL -> if (isEn) "✓ Normal" else "✓ ปกติ"
                MetricStatus.HIGH -> if (isEn) "+ Over" else "+ เกินเกณฑ์"
                MetricStatus.LOW -> if (isEn) "− Under" else "− น้อยกว่าเกณฑ์"
                MetricStatus.NA -> "—"
            }
            FormSurfaceCard(
                cornerRadius = 20.dp,
                padding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                borderStroke = androidx.compose.foundation.BorderStroke(1.5.dp, FormColors.CharcoalInk),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(if (isEn) "Quick BMI Preview" else "ค่า BMI เบื้องต้น", fontSize = 14.sp, color = FormColors.InkSecondary)
                        Text("BMI ${UnitFormatter.formatOneDecimal(bmi)}", fontFamily = SpaceGrotesk, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                    }
                    FormStatusPill(label = bmiLabel, status = bmiStatus)
                }
            }
        }

        // Standing posture diagram card
        FormSurfaceCard(
            modifier = Modifier.weight(1f),
            backgroundColor = FormColors.CreamSoft,
            cornerRadius = 26.dp,
            padding = PaddingValues(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                WeighingPostureIllustration(hasWeight = isLocked || hasPersonWeight)
            }
            Text(
                text = if (isEn) {
                    "Bare feet on the metal plates · Do NOT hold the handles yet"
                } else {
                    "ยืนเท้าเปล่าให้ตรงแผ่นโลหะ · ยังไม่ต้องจับมือจับ"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = FormColors.CharcoalInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        FormWarningBanner(
            text = if (scanMode == ScanMode.FULL_BIA) {
                if (isEn) "Next step: Hold both handles for body fat scan" else "ขั้นต่อไป: จับมือจับทั้ง 2 ข้าง (ยืนนิ่ง 2–3 วิก่อน)"
            } else {
                if (isEn) "Stand still for 2–3 seconds so weight can lock accurately" else "ยืนนิ่ง 2–3 วินาที เพื่อให้เครื่องล็อกน้ำหนักได้แม่นยำ"
            },
            icon = FormIcons.Accessibility,
        )
    }
}

/**
 * Isolated leaf composable so 60fps weight-smoothing recompositions never invalidate the rest
 * of [KioskWeighingScreen].
 */
@Composable
private fun WeighingLiveReadout(
    liveWeightFlow: StateFlow<Double>,
    lockedWeightKg: Double?,
    unitSystem: UnitSystem,
    reduceMotion: Boolean,
) {
    val liveWeightKg by liveWeightFlow.collectAsState()
    val shownKg = lockedWeightKg ?: liveWeightKg
    val displayKg by animateFloatAsState(
        targetValue = shownKg.toFloat(),
        animationSpec = if (shownKg <= 0.2 || reduceMotion) {
            snap()
        } else {
            tween(durationMillis = 120, easing = FormMotion.EaseOutStrong)
        },
        label = "live_weight_smooth",
    )
    val formatted = UnitFormatter.formatWeight(displayKg.toDouble(), unitSystem)
    val splitIdx = formatted.indexOf(' ')
    val numericPart = if (splitIdx >= 0) formatted.substring(0, splitIdx) else formatted
    val unitPart = if (splitIdx >= 0) formatted.substring(splitIdx + 1) else ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = if (shownKg <= 0.2) "00.0" else numericPart,
            fontFamily = SpaceGrotesk,
            fontSize = 96.sp,
            lineHeight = 96.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = unitPart,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.InkSecondary,
            modifier = Modifier.padding(bottom = 14.dp),
        )
    }
}

@Composable
private fun WeighingPostureIllustration(hasWeight: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val h = size.height

        // Standing scale base plate
        val plateW = size.width * 0.58f
        val plateH = h * 0.16f
        val plateTop = h * 0.78f
        drawRoundRect(
            color = if (hasWeight) FormColors.YellowPrimary else FormColors.SurfaceWhite,
            topLeft = Offset(cx - plateW / 2f, plateTop),
            size = Size(plateW, plateH),
            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
        )
        drawRoundRect(
            color = FormColors.CharcoalInk,
            topLeft = Offset(cx - plateW / 2f, plateTop),
            size = Size(plateW, plateH),
            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
            style = Stroke(width = 3.dp.toPx()),
        )

        // Electrode foot pads on plate
        val padW = plateW * 0.30f
        val padH = plateH * 0.52f
        val padY = plateTop + plateH * 0.24f
        listOf(cx - plateW * 0.36f, cx + plateW * 0.06f).forEach { left ->
            drawRoundRect(
                color = FormColors.InkMutedLight.copy(alpha = 0.45f),
                topLeft = Offset(left, padY),
                size = Size(padW, padH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
        }

        // Upright human figure with arms relaxed straight at sides
        val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val ink = FormColors.CharcoalInk

        drawCircle(
            color = ink,
            radius = h * 0.075f,
            center = Offset(cx, h * 0.16f),
            style = stroke,
        )
        drawLine(ink, Offset(cx, h * 0.24f), Offset(cx, h * 0.52f), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        // Shoulders & relaxed straight arms
        drawLine(ink, Offset(cx - h * 0.12f, h * 0.30f), Offset(cx + h * 0.12f, h * 0.30f), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(ink, Offset(cx - h * 0.12f, h * 0.30f), Offset(cx - h * 0.14f, h * 0.54f), strokeWidth = 4.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(ink, Offset(cx + h * 0.12f, h * 0.30f), Offset(cx + h * 0.14f, h * 0.54f), strokeWidth = 4.5.dp.toPx(), cap = StrokeCap.Round)
        // Straight legs onto pads
        drawLine(ink, Offset(cx - h * 0.055f, h * 0.52f), Offset(cx - h * 0.08f, plateTop + 2.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(ink, Offset(cx + h * 0.055f, h * 0.52f), Offset(cx + h * 0.08f, plateTop + 2.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
    }
}
