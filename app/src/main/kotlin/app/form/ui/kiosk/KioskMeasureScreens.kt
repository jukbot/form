package app.form.ui.kiosk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.model.CanonicalScan
import app.form.model.ScanMode
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.session.BiaScanPhase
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
import kotlinx.coroutines.delay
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

/**
 * `K-06-A..D`: 8-point BIA measurement screen aligned with `mock/index.html` (`สแกน 8 จุด`).
 *
 * Clearly distinguishes two phases:
 * 1. `WAITING_FOR_GRIP`: Feet are on the scale plates (`✓`), both hand nodes emit pulsing
 *    yellow ripples, right-side hand rows blink `#FFE98A` ↔ `#FFD43B`, progress stays at `0%`,
 *    and the prominent `.gripcue` banner instructs the user to grip both handles with thumbs
 *    on the metal strips before measurement starts automatically.
 * 2. `MEASURING_20KHZ` / `MEASURING_100KHZ` / `COMPUTING`: All 4 limb points lock (`✓`),
 *    right-side switches to the 5-segment checklist, the horizontal scan beam sweeps over the
 *    rear-view silhouette, countdown ticks, and the striped bar fills smoothly.
 */
@Composable
fun KioskBiaScanScreen(
    isEn: Boolean,
    lockedWeightKg: Double?,
    unitSystem: UnitSystem,
    biaPhase: BiaScanPhase = BiaScanPhase.WAITING_FOR_GRIP,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    val isWaitingForGrip = biaPhase == BiaScanPhase.WAITING_FOR_GRIP

    // Gentle audio nudge if the user still hasn't gripped both handles after 10 seconds
    LaunchedEffect(isWaitingForGrip) {
        if (isWaitingForGrip) {
            delay(10_000L)
            sound.playUserError()
        }
    }

    // Countdown & segment timer ONLY runs once both hands grip and BMH05108 begins measuring.
    var measureElapsedSec by remember(isWaitingForGrip) { mutableIntStateOf(0) }
    LaunchedEffect(isWaitingForGrip) {
        if (!isWaitingForGrip) {
            while (measureElapsedSec < 20) {
                delay(1_000L)
                measureElapsedSec += 1
            }
        }
    }

    // Single lightweight transition for grip-wait pulsing/ripples or active scan sweep.
    // Keep as State<Float> (never read .value in this scope) so KioskBiaScanningScreen does NOT recompose at 60fps.
    val infiniteTransition = rememberInfiniteTransition(label = "bia_scan_motion")
    val gripPulseState = if (reduceMotion || !isWaitingForGrip) {
        null
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "grip_pulse",
        )
    }
    val gripRippleState = if (reduceMotion || !isWaitingForGrip) {
        null
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "grip_ripple",
        )
    }
    val sweepPhaseState = if (reduceMotion || isWaitingForGrip) {
        null
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_400, easing = FormMotion.EaseOutStrong),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "scan_sweep",
        )
    }
    val gripPulseProvider: () -> Float = { gripPulseState?.value ?: 0f }
    val gripRippleProvider: () -> Float = { gripRippleState?.value ?: 0f }
    val sweepPhaseProvider: () -> Float = { sweepPhaseState?.value ?: 0.5f }

    val progressFraction = when (biaPhase) {
        BiaScanPhase.WAITING_FOR_GRIP -> 0f
        BiaScanPhase.MEASURING_20KHZ -> (0.12f + measureElapsedSec * 0.08f).coerceAtMost(0.48f)
        BiaScanPhase.MEASURING_100KHZ -> (0.55f + (measureElapsedSec - 4).coerceAtLeast(0) * 0.08f).coerceAtMost(0.88f)
        BiaScanPhase.COMPUTING -> 0.96f
    }
    val animatedProgressState = animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = if (reduceMotion || isWaitingForGrip) snap() else tween(280, easing = FormMotion.EaseOutStrong),
        label = "bia_progress_bar",
    )
    val progressProvider: () -> Float = { animatedProgressState.value }

    val segments = remember(isEn) {
        if (isEn) {
            listOf(
                "Right arm" to FormIcons.Hand,
                "Left arm" to FormIcons.Hand,
                "Trunk" to FormIcons.Accessibility,
                "Right leg" to FormIcons.Footprint,
                "Left leg" to FormIcons.Footprint,
            )
        } else {
            listOf(
                "แขนขวา" to FormIcons.Hand,
                "แขนซ้าย" to FormIcons.Hand,
                "ลำตัว" to FormIcons.Accessibility,
                "ขาขวา" to FormIcons.Footprint,
                "ขาซ้าย" to FormIcons.Footprint,
            )
        }
    }
    val activeSegmentIdx = when (biaPhase) {
        BiaScanPhase.WAITING_FOR_GRIP -> -1
        BiaScanPhase.COMPUTING -> 5
        else -> (progressFraction * 5f).toInt().coerceIn(0, 4)
    }

    val statusLabel = when (biaPhase) {
        BiaScanPhase.WAITING_FOR_GRIP -> if (isEn) {
            "Waiting for both hands · starts automatically"
        } else {
            "รอจับมือจับทั้ง 2 ข้าง · เครื่องจะเริ่มวัดเอง"
        }
        BiaScanPhase.COMPUTING -> if (isEn) {
            "Calculating body composition..."
        } else {
            "กำลังคำนวณผลองค์ประกอบร่างกาย..."
        }
        BiaScanPhase.MEASURING_20KHZ,
        BiaScanPhase.MEASURING_100KHZ,
        -> {
            val segName = segments[activeSegmentIdx.coerceIn(0, 4)].first
            if (isEn) "Measuring $segName · hold still" else "กำลังวัด$segName · ยืนนิ่งๆ"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (isEn) "Hold both handles" else "จับมือจับทั้ง 2 ข้าง",
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = if (isEn) {
                        "Thumbs on the metal strips, arms slightly out"
                    } else {
                        "นิ้วโป้งแตะแถบโลหะ กางแขนเล็กน้อย"
                    },
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    color = FormColors.InkSecondary,
                )
            }
            if (lockedWeightKg != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(FormColors.YellowPrimary)
                        .border(2.dp, FormColors.CharcoalInk, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(FormIcons.Check, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(18.dp))
                    Text(
                        text = UnitFormatter.formatWeight(lockedWeightKg, unitSystem),
                        fontFamily = SpaceGrotesk,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
            }
        }

        // Main diagram + live contact/segment checklist card
        FormSurfaceCard(
            modifier = Modifier.weight(1f),
            cornerRadius = 28.dp,
            padding = PaddingValues(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Rear-view silhouette holding handles with ripple grip cues or scan sweep beam
                Box(
                    modifier = Modifier
                        .weight(0.86f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(FormColors.CreamSoft)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BiaRearPostureCanvas(
                        isWaitingForGrip = isWaitingForGrip,
                        activeSegmentIdx = activeSegmentIdx,
                        gripPulseProvider = gripPulseProvider,
                        gripRippleProvider = gripRippleProvider,
                        sweepPhaseProvider = sweepPhaseProvider,
                        reduceMotion = reduceMotion,
                    )
                }

                BiaChecklistColumn(
                    isWaitingForGrip = isWaitingForGrip,
                    segments = segments,
                    activeSegmentIdx = activeSegmentIdx,
                    gripPulseProvider = gripPulseProvider,
                    isEn = isEn,
                    modifier = Modifier.weight(1.14f),
                )
            }

            Spacer(Modifier.height(2.dp))

            BiaCueSlotBanner(
                isWaitingForGrip = isWaitingForGrip,
                biaPhase = biaPhase,
                measureElapsedSec = measureElapsedSec,
                gripPulseProvider = gripPulseProvider,
                reduceMotion = reduceMotion,
                isEn = isEn,
            )

            BiaProgressFooter(
                isWaitingForGrip = isWaitingForGrip,
                statusLabel = statusLabel,
                hasProgress = progressFraction > 0f,
                progressProvider = progressProvider,
                reduceMotion = reduceMotion,
            )
        }
    }
}

@Composable
private fun BiaChecklistColumn(
    isWaitingForGrip: Boolean,
    segments: List<Pair<String, ImageVector>>,
    activeSegmentIdx: Int,
    gripPulseProvider: () -> Float,
    isEn: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isWaitingForGrip) {
            val contacts = remember(isEn) {
                if (isEn) {
                    listOf(
                        Triple("Left hand", FormIcons.Hand, ContactRowState.GRIP_WAIT),
                        Triple("Right hand", FormIcons.Hand, ContactRowState.GRIP_WAIT),
                        Triple("Left foot", FormIcons.Footprint, ContactRowState.CONNECTED),
                        Triple("Right foot", FormIcons.Footprint, ContactRowState.CONNECTED),
                    )
                } else {
                    listOf(
                        Triple("มือซ้าย", FormIcons.Hand, ContactRowState.GRIP_WAIT),
                        Triple("มือขวา", FormIcons.Hand, ContactRowState.GRIP_WAIT),
                        Triple("เท้าซ้าย", FormIcons.Footprint, ContactRowState.CONNECTED),
                        Triple("เท้าขวา", FormIcons.Footprint, ContactRowState.CONNECTED),
                    )
                }
            }
            contacts.forEach { (label, icon, rowState) ->
                BiaContactChecklistItem(
                    label = label,
                    leadingIcon = icon,
                    state = rowState,
                    pulseProvider = if (rowState == ContactRowState.GRIP_WAIT) gripPulseProvider else { { 0f } },
                    isEn = isEn,
                )
            }
        } else {
            segments.forEachIndexed { idx, (label, icon) ->
                val rowState = when {
                    activeSegmentIdx > idx -> ContactRowState.CONNECTED
                    activeSegmentIdx == idx -> ContactRowState.MEASURING_NOW
                    else -> ContactRowState.PENDING
                }
                BiaContactChecklistItem(
                    label = label,
                    leadingIcon = icon,
                    state = rowState,
                    pulseProvider = { 0f },
                    isEn = isEn,
                    compact = true,
                )
            }
        }

        Text(
            text = if (isEn) {
                "Back view · left is your left"
            } else {
                "ภาพมองจากด้านหลัง ซ้ายคือซ้ายของคุณ"
            },
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = FormColors.InkSecondary,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp),
        )
    }
}

@Composable
private fun BiaCueSlotBanner(
    isWaitingForGrip: Boolean,
    biaPhase: BiaScanPhase,
    measureElapsedSec: Int,
    gripPulseProvider: () -> Float,
    reduceMotion: Boolean,
    isEn: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 90.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isWaitingForGrip) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 90.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .drawBehind {
                        val cueBg = if (reduceMotion) {
                            FormColors.YellowPrimary
                        } else {
                            lerp(FormColors.YellowPrimary, FormColors.SurfaceWhite, gripPulseProvider() * 0.85f)
                        }
                        drawRect(cueBg)
                    }
                    .border(3.dp, FormColors.CharcoalInk, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Hand,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier
                        .size(38.dp)
                        .graphicsLayer {
                            val iconScale = if (reduceMotion) 1f else 1f + (gripPulseProvider() * 0.16f)
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (isEn) "Hold the handles now" else "จับมือจับได้เลย",
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isEn) {
                            "Both hands · thumbs on the metal strip"
                        } else {
                            "จับทั้ง 2 ข้าง ให้นิ้วโป้งแตะแถบโลหะ"
                        },
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.CharcoalInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else if (biaPhase == BiaScanPhase.COMPUTING) {
            Text(
                text = if (isEn) "Computing your 8-point results..." else "จับครบ 8 จุดแล้ว · กำลังคำนวณผล...",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
                textAlign = TextAlign.Center,
            )
        } else {
            val secLeft = (10 - measureElapsedSec).coerceAtLeast(1)
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isEn) "About" else "อีก",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Text(
                    text = secLeft.toString(),
                    fontFamily = SpaceGrotesk,
                    fontSize = 54.sp,
                    lineHeight = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = if (isEn) "sec left" else "วินาที",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun BiaProgressFooter(
    isWaitingForGrip: Boolean,
    statusLabel: String,
    hasProgress: Boolean,
    progressProvider: () -> Float,
    reduceMotion: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isWaitingForGrip) FormIcons.TouchApp else FormIcons.Bolt,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = statusLabel,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            BiaProgressPercentText(progressProvider = progressProvider)
        }

        BiaStripedProgressBar(
            hasProgress = hasProgress,
            progressProvider = progressProvider,
            reduceMotion = reduceMotion,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BiaProgressPercentText(progressProvider: () -> Float) {
    Text(
        text = "${(progressProvider() * 100).toInt()}%",
        fontFamily = SpaceGrotesk,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        color = FormColors.InkSecondary,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
        maxLines = 1,
    )
}

/**
 * Matches `.prog` in `mock/index.html`: 30dp white track, 16dp corner radius, 2dp charcoal border,
 * and animated -45deg repeating `#FFD43B` / `#FFE98A` diagonal stripes (800ms linear loop).
 */
@Composable
private fun BiaStripedProgressBar(
    hasProgress: Boolean,
    progressProvider: () -> Float,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val stripePhaseState = if (reduceMotion || !hasProgress) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "bia_stripe_transition")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "bia_stripe_phase",
        )
    }

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(shape)
            .background(FormColors.SurfaceWhite)
            .border(2.dp, FormColors.CharcoalInk, shape),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val fillWidth = size.width * progressProvider().coerceIn(0f, 1f)
            if (fillWidth <= 0f) return@Canvas

            val stripeWidth = 12.dp.toPx()
            val period = 34.dp.toPx()
            val phasePx = stripePhaseState.value * period

            clipRect(right = fillWidth) {
                drawRect(
                    color = FormColors.YellowSoft,
                    size = Size(fillWidth, size.height),
                )
                var x = -size.height - period + phasePx
                while (x < fillWidth + period) {
                    drawLine(
                        color = FormColors.YellowPrimary,
                        start = Offset(x, size.height + stripeWidth),
                        end = Offset(x + size.height + stripeWidth * 2f, -stripeWidth),
                        strokeWidth = stripeWidth,
                    )
                    x += period
                }
            }
        }
    }
}

private enum class ContactRowState {
    GRIP_WAIT,
    CONNECTED,
    MEASURING_NOW,
    PENDING,
}

@Composable
private fun BiaContactChecklistItem(
    label: String,
    leadingIcon: ImageVector,
    state: ContactRowState,
    pulseProvider: () -> Float,
    isEn: Boolean,
    compact: Boolean = false,
) {
    val borderColor = when (state) {
        ContactRowState.GRIP_WAIT -> FormColors.CharcoalInk
        ContactRowState.CONNECTED -> FormColors.SuccessGreen
        ContactRowState.MEASURING_NOW -> FormColors.CharcoalInk
        ContactRowState.PENDING -> FormColors.YellowBorder
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 50.dp else 58.dp)
            .clip(RoundedCornerShape(16.dp))
            .drawBehind {
                val bg = when (state) {
                    ContactRowState.GRIP_WAIT -> lerp(FormColors.YellowSoft, FormColors.YellowPrimary, pulseProvider())
                    ContactRowState.CONNECTED -> FormColors.SurfaceWhite
                    ContactRowState.MEASURING_NOW -> FormColors.YellowHighlight
                    ContactRowState.PENDING -> FormColors.SurfaceMuted.copy(alpha = 0.55f)
                }
                drawRect(bg)
            }
            .border(2.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (state == ContactRowState.PENDING) FormColors.InkMuted else FormColors.CharcoalInk,
            modifier = Modifier.size(if (compact) 22.dp else 24.dp),
        )
        Text(
            text = label,
            fontSize = if (compact) 15.5.sp else 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            color = if (state == ContactRowState.PENDING) FormColors.InkMuted else FormColors.CharcoalInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        when (state) {
            ContactRowState.GRIP_WAIT -> {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(FormColors.CharcoalInk)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = FormIcons.TouchApp,
                        contentDescription = null,
                        tint = FormColors.YellowPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (isEn) "Grip" else "รอจับ",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.YellowPrimary,
                    )
                }
            }
            ContactRowState.CONNECTED -> {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(FormColors.SuccessGreen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FormIcons.Check,
                        contentDescription = null,
                        tint = FormColors.SurfaceWhite,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            ContactRowState.MEASURING_NOW -> {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(FormColors.YellowPrimary)
                        .border(2.dp, FormColors.CharcoalInk, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FormIcons.Bolt,
                        contentDescription = null,
                        tint = FormColors.CharcoalInk,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            ContactRowState.PENDING -> {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(FormColors.SurfaceWhite)
                        .border(1.5.dp, FormColors.InkMutedLight, CircleShape),
                )
            }
        }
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

@Composable
private fun BiaRearPostureCanvas(
    isWaitingForGrip: Boolean,
    activeSegmentIdx: Int,
    gripPulseProvider: () -> Float,
    gripRippleProvider: () -> Float,
    sweepPhaseProvider: () -> Float,
    reduceMotion: Boolean,
) {
    val density = LocalDensity.current
    val stroke25 = remember(density) { Stroke(width = with(density) { 2.5.dp.toPx() }) }
    val stroke30 = remember(density) { Stroke(width = with(density) { 3.dp.toPx() }) }
    val stroke30Round = remember(density) { Stroke(width = with(density) { 3.dp.toPx() }, join = StrokeJoin.Round) }
    val stroke35 = remember(density) { Stroke(width = with(density) { 3.5.dp.toPx() }) }
    val checkStroke = remember(density) {
        Stroke(width = with(density) { 2.6.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val bodyPath = remember { Path() }
    val checkPath = remember { Path() }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val gripPulsePhase = gripPulseProvider()
        val gripRipplePhase = gripRippleProvider()
        val sweepPhase = sweepPhaseProvider()
        val cx = size.width * 0.5f
        val h = size.height
        val w = size.width
        val ink = FormColors.CharcoalInk

        // Kiosk footplate (matching mock/index.html SVG baseplate)
        val plateW = w * 0.68f
        val plateTop = h * 0.87f
        val plateH = h * 0.08f
        val plateRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        drawRoundRect(
            color = FormColors.SurfaceMuted,
            topLeft = Offset(cx - plateW / 2f, plateTop),
            size = Size(plateW, plateH),
            cornerRadius = plateRadius,
        )
        drawRoundRect(
            color = ink,
            topLeft = Offset(cx - plateW / 2f, plateTop),
            size = Size(plateW, plateH),
            cornerRadius = plateRadius,
            style = stroke25,
        )

        // Segment highlight fills matching SEGS order: 0=RA, 1=LA, 2=Trunk, 3=RL, 4=LL
        fun segColor(idx: Int): Color = when {
            isWaitingForGrip -> FormColors.SurfaceWhite
            activeSegmentIdx > idx -> FormColors.YellowPrimary
            activeSegmentIdx == idx -> FormColors.YellowHighlight
            else -> FormColors.SurfaceWhite
        }

        // Torso trapezoid (back view)
        bodyPath.reset()
        bodyPath.moveTo(cx - w * 0.16f, h * 0.25f)
        bodyPath.lineTo(cx + w * 0.16f, h * 0.25f)
        bodyPath.lineTo(cx + w * 0.18f, h * 0.56f)
        bodyPath.lineTo(cx - w * 0.18f, h * 0.56f)
        bodyPath.close()
        drawPath(path = bodyPath, color = segColor(2))
        drawPath(path = bodyPath, color = ink, style = stroke30Round)

        // Head (#FFE98A fill + charcoal outline like mock/index.html)
        drawCircle(color = FormColors.YellowSoft, radius = h * 0.072f, center = Offset(cx, h * 0.13f))
        drawCircle(color = ink, radius = h * 0.072f, center = Offset(cx, h * 0.13f), style = stroke30)

        // Outward arms holding vertical handle grips
        val leftShoulder = Offset(cx - w * 0.16f, h * 0.27f)
        val rightShoulder = Offset(cx + w * 0.16f, h * 0.27f)
        val leftHand = Offset(cx - w * 0.35f, h * 0.56f)
        val rightHand = Offset(cx + w * 0.35f, h * 0.56f)

        // Highlight under-stroke for active/completed arms (LA=1, RA=0)
        if (!isWaitingForGrip && activeSegmentIdx >= 1) {
            drawLine(segColor(1), leftShoulder, leftHand, strokeWidth = 11.dp.toPx(), cap = StrokeCap.Round)
        }
        if (!isWaitingForGrip && activeSegmentIdx >= 0) {
            drawLine(segColor(0), rightShoulder, rightHand, strokeWidth = 11.dp.toPx(), cap = StrokeCap.Round)
        }
        drawLine(ink, leftShoulder, leftHand, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawLine(ink, rightShoulder, rightHand, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)

        // Vertical handle electrode bars (`.hz.grip` pulses yellow during WAITING_FOR_GRIP)
        val handleFill = if (isWaitingForGrip) {
            if (reduceMotion) FormColors.YellowPrimary else lerp(FormColors.SurfaceMuted, FormColors.YellowPrimary, gripPulsePhase)
        } else {
            FormColors.SurfaceMuted
        }
        val handleW = w * 0.11f
        val handleH = h * 0.16f
        for (i in 0..1) {
            val pt = if (i == 0) leftHand else rightHand
            val topLeft = Offset(pt.x - handleW / 2f, pt.y - handleH * 0.25f)
            drawRoundRect(
                color = handleFill,
                topLeft = topLeft,
                size = Size(handleW, handleH),
                cornerRadius = plateRadius,
            )
            drawRoundRect(
                color = ink,
                topLeft = topLeft,
                size = Size(handleW, handleH),
                cornerRadius = plateRadius,
                style = stroke25,
            )
        }

        // Legs to footplate (RL=3, LL=4)
        val leftHip = Offset(cx - w * 0.09f, h * 0.56f)
        val rightHip = Offset(cx + w * 0.09f, h * 0.56f)
        val leftFoot = Offset(cx - w * 0.12f, plateTop)
        val rightFoot = Offset(cx + w * 0.12f, plateTop)
        if (!isWaitingForGrip && activeSegmentIdx >= 4) {
            drawLine(segColor(4), leftHip, leftFoot, strokeWidth = 11.dp.toPx(), cap = StrokeCap.Round)
        }
        if (!isWaitingForGrip && activeSegmentIdx >= 3) {
            drawLine(segColor(3), rightHip, rightFoot, strokeWidth = 11.dp.toPx(), cap = StrokeCap.Round)
        }
        drawLine(ink, leftHip, leftFoot, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(ink, rightHip, rightFoot, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)

        // Dashed bio-impedance circuit lines once all 4 limbs are connected
        if (!isWaitingForGrip) {
            drawLine(ink.copy(alpha = 0.65f), leftHand, rightHand, strokeWidth = 1.8.dp.toPx(), pathEffect = dashEffect)
            drawLine(ink.copy(alpha = 0.65f), leftFoot, rightFoot, strokeWidth = 1.8.dp.toPx(), pathEffect = dashEffect)
        }

        // Helper to draw a crisp checkmark inside solid `.dot.ok` contact badges
        fun drawCheckDot(center: Offset, radiusPx: Float) {
            drawCircle(color = ink, radius = radiusPx, center = center)
            val r = radiusPx * 0.42f
            checkPath.reset()
            checkPath.moveTo(center.x - r, center.y)
            checkPath.lineTo(center.x - r * 0.2f, center.y + r * 0.8f)
            checkPath.lineTo(center.x + r * 1.1f, center.y - r * 0.7f)
            drawPath(
                path = checkPath,
                color = FormColors.YellowPrimary,
                style = checkStroke,
            )
        }

        // Hand contact badges: pulsing yellow + dual expanding ripple rings during WAITING_FOR_GRIP, solid check once measuring
        val handDotRadius = 13.dp.toPx()
        for (i in 0..1) {
            val hand = if (i == 0) leftHand else rightHand
            if (isWaitingForGrip) {
                if (!reduceMotion) {
                    for (ri in 0..1) {
                        val phase = if (ri == 0) gripRipplePhase else (gripRipplePhase + 0.5f) % 1f
                        val r = handDotRadius * (1f + phase * 1.25f)
                        val alpha = (1f - phase).coerceIn(0f, 1f)
                        drawCircle(
                            color = FormColors.YellowPrimary.copy(alpha = alpha),
                            radius = r,
                            center = hand,
                            style = stroke35,
                        )
                    }
                }
                drawCircle(color = FormColors.YellowPrimary, radius = handDotRadius, center = hand)
                drawCircle(color = ink, radius = handDotRadius, center = hand, style = stroke25)
                // Inner pulsing attention dot inside yellow hand circle
                val innerR = 4.dp.toPx() * (1f + gripPulsePhase * 0.25f)
                drawCircle(color = ink, radius = innerR, center = hand)
            } else {
                drawCheckDot(hand, handDotRadius)
            }
        }

        // Foot contact badges: always locked (`✓`) because weight already stabilized on the footplates
        val footDotRadius = 11.dp.toPx()
        drawCheckDot(Offset(leftFoot.x, leftFoot.y - 4.dp.toPx()), footDotRadius)
        drawCheckDot(Offset(rightFoot.x, rightFoot.y - 4.dp.toPx()), footDotRadius)

        // Horizontal scanning sweep beam (`.sweep` in mock/index.html) ONLY while actively measuring
        if (!isWaitingForGrip) {
            val sweepY = h * (0.08f + sweepPhase * 0.82f)
            drawLine(
                color = FormColors.YellowPrimary.copy(alpha = 0.55f),
                start = Offset(w * 0.06f, sweepY),
                end = Offset(w * 0.94f, sweepY),
                strokeWidth = 14.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ink,
                start = Offset(w * 0.08f, sweepY),
                end = Offset(w * 0.92f, sweepY),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
