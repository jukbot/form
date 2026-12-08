package app.form.ui.kiosk

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.session.BiaScanPhase
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.rememberReducedMotion
import kotlinx.coroutines.delay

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
