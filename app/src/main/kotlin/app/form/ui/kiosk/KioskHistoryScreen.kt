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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private const val MAX_CHART_SCANS = 365

/**
 * `K-HIS-01..03`: Past measurement history viewer for returning members via phone lookup.
 * Supports:
 * - Interactive 3-track Line Chart (`กราฟเส้น`) up to 365 scans with horizontal touch/fling
 *   scroll gesture, bottom draggable scrollbar (no cluttering left/right arrow buttons),
 *   "ไปที่ผลล่าสุด" jump button, and tap-to-select + "ดูเชิงลึก" drill-down card.
 * - 5-row Paginated Table (`ตาราง`) where every row opens in-depth detail compared against
 *   the scan before that calendar day.
 * - PDPA self-service permanent deletion of all user data and saved PDF reports.
 */
@Composable
fun KioskHistoryScreen(
    phoneMasked: String,
    scansDesc: List<CanonicalScan>,
    isLoading: Boolean,
    isEn: Boolean,
    unitSystem: UnitSystem,
    onBackHome: () -> Unit,
    onStartNewScan: () -> Unit,
    selectedIndexDesc: Int = 0,
    onSelectIndexDesc: (Int) -> Unit = {},
    onOpenDetail: (Int) -> Unit = {},
    canDeleteData: Boolean = false,
    isDeleting: Boolean = false,
    deletedSuccessfully: Boolean = false,
    onDeleteAllMyData: () -> Unit = {},
) {
    val sound = LocalFormSound.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = chart, 1 = table
    var page by remember(scansDesc) { mutableIntStateOf((selectedIndexDesc / 5).coerceAtLeast(0)) }
    var showDeleteConfirm by remember(phoneMasked) { mutableStateOf(false) }

    val cappedDesc = remember(scansDesc) { scansDesc.take(MAX_CHART_SCANS) }
    val chronological = remember(cappedDesc) { cappedDesc.reversed() }
    val safeSelectedDesc = selectedIndexDesc.coerceIn(0, (cappedDesc.size - 1).coerceAtLeast(0))
    val latest = cappedDesc.firstOrNull()
    val oldest = cappedDesc.lastOrNull()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = if (isEn) "Your history" else "ผลย้อนหลังของคุณ",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = "$phoneMasked · ${cappedDesc.size} ${if (isEn) "scans" else "ครั้ง"}",
                        fontFamily = SpaceGrotesk,
                        fontSize = 15.sp,
                        color = FormColors.InkSecondary,
                    )
                }
                if (latest != null && oldest != null && cappedDesc.size > 1) {
                    val deltaW = latest.weightKg - oldest.weightKg
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(FormColors.YellowPrimary)
                            .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = UnitFormatter.formatWeightDelta(deltaW, unitSystem),
                            fontFamily = SpaceGrotesk,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                    }
                }
            }

            when {
                isLoading -> {
                    FormSurfaceCard(modifier = Modifier.weight(1f)) {
                        Text(if (isEn) "Loading records..." else "กำลังค้นหาประวัติการวัด...", fontSize = 18.sp)
                    }
                }
                deletedSuccessfully -> {
                    FormSurfaceCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 26.dp,
                        padding = PaddingValues(24.dp),
                        borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
                    ) {
                        Icon(
                            FormIcons.Check,
                            contentDescription = null,
                            tint = FormColors.CharcoalInk,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = if (isEn) "All your data has been deleted" else "ลบข้อมูลทั้งหมดของคุณเรียบร้อยแล้ว",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                        Text(
                            text = if (isEn) {
                                "Phone profile $phoneMasked, all scan history, and saved PDF reports on this machine have been permanently removed."
                            } else {
                                "โปรไฟล์เบอร์ $phoneMasked ประวัติการวัดทั้งหมด และไฟล์รายงาน PDF ในเครื่องนี้ถูกลบออกอย่างถาวรแล้ว"
                            },
                            fontSize = 17.sp,
                            color = FormColors.InkSecondary,
                        )
                        Spacer(Modifier.weight(1f))
                        FormPrimaryButton(
                            text = if (isEn) "Return to home" else "กลับหน้าแรก",
                            onClick = onBackHome,
                            icon = FormIcons.Home,
                        )
                    }
                }
                cappedDesc.isEmpty() -> {
                    FormSurfaceCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 26.dp,
                        padding = PaddingValues(24.dp),
                    ) {
                        Text(
                            text = if (isEn) "No scans found for $phoneMasked" else "ยังไม่มีประวัติการวัดสำหรับเบอร์ $phoneMasked",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                        Text(
                            text = if (isEn) "Run your first scan on this machine and choose Save." else "ลองเริ่มสแกนครั้งแรกแล้วกดบันทึกผลได้เลย",
                            fontSize = 17.sp,
                            color = FormColors.InkSecondary,
                        )
                        Spacer(Modifier.weight(1f))
                        FormPrimaryButton(
                            text = if (isEn) "Start first scan" else "เริ่มวัดเลย",
                            onClick = onStartNewScan,
                            icon = FormIcons.Accessibility,
                        )
                    }
                }
                else -> {
                    FormSegmentedControl(
                        options = listOf(
                            (if (isEn) "Trend chart" else "กราฟเส้น") to FormIcons.Insights,
                            (if (isEn) "Table" else "ตาราง") to FormIcons.History,
                        ),
                        selectedIndex = modeTab,
                        onSelect = { modeTab = it },
                    )

                    if (modeTab == 0) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HistoryScrollableChartCard(
                                chronological = chronological,
                                selectedDescIndex = safeSelectedDesc,
                                isEn = isEn,
                                unitSystem = unitSystem,
                                onSelectDescIndex = onSelectIndexDesc,
                                onOpenDetail = onOpenDetail,
                                modifier = Modifier.weight(1f),
                            )

                            val selectedScan = cappedDesc[safeSelectedDesc]
                            val tzOffsetMs = remember(selectedScan.scanUuid) {
                                TimeZone.getDefault().getOffset(selectedScan.measuredAtEpochMs).toLong()
                            }
                            val prevDayScan = remember(selectedScan.scanUuid, cappedDesc) {
                                ScanHistoryRules.findPreviousDayScanFor(selectedScan, cappedDesc, tzOffsetMs)
                            }
                            HistorySelectedScanBar(
                                scan = selectedScan,
                                previousDayScan = prevDayScan,
                                isLatest = safeSelectedDesc == 0,
                                isEn = isEn,
                                unitSystem = unitSystem,
                                onOpenDetail = { onOpenDetail(safeSelectedDesc) },
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HistoryPaginatedTable(
                                scansDesc = cappedDesc,
                                page = page,
                                onPageChange = { page = it },
                                onClickRow = { absIndex ->
                                    onSelectIndexDesc(absIndex)
                                    onOpenDetail(absIndex)
                                },
                                isEn = isEn,
                                unitSystem = unitSystem,
                                modifier = Modifier.weight(1f),
                            )

                            if (latest != null && oldest != null && cappedDesc.size > 1) {
                                val oldestFull = cappedDesc.lastOrNull { it.bodyFatPct != null && it.scanUuid != latest.scanUuid }
                                val wtDelta = UnitFormatter.formatWeightDelta(latest.weightKg - oldest.weightKg, unitSystem)
                                val musDelta = if (latest.muscleKg != null && oldestFull?.muscleKg != null) {
                                    UnitFormatter.formatWeightDelta(latest.muscleKg!! - oldestFull.muscleKg!!, unitSystem)
                                } else {
                                    "—"
                                }
                                val fatDelta = if (latest.bodyFatPct != null && oldestFull?.bodyFatPct != null) {
                                    "${UnitFormatter.formatSignedOneDecimal(latest.bodyFatPct!! - oldestFull.bodyFatPct!!)}%"
                                } else {
                                    "—"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(FormColors.YellowSoft)
                                        .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PeriodDeltaCell(label = if (isEn) "Wt Δ" else "น้ำหนัก", value = wtDelta)
                                    PeriodDeltaCell(label = if (isEn) "Muscle Δ" else "กล้ามเนื้อ", value = musDelta)
                                    PeriodDeltaCell(label = if (isEn) "Fat Δ" else "ไขมัน%", value = fatDelta)
                                }
                            }
                        }
                    }
                }
            }

            if (canDeleteData) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(FormColors.DangerSoft)
                        .border(2.dp, FormColors.Danger, RoundedCornerShape(22.dp))
                        .clickable(enabled = !isDeleting) {
                            sound.playButtonTap()
                            showDeleteConfirm = true
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        FormIcons.Delete,
                        contentDescription = null,
                        tint = FormColors.Danger,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = if (isEn) "Delete all my data (PDPA)" else "ลบข้อมูลทั้งหมดของฉัน (PDPA)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.Danger,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Home" else "กลับหน้าแรก",
                    onClick = onBackHome,
                    icon = FormIcons.Home,
                    modifier = Modifier.weight(1f),
                    minHeight = 68.dp,
                )
                FormPrimaryButton(
                    text = if (isEn) "New scan" else "วัดรอบใหม่",
                    onClick = onStartNewScan,
                    icon = FormIcons.Accessibility,
                    modifier = Modifier.weight(1.2f),
                    minHeight = 68.dp,
                )
            }
        }

        if (showDeleteConfirm) {
            DeleteMyDataConfirmDialog(
                phoneMasked = phoneMasked,
                scanCount = cappedDesc.size,
                isEn = isEn,
                isDeleting = isDeleting,
                onDismiss = {
                    if (!isDeleting) showDeleteConfirm = false
                },
                onConfirmDelete = {
                    showDeleteConfirm = false
                    onDeleteAllMyData()
                },
            )
        }
    }
}

@Composable
private fun HistorySelectedScanBar(
    scan: CanonicalScan,
    previousDayScan: CanonicalScan?,
    isLatest: Boolean,
    isEn: Boolean,
    unitSystem: UnitSystem,
    onOpenDetail: () -> Unit,
) {
    val dateText = formatKioskShortDate(scan.measuredAtEpochMs, isEn)
    val wtText = UnitFormatter.formatWeight(scan.weightKg, unitSystem)
    val wtDelta = previousDayScan?.let { UnitFormatter.formatWeightDelta(scan.weightKg - it.weightKg, unitSystem) }?.let { " ($it)" } ?: ""
    val metricsLine = if (scan.scanMode == ScanMode.WEIGHT_ONLY || scan.bodyFatPct == null) {
        if (isEn) "$wtText$wtDelta · Weight & BMI only" else "$wtText$wtDelta · เฉพาะน้ำหนัก/BMI"
    } else {
        val fatText = "${UnitFormatter.formatOneDecimal(scan.bodyFatPct!!)}%"
        val musText = scan.muscleKg?.let { UnitFormatter.formatWeight(it, unitSystem) } ?: "—"
        if (isEn) {
            "$wtText$wtDelta · Fat $fatText · Muscle $musText"
        } else {
            "$wtText$wtDelta · ไขมัน $fatText · กล้าม $musText"
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = FormColors.SurfaceWhite,
        border = BorderStroke(1.5.dp, FormColors.YellowBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = dateText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                        maxLines = 1,
                    )
                    if (isLatest) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(FormColors.YellowPrimary)
                                .border(1.5.dp, FormColors.CharcoalInk, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (isEn) "Latest" else "ล่าสุด",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = FormColors.CharcoalInk,
                            )
                        }
                    }
                }
                Text(
                    text = metricsLine,
                    fontSize = 14.sp,
                    color = FormColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val detailDesc = if (isEn) "Details" else "ดูเชิงลึก"
            FormPrimaryButton(
                text = "",
                onClick = onOpenDetail,
                icon = FormIcons.Insights,
                iconSize = 28.dp,
                minHeight = 56.dp,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .width(60.dp)
                    .semantics { contentDescription = detailDesc },
            )
        }
    }
}

internal fun computeBounds(values: List<Double>): Pair<Double, Double> {
    if (values.isEmpty()) return 0.0 to 1.0
    val minV = values.minOrNull() ?: 0.0
    val maxV = values.maxOrNull() ?: minV
    val span = (maxV - minV).coerceAtLeast(0.5)
    return minV to span
}

@Composable
private fun DeleteMyDataConfirmDialog(
    phoneMasked: String,
    scanCount: Int,
    isEn: Boolean,
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val sound = LocalFormSound.current
    LaunchedEffect(Unit) {
        sound.playUserError()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FormColors.CharcoalInk.copy(alpha = 0.48f))
            .clickable(enabled = !isDeleting) {
                sound.playButtonTap()
                onDismiss()
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(28.dp),
            color = FormColors.SurfaceWhite,
            border = BorderStroke(2.5.dp, FormColors.Danger),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    FormIcons.Warning,
                    contentDescription = null,
                    tint = FormColors.Danger,
                    modifier = Modifier.size(52.dp),
                )
                Text(
                    text = if (isEn) "Delete all your data?" else "ยืนยันลบข้อมูลทั้งหมดของคุณ?",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(FormColors.DangerSoft)
                        .border(1.5.dp, FormColors.Danger, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isEn) {
                            "$phoneMasked · $scanCount saved scan(s)"
                        } else {
                            "เบอร์ $phoneMasked · ประวัติการวัด $scanCount ครั้ง"
                        },
                        fontFamily = SpaceGrotesk,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.Danger,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = if (isEn) {
                        "Your phone profile, PDPA consent, all scan history, and saved PDF reports on this kiosk will be permanently deleted and cannot be recovered."
                    } else {
                        "โปรไฟล์เบอร์โทร การยินยอม PDPA ประวัติการวัดทั้งหมด และไฟล์รายงาน PDF ในเครื่องนี้จะถูกลบอย่างถาวรและไม่สามารถกู้คืนได้"
                    },
                    fontSize = 16.sp,
                    color = FormColors.InkSecondary,
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FormSecondaryButton(
                        text = if (isEn) "Cancel" else "ยกเลิก",
                        onClick = onDismiss,
                        enabled = !isDeleting,
                        modifier = Modifier.weight(1f),
                        minHeight = 64.dp,
                    )
                    FormSecondaryButton(
                        text = if (isEn) "Delete all" else "ลบข้อมูลถาวร",
                        onClick = onConfirmDelete,
                        enabled = !isDeleting,
                        darkArmed = true,
                        icon = FormIcons.Delete,
                        modifier = Modifier.weight(1.1f),
                        minHeight = 64.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodDeltaCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = FormColors.InkSecondary)
        Text(value, fontFamily = SpaceGrotesk, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
    }
}

@Composable
private fun HistoryPaginatedTable(
    scansDesc: List<CanonicalScan>,
    page: Int,
    onPageChange: (Int) -> Unit,
    onClickRow: (Int) -> Unit,
    isEn: Boolean,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val sound = LocalFormSound.current
    val pageSize = 5
    val totalPages = ((scansDesc.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = page.coerceIn(0, totalPages - 1)
    val startIdx = safePage * pageSize
    val slice = scansDesc.drop(startIdx).take(pageSize)

    FormSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        padding = PaddingValues(14.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text(if (isEn) "Date" else "วันที่", modifier = Modifier.weight(1.35f), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FormColors.InkMuted)
            Text(if (isEn) "Wt" else "นน.", modifier = Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FormColors.InkMuted, textAlign = TextAlign.End)
            Text(if (isEn) "Fat%" else "ไขมัน", modifier = Modifier.weight(0.95f), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FormColors.InkMuted, textAlign = TextAlign.End)
            Text(if (isEn) "Mus" else "กล้ามฯ", modifier = Modifier.weight(0.95f), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FormColors.InkMuted, textAlign = TextAlign.End)
            Spacer(Modifier.width(22.dp))
        }
        HorizontalDivider(color = FormColors.CharcoalInk, thickness = 1.5.dp)

        slice.forEachIndexed { idx, row ->
            val absIdx = startIdx + idx
            val isLatest = absIdx == 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isLatest) FormColors.YellowSoft else Color.Transparent)
                    .clickable {
                        sound.playButtonTap()
                        onClickRow(absIdx)
                    }
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatKioskShortDate(row.measuredAtEpochMs, isEn),
                    modifier = Modifier.weight(1.35f),
                    fontSize = 14.sp,
                    fontWeight = if (isLatest) FontWeight.Bold else FontWeight.SemiBold,
                    color = FormColors.CharcoalInk,
                    maxLines = 1,
                )
                Text(
                    text = UnitFormatter.formatWeight(row.weightKg, unitSystem),
                    modifier = Modifier.weight(1f),
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = row.bodyFatPct?.let { "${UnitFormatter.formatOneDecimal(it)}%" } ?: "—",
                    modifier = Modifier.weight(0.95f),
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.sp,
                    textAlign = TextAlign.End,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = row.muscleKg?.let { UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(it, unitSystem)) } ?: "—",
                    modifier = Modifier.weight(0.95f),
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.sp,
                    textAlign = TextAlign.End,
                    color = FormColors.CharcoalInk,
                )
                Icon(
                    FormIcons.ArrowForward,
                    contentDescription = if (isEn) "View details" else "ดูรายละเอียด",
                    tint = FormColors.InkSecondary,
                    modifier = Modifier.padding(start = 6.dp).size(16.dp),
                )
            }
            if (idx < slice.lastIndex) HorizontalDivider(color = FormColors.DividerWarm)
        }

        Spacer(Modifier.weight(1f))

        Text(
            text = if (isEn) "Tap any row to inspect full details" else "แตะแถวใดก็ได้เพื่อดูรายละเอียดเชิงลึกของวันนั้น",
            fontSize = 12.sp,
            color = FormColors.InkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )

        if (totalPages > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Newer" else "ใหม่กว่า",
                    onClick = { onPageChange((safePage - 1).coerceAtLeast(0)) },
                    enabled = safePage > 0,
                    minHeight = 46.dp,
                )
                val rangeStart = startIdx + 1
                val rangeEnd = (startIdx + slice.size).coerceAtMost(scansDesc.size)
                Text(
                    text = if (isEn) "$rangeStart–$rangeEnd of ${scansDesc.size}" else "รายการ $rangeStart–$rangeEnd / ${scansDesc.size}",
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                FormSecondaryButton(
                    text = if (isEn) "Older" else "เก่ากว่า",
                    onClick = { onPageChange((safePage + 1).coerceAtMost(totalPages - 1)) },
                    enabled = safePage < totalPages - 1,
                    minHeight = 46.dp,
                )
            }
        }
    }
}
