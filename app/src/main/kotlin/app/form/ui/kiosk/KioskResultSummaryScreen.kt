package app.form.ui.kiosk

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.model.CanonicalScan
import app.form.model.ConsistencyMilestone
import app.form.model.GuidanceResult
import app.form.model.ScanMode
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.MetricStatus
import app.form.ui.kit.rememberReducedMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow

@Composable
fun KioskResultScreen(
    scan: CanonicalScan,
    previousScan: CanonicalScan?,
    guidance: GuidanceResult?,
    milestone: ConsistencyMilestone?,
    isEn: Boolean,
    unitSystem: UnitSystem,
    inactivityRemainingFlow: StateFlow<Int>? = null,
    onOpenDetail: () -> Unit,
    onContinueNext: () -> Unit,
) {
    val isFullBia = scan.scanMode == ScanMode.FULL_BIA
    val reduceMotion = rememberReducedMotion()
    val reveal = remember(scan.scanUuid) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(scan.scanUuid, reduceMotion) {
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(FormMotion.DURATION_SCORE_REVEAL_MS, easing = FormMotion.EaseOutStrong),
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(
                text = if (isEn) "Your results" else "ผลตรวจร่างกาย",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            AutoClearCountdownLabel(
                isEn = isEn,
                inactivityRemainingFlow = inactivityRemainingFlow,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StaggeredEntrance(key = scan.scanUuid, delayMs = 0, reduceMotion = reduceMotion) {
                ResultHeroCard(
                    scan = scan,
                    previousScan = previousScan,
                    milestone = milestone,
                    isFullBia = isFullBia,
                    revealProvider = { reveal.value },
                    isEn = isEn,
                    unitSystem = unitSystem,
                )
            }

            StaggeredEntrance(key = scan.scanUuid, delayMs = 45, reduceMotion = reduceMotion) {
                ResultCoreMetricsGrid(
                    scan = scan,
                    previousScan = previousScan,
                    isFullBia = isFullBia,
                    isEn = isEn,
                    unitSystem = unitSystem,
                )
            }

            guidance?.let { g ->
                StaggeredEntrance(key = scan.scanUuid, delayMs = 85, reduceMotion = reduceMotion) {
                    ResultGuidanceCard(guidance = g, isEn = isEn)
                }
            }
        }

        ResultFooterActions(
            isFullBia = isFullBia,
            isEn = isEn,
            onOpenDetail = onOpenDetail,
            onContinueNext = onContinueNext,
        )
    }
}

@Composable
private fun ResultHeroCard(
    scan: CanonicalScan,
    previousScan: CanonicalScan?,
    milestone: ConsistencyMilestone?,
    isFullBia: Boolean,
    revealProvider: () -> Float,
    isEn: Boolean,
    unitSystem: UnitSystem,
) {
    FormSurfaceCard(
        backgroundColor = FormColors.CharcoalInk,
        cornerRadius = 28.dp,
        padding = PaddingValues(horizontal = 22.dp, vertical = 18.dp),
    ) {
        if (isFullBia) {
            val score = (scan.bodyScore ?: 0).coerceIn(0, 100)
            val scoreDelta = previousScan?.bodyScore?.let { score - it }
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
                        text = if (isEn) "BODY SCORE" else "คะแนนร่างกายรวม",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.OnDarkSecondary,
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        AnimatedScoreNumberText(
                            score = if (scan.bodyScore != null) score else null,
                            revealProvider = revealProvider,
                        )
                        Text(
                            text = " / 100",
                            fontFamily = SpaceGrotesk,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.OnDarkSecondary,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        if (scoreDelta != null && scoreDelta != 0) {
                            Spacer(Modifier.width(8.dp))
                            val sign = if (scoreDelta > 0) "+$scoreDelta" else "$scoreDelta"
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .graphicsLayer {
                                        alpha = ((revealProvider() - 0.65f) / 0.35f).coerceIn(0f, 1f)
                                    }
                                    .clip(CircleShape)
                                    .background(FormColors.YellowSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = if (isEn) "$sign prev" else "$sign ครั้งก่อน",
                                    fontFamily = SpaceGrotesk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FormColors.CharcoalInk,
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val tierText = when {
                            score >= 85 -> if (isEn) "Excellent" else "สมดุลดีเยี่ยม"
                            score >= 70 -> if (isEn) "Balanced" else "สมดุลดี"
                            else -> if (isEn) "Needs focus" else "ควรดูแลเพิ่มเติม"
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(FormColors.YellowPrimary)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(tierText, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                        }
                        scan.extended?.let { ext ->
                            Text(
                                text = if (isEn) {
                                    "Body Age ${ext.bodyAge} vs ${scan.ageAtScan}"
                                } else {
                                    "อายุร่างกาย ${ext.bodyAge} ปี (จริง ${scan.ageAtScan})"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = FormColors.OnDarkSecondary,
                            )
                        }
                    }
                    milestone?.let { m ->
                        Text(
                            text = if (isEn) m.badgeEn else m.badgeTh,
                            fontSize = 13.sp,
                            color = FormColors.OnDarkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                ScoreRingCanvas(
                    score = score,
                    progressProvider = revealProvider,
                    modifier = Modifier.size(92.dp),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isEn) "WEIGHT + BMI ONLY" else "ชั่งน้ำหนัก + BMI",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.OnDarkSecondary,
                    )
                    Text(
                        text = UnitFormatter.formatWeight(scan.weightKg, unitSystem),
                        style = FormNumericTypography.heroScore.copy(fontFeatureSettings = "tnum"),
                        color = FormColors.YellowPrimary,
                    )
                    Text(
                        text = if (isEn) "BIA bio-impedance skipped" else "ไม่ได้ส่งสัญญาณไฟฟ้า BIA",
                        fontSize = 14.sp,
                        color = FormColors.OnDarkSecondary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("BMI", fontSize = 14.sp, color = FormColors.OnDarkSecondary)
                    Text(
                        text = UnitFormatter.formatOneDecimal(scan.bmi),
                        style = FormNumericTypography.heroScore.copy(fontFeatureSettings = "tnum"),
                        color = FormColors.SurfaceWhite,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedScoreNumberText(
    score: Int?,
    revealProvider: () -> Float,
) {
    val displayedScore by remember(score) {
        derivedStateOf {
            score?.let { (it * revealProvider()).roundToInt().toString() } ?: "--"
        }
    }
    Text(
        text = displayedScore,
        style = FormNumericTypography.heroScore.copy(fontFeatureSettings = "tnum"),
        color = FormColors.YellowPrimary,
    )
}

@Composable
private fun ResultCoreMetricsGrid(
    scan: CanonicalScan,
    previousScan: CanonicalScan?,
    isFullBia: Boolean,
    isEn: Boolean,
    unitSystem: UnitSystem,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val weightDelta = previousScan?.let { scan.weightKg - it.weightKg }
        val bmiLow = scan.extended?.bmiLow ?: 18.5
        val bmiHigh = scan.extended?.bmiHigh ?: 22.9
        val bmiStatus = rangeStatus(scan.bmi, bmiLow, bmiHigh)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoreMetricTile(
                modifier = Modifier.weight(1f),
                title = if (isEn) "Weight" else "น้ำหนัก",
                valueText = UnitFormatter.formatWeight(scan.weightKg, unitSystem),
                bandText = weightDelta?.let {
                    val d = UnitFormatter.formatWeightDelta(it, unitSystem)
                    if (isEn) "vs last: $d" else "เทียบครั้งก่อน $d"
                } ?: if (isEn) "Baseline check" else "ครั้งแรกที่เทียบ",
                status = MetricStatus.NORMAL,
                statusLabel = statusLabel(MetricStatus.NORMAL, isEn),
            )
            CoreMetricTile(
                modifier = Modifier.weight(1f),
                title = "BMI",
                valueText = UnitFormatter.formatOneDecimal(scan.bmi),
                bandText = "${UnitFormatter.formatOneDecimal(bmiLow)}–${UnitFormatter.formatOneDecimal(bmiHigh)}",
                status = bmiStatus,
                statusLabel = statusLabel(bmiStatus, isEn),
            )
        }

        if (isFullBia) {
            val fatPct = scan.bodyFatPct
            val fatStatus = if (fatPct != null && scan.bodyFatLowPct != null && scan.bodyFatHighPct != null) {
                rangeStatus(fatPct, scan.bodyFatLowPct!!, scan.bodyFatHighPct!!)
            } else {
                MetricStatus.NA
            }
            val muscleKg = scan.muscleKg
            val muscleStatus = if (muscleKg != null && scan.muscleLowKg != null && scan.muscleHighKg != null) {
                rangeStatus(muscleKg, scan.muscleLowKg!!, scan.muscleHighKg!!)
            } else {
                MetricStatus.NA
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CoreMetricTile(
                    modifier = Modifier.weight(1f),
                    title = if (isEn) "Body fat %" else "ไขมันในร่างกาย",
                    valueText = fatPct?.let { "${UnitFormatter.formatOneDecimal(it)}%" } ?: "—",
                    bandText = if (scan.bodyFatLowPct != null && scan.bodyFatHighPct != null) {
                        "${UnitFormatter.formatOneDecimal(scan.bodyFatLowPct!!)}–${UnitFormatter.formatOneDecimal(scan.bodyFatHighPct!!)}%"
                    } else {
                        "—"
                    },
                    status = fatStatus,
                    statusLabel = statusLabel(fatStatus, isEn),
                )
                CoreMetricTile(
                    modifier = Modifier.weight(1f),
                    title = if (isEn) "Skeletal muscle" else "กล้ามเนื้อลาย",
                    valueText = muscleKg?.let { UnitFormatter.formatWeight(it, unitSystem) } ?: "—",
                    bandText = if (scan.muscleLowKg != null && scan.muscleHighKg != null) {
                        UnitFormatter.formatWeightRange(scan.muscleLowKg!!, scan.muscleHighKg!!, unitSystem)
                    } else {
                        "—"
                    },
                    status = muscleStatus,
                    statusLabel = statusLabel(muscleStatus, isEn),
                )
            }

            val ext = scan.extended
            val visc = scan.visceralFatLevel
            val viscStatus = if (visc != null && ext != null) {
                rangeStatus(visc.toDouble(), ext.visceralFatLow.toDouble(), ext.visceralFatHigh.toDouble())
            } else {
                MetricStatus.NA
            }
            val bmr = scan.bmrKcal
            val bmrStatus = if (bmr != null && ext != null) {
                rangeStatus(bmr.toDouble(), ext.bmrLowKcal.toDouble(), ext.bmrHighKcal.toDouble())
            } else {
                MetricStatus.NA
            }
            val waterStatus = ext?.bodyWaterKg?.let { rangeStatus(it.value, it.low, it.high) } ?: MetricStatus.NA
            val boneStatus = ext?.boneMassKg?.let { rangeStatus(it.value, it.low, it.high) } ?: MetricStatus.NA

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CoreMetricTile(
                    modifier = Modifier.weight(1f),
                    title = if (isEn) "Visceral fat" else "ไขมันช่องท้อง",
                    valueText = visc?.let { "Lv.$it" } ?: "—",
                    bandText = if (ext != null) "Lv.${ext.visceralFatLow}–${ext.visceralFatHigh}" else "Lv.1–9",
                    status = viscStatus,
                    statusLabel = statusLabel(viscStatus, isEn),
                )
                CoreMetricTile(
                    modifier = Modifier.weight(1f),
                    title = if (isEn) "Daily burn (BMR)" else "เผาผลาญ (BMR)",
                    valueText = bmr?.let { "$it kcal" } ?: "—",
                    bandText = if (ext != null) "${ext.bmrLowKcal}–${ext.bmrHighKcal}" else "kcal/day",
                    status = bmrStatus,
                    statusLabel = statusLabel(bmrStatus, isEn),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CoreMetricTile(
                    modifier = Modifier.weight(1f),
                    title = if (isEn) "Body water" else "น้ำในร่างกาย",
                    valueText = ext?.bodyWaterKg?.let { UnitFormatter.formatWeight(it.value, unitSystem) } ?: "—",
                    bandText = ext?.bodyWaterKg?.let {
                        UnitFormatter.formatWeightRange(it.low, it.high, unitSystem)
                    } ?: "—",
                    status = waterStatus,
                    statusLabel = statusLabel(waterStatus, isEn),
                )
                CoreMetricTile(
                    modifier = Modifier.weight(1f),
                    title = if (isEn) "Bone mass" else "มวลกระดูก",
                    valueText = ext?.boneMassKg?.let { UnitFormatter.formatWeight(it.value, unitSystem) } ?: "—",
                    bandText = ext?.boneMassKg?.let {
                        UnitFormatter.formatWeightRange(it.low, it.high, unitSystem)
                    } ?: "—",
                    status = boneStatus,
                    statusLabel = statusLabel(boneStatus, isEn),
                )
            }
        }
    }
}

@Composable
private fun ResultGuidanceCard(
    guidance: GuidanceResult,
    isEn: Boolean,
) {
    FormSurfaceCard(
        backgroundColor = FormColors.CreamSoft,
        cornerRadius = 22.dp,
        padding = PaddingValues(16.dp),
        borderStroke = BorderStroke(1.5.dp, FormColors.YellowBorder),
    ) {
        Text(
            text = guidance.headline(isEn),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        guidance.recommendations(isEn).take(2).forEach { tip ->
            Text(
                text = "• $tip",
                fontSize = 15.sp,
                lineHeight = 21.sp,
                color = FormColors.InkSecondary,
            )
        }
        guidance.timeOfDayVarianceNote(isEn)?.let { note ->
            Text(
                text = note,
                fontSize = 13.sp,
                color = FormColors.InkMuted,
            )
        }
    }
}

@Composable
private fun ResultFooterActions(
    isFullBia: Boolean,
    isEn: Boolean,
    onOpenDetail: () -> Unit,
    onContinueNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isFullBia) {
            FormSecondaryButton(
                text = if (isEn) "Insights" else "ข้อมูลเชิงลึก",
                onClick = onOpenDetail,
                icon = FormIcons.Insights,
                modifier = Modifier.weight(1f),
                minHeight = 76.dp,
            )
        }
        FormPrimaryButton(
            text = if (isEn) "Get my results" else "รับผล / พิมพ์รายงาน",
            onClick = onContinueNext,
            trailingIcon = FormIcons.ArrowForward,
            modifier = Modifier.weight(1.25f),
            minHeight = 76.dp,
        )
    }
}
