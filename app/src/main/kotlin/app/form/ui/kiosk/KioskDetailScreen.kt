package app.form.ui.kiosk

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.model.CanonicalScan
import app.form.model.ScanMode
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSegmentedControl
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormVoiceCaptionBar
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.rememberReducedMotion
import java.util.Calendar
import java.util.TimeZone
import app.form.model.ScanEvaluator
import kotlin.math.abs
import kotlin.math.roundToInt

private val THAI_SHORT_MONTHS = arrayOf(
    "ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.",
    "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.",
)
private val EN_SHORT_MONTHS = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

internal fun formatKioskShortDate(epochMs: Long, isEn: Boolean, includeYear: Boolean = true): String {
    val cal = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = epochMs }
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val monthIdx = cal.get(Calendar.MONTH).coerceIn(0, 11)
    val year = cal.get(Calendar.YEAR)
    return if (isEn) {
        if (includeYear) "$day ${EN_SHORT_MONTHS[monthIdx]} $year" else "$day ${EN_SHORT_MONTHS[monthIdx]}"
    } else {
        val beShort = (year + 543) % 100
        if (includeYear) "$day ${THAI_SHORT_MONTHS[monthIdx]} ${beShort.toString().padStart(2, '0')}" else "$day ${THAI_SHORT_MONTHS[monthIdx]}"
    }
}

internal fun formatSignedDelta(
    current: Double?,
    previous: Double?,
    decimals: Int = 1,
    unitSuffix: String = "",
): String? {
    if (current == null || previous == null) return null
    val diff = current - previous
    val formatted = when (decimals) {
        0 -> {
            val rounded = diff.roundToInt()
            if (rounded > 0) "+$rounded" else if (rounded < 0) "−${abs(rounded)}" else "0"
        }
        2 -> {
            val sign = if (diff > 0.004) "+" else if (diff < -0.004) "−" else ""
            "$sign${UnitFormatter.formatTwoDecimals(abs(diff))}"
        }
        else -> {
            val sign = if (diff > 0.04) "+" else if (diff < -0.04) "−" else ""
            "$sign${UnitFormatter.formatOneDecimal(abs(diff))}"
        }
    }
    return if (unitSuffix.isEmpty()) formatted else "$formatted$unitSuffix"
}

internal fun formatSignedMassDelta(
    currentKg: Double?,
    previousKg: Double?,
    unitSystem: UnitSystem,
): String? {
    if (currentKg == null || previousKg == null) return null
    val curr = UnitFormatter.convertWeight(currentKg, unitSystem)
    val prev = UnitFormatter.convertWeight(previousKg, unitSystem)
    return formatSignedDelta(curr, prev, decimals = 1)
}

/**
 * Navigation context when [KioskDetailScreen] is opened from Member History drill-down
 * (replaces 7 nullable boolean/label/callback params and prevents impossible state combinations).
 */
data class HistoryDetailNav(
    val olderDateLabel: String? = null,
    val newerDateLabel: String? = null,
    val onOpenOlder: (() -> Unit)? = null,
    val onOpenNewer: (() -> Unit)? = null,
)

/**
 * `K-07B`: 3-tab detailed inspection sheet (`องค์ประกอบ`, `แยกส่วน`, `ดัชนี`).
 * Supports both live post-scan inspection and historical record drill-down (`historyNav != null`),
 * displaying deltas against the most recent scan from an earlier calendar day (`comparisonScan`).
 */
@Composable
fun KioskDetailScreen(
    scan: CanonicalScan,
    isEn: Boolean,
    unitSystem: UnitSystem,
    onBack: () -> Unit,
    onContinueNext: () -> Unit,
    comparisonScan: CanonicalScan? = null,
    historyNav: HistoryDetailNav? = null,
) {
    val isFullBia = scan.scanMode == ScanMode.FULL_BIA && scan.extended != null
    var activeTab by remember(scan.scanUuid) { mutableIntStateOf(0) }
    val reduceMotion = rememberReducedMotion()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (historyNav != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEn) {
                            formatKioskShortDate(scan.measuredAtEpochMs, isEn = true)
                        } else {
                            "ผลวันที่ ${formatKioskShortDate(scan.measuredAtEpochMs, isEn = false)}"
                        },
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(FormColors.CharcoalInk)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(FormIcons.History, contentDescription = null, tint = FormColors.YellowPrimary, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (isEn) "History" else "ผลย้อนหลัง",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.SurfaceWhite,
                        )
                    }
                    Text(
                        text = comparisonScan?.let { prev ->
                            val prevDate = formatKioskShortDate(prev.measuredAtEpochMs, isEn)
                            if (isEn) "vs $prevDate" else "เทียบกับ $prevDate"
                        } ?: if (isEn) "First recorded day" else "ครั้งแรกที่วัด",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.InkSecondary,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isEn) "Detailed report" else "รายละเอียดร่างกาย",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                comparisonScan?.let { prev ->
                    Text(
                        text = if (isEn) {
                            "vs ${formatKioskShortDate(prev.measuredAtEpochMs, isEn = true)}"
                        } else {
                            "เทียบกับ ${formatKioskShortDate(prev.measuredAtEpochMs, isEn = false)}"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.InkSecondary,
                    )
                }
            }
        }

        if (isFullBia) {
            FormSegmentedControl(
                options = listOf(
                    (if (isEn) "Composition" else "องค์ประกอบ") to FormIcons.Scale,
                    (if (isEn) "Segmental" else "แยกส่วน 5 จุด") to FormIcons.Accessibility,
                    (if (isEn) "Indices" else "ดัชนีอื่นๆ") to FormIcons.Insights,
                ),
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
            )
        }

        AnimatedContent(
            targetState = if (isFullBia) activeTab else 0,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                FormMotion.directionalSlideSpec(
                    reduceMotion = reduceMotion,
                    forward = targetState >= initialState,
                    slideDivisor = 20,
                )
            },
            label = "detail_tab_transition",
        ) { tab ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                when (tab) {
                    0 -> CompositionDetailTab(
                        scan = scan,
                        comparisonScan = comparisonScan,
                        isEn = isEn,
                        unitSystem = unitSystem,
                    )
                    1 -> SegmentalDetailTab(
                        scan = scan,
                        comparisonScan = comparisonScan,
                        isEn = isEn,
                        unitSystem = unitSystem,
                    )
                    else -> IndicesDetailTab(
                        scan = scan,
                        comparisonScan = comparisonScan,
                        isEn = isEn,
                        unitSystem = unitSystem,
                    )
                }
            }
        }

        if (historyNav != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FormSecondaryButton(
                    text = if (isEn) {
                        historyNav.olderDateLabel?.let { "Older · $it" } ?: "Older"
                    } else {
                        historyNav.olderDateLabel?.let { "ก่อนหน้า · $it" } ?: "ครั้งก่อน"
                    },
                    onClick = { historyNav.onOpenOlder?.invoke() },
                    enabled = historyNav.onOpenOlder != null,
                    icon = FormIcons.ArrowBack,
                    modifier = Modifier.weight(1f),
                    minHeight = 68.dp,
                )
                FormPrimaryButton(
                    text = if (isEn) "History" else "ผลย้อนหลัง",
                    onClick = onBack,
                    icon = FormIcons.History,
                    modifier = Modifier.weight(1f),
                    minHeight = 68.dp,
                )
                FormSecondaryButton(
                    text = if (isEn) {
                        historyNav.newerDateLabel?.let { "Newer · $it" } ?: "Newer"
                    } else {
                        historyNav.newerDateLabel?.let { "ถัดไป · $it" } ?: "ครั้งถัดไป"
                    },
                    onClick = { historyNav.onOpenNewer?.invoke() },
                    enabled = historyNav.onOpenNewer != null,
                    modifier = Modifier.weight(1f),
                    minHeight = 68.dp,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Summary" else "กลับหน้าสรุป",
                    onClick = onBack,
                    icon = FormIcons.ArrowBack,
                    modifier = Modifier.weight(1f),
                    minHeight = 72.dp,
                )
                FormPrimaryButton(
                    text = if (isEn) "Save / Print" else "บันทึก / พิมพ์",
                    onClick = onContinueNext,
                    trailingIcon = FormIcons.ArrowForward,
                    modifier = Modifier.weight(1.25f),
                    minHeight = 72.dp,
                )
            }
        }

        FormVoiceCaptionBar(text = KioskCopy.voiceCaption(isEn, if (historyNav != null) "history" else "detail"))
    }
}

@Composable
private fun CompositionDetailTab(
    scan: CanonicalScan,
    comparisonScan: CanonicalScan?,
    isEn: Boolean,
    unitSystem: UnitSystem,
) {
    val ext = scan.extended
    val prevExt = comparisonScan?.extended
    val reduceMotion = rememberReducedMotion()
    val barReveal = remember(scan.scanUuid) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(scan.scanUuid, reduceMotion) {
        if (reduceMotion) {
            barReveal.snapTo(1f)
        } else {
            barReveal.snapTo(0f)
            barReveal.animateTo(1f, tween(360, easing = FormMotion.EaseOutStrong))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ext != null) {
            // Visual proportional bar (Water + Protein + Minerals + Fat)
            val water = ext.bodyWaterKg.value.coerceAtLeast(0.0)
            val protein = ext.proteinKg.value.coerceAtLeast(0.0)
            val mineral = ext.mineralsKg.value.coerceAtLeast(0.0)
            val fat = ext.bodyFatMassKg.value.coerceAtLeast(0.0)
            val total = (water + protein + mineral + fat).coerceAtLeast(1.0)
            val weightDeltaText = comparisonScan?.let { UnitFormatter.formatWeightDelta(scan.weightKg - it.weightKg, unitSystem) }

            FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isEn) {
                            "Weight breakdown (${UnitFormatter.formatWeight(scan.weightKg, unitSystem)})"
                        } else {
                            "สัดส่วนน้ำหนักรวม (${UnitFormatter.formatWeight(scan.weightKg, unitSystem)})"
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                        modifier = Modifier.weight(1f),
                    )
                    if (!weightDeltaText.isNullOrBlank()) {
                        DeltaBadge(text = weightDeltaText)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(FormColors.SurfaceMuted)
                        .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(11.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = barReveal.value
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            },
                    ) {
                        Box(Modifier.weight((water / total).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().background(FormColors.YellowPrimary))
                        Box(Modifier.weight((protein / total).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().background(FormColors.CharcoalInk))
                        Box(Modifier.weight((mineral / total).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().background(FormColors.InkMuted))
                        Box(Modifier.weight((fat / total).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().background(FormColors.YellowSoft))
                    }
                }

                CompositionRow(
                    label = if (isEn) "Total Body Water" else "น้ำในร่างกาย",
                    valueText = UnitFormatter.formatWeight(ext.bodyWaterKg.value, unitSystem),
                    bandText = UnitFormatter.formatWeightRange(ext.bodyWaterKg.low, ext.bodyWaterKg.high, unitSystem),
                    status = rangeStatus(ext.bodyWaterKg.value, ext.bodyWaterKg.low, ext.bodyWaterKg.high),
                    isEn = isEn,
                    deltaText = formatSignedMassDelta(ext.bodyWaterKg.value, prevExt?.bodyWaterKg?.value, unitSystem),
                )
                HorizontalDivider(color = FormColors.DividerWarm)
                CompositionRow(
                    label = if (isEn) "Protein" else "โปรตีน",
                    valueText = UnitFormatter.formatWeight(ext.proteinKg.value, unitSystem),
                    bandText = UnitFormatter.formatWeightRange(ext.proteinKg.low, ext.proteinKg.high, unitSystem),
                    status = rangeStatus(ext.proteinKg.value, ext.proteinKg.low, ext.proteinKg.high),
                    isEn = isEn,
                    deltaText = formatSignedMassDelta(ext.proteinKg.value, prevExt?.proteinKg?.value, unitSystem),
                )
                HorizontalDivider(color = FormColors.DividerWarm)
                CompositionRow(
                    label = if (isEn) "Minerals" else "แร่ธาตุ",
                    valueText = UnitFormatter.formatWeight(ext.mineralsKg.value, unitSystem),
                    bandText = UnitFormatter.formatWeightRange(ext.mineralsKg.low, ext.mineralsKg.high, unitSystem),
                    status = rangeStatus(ext.mineralsKg.value, ext.mineralsKg.low, ext.mineralsKg.high),
                    isEn = isEn,
                    deltaText = formatSignedMassDelta(ext.mineralsKg.value, prevExt?.mineralsKg?.value, unitSystem),
                )
                HorizontalDivider(color = FormColors.DividerWarm)
                CompositionRow(
                    label = if (isEn) "Body Fat Mass" else "มวลไขมัน",
                    valueText = UnitFormatter.formatWeight(ext.bodyFatMassKg.value, unitSystem),
                    bandText = UnitFormatter.formatWeightRange(ext.bodyFatMassKg.low, ext.bodyFatMassKg.high, unitSystem),
                    status = rangeStatus(ext.bodyFatMassKg.value, ext.bodyFatMassKg.low, ext.bodyFatMassKg.high),
                    isEn = isEn,
                    deltaText = formatSignedMassDelta(ext.bodyFatMassKg.value, prevExt?.bodyFatMassKg?.value, unitSystem),
                )
                HorizontalDivider(color = FormColors.DividerWarm)
                CompositionRow(
                    label = if (isEn) "Fat-Free Mass" else "มวลกายไร้ไขมัน",
                    valueText = UnitFormatter.formatWeight(ext.fatFreeMassKg.value, unitSystem),
                    bandText = if (isEn) "Bone ${UnitFormatter.formatWeight(ext.boneMassKg.value, unitSystem)}" else "มวลกระดูก ${UnitFormatter.formatWeight(ext.boneMassKg.value, unitSystem)}",
                    status = rangeStatus(ext.fatFreeMassKg.value, ext.fatFreeMassKg.low, ext.fatFreeMassKg.high),
                    isEn = isEn,
                    deltaText = formatSignedMassDelta(ext.fatFreeMassKg.value, prevExt?.fatFreeMassKg?.value, unitSystem),
                )
            }

            // Target / Control summary
            FormSurfaceCard(
                backgroundColor = FormColors.CreamSoft,
                cornerRadius = 22.dp,
                padding = PaddingValues(16.dp),
            ) {
                Text(
                    text = if (isEn) "Body balance targets" else "เป้าหมายปรับสมดุลร่างกาย",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompactChipCard(
                        modifier = Modifier.weight(1f),
                        label = if (isEn) "Ideal weight" else "น้ำหนักเหมาะสม",
                        value = UnitFormatter.formatWeight(ext.idealWeightKg, unitSystem),
                    )
                    CompactChipCard(
                        modifier = Modifier.weight(1f),
                        label = if (isEn) "Muscle control" else "ปรับกล้ามเนื้อ",
                        value = UnitFormatter.formatWeightDelta(ext.muscleControlKg, unitSystem),
                    )
                    CompactChipCard(
                        modifier = Modifier.weight(1f),
                        label = if (isEn) "Fat control" else "ปรับไขมัน",
                        value = UnitFormatter.formatWeightDelta(ext.fatControlKg, unitSystem),
                    )
                }
            }
        } else {
            FormWarningBanner(
                text = if (isEn) {
                    "Weight & BMI only on this date (no 8-point BIA scan recorded)."
                } else {
                    "วันนั้นบันทึกเฉพาะน้ำหนักและ BMI (ไม่ได้วัดองค์ประกอบร่างกาย 8 จุด)"
                },
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactChipCard(
                    modifier = Modifier.weight(1f),
                    label = if (isEn) "Weight" else "น้ำหนัก",
                    value = UnitFormatter.formatWeight(scan.weightKg, unitSystem),
                    deltaText = comparisonScan?.let { UnitFormatter.formatWeightDelta(scan.weightKg - it.weightKg, unitSystem) },
                )
                CompactChipCard(
                    modifier = Modifier.weight(1f),
                    label = "BMI",
                    value = UnitFormatter.formatOneDecimal(scan.bmi),
                    deltaText = formatSignedDelta(scan.bmi, comparisonScan?.bmi),
                )
            }
        }
    }
}

@Composable
private fun SegmentalDetailTab(
    scan: CanonicalScan,
    comparisonScan: CanonicalScan?,
    isEn: Boolean,
    unitSystem: UnitSystem,
) {
    val seg = scan.segmental
    val prevSeg = comparisonScan?.segmental
    var selectedIdx by remember(scan.scanUuid) { mutableIntStateOf(2) } // default trunk

    if (seg == null) {
        FormSurfaceCard {
            Text(
                text = if (isEn) "5-segment breakdown unavailable for this scan." else "ไม่พบข้อมูลแยกส่วน 5 จุดสำหรับผลสแกนนี้",
                fontSize = 17.sp,
                color = FormColors.InkSecondary,
            )
        }
        return
    }

    val segments = listOf(
        SegmentEntry(
            label = if (isEn) "Left Arm" else "แขนซ้าย",
            muscleKg = seg.muscleKg.leftArm,
            musclePct = seg.musclePctStandard.leftArm,
            fatKg = seg.fatKg.leftArm,
            fatPct = seg.fatPctStandard.leftArm,
            muscleDeltaText = formatSignedMassDelta(seg.muscleKg.leftArm, prevSeg?.muscleKg?.leftArm, unitSystem),
            fatDeltaText = formatSignedMassDelta(seg.fatKg.leftArm, prevSeg?.fatKg?.leftArm, unitSystem),
        ),
        SegmentEntry(
            label = if (isEn) "Right Arm" else "แขนขวา",
            muscleKg = seg.muscleKg.rightArm,
            musclePct = seg.musclePctStandard.rightArm,
            fatKg = seg.fatKg.rightArm,
            fatPct = seg.fatPctStandard.rightArm,
            muscleDeltaText = formatSignedMassDelta(seg.muscleKg.rightArm, prevSeg?.muscleKg?.rightArm, unitSystem),
            fatDeltaText = formatSignedMassDelta(seg.fatKg.rightArm, prevSeg?.fatKg?.rightArm, unitSystem),
        ),
        SegmentEntry(
            label = if (isEn) "Trunk" else "ลำตัว",
            muscleKg = seg.muscleKg.trunk,
            musclePct = seg.musclePctStandard.trunk,
            fatKg = seg.fatKg.trunk,
            fatPct = seg.fatPctStandard.trunk,
            muscleDeltaText = formatSignedMassDelta(seg.muscleKg.trunk, prevSeg?.muscleKg?.trunk, unitSystem),
            fatDeltaText = formatSignedMassDelta(seg.fatKg.trunk, prevSeg?.fatKg?.trunk, unitSystem),
        ),
        SegmentEntry(
            label = if (isEn) "Left Leg" else "ขาซ้าย",
            muscleKg = seg.muscleKg.leftLeg,
            musclePct = seg.musclePctStandard.leftLeg,
            fatKg = seg.fatKg.leftLeg,
            fatPct = seg.fatPctStandard.leftLeg,
            muscleDeltaText = formatSignedMassDelta(seg.muscleKg.leftLeg, prevSeg?.muscleKg?.leftLeg, unitSystem),
            fatDeltaText = formatSignedMassDelta(seg.fatKg.leftLeg, prevSeg?.fatKg?.leftLeg, unitSystem),
        ),
        SegmentEntry(
            label = if (isEn) "Right Leg" else "ขาขวา",
            muscleKg = seg.muscleKg.rightLeg,
            musclePct = seg.musclePctStandard.rightLeg,
            fatKg = seg.fatKg.rightLeg,
            fatPct = seg.fatPctStandard.rightLeg,
            muscleDeltaText = formatSignedMassDelta(seg.muscleKg.rightLeg, prevSeg?.muscleKg?.rightLeg, unitSystem),
            fatDeltaText = formatSignedMassDelta(seg.fatKg.rightLeg, prevSeg?.fatKg?.rightLeg, unitSystem),
        ),
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // K-07B-S1: Rear-view silhouette flanked by 5 floating callout boxes + dashed leader lines
        FormSurfaceCard(cornerRadius = 24.dp, padding = PaddingValues(14.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(FormColors.CreamSoft)
                    .padding(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left column (Rear view: user's Left side)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SegmentCalloutBox(entry = segments[0], selected = selectedIdx == 0, isEn = isEn, unitSystem = unitSystem, onClick = { selectedIdx = 0 })
                        SegmentCalloutBox(entry = segments[3], selected = selectedIdx == 3, isEn = isEn, unitSystem = unitSystem, onClick = { selectedIdx = 3 })
                    }

                    // Center silhouette + dashed leader connectors
                    Box(
                        modifier = Modifier
                            .size(width = 148.dp, height = 246.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SegmentalLeaderOverlay(selectedIdx = selectedIdx)
                        SegmentalSilhouetteCanvas(
                            selectedIdx = selectedIdx,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp),
                        )
                    }

                    // Right column (Rear view: user's Right side + Trunk)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SegmentCalloutBox(entry = segments[1], selected = selectedIdx == 1, isEn = isEn, unitSystem = unitSystem, onClick = { selectedIdx = 1 })
                        SegmentCalloutBox(entry = segments[2], selected = selectedIdx == 2, isEn = isEn, unitSystem = unitSystem, onClick = { selectedIdx = 2 })
                        SegmentCalloutBox(entry = segments[4], selected = selectedIdx == 4, isEn = isEn, unitSystem = unitSystem, onClick = { selectedIdx = 4 })
                    }
                }
            }
            Text(
                text = if (isEn) {
                    "Rear view · Your left is on the left · Tap any box to inspect"
                } else {
                    "ภาพมองจากด้านหลัง · ซ้ายคือข้างซ้ายของคุณ · แตะกล่องเพื่อดูค่าละเอียด"
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = FormColors.InkMuted,
            )
        }

        val current = segments[selectedIdx]
        FormSurfaceCard(
            backgroundColor = FormColors.CharcoalInk,
            cornerRadius = 22.dp,
            padding = PaddingValues(18.dp),
        ) {
            Text(
                text = current.label,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.YellowPrimary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (isEn) "Muscle" else "มวลกล้ามเนื้อ", fontSize = 14.sp, color = FormColors.OnDarkSecondary)
                        current.muscleDeltaText?.let { DeltaBadge(text = it, onDark = true) }
                    }
                    Text(
                        text = UnitFormatter.formatWeight(current.muscleKg, unitSystem),
                        style = FormNumericTypography.metricLarge,
                        color = FormColors.SurfaceWhite,
                    )
                    Text(
                        text = "${UnitFormatter.formatOneDecimal(current.musclePct)}% ${if (isEn) "of norm" else "ของเกณฑ์"}",
                        fontSize = 14.sp,
                        color = FormColors.OnDarkSecondary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (isEn) "Segment fat" else "ไขมันส่วนนี้", fontSize = 14.sp, color = FormColors.OnDarkSecondary)
                        current.fatDeltaText?.let { DeltaBadge(text = it, onDark = true) }
                    }
                    Text(
                        text = UnitFormatter.formatWeight(current.fatKg, unitSystem),
                        style = FormNumericTypography.metricLarge,
                        color = FormColors.SurfaceWhite,
                    )
                    Text(
                        text = "${UnitFormatter.formatOneDecimal(current.fatPct)}% ${if (isEn) "of norm" else "ของเกณฑ์"}",
                        fontSize = 14.sp,
                        color = FormColors.OnDarkSecondary,
                    )
                }
            }
        }

        // K-07B-S2: Segmental Insight Tip Card (via canonical core-model ScanEvaluator)
        val balance = ScanEvaluator.evaluateSegmentalBalance(seg)
        val armDiff = balance.armDiffKg
        val legDiff = balance.legDiffKg
        val insightBody = if (isEn) {
            val symmetry = if (balance.armBalanced && balance.legBalanced) {
                "Left and right limb muscle balance looks even."
            } else {
                "Minor left/right limb difference noted (Arm diff ${UnitFormatter.formatWeight(armDiff, unitSystem)}, Leg diff ${UnitFormatter.formatWeight(legDiff, unitSystem)})."
            }
            val trunkNote = if (balance.trunkFatHigh) {
                "Trunk fat is above standard (${UnitFormatter.formatOneDecimal(balance.trunkFatPctStandard)}%); steady brisk walking helps core balance."
            } else {
                "Trunk fat sits within a healthy range (${UnitFormatter.formatOneDecimal(balance.trunkFatPctStandard)}%)."
            }
            "$symmetry $trunkNote"
        } else {
            val symmetry = if (balance.armBalanced && balance.legBalanced) {
                "กล้ามเนื้อแขนและขาซ้าย-ขวาสมดุลกันดีมาก"
            } else {
                "กล้ามเนื้อซ้าย-ขวาต่างกันเล็กน้อย (แขนต่าง ${UnitFormatter.formatWeight(armDiff, unitSystem)}, ขาต่าง ${UnitFormatter.formatWeight(legDiff, unitSystem)})"
            }
            val trunkNote = if (balance.trunkFatHigh) {
                "ไขมันช่วงลำตัวสูงกว่าเกณฑ์ (${UnitFormatter.formatOneDecimal(balance.trunkFatPctStandard)}%) แนะนำเดินเร็วหรือคุมหวาน-มันเพิ่ม"
            } else {
                "ไขมันช่วงลำตัวอยู่ในเกณฑ์ดี (${UnitFormatter.formatOneDecimal(balance.trunkFatPctStandard)}%)"
            }
            "$symmetry · $trunkNote"
        }
        FormSurfaceCard(
            backgroundColor = FormColors.YellowHighlight,
            cornerRadius = 20.dp,
            padding = PaddingValues(14.dp),
            borderStroke = BorderStroke(1.5.dp, FormColors.CharcoalInk),
        ) {
            Text(
                text = if (isEn) "Segmental balance tip" else "คำแนะนำสมดุลแยกส่วน",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            Text(
                text = insightBody,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = FormColors.CharcoalInk,
            )
        }
    }
}

@Composable
private fun IndicesDetailTab(
    scan: CanonicalScan,
    comparisonScan: CanonicalScan?,
    isEn: Boolean,
    unitSystem: UnitSystem,
) {
    val ext = scan.extended
    val prevExt = comparisonScan?.extended
    val tiles = buildList {
        add(
            Triple(
                if (isEn) "BMI" else "ดัชนีมวลกาย BMI",
                UnitFormatter.formatOneDecimal(scan.bmi),
                formatSignedDelta(scan.bmi, comparisonScan?.bmi),
            ),
        )
        add(
            Triple(
                if (isEn) "BMR" else "เผาผลาญพื้นฐาน BMR",
                scan.bmrKcal?.let { "$it kcal" } ?: "—",
                formatSignedDelta(scan.bmrKcal?.toDouble(), comparisonScan?.bmrKcal?.toDouble(), decimals = 0),
            ),
        )
        add(
            Triple(
                if (isEn) "Visceral fat" else "ไขมันช่องท้อง",
                scan.visceralFatLevel?.let { "Lv.$it" } ?: "—",
                formatSignedDelta(scan.visceralFatLevel?.toDouble(), comparisonScan?.visceralFatLevel?.toDouble(), decimals = 0),
            ),
        )
        if (ext != null) {
            add(
                Triple(
                    if (isEn) "Body age" else "อายุร่างกาย",
                    "${ext.bodyAge} ${if (isEn) "yrs" else "ปี"}",
                    formatSignedDelta(ext.bodyAge.toDouble(), prevExt?.bodyAge?.toDouble(), decimals = 0),
                ),
            )
            add(
                Triple(
                    if (isEn) "Waist-Hip (WHR)" else "สัดส่วนเอว-สะโพก WHR",
                    UnitFormatter.formatTwoDecimals(ext.whr.value),
                    formatSignedDelta(ext.whr.value, prevExt?.whr?.value, decimals = 2),
                ),
            )
            val smiValue = ScanEvaluator.normalizeSmi(ext.smi)
            val prevSmiValue = prevExt?.let { ScanEvaluator.normalizeSmi(it.smi) }
            add(
                Triple(
                    if (isEn) "SMI" else "ดัชนีมวลกล้ามเนื้อ SMI",
                    "${UnitFormatter.formatOneDecimal(smiValue)} kg/m²",
                    formatSignedDelta(smiValue, prevSmiValue, decimals = 1),
                ),
            )
            add(
                Triple(
                    if (isEn) "Subcutaneous fat" else "ไขมันใต้ผิวหนัง",
                    "${UnitFormatter.formatOneDecimal(ext.subcutaneousFatPct.value)}%",
                    formatSignedDelta(ext.subcutaneousFatPct.value, prevExt?.subcutaneousFatPct?.value),
                ),
            )
            add(
                Triple(
                    if (isEn) "Obesity degree" else "ระดับความอ้วน",
                    "${UnitFormatter.formatOneDecimal(ext.obesityDegreePct)}%",
                    formatSignedDelta(ext.obesityDegreePct, prevExt?.obesityDegreePct),
                ),
            )
            add(
                Triple(
                    if (isEn) "Body Cell Mass" else "มวลเซลล์ร่างกาย",
                    UnitFormatter.formatWeight(ext.bodyCellMassKg.value, unitSystem),
                    formatSignedMassDelta(ext.bodyCellMassKg.value, prevExt?.bodyCellMassKg?.value, unitSystem),
                ),
            )
            add(
                Triple(
                    if (isEn) "ECW / ICW Water" else "น้ำภายนอก / ภายใน",
                    "${UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(ext.extracellularWaterKg.value, unitSystem))} / ${UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(ext.intracellularWaterKg.value, unitSystem))} ${UnitFormatter.weightUnit(unitSystem)}",
                    null,
                ),
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { (label, value, delta) ->
                    CompactChipCard(modifier = Modifier.weight(1f), label = label, value = value, deltaText = delta)
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
