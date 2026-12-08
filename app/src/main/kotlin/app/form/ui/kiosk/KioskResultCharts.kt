package app.form.ui.kiosk

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormStatusPill
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.MetricStatus
import app.form.ui.kit.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

internal data class SegmentEntry(
    val label: String,
    val muscleKg: Double,
    val musclePct: Double,
    val fatKg: Double,
    val fatPct: Double,
    val muscleDeltaText: String? = null,
    val fatDeltaText: String? = null,
)

@Composable
internal fun DeltaBadge(
    text: String,
    modifier: Modifier = Modifier,
    onDark: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (onDark) Color(0xFF3A3529) else FormColors.SurfaceMuted)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (onDark) FormColors.YellowPrimary else FormColors.CharcoalInk,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
    }
}

@Composable
internal fun CoreMetricTile(
    title: String,
    valueText: String,
    bandText: String,
    status: MetricStatus,
    statusLabel: String,
    modifier: Modifier = Modifier,
) {
    FormSurfaceCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        padding = PaddingValues(14.dp),
        borderStroke = BorderStroke(1.5.dp, FormColors.YellowBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = FormColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            FormStatusPill(label = statusLabel, status = status)
        }
        Text(
            text = valueText,
            style = FormNumericTypography.metricLarge,
            color = FormColors.CharcoalInk,
        )
        Text(
            text = bandText,
            fontSize = 13.sp,
            color = FormColors.InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun CompactChipCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    deltaText: String? = null,
) {
    FormSurfaceCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        borderStroke = BorderStroke(1.5.dp, FormColors.YellowBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                color = FormColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!deltaText.isNullOrBlank()) {
                DeltaBadge(text = deltaText, modifier = Modifier.padding(start = 6.dp))
            }
        }
        Text(value, style = FormNumericTypography.metricMedium, color = FormColors.CharcoalInk)
    }
}

@Composable
internal fun CompositionRow(
    label: String,
    valueText: String,
    bandText: String,
    status: MetricStatus,
    isEn: Boolean,
    deltaText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                if (!deltaText.isNullOrBlank()) {
                    DeltaBadge(text = deltaText)
                }
            }
            Text(bandText, fontSize = 13.sp, color = FormColors.InkMuted)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(valueText, style = FormNumericTypography.metricMedium, color = FormColors.CharcoalInk)
            FormStatusPill(label = statusLabel(status, isEn), status = status)
        }
    }
}

@Composable
internal fun StaggeredEntrance(
    key: Any?,
    delayMs: Int,
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    val progress = remember(key) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(key, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            if (delayMs > 0) delay(delayMs.toLong())
            progress.animateTo(1f, tween(240, easing = FormMotion.EaseOutStrong))
        }
    }
    Box(
        modifier = if (reduceMotion) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = progress.value
                    alpha = p
                    translationY = (1f - p) * 10.dp.toPx()
                }
        },
    ) {
        content()
    }
}

@Composable
internal fun ScoreRingCanvas(
    score: Int,
    progressProvider: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val stroke = remember(density) {
        Stroke(width = with(density) { 10.dp.toPx() }, cap = StrokeCap.Round)
    }
    Canvas(modifier = modifier) {
        val strokePx = stroke.width
        val inset = strokePx / 2f
        val ringSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
            color = Color(0xFF3A3529),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = ringSize,
            style = stroke,
        )
        drawArc(
            color = FormColors.YellowPrimary,
            startAngle = -90f,
            sweepAngle = (score / 100f) * 360f * progressProvider(),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = ringSize,
            style = stroke,
        )
    }
}

@Composable
internal fun SegmentCalloutBox(
    entry: SegmentEntry,
    selected: Boolean,
    isEn: Boolean,
    unitSystem: UnitSystem = UnitSystem.METRIC,
    onClick: () -> Unit,
) {
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = FormMotion.pressSpec(reduceMotion, pressed),
        label = "segment_callout_press",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = pressScaleState.value
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) FormColors.YellowPrimary else FormColors.SurfaceWhite)
            .border(
                width = if (selected) 2.dp else 1.5.dp,
                color = if (selected) FormColors.CharcoalInk else FormColors.YellowBorder,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
            ) {
                sound.playButtonTap()
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = entry.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
            maxLines = 1,
        )
        Text(
            text = "${if (isEn) "M" else "ก"} ${UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(entry.muscleKg, unitSystem))} · ${if (isEn) "F" else "ข"} ${UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(entry.fatKg, unitSystem))}",
            fontFamily = SpaceGrotesk,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
        )
        if (!entry.muscleDeltaText.isNullOrBlank() || !entry.fatDeltaText.isNullOrBlank()) {
            val mDl = entry.muscleDeltaText ?: "0.0"
            val fDl = entry.fatDeltaText ?: "0.0"
            Text(
                text = "Δ $mDl / $fDl",
                fontFamily = SpaceGrotesk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.InkSecondary,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
    }
}

private val SEGMENTAL_LEADER_DASH = PathEffect.dashPathEffect(floatArrayOf(7f, 5f), 0f)

@Composable
internal fun SegmentalLeaderOverlay(selectedIdx: Int) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val leaders = listOf(
            // 0: Left arm -> left side top
            Offset(0f, h * 0.30f) to Offset(w * 0.24f, h * 0.32f),
            // 1: Right arm -> right side top
            Offset(w, h * 0.22f) to Offset(w * 0.76f, h * 0.32f),
            // 2: Trunk -> right side mid
            Offset(w, h * 0.50f) to Offset(w * 0.62f, h * 0.43f),
            // 3: Left leg -> left side bottom
            Offset(0f, h * 0.72f) to Offset(w * 0.40f, h * 0.76f),
            // 4: Right leg -> right side bottom
            Offset(w, h * 0.78f) to Offset(w * 0.60f, h * 0.76f),
        )
        leaders.forEachIndexed { idx, (start, end) ->
            val active = idx == selectedIdx
            drawLine(
                color = if (active) FormColors.CharcoalInk else FormColors.BorderDashed,
                start = start,
                end = end,
                strokeWidth = if (active) 2.5.dp.toPx() else 1.5.dp.toPx(),
                pathEffect = SEGMENTAL_LEADER_DASH,
            )
        }
    }
}

@Composable
internal fun SegmentalSilhouetteCanvas(
    selectedIdx: Int,
    modifier: Modifier = Modifier,
) {
    val trunkPath = remember { Path() }
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val h = size.height
        val w = size.width
        val ink = FormColors.CharcoalInk

        fun segColor(idx: Int): Color = if (idx == selectedIdx) FormColors.YellowPrimary else FormColors.SurfaceWhite

        drawCircle(color = FormColors.SurfaceWhite, radius = h * 0.08f, center = Offset(cx, h * 0.12f))
        drawCircle(color = ink, radius = h * 0.08f, center = Offset(cx, h * 0.12f), style = Stroke(width = 2.dp.toPx()))

        // Trunk (idx 2)
        trunkPath.reset()
        trunkPath.moveTo(cx - w * 0.18f, h * 0.24f)
        trunkPath.lineTo(cx + w * 0.18f, h * 0.24f)
        trunkPath.lineTo(cx + w * 0.14f, h * 0.56f)
        trunkPath.lineTo(cx - w * 0.14f, h * 0.56f)
        trunkPath.close()
        drawPath(trunkPath, color = segColor(2))
        drawPath(trunkPath, color = ink, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))

        // Left Arm (idx 0) & Right Arm (idx 1)
        drawLine(if (selectedIdx == 0) FormColors.YellowPrimary else FormColors.InkMutedLight, Offset(cx - w * 0.20f, h * 0.26f), Offset(cx - w * 0.36f, h * 0.52f), strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
        drawLine(if (selectedIdx == 1) FormColors.YellowPrimary else FormColors.InkMutedLight, Offset(cx + w * 0.20f, h * 0.26f), Offset(cx + w * 0.36f, h * 0.52f), strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)

        // Left Leg (idx 3) & Right Leg (idx 4)
        drawLine(if (selectedIdx == 3) FormColors.YellowPrimary else FormColors.InkMutedLight, Offset(cx - w * 0.10f, h * 0.58f), Offset(cx - w * 0.14f, h * 0.92f), strokeWidth = 11.dp.toPx(), cap = StrokeCap.Round)
        drawLine(if (selectedIdx == 4) FormColors.YellowPrimary else FormColors.InkMutedLight, Offset(cx + w * 0.10f, h * 0.58f), Offset(cx + w * 0.14f, h * 0.92f), strokeWidth = 11.dp.toPx(), cap = StrokeCap.Round)
    }
}

internal fun rangeStatus(value: Double, low: Double, high: Double): MetricStatus = when {
    value < low -> MetricStatus.LOW
    value > high -> MetricStatus.HIGH
    else -> MetricStatus.NORMAL
}

internal fun statusLabel(status: MetricStatus, isEn: Boolean): String = when (status) {
    MetricStatus.NORMAL -> if (isEn) "✓ Normal" else "✓ ปกติ"
    MetricStatus.HIGH -> if (isEn) "+ High" else "+ สูง"
    MetricStatus.LOW -> if (isEn) "− Low" else "− ต่ำ"
    MetricStatus.NA -> "—"
}

@Composable
internal fun AutoClearCountdownLabel(
    isEn: Boolean,
    inactivityRemainingFlow: StateFlow<Int>?,
) {
    val sec = inactivityRemainingFlow?.collectAsState()?.value ?: 180
    Text(
        text = if (isEn) "Auto-clear in ${sec}s" else "ล้างหน้าจอใน $sec วิ",
        fontFamily = SpaceGrotesk,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = FormColors.InkMuted,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}
