package app.form.ui.kiosk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.form.theme.FormColors

@Composable
internal fun BiaRearPostureCanvas(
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
