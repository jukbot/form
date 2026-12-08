package app.form.ui.kiosk

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.audio.LocalFormSound
import app.form.model.CanonicalScan
import app.form.model.ScanHistoryRules
import app.form.model.ScanMode
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSegmentedControl
import app.form.ui.kit.FormSurfaceCard
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.launch

private const val VISIBLE_CHART_SLOTS = 8

private enum class MarkerShape {
    CIRCLE,
    SQUARE,
    TRIANGLE,
}

/**
 * Viewport-clipped, gesture-scrollable 3-track line chart supporting up to 365 scans in O(1) GPU memory.
 * Features:
 * - Direct horizontal touch swipe & fling physics on the chart canvas
 * - Clean bottom interactive scrollbar (tap or drag) with NO left/right arrow buttons
 * - Prominent "ไปที่ผลล่าสุด" jump button whenever scrolled away from latest results
 * - Tap any column to select; tap again (or tap "ดูเชิงลึก" below) to inspect full details
 */
@Composable
internal fun HistoryScrollableChartCard(
    chronological: List<CanonicalScan>,
    selectedDescIndex: Int,
    isEn: Boolean,
    unitSystem: UnitSystem,
    onSelectDescIndex: (Int) -> Unit,
    onOpenDetail: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sound = LocalFormSound.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val n = chronological.size
    val canScroll = n > VISIBLE_CHART_SLOTS
    val selectedChronoIdx = (n - 1 - selectedDescIndex).coerceIn(0, (n - 1).coerceAtLeast(0))

    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    val colPitchPx = if (viewportWidthPx > 0f) {
        if (canScroll) viewportWidthPx / VISIBLE_CHART_SLOTS.toFloat() else viewportWidthPx / n.coerceAtLeast(1).toFloat()
    } else {
        1f
    }
    val contentWidthPx = colPitchPx * n
    val maxScrollPx = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)

    val scrollAnim = remember(n) { Animatable(0f) }
    var initializedForN by remember(n) { mutableStateOf(false) }
    var hasUserSwiped by remember(n) { mutableStateOf(false) }

    // Start scrolled all the way to the right (latest 8 results) on initial layout
    LaunchedEffect(maxScrollPx, initializedForN) {
        if (viewportWidthPx > 0f && !initializedForN) {
            val targetScroll = if (canScroll) {
                val selCenter = (selectedChronoIdx + 0.5f) * colPitchPx
                if (selectedDescIndex == 0) {
                    maxScrollPx
                } else {
                    (selCenter - viewportWidthPx / 2f).coerceIn(0f, maxScrollPx)
                }
            } else {
                0f
            }
            scrollAnim.snapTo(targetScroll)
            initializedForN = true
        }
    }

    val isAtLatest by remember(canScroll, maxScrollPx, colPitchPx) {
        derivedStateOf {
            val s = scrollAnim.value.coerceIn(0f, maxScrollPx)
            !canScroll || s >= maxScrollPx - colPitchPx * 0.45f
        }
    }

    val visibleRange by remember(n, viewportWidthPx, colPitchPx, maxScrollPx) {
        derivedStateOf {
            if (viewportWidthPx > 0f && colPitchPx > 0f && n > 0) {
                val s = scrollAnim.value.coerceIn(0f, maxScrollPx)
                val first = floor(s / colPitchPx).toInt().coerceIn(0, n - 1)
                val last = (ceil((s + viewportWidthPx) / colPitchPx).toInt() - 1).coerceIn(first, n - 1)
                first to last
            } else {
                0 to (n - 1).coerceAtLeast(0)
            }
        }
    }
    val (firstVisIdx, lastVisIdx) = visibleRange

    val weightValues = remember(chronological, unitSystem) {
        chronological.map { s -> UnitFormatter.convertWeight(s.weightKg, unitSystem) }
    }
    val muscleValues = remember(chronological, unitSystem) {
        chronological.map { s -> s.muscleKg?.let { UnitFormatter.convertWeight(it, unitSystem) } }
    }
    val fatValues = remember(chronological) {
        chronological.map { it.bodyFatPct }
    }

    val weightBounds = remember(weightValues) { computeBounds(weightValues) }
    val muscleBounds = remember(muscleValues) { computeBounds(muscleValues.filterNotNull()) }
    val fatBounds = remember(fatValues) { computeBounds(fatValues.filterNotNull()) }

    val dateLabels = remember(chronological, isEn) {
        val cal = Calendar.getInstance(TimeZone.getDefault())
        var prevYear = -1
        chronological.mapIndexed { idx, scan ->
            cal.timeInMillis = scan.measuredAtEpochMs
            val yr = cal.get(Calendar.YEAR)
            val showYr = (idx == 0 && canScroll) || (prevYear != -1 && yr != prevYear)
            prevYear = yr
            val d = cal.get(Calendar.DAY_OF_MONTH)
            val m = cal.get(Calendar.MONTH) + 1
            if (showYr) {
                val yy = if (isEn) (yr % 100) else ((yr + 543) % 100)
                "$d/$m/${yy.toString().padStart(2, '0')}"
            } else {
                "$d/$m"
            }
        }
    }

    val valueTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = FormColors.CharcoalInk.toArgb()
            textSize = with(density) { 11.5.sp.toPx() }
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }
    val valueTextBoldPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = FormColors.CharcoalInk.toArgb()
            textSize = with(density) { 12.sp.toPx() }
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    val axisTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = FormColors.InkSecondary.toArgb()
            textSize = with(density) { 11.sp.toPx() }
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }

    val rangeText = remember(firstVisIdx, lastVisIdx, chronological, isEn) {
        if (chronological.isEmpty()) "" else {
            val a = formatKioskShortDate(chronological[firstVisIdx].measuredAtEpochMs, isEn, includeYear = false)
            val b = formatKioskShortDate(chronological[lastVisIdx].measuredAtEpochMs, isEn, includeYear = true)
            if (firstVisIdx == lastVisIdx) b else "$a – $b"
        }
    }
    val visibleCount = (lastVisIdx - firstVisIdx + 1).coerceAtLeast(1)

    FormSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        borderStroke = BorderStroke(1.5.dp, FormColors.YellowBorder),
    ) {
        // Header: visible date range + "ปัดดูผลเก่า" hint OR "ไปที่ผลล่าสุด" jump button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rangeText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (canScroll) {
                        if (isEn) "Showing $visibleCount of $n scans" else "แสดง $visibleCount จาก $n ครั้ง"
                    } else {
                        if (isEn) "$n scan(s)" else "$n ครั้ง"
                    },
                    fontSize = 12.sp,
                    color = FormColors.InkSecondary,
                    maxLines = 1,
                )
            }

            if (canScroll && !isAtLatest) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(CircleShape)
                        .background(FormColors.YellowPrimary)
                        .border(2.dp, FormColors.CharcoalInk, CircleShape)
                        .clickable {
                            sound.playButtonTap()
                            hasUserSwiped = true
                            onSelectDescIndex(0)
                            scope.launch {
                                scrollAnim.animateTo(
                                    targetValue = maxScrollPx,
                                    animationSpec = tween(280, easing = FormMotion.EaseOutStrong),
                                )
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (isEn) "Latest" else "ไปที่ผลล่าสุด",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Icon(
                        FormIcons.ArrowForward,
                        contentDescription = null,
                        tint = FormColors.CharcoalInk,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else if (canScroll && !hasUserSwiped) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(FormColors.YellowSoft)
                        .border(1.5.dp, FormColors.CharcoalInk, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(FormIcons.ArrowBack, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(14.dp))
                    Text(
                        text = if (isEn) "Swipe older" else "ปัดดูผลเก่า",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
            }
        }

        // Unified 3-track chart grid: Fixed Left Legend + Gesture-Scrollable Viewport Canvas
        val unitWeight = if (unitSystem == UnitSystem.IMPERIAL) "lb" else "kg"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Fixed Left Legend column (aligned with 3 equal tracks + bottom date axis)
            Column(
                modifier = Modifier
                    .width(82.dp)
                    .fillMaxSize(),
            ) {
                LegendTrackRow(
                    title = if (isEn) "Weight" else "น้ำหนัก",
                    unit = unitWeight,
                    shape = MarkerShape.CIRCLE,
                    dashPattern = null,
                    modifier = Modifier.weight(1f),
                )
                LegendTrackRow(
                    title = if (isEn) "Muscle" else "กล้ามเนื้อ",
                    unit = unitWeight,
                    shape = MarkerShape.SQUARE,
                    dashPattern = floatArrayOf(10f, 7f),
                    modifier = Modifier.weight(1f),
                )
                LegendTrackRow(
                    title = if (isEn) "Body fat" else "% ไขมัน",
                    unit = "%",
                    shape = MarkerShape.TRIANGLE,
                    dashPattern = floatArrayOf(4f, 6f),
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = if (isEn) "Date" else "วัน/เดือน",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.InkMuted,
                    )
                }
            }

            // Interactive viewport-clipped chart canvas (handles up to 365 scans smoothly)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .onSizeChanged { sz ->
                        viewportWidthPx = sz.width.toFloat()
                    }
                    .pointerInput(n, colPitchPx, maxScrollPx, selectedDescIndex) {
                        detectTapGestures { offset ->
                            if (n == 0 || colPitchPx <= 0f) return@detectTapGestures
                            val contentX = offset.x + scrollAnim.value
                            val tappedChrono = (contentX / colPitchPx).toInt().coerceIn(0, n - 1)
                            val tappedDesc = (n - 1 - tappedChrono).coerceIn(0, n - 1)
                            sound.playButtonTap()
                            if (tappedDesc == selectedDescIndex) {
                                onOpenDetail(tappedDesc)
                            } else {
                                onSelectDescIndex(tappedDesc)
                            }
                        }
                    }
                    .pointerInput(n, maxScrollPx) {
                        if (!canScroll) return@pointerInput
                        val velocityTracker = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                hasUserSwiped = true
                                velocityTracker.resetTracking()
                                scope.launch { scrollAnim.stop() }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                scope.launch {
                                    scrollAnim.snapTo((scrollAnim.value - dragAmount).coerceIn(0f, maxScrollPx))
                                }
                            },
                            onDragEnd = {
                                val velocityX = velocityTracker.calculateVelocity().x
                                scope.launch {
                                    scrollAnim.updateBounds(lowerBound = 0f, upperBound = maxScrollPx)
                                    scrollAnim.animateDecay(
                                        initialVelocity = -velocityX,
                                        animationSpec = exponentialDecay(frictionMultiplier = 1.6f),
                                    )
                                }
                            },
                        )
                    },
            ) {
                val seriesPath = remember { Path() }
                val triPath = remember { Path() }
                val muscleDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f) }
                val fatDash = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f) }
                val selectionStroke = remember(density) { Stroke(width = with(density) { 2.dp.toPx() }) }
                val solidSeriesStroke = remember(density) {
                    Stroke(
                        width = with(density) { 2.4.dp.toPx() },
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                }
                val muscleSeriesStroke = remember(density, muscleDash) {
                    Stroke(
                        width = with(density) { 2.4.dp.toPx() },
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = muscleDash,
                    )
                }
                val fatSeriesStroke = remember(density, fatDash) {
                    Stroke(
                        width = with(density) { 2.4.dp.toPx() },
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = fatDash,
                    )
                }
                val markerStroke = remember(density) { Stroke(width = with(density) { 1.8.dp.toPx() }) }
                val markerTriStroke = remember(density) {
                    Stroke(width = with(density) { 1.8.dp.toPx() }, join = StrokeJoin.Round)
                }
                val leftFadeColors = remember {
                    listOf(FormColors.SurfaceWhite.copy(alpha = 0.92f), Color.Transparent)
                }
                val rightFadeColors = remember {
                    listOf(Color.Transparent, FormColors.SurfaceWhite.copy(alpha = 0.92f))
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (n == 0 || colPitchPx <= 0f) return@Canvas
                    val scrollPx = scrollAnim.value.coerceIn(0f, maxScrollPx)
                    val axisH = 24.dp.toPx()
                    val plotTotalH = (size.height - axisH).coerceAtLeast(60f)
                    val trackH = plotTotalH / 3f

                    val drawFirstVis = floor(scrollPx / colPitchPx).toInt().coerceIn(0, n - 1)
                    val drawLastVis = (ceil((scrollPx + size.width) / colPitchPx).toInt() - 1).coerceIn(drawFirstVis, n - 1)
                    val startDraw = (drawFirstVis - 1).coerceAtLeast(0)
                    val endDraw = (drawLastVis + 1).coerceAtMost(n - 1)

                    fun xOf(chronoIdx: Int): Float = (chronoIdx + 0.5f) * colPitchPx - scrollPx

                    // Highlight selected column across all 3 tracks + date axis
                    if (selectedChronoIdx in startDraw..endDraw) {
                        val selX = xOf(selectedChronoIdx)
                        val bandW = (colPitchPx * 0.86f).coerceIn(28.dp.toPx(), 52.dp.toPx())
                        val bandCorner = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        drawRoundRect(
                            color = FormColors.YellowSoft.copy(alpha = 0.85f),
                            topLeft = Offset(selX - bandW / 2f, 2.dp.toPx()),
                            size = Size(bandW, size.height - 4.dp.toPx()),
                            cornerRadius = bandCorner,
                        )
                        drawRoundRect(
                            color = FormColors.CharcoalInk,
                            topLeft = Offset(selX - bandW / 2f, 2.dp.toPx()),
                            size = Size(bandW, size.height - 4.dp.toPx()),
                            cornerRadius = bandCorner,
                            style = selectionStroke,
                        )
                    }

                    // Horizontal separators between tracks
                    for (t in 1..3) {
                        val y = trackH * t
                        drawLine(
                            color = FormColors.DividerWarm,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    // Draw each of the 3 series
                    fun drawSeries(
                        trackIndex: Int,
                        values: List<Double?>,
                        bounds: Pair<Double, Double>,
                        shape: MarkerShape,
                        seriesStroke: Stroke,
                    ) {
                        val trackTop = trackH * trackIndex
                        val topPad = 20.dp.toPx()
                        val bottomPad = 10.dp.toPx()
                        val usableH = (trackH - topPad - bottomPad).coerceAtLeast(10f)
                        val (minV, span) = bounds

                        seriesPath.reset()
                        var penDown = false
                        val visiblePoints = ArrayList<Triple<Int, Offset, Double>>(endDraw - startDraw + 1)

                        for (i in startDraw..endDraw) {
                            val v = values[i]
                            if (v == null) {
                                penDown = false
                                continue
                            }
                            val x = xOf(i)
                            val norm = ((v - minV) / span).toFloat().coerceIn(0f, 1f)
                            val y = trackTop + topPad + (1f - norm) * usableH
                            val pt = Offset(x, y)
                            visiblePoints.add(Triple(i, pt, v))
                            if (!penDown) {
                                seriesPath.moveTo(x, y)
                                penDown = true
                            } else {
                                seriesPath.lineTo(x, y)
                            }
                        }

                        if (visiblePoints.size > 1) {
                            drawPath(
                                path = seriesPath,
                                color = FormColors.CharcoalInk,
                                style = seriesStroke,
                            )
                        }

                        for ((idx, pt, value) in visiblePoints) {
                            if (pt.x < -16f || pt.x > size.width + 16f) continue
                            val isSelected = idx == selectedChronoIdx
                            val fill = if (isSelected) FormColors.YellowPrimary else FormColors.CharcoalInk
                            val r = if (isSelected) 5.5.dp.toPx() else 4.dp.toPx()
                            when (shape) {
                                MarkerShape.CIRCLE -> {
                                    drawCircle(color = fill, radius = r, center = pt)
                                    if (isSelected) {
                                        drawCircle(color = FormColors.CharcoalInk, radius = r, center = pt, style = markerStroke)
                                    }
                                }
                                MarkerShape.SQUARE -> {
                                    val tl = Offset(pt.x - r, pt.y - r)
                                    val sz = Size(r * 2f, r * 2f)
                                    drawRect(color = fill, topLeft = tl, size = sz)
                                    if (isSelected) {
                                        drawRect(color = FormColors.CharcoalInk, topLeft = tl, size = sz, style = markerStroke)
                                    }
                                }
                                MarkerShape.TRIANGLE -> {
                                    triPath.reset()
                                    triPath.moveTo(pt.x, pt.y - r * 1.2f)
                                    triPath.lineTo(pt.x + r * 1.1f, pt.y + r * 0.9f)
                                    triPath.lineTo(pt.x - r * 1.1f, pt.y + r * 0.9f)
                                    triPath.close()
                                    drawPath(triPath, color = fill)
                                    if (isSelected) {
                                        drawPath(triPath, color = FormColors.CharcoalInk, style = markerTriStroke)
                                    }
                                }
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                UnitFormatter.formatOneDecimal(value),
                                pt.x,
                                pt.y - 8.dp.toPx(),
                                if (isSelected) valueTextBoldPaint else valueTextPaint,
                            )
                        }
                    }

                    drawSeries(0, weightValues, weightBounds, MarkerShape.CIRCLE, solidSeriesStroke)
                    drawSeries(1, muscleValues, muscleBounds, MarkerShape.SQUARE, muscleSeriesStroke)
                    drawSeries(2, fatValues, fatBounds, MarkerShape.TRIANGLE, fatSeriesStroke)

                    // Bottom Date Axis Labels
                    val dateBaselineY = plotTotalH + axisH * 0.72f
                    for (i in startDraw..endDraw) {
                        val x = xOf(i)
                        if (x < -12f || x > size.width + 12f) continue
                        val isSel = i == selectedChronoIdx
                        drawContext.canvas.nativeCanvas.drawText(
                            dateLabels[i],
                            x,
                            dateBaselineY,
                            if (isSel) valueTextBoldPaint else axisTextPaint,
                        )
                    }

                    // Subtle left/right fade masks when more scans exist off-screen (no arrow buttons)
                    val fadeW = 24.dp.toPx()
                    if (canScroll && scrollPx > 4f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = leftFadeColors,
                                startX = 0f,
                                endX = fadeW,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fadeW, size.height),
                        )
                    }
                    if (canScroll && scrollPx < maxScrollPx - 4f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = rightFadeColors,
                                startX = size.width - fadeW,
                                endX = size.width,
                            ),
                            topLeft = Offset(size.width - fadeW, 0f),
                            size = Size(fadeW, size.height),
                        )
                    }
                }
            }
        }

        // Bottom interactive Scrollbar (ONLY when > 8 scans; supports tap & drag scrubbing, NO left/right buttons)
        if (canScroll && maxScrollPx > 0f) {
            HistoryChartScrollbar(
                scrollFractionProvider = { (scrollAnim.value.coerceIn(0f, maxScrollPx) / maxScrollPx).coerceIn(0f, 1f) },
                visibleFraction = (VISIBLE_CHART_SLOTS.toFloat() / n.toFloat()).coerceIn(0.08f, 1f),
                onScrubToFraction = { frac ->
                    hasUserSwiped = true
                    scope.launch {
                        scrollAnim.snapTo((frac * maxScrollPx).coerceIn(0f, maxScrollPx))
                    }
                },
                onTapToFraction = { frac ->
                    sound.playButtonTap()
                    hasUserSwiped = true
                    scope.launch {
                        scrollAnim.animateTo(
                            targetValue = (frac * maxScrollPx).coerceIn(0f, maxScrollPx),
                            animationSpec = tween(220, easing = FormMotion.EaseOutStrong),
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 88.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun LegendTrackRow(
    title: String,
    unit: String,
    shape: MarkerShape,
    dashPattern: FloatArray?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = unit,
                fontFamily = SpaceGrotesk,
                fontSize = 11.sp,
                color = FormColors.InkSecondary,
            )
            val legendDashEffect = remember(dashPattern) { dashPattern?.let { PathEffect.dashPathEffect(it, 0f) } }
            val triPath = remember { Path() }
            Canvas(modifier = Modifier.size(width = 36.dp, height = 10.dp)) {
                val cy = size.height / 2f
                drawLine(
                    color = FormColors.CharcoalInk,
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = legendDashEffect,
                )
                val cx = size.width / 2f
                val r = 3.5.dp.toPx()
                when (shape) {
                    MarkerShape.CIRCLE -> drawCircle(FormColors.CharcoalInk, r, Offset(cx, cy))
                    MarkerShape.SQUARE -> drawRect(FormColors.CharcoalInk, Offset(cx - r, cy - r), Size(r * 2f, r * 2f))
                    MarkerShape.TRIANGLE -> {
                        triPath.reset()
                        triPath.moveTo(cx, cy - r * 1.15f)
                        triPath.lineTo(cx + r * 1.05f, cy + r * 0.9f)
                        triPath.lineTo(cx - r * 1.05f, cy + r * 0.9f)
                        triPath.close()
                        drawPath(triPath, FormColors.CharcoalInk)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryChartScrollbar(
    scrollFractionProvider: () -> Float,
    visibleFraction: Float,
    onScrubToFraction: (Float) -> Unit,
    onTapToFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .height(28.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .pointerInput(visibleFraction) {
                detectTapGestures { offset ->
                    if (trackWidthPx <= 0f) return@detectTapGestures
                    val thumbW = (trackWidthPx * visibleFraction).coerceAtLeast(32.dp.toPx())
                    val usable = (trackWidthPx - thumbW).coerceAtLeast(1f)
                    val frac = ((offset.x - thumbW / 2f) / usable).coerceIn(0f, 1f)
                    onTapToFraction(frac)
                }
            }
            .pointerInput(visibleFraction) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (trackWidthPx <= 0f) return@detectHorizontalDragGestures
                    val thumbW = (trackWidthPx * visibleFraction).coerceAtLeast(32.dp.toPx())
                    val usable = (trackWidthPx - thumbW).coerceAtLeast(1f)
                    val frac = ((change.position.x - thumbW / 2f) / usable).coerceIn(0f, 1f)
                    onScrubToFraction(frac)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val railH = 8.dp.toPx()
            val railTop = (size.height - railH) / 2f
            drawRoundRect(
                color = FormColors.SurfaceMuted,
                topLeft = Offset(0f, railTop),
                size = Size(size.width, railH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            val thumbH = 12.dp.toPx()
            val thumbTop = (size.height - thumbH) / 2f
            val thumbW = (size.width * visibleFraction).coerceIn(32.dp.toPx(), size.width)
            val thumbX = ((size.width - thumbW) * scrollFractionProvider().coerceIn(0f, 1f)).coerceIn(0f, size.width - thumbW)
            drawRoundRect(
                color = FormColors.CharcoalInk,
                topLeft = Offset(thumbX, thumbTop),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
        }
    }
}

