package app.form.report

import app.form.admin.DeviceHardwareInfo
import app.form.model.CanonicalScan
import app.form.model.ClinicalBand
import app.form.model.ExtendedBodyMetrics
import app.form.model.Gender
import app.form.model.GuidanceResult
import app.form.model.PhoneNormalizer
import app.form.model.ScanEvaluator
import app.form.model.ScanHistoryRules
import app.form.model.ScanMode
import app.form.model.SegmentalSummary
import app.form.model.SegmentalValues
import app.form.model.TrendStatus
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

enum class ReportStatus {
    OK,
    HIGH,
    LOW,
    NA,
    ;

    fun symbol(): String = when (this) {
        OK -> "✓"
        HIGH -> "▲"
        LOW -> "▼"
        NA -> "—"
    }

    fun labelText(isEn: Boolean): String = when (this) {
        OK -> if (isEn) "Normal" else "ปกติ"
        HIGH -> if (isEn) "High" else "สูง"
        LOW -> if (isEn) "Low" else "ต่ำ"
        NA -> "—"
    }

    fun pillText(isEn: Boolean): String = when (this) {
        OK -> if (isEn) "✓ Normal" else "✓ ปกติ"
        HIGH -> if (isEn) "▲ High" else "▲ สูง"
        LOW -> if (isEn) "▼ Low" else "▼ ต่ำ"
        NA -> "—"
    }

    companion object {
        fun fromRange(value: Double?, low: Double?, high: Double?): ReportStatus =
            fromClinicalBand(ClinicalBand.fromRange(value, low, high))

        fun fromClinicalBand(band: ClinicalBand): ReportStatus = when (band) {
            ClinicalBand.LOW -> LOW
            ClinicalBand.NORMAL -> OK
            ClinicalBand.HIGH -> HIGH
            ClinicalBand.NA -> NA
        }
    }
}

enum class ReportMarkerShape {
    CIRCLE,
    SQUARE,
    TRIANGLE,
}

data class ReportRenderOptions(
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val isEn: Boolean = false,
    val blackAndWhite: Boolean = false,
    val cloudR2Connected: Boolean = false,
    val gymBranchLabel: String = "",
    val deviceModel: String = "",
    val bmhFirmwareVersion: String = "",
    val viewMode: ReportViewMode = ReportViewMode.NORMAL,
)

data class A4CoreCard(
    val label: String,
    val valueText: String,
    val unitText: String,
    val deltaText: String?,
    val status: ReportStatus,
    val iconKey: String = "weight",
)

data class A4RangeBarItem(
    val label: String,
    val subtitle: String,
    val value: Double,
    val valueText: String,
    val minScale: Double,
    val maxScale: Double,
    val lowNorm: Double,
    val highNorm: Double,
    val rangeText: String,
    val status: ReportStatus,
    val minText: String = "",
    val maxText: String = "",
)

data class A4HistorySeries(
    val label: String,
    val unit: String,
    val values: List<Double>,
    val markerShape: ReportMarkerShape,
)

data class A4TrainerMetric(
    val label: String,
    val value: String,
)

data class A4CompRow(
    val label: String,
    val valueText: String,
    val rangeText: String,
    val status: ReportStatus,
)

data class A4SegmentItem(
    val label: String,
    val kgText: String,
    val pctText: String,
    val status: ReportStatus,
    val pctNumberText: String = pctText,
)

data class A4IndexItem(
    val label: String,
    val valueText: String,
    val status: ReportStatus,
)

data class A4ImpedanceRow(
    val segment: String,
    val hz20Text: String,
    val hz100Text: String,
)

data class A4ReportDocumentModel(
    val isEn: Boolean,
    val isFullBia: Boolean,
    val pageCount: Int,
    val weightUnitLabel: String = "kg",
    val reportTitle: String,
    val page2Title: String,
    val roleLabel: String,
    val whoDisplay: String,
    val isMale: Boolean,
    val sexAgeHeightLine: String,
    val demogLine: String,
    val rangeSourceNote: String,
    val page2DemogLine: String,
    val page2DeviceLine: String,
    val dateTimeText: String,
    val showCloudQr: Boolean,
    val storageStatusTitle: String,
    val storageStatusSub: String,
    val bodyScore: Int?,
    val bodyAgeText: String?,
    val coreCards: List<A4CoreCard>,
    val guidanceHeading: String,
    val guidanceHeadline: String,
    val guidanceTips: List<String>,
    val targetLine: String?,
    val timeVarianceNote: String?,
    val rangeBars: List<A4RangeBarItem>,
    val historyDates: List<String>,
    val historySeries: List<A4HistorySeries>,
    val historyEmptyNote: String,
    val trainerStrip: List<A4TrainerMetric>,
    val compRows: List<A4CompRow>,
    val musclePanelTitle: String,
    val fatPanelTitle: String,
    val muscleSegments: List<A4SegmentItem>,
    val fatSegments: List<A4SegmentItem>,
    val weightPlan: List<A4TrainerMetric>,
    val indices: List<A4IndexItem>,
    val bodyTypeLabels: List<String>,
    val bodyTypeRowAxes: List<String>,
    val bodyTypeColAxes: List<String>,
    val bodyTypeActiveIdx: Int,
    val impedanceRows: List<A4ImpedanceRow>,
    val nextRescanText: String,
    val footerP1: String,
    val footerP2: String,
    val footerP2Disclaimer: String,
    val disclaimer: String,
    val gymBranchLabel: String = "",
    val kioskCodeTag: String = "",
    val hasSegmentalBalance: Boolean = false,
    val armBalanced: Boolean = true,
    val legBalanced: Boolean = true,
)

data class ThermalSlipMetricRow(
    val label: String,
    val valueText: String,
    val prevDeltaText: String?,
    val status: ReportStatus,
)

data class ThermalSlipKeyTile(
    val label: String,
    val valueText: String,
)

data class ThermalSlipModel(
    val isEn: Boolean,
    val isGuest: Boolean,
    val isFullBia: Boolean,
    val title: String,
    val dateTimeText: String,
    val roleLabel: String,
    val whoText: String,
    val demogLine: String,
    val bodyScore: Int?,
    val rows: List<ThermalSlipMetricRow>,
    val keyTiles: List<ThermalSlipKeyTile>,
    val advancedLines: List<String>,
    val guidanceHeadline: String,
    val guidanceTip: String?,
    val deskCue: String,
    val showCloudQr: Boolean,
    val storageNoticeTitle: String,
    val storageNoticeSub: String,
    val nextRescanText: String,
    val legendText: String,
    val disclaimerText: String,
    val gymBranchLabel: String = "",
    val hardwareFooterText: String = "",
)

object ReportLocalization {
    private val thMonths = arrayOf(
        "ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.",
        "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.",
    )
    private val enMonths = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )

    fun dateTime(epochMs: Long, isEn: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val mon = cal.get(Calendar.MONTH).coerceIn(0, 11)
        val year = cal.get(Calendar.YEAR)
        val hh = cal.get(Calendar.HOUR_OF_DAY)
        val mm = cal.get(Calendar.MINUTE)
        return if (isEn) {
            String.format(Locale.US, "%d %s %d · %02d:%02d", day, enMonths[mon], year, hh, mm)
        } else {
            String.format(Locale.US, "%d %s %d · %02d:%02d น.", day, thMonths[mon], year + 543, hh, mm)
        }
    }

    fun historyAxisDate(epochMs: Long, isEn: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val mon = cal.get(Calendar.MONTH) + 1
        val yr = cal.get(Calendar.YEAR)
        val yy = (if (isEn) yr else yr + 543) % 100
        return String.format(Locale.US, "%02d.%02d.%02d", day, mon, yy)
    }

    fun shortDate(epochMs: Long): String = SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(epochMs))

    fun formatKcal(kcal: Int): String = String.format(Locale.US, "%,d kcal", kcal)

    fun formatControlWeight(deltaKg: Double, unitSystem: UnitSystem): String {
        val scaled = UnitFormatter.convertWeight(deltaKg, unitSystem)
        val unit = UnitFormatter.weightUnit(unitSystem)
        val sign = when {
            scaled < -0.05 -> "\u2212"
            scaled > 0.05 -> "+"
            else -> ""
        }
        return "$sign${UnitFormatter.formatOneDecimal(abs(scaled))} $unit"
    }

    fun headline(scan: CanonicalScan, guidance: GuidanceResult, isEn: Boolean): String =
        guidance.headline(isEn)

    fun tips(scan: CanonicalScan, guidance: GuidanceResult, isEn: Boolean): List<String> =
        guidance.recommendations(isEn)

    fun timeNote(guidance: GuidanceResult, isEn: Boolean): String? =
        guidance.timeOfDayVarianceNote(isEn)

    fun disclaimer(isEn: Boolean): String = if (isEn) {
        "Wellness estimate from 8-point BIA; not a medical diagnosis. Scan before meals/exercise for best consistency."
    } else {
        GuidanceResult.DISCLAIMER_TH
    }
}

object A4ReportModelBuilder {
    fun build(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        options: ReportRenderOptions,
    ): A4ReportDocumentModel = build(
        scan = scan,
        phoneNormalized = phoneNormalized,
        historyDesc = historyDesc,
        guidance = guidance,
        unitSystem = options.unitSystem,
        isEn = options.isEn,
        cloudR2Connected = options.cloudR2Connected,
        gymBranchLabel = options.gymBranchLabel,
        deviceModel = options.deviceModel,
        bmhFirmwareVersion = options.bmhFirmwareVersion,
    )

    private data class CoreStatuses(
        val bmiLow: Double,
        val bmiHigh: Double,
        val wtLow: Double,
        val wtHigh: Double,
        val wtStatus: ReportStatus,
        val fatStatus: ReportStatus,
        val musStatus: ReportStatus,
        val viscStatus: ReportStatus,
        val bmiStatus: ReportStatus,
    )

    private data class SegmentalPanels(
        val musclePanelTitle: String,
        val fatPanelTitle: String,
        val muscleSegments: List<A4SegmentItem>,
        val fatSegments: List<A4SegmentItem>,
    )

    fun build(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        isEn: Boolean = false,
        cloudR2Connected: Boolean = false,
        gymBranchLabel: String = "",
        deviceModel: String = "",
        bmhFirmwareVersion: String = "",
    ): A4ReportDocumentModel {
        val isFullBia = scan.scanMode == ScanMode.FULL_BIA
        val isGuest = phoneNormalized == null
        val tzOffsetMs = TimeZone.getDefault().getOffset(scan.measuredAtEpochMs).toLong()
        val prev = if (isGuest) null else ScanHistoryRules.findPreviousDayScanFor(scan, historyDesc, tzOffsetMs)
        val ext = scan.extended
        val seg = scan.segmental
        val showCloudQr = cloudR2Connected && !isGuest
        val isMale = scan.sexAtScan == Gender.MALE
        val sexText = when (scan.sexAtScan) {
            Gender.MALE -> if (isEn) "Male" else "ชาย"
            Gender.FEMALE -> if (isEn) "Female" else "หญิง"
        }
        val roleLabel = if (isGuest) {
            if (isEn) "Guest" else "ผู้ใช้ทั่วไป"
        } else {
            if (isEn) "Member" else "สมาชิก"
        }
        val who = phoneNormalized?.let { PhoneNormalizer.mask(it) } ?: if (isEn) "Guest" else "ไม่ระบุตัวตน"
        val ageUnit = if (isEn) "years" else "ปี"
        val sexAgeHeightLine = "$sexText · ${scan.ageAtScan} $ageUnit · ${UnitFormatter.formatHeight(scan.heightCmAtScan, unitSystem)}"
        val demog = "$sexAgeHeightLine · ${UnitFormatter.formatWeight(scan.weightKg, unitSystem)}"
        val page2DemogLine = "· $sexText ${scan.ageAtScan} $ageUnit · ${UnitFormatter.formatHeight(scan.heightCmAtScan, unitSystem)} · ${UnitFormatter.formatWeight(scan.weightKg, unitSystem)}"
        val dtText = ReportLocalization.dateTime(scan.measuredAtEpochMs, isEn)
        val page2DeviceLine = if (isEn) "$dtText · BMH05108 8-point 20/100 kHz" else "$dtText · BMH05108 8 จุด 20/100 kHz"

        val statuses = computeCoreStatuses(scan)
        val evaluated = ScanEvaluator.evaluate(scan, prev)
        val segBalance = evaluated.segmentalBalance
        val armBalanced = segBalance?.armBalanced ?: true
        val legBalanced = segBalance?.legBalanced ?: true
        val balanceSummary = segBalance?.let {
            val armMark = if (it.armBalanced) "✓" else "!"
            val legMark = if (it.legBalanced) "✓" else "!"
            if (isEn) "Arms $armMark Legs $legMark" else "แขน $armMark ขา $legMark"
        } ?: "—"

        val smiEval = evaluated.smi
        val smiValue = smiEval?.valueKgPerM2
        val smiCutoff = smiEval?.cutoffKgPerM2 ?: if (isMale) ScanEvaluator.SMI_CUTOFF_MALE else ScanEvaluator.SMI_CUTOFF_FEMALE
        val smiStatus = smiEval?.let { ReportStatus.fromClinicalBand(it.band) } ?: ReportStatus.NA

        val (historyDates, historySeries) = buildHistorySparklines(scan, historyDesc, isGuest, unitSystem, isEn)
        val segmentalPanels = buildSegmentalPanels(seg, armBalanced, legBalanced, unitSystem, isEn)

        val nextStart = ReportLocalization.shortDate(scan.measuredAtEpochMs + 7L * 86_400_000L)
        val nextEnd = ReportLocalization.shortDate(scan.measuredAtEpochMs + 14L * 86_400_000L)
        val storageTitle = when {
            showCloudQr -> if (isEn) "See your history" else "ดูประวัติ"
            isGuest -> if (isEn) "Not saved on kiosk" else "ไม่ได้บันทึกผลวัด"
            else -> if (isEn) "Saved offline on kiosk" else "บันทึกแบบออฟไลน์ในเครื่องนี้"
        }
        val storageSub = when {
            showCloudQr -> if (isEn) "Scan, then sign in with your mobile number" else "สแกน แล้วเข้าระบบด้วยเบอร์มือถือ"
            isGuest -> if (isEn) "Enter your mobile number next time to see your trend chart" else "ใส่เบอร์มือถือครั้งหน้า เพื่อดูกราฟประวัติย้อนหลัง"
            else -> if (isEn) "Offline local storage · check history anytime on this kiosk" else "โหมดออฟไลน์ ยังไม่เชื่อมคลาวด์ · ดูประวัติได้ที่หน้าตู้"
        }

        val pageCount = if (isFullBia) 2 else 1
        val cleanFw = bmhFirmwareVersion.trim()
        val hardwareTag = DeviceHardwareInfo.formatReportHardwareTag(deviceModel, bmhFirmwareVersion)
        val footerP1 = if (pageCount == 2) {
            if (isEn) "Page 1/2 · segments on page 2 · $hardwareTag" else "หน้า 1/2 · แยกส่วนดูหน้า 2 · $hardwareTag"
        } else {
            if (isEn) "Page 1/1 · Weight + BMI · $hardwareTag" else "หน้า 1/1 · ชั่งน้ำหนัก · $hardwareTag"
        }
        val footerP2 = if (cleanFw.isNotEmpty()) {
            if (isEn) "Page 2/2 · $hardwareTag" else "หน้า 2/2 · $hardwareTag"
        } else {
            if (isEn) "Page 2/2 · $hardwareTag 20/100 kHz" else "หน้า 2/2 · $hardwareTag 20/100 kHz"
        }

        return A4ReportDocumentModel(
            isEn = isEn,
            isFullBia = isFullBia,
            pageCount = pageCount,
            weightUnitLabel = UnitFormatter.weightUnit(unitSystem),
            reportTitle = if (isEn) "Body composition result" else "ผลวัดองค์ประกอบร่างกาย",
            page2Title = if (isEn) "In-Depth Details" else "รายละเอียดเชิงลึก",
            roleLabel = roleLabel,
            whoDisplay = who,
            isMale = isMale,
            sexAgeHeightLine = sexAgeHeightLine,
            demogLine = demog,
            rangeSourceNote = if (isEn) {
                "Normal ranges come from the machine, by sex, age and height"
            } else {
                "ช่วงปกติจริงมาจากเครื่องตามเพศ อายุ และส่วนสูง"
            },
            page2DemogLine = page2DemogLine,
            page2DeviceLine = page2DeviceLine,
            dateTimeText = dtText,
            showCloudQr = showCloudQr,
            storageStatusTitle = storageTitle,
            storageStatusSub = storageSub,
            bodyScore = scan.bodyScore,
            bodyAgeText = ext?.let {
                if (isEn) "Body age ${it.bodyAge} years" else "อายุร่างกาย ${it.bodyAge} ปี"
            },
            coreCards = buildCoreCards(scan, prev, statuses, unitSystem, isEn),
            guidanceHeading = if (isEn) "What this means" else "ผลนี้บอกอะไร",
            guidanceHeadline = ReportLocalization.headline(scan, guidance, isEn),
            guidanceTips = ReportLocalization.tips(scan, guidance, isEn),
            targetLine = buildTargetLine(ext, unitSystem, isEn),
            timeVarianceNote = ReportLocalization.timeNote(guidance, isEn),
            rangeBars = buildRangeBars(scan, statuses, unitSystem, isEn),
            historyDates = historyDates,
            historySeries = historySeries,
            historyEmptyNote = if (isEn) {
                "No history yet. Measure again with the same mobile number to see your weight, muscle and fat chart here."
            } else {
                "ยังไม่มีประวัติเทียบย้อนหลัง วัดครั้งหน้าด้วยเบอร์มือถือเดิม จะเห็นกราฟน้ำหนัก กล้ามเนื้อ และไขมันตรงนี้"
            },
            trainerStrip = buildTrainerStrip(scan, smiValue, balanceSummary, unitSystem, isEn),
            compRows = buildCompositionRows(ext, unitSystem, isEn),
            musclePanelTitle = segmentalPanels.musclePanelTitle,
            fatPanelTitle = segmentalPanels.fatPanelTitle,
            muscleSegments = segmentalPanels.muscleSegments,
            fatSegments = segmentalPanels.fatSegments,
            weightPlan = buildWeightPlan(scan, unitSystem, isEn),
            indices = buildIndices(scan, statuses, smiValue, smiCutoff, smiStatus, isEn),
            bodyTypeLabels = ScanEvaluator.bodyTypeLabels(isEn),
            bodyTypeRowAxes = if (isEn) listOf("High fat", "Normal fat", "Low fat") else listOf("ไขมันสูง", "ไขมันปกติ", "ไขมันต่ำ"),
            bodyTypeColAxes = if (isEn) listOf("Low muscle", "Normal muscle", "High muscle") else listOf("กล้ามน้อย", "กล้ามปกติ", "กล้ามมาก"),
            bodyTypeActiveIdx = evaluated.bodyType?.cellIndex ?: 4,
            impedanceRows = ext?.let { buildImpedanceRows(it.impedance20kHzOhm, it.impedance100kHzOhm, isEn) } ?: emptyList(),
            nextRescanText = if (isEn) "Recommended next scan: $nextStart – $nextEnd" else "แนะนำวัดซ้ำช่วง $nextStart – $nextEnd",
            footerP1 = footerP1,
            footerP2 = footerP2,
            footerP2Disclaimer = if (isEn) {
                "* Calculated from the machine output, not measured directly · no phase angle in 8-point mode"
            } else {
                "* คำนวณจากค่าที่เครื่องให้ ไม่ได้วัดตรง · ไม่มี phase angle ในโหมด 8 จุด"
            },
            disclaimer = if (isEn) {
                "BIA estimate, not a medical diagnosis · most accurate before meals and exercise"
            } else {
                "ค่าประมาณจากเครื่อง BIA 8 จุด ไม่ใช่การวินิจฉัยทางการแพทย์ · วัดก่อนอาหาร ก่อนออกกำลังกาย ได้ผลแม่นที่สุด"
            },
            gymBranchLabel = gymBranchLabel.trim(),
            kioskCodeTag = hardwareTag,
            hasSegmentalBalance = seg != null,
            armBalanced = armBalanced,
            legBalanced = legBalanced,
        )
    }

    private fun computeCoreStatuses(scan: CanonicalScan): CoreStatuses {
        val ext = scan.extended
        val hM = scan.heightCmAtScan / 100.0
        val bmiLow = ext?.bmiLow ?: 18.5
        val bmiHigh = ext?.bmiHigh ?: 22.9
        val wtLow = ext?.idealWeightKg?.let { it * 0.85 } ?: (bmiLow * hM * hM)
        val wtHigh = ext?.idealWeightKg?.let { it * 1.15 } ?: (bmiHigh * hM * hM)
        val viscStatus = if (scan.visceralFatLevel != null && ext != null) {
            rangeStatus(scan.visceralFatLevel!!.toDouble(), ext.visceralFatLow.toDouble(), ext.visceralFatHigh.toDouble())
        } else if (scan.visceralFatLevel != null) {
            rangeStatus(scan.visceralFatLevel!!.toDouble(), 1.0, 9.0)
        } else {
            ReportStatus.NA
        }
        return CoreStatuses(
            bmiLow = bmiLow,
            bmiHigh = bmiHigh,
            wtLow = wtLow,
            wtHigh = wtHigh,
            wtStatus = rangeStatus(scan.weightKg, wtLow, wtHigh),
            fatStatus = rangeStatus(scan.bodyFatPct, scan.bodyFatLowPct, scan.bodyFatHighPct),
            musStatus = rangeStatus(scan.muscleKg, scan.muscleLowKg, scan.muscleHighKg),
            viscStatus = viscStatus,
            bmiStatus = rangeStatus(scan.bmi, bmiLow, bmiHigh),
        )
    }

    private fun buildCoreCards(
        scan: CanonicalScan,
        prev: CanonicalScan?,
        st: CoreStatuses,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): List<A4CoreCard> {
        val wtUnit = UnitFormatter.weightUnit(unitSystem)
        val wtDelta = prev?.let {
            val d = UnitFormatter.formatWeightDelta(scan.weightKg - it.weightKg, unitSystem)
            if (isEn) "$d vs prev" else "$d เทียบเดิม"
        }
        val weightCard = A4CoreCard(
            label = if (isEn) "Weight" else "น้ำหนัก",
            valueText = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(scan.weightKg, unitSystem)),
            unitText = wtUnit,
            deltaText = wtDelta,
            status = st.wtStatus,
            iconKey = "weight",
        )
        return if (scan.scanMode == ScanMode.FULL_BIA) {
            listOf(
                weightCard,
                A4CoreCard(
                    label = if (isEn) "Body fat" else "ไขมัน",
                    valueText = scan.bodyFatPct?.let { UnitFormatter.formatOneDecimal(it) } ?: "—",
                    unitText = "%",
                    deltaText = prev?.bodyFatPct?.let { old ->
                        scan.bodyFatPct?.let { "${UnitFormatter.formatSignedOneDecimal(it - old)}%" }
                    },
                    status = st.fatStatus,
                    iconKey = "fat",
                ),
                A4CoreCard(
                    label = if (isEn) "Muscle (SMM)" else "กล้ามเนื้อ (SMM)",
                    valueText = scan.muscleKg?.let { UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(it, unitSystem)) } ?: "—",
                    unitText = wtUnit,
                    deltaText = prev?.muscleKg?.let { old ->
                        scan.muscleKg?.let { UnitFormatter.formatWeightDelta(it - old, unitSystem) }
                    },
                    status = st.musStatus,
                    iconKey = "muscle",
                ),
                A4CoreCard(
                    label = if (isEn) "Visceral fat" else "ไขมันช่องท้อง",
                    valueText = scan.visceralFatLevel?.toString() ?: "—",
                    unitText = "level",
                    deltaText = null,
                    status = st.viscStatus,
                    iconKey = "visceral",
                ),
            )
        } else {
            listOf(
                weightCard,
                A4CoreCard(
                    label = "BMI",
                    valueText = UnitFormatter.formatOneDecimal(scan.bmi),
                    unitText = "${UnitFormatter.formatOneDecimal(st.bmiLow)}–${UnitFormatter.formatOneDecimal(st.bmiHigh)}",
                    deltaText = null,
                    status = st.bmiStatus,
                    iconKey = "weight",
                ),
            )
        }
    }

    private fun buildRangeBars(
        scan: CanonicalScan,
        st: CoreStatuses,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): List<A4RangeBarItem> = buildList {
        val normWord = if (isEn) "Normal" else "ปกติ"
        val wtDisp = UnitFormatter.convertWeight(scan.weightKg, unitSystem)
        val wtLowDisp = UnitFormatter.convertWeight(st.wtLow, unitSystem)
        val wtHighDisp = UnitFormatter.convertWeight(st.wtHigh, unitSystem)
        val wtStep = if (unitSystem == UnitSystem.IMPERIAL) 10.0 else 5.0
        val wtMin = (floor((wtLowDisp.coerceAtMost(wtDisp) - wtStep * 2) / wtStep) * wtStep).coerceAtLeast(wtStep * 4)
        val wtMax = (ceil((wtHighDisp.coerceAtLeast(wtDisp) + wtStep * 2.4) / wtStep) * wtStep).coerceAtLeast(wtMin + wtStep * 5)
        add(
            A4RangeBarItem(
                label = if (isEn) "Weight" else "น้ำหนัก",
                subtitle = if (isEn) "Ideal weight for height" else "เทียบน้ำหนักที่เหมาะกับส่วนสูง",
                value = wtDisp,
                valueText = UnitFormatter.formatWeight(scan.weightKg, unitSystem),
                minScale = wtMin,
                maxScale = wtMax,
                lowNorm = wtLowDisp,
                highNorm = wtHighDisp,
                rangeText = "$normWord ${UnitFormatter.formatWeightRange(st.wtLow, st.wtHigh, unitSystem)}",
                status = st.wtStatus,
                minText = "${wtMin.toInt()}",
                maxText = "${wtMax.toInt()}",
            ),
        )
        val bmiMin = 14.0
        val bmiMax = 34.0.coerceAtLeast(ceil(scan.bmi + 2.0))
        add(
            A4RangeBarItem(
                label = "BMI",
                subtitle = if (isEn) "Asian cut-offs" else "เกณฑ์คนเอเชีย",
                value = scan.bmi,
                valueText = UnitFormatter.formatOneDecimal(scan.bmi),
                minScale = bmiMin,
                maxScale = bmiMax,
                lowNorm = st.bmiLow,
                highNorm = st.bmiHigh,
                rangeText = "$normWord ${UnitFormatter.formatOneDecimal(st.bmiLow)}–${UnitFormatter.formatOneDecimal(st.bmiHigh)}",
                status = st.bmiStatus,
                minText = "${bmiMin.toInt()}",
                maxText = "${bmiMax.toInt()}",
            ),
        )
        if (scan.scanMode == ScanMode.FULL_BIA) {
            scan.bodyFatPct?.let { fat ->
                val fLow = scan.bodyFatLowPct ?: 18.0
                val fHigh = scan.bodyFatHighPct ?: 28.0
                add(
                    A4RangeBarItem(
                        label = if (isEn) "Body fat" else "ไขมันในร่างกาย",
                        subtitle = if (isEn) "Raises diabetes risk" else "ไขมันมากเสี่ยงเบาหวาน ความดัน",
                        value = fat,
                        valueText = "${UnitFormatter.formatOneDecimal(fat)}%",
                        minScale = 5.0,
                        maxScale = 50.0,
                        lowNorm = fLow,
                        highNorm = fHigh,
                        rangeText = "$normWord ${UnitFormatter.formatOneDecimal(fLow)}–${UnitFormatter.formatOneDecimal(fHigh)}%",
                        status = st.fatStatus,
                        minText = "5",
                        maxText = "50",
                    ),
                )
            }
            scan.muscleKg?.let { mus ->
                val mLow = scan.muscleLowKg ?: 20.0
                val mHigh = scan.muscleHighKg ?: 32.0
                val musDisp = UnitFormatter.convertWeight(mus, unitSystem)
                val mLowDisp = UnitFormatter.convertWeight(mLow, unitSystem)
                val mHighDisp = UnitFormatter.convertWeight(mHigh, unitSystem)
                val mStep = if (unitSystem == UnitSystem.IMPERIAL) 5.0 else 2.0
                val mMin = (floor((mLowDisp.coerceAtMost(musDisp) - mStep * 3) / mStep) * mStep).coerceAtLeast(mStep * 4)
                val mMax = (ceil((mHighDisp.coerceAtLeast(musDisp) + mStep * 3) / mStep) * mStep).coerceAtLeast(mMin + mStep * 6)
                add(
                    A4RangeBarItem(
                        label = if (isEn) "Skeletal Muscle Mass (SMM)" else "มวลกล้ามเนื้อโครงร่าง (SMM)",
                        subtitle = if (isEn) "Keeps you steady" else "ช่วยทรงตัว ป้องกันหกล้ม",
                        value = musDisp,
                        valueText = UnitFormatter.formatWeight(mus, unitSystem),
                        minScale = mMin,
                        maxScale = mMax,
                        lowNorm = mLowDisp,
                        highNorm = mHighDisp,
                        rangeText = "$normWord ${UnitFormatter.formatWeightRange(mLow, mHigh, unitSystem)}",
                        status = st.musStatus,
                        minText = "${mMin.toInt()}",
                        maxText = "${mMax.toInt()}",
                    ),
                )
            }
            scan.visceralFatLevel?.let { vf ->
                val vLow = scan.extended?.visceralFatLow?.toDouble() ?: 1.0
                val vHigh = scan.extended?.visceralFatHigh?.toDouble() ?: 9.0
                add(
                    A4RangeBarItem(
                        label = if (isEn) "Visceral fat" else "ไขมันช่องท้อง",
                        subtitle = if (isEn) "Fat around the organs" else "ไขมันรอบอวัยวะภายใน",
                        value = vf.toDouble(),
                        valueText = "level $vf",
                        minScale = 1.0,
                        maxScale = 20.0,
                        lowNorm = vLow,
                        highNorm = vHigh,
                        rangeText = "$normWord ${vLow.toInt()}–${vHigh.toInt()}",
                        status = st.viscStatus,
                        minText = "1",
                        maxText = "20",
                    ),
                )
            }
        }
    }

    private fun buildHistorySparklines(
        scan: CanonicalScan,
        historyDesc: List<CanonicalScan>,
        isGuest: Boolean,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): Pair<List<String>, List<A4HistorySeries>> {
        val combinedDesc = if (isGuest) {
            listOf(scan)
        } else {
            (listOf(scan) + historyDesc.filter { it.scanUuid != scan.scanUuid }).take(5)
        }
        val chrono = combinedDesc.reversed()
        val dates = chrono.map { ReportLocalization.historyAxisDate(it.measuredAtEpochMs, isEn) }
        val wtUnit = UnitFormatter.weightUnit(unitSystem)
        val series = buildList {
            add(
                A4HistorySeries(
                    if (isEn) "Weight" else "น้ำหนัก",
                    wtUnit,
                    chrono.map { UnitFormatter.convertWeight(it.weightKg, unitSystem) },
                    ReportMarkerShape.CIRCLE,
                ),
            )
            val musPts = chrono.mapNotNull { it.muscleKg }
            if (musPts.isNotEmpty()) {
                add(
                    A4HistorySeries(
                        if (isEn) "Muscle (SMM)" else "กล้ามเนื้อ (SMM)",
                        wtUnit,
                        musPts.map { UnitFormatter.convertWeight(it, unitSystem) },
                        ReportMarkerShape.SQUARE,
                    ),
                )
            }
            val fatPts = chrono.mapNotNull { it.bodyFatPct }
            if (fatPts.isNotEmpty()) {
                add(A4HistorySeries(if (isEn) "% body fat" else "% ไขมัน", "%", fatPts, ReportMarkerShape.TRIANGLE))
            }
        }
        return dates to series
    }

    private fun buildTrainerStrip(
        scan: CanonicalScan,
        smiValue: Double?,
        balanceSummary: String,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): List<A4TrainerMetric> {
        val ext = scan.extended
        return listOf(
            A4TrainerMetric(
                if (isEn) "Basal Metabolic Rate (BMR)" else "อัตราการเผาผลาญพื้นฐาน (BMR)",
                scan.bmrKcal?.let { ReportLocalization.formatKcal(it) } ?: "—",
            ),
            A4TrainerMetric(if (isEn) "Suggested energy/day" else "พลังงานแนะนำ/วัน", ext?.let { ReportLocalization.formatKcal(it.recommendedCaloriesKcal) } ?: "—"),
            A4TrainerMetric(if (isEn) "Fat mass" else "มวลไขมัน", ext?.let { UnitFormatter.formatWeight(it.bodyFatMassKg.value, unitSystem) } ?: "—"),
            A4TrainerMetric(if (isEn) "Fat-Free Mass (FFM)" else "มวลไร้ไขมัน (FFM)", ext?.let { UnitFormatter.formatWeight(it.fatFreeMassKg.value, unitSystem) } ?: "—"),
            A4TrainerMetric(
                if (isEn) "Water / bone mass" else "น้ำ / มวลกระดูก",
                ext?.let {
                    val water = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(it.bodyWaterKg.value, unitSystem))
                    val bone = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(it.boneMassKg.value, unitSystem))
                    "$water / $bone ${UnitFormatter.weightUnit(unitSystem)}"
                } ?: "—",
            ),
            A4TrainerMetric(
                if (isEn) "Skeletal Muscle Index (SMI)" else "ดัชนีมวลกล้ามเนื้อโครงร่าง (SMI)",
                smiValue?.let { "${UnitFormatter.formatOneDecimal(it)} kg/m²" } ?: "—",
            ),
            A4TrainerMetric(if (isEn) "Target weight" else "น้ำหนักเป้าหมาย", ext?.let { UnitFormatter.formatWeight(it.targetWeightKg, unitSystem) } ?: "—"),
            A4TrainerMetric(if (isEn) "Left-right balance" else "สมดุลซ้าย-ขวา", balanceSummary),
        )
    }

    private fun buildCompositionRows(
        ext: ExtendedBodyMetrics?,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): List<A4CompRow> {
        if (ext == null) return emptyList()
        val ecwRatio = if (ext.bodyWaterKg.value > 0.1) ext.extracellularWaterKg.value / ext.bodyWaterKg.value else 0.0
        return listOf(
            compRow(if (isEn) "Total body water (TBW)" else "น้ำทั้งหมด (TBW)", ext.bodyWaterKg.value, ext.bodyWaterKg.low, ext.bodyWaterKg.high, unitSystem),
            compRow(if (isEn) "Intracellular water (ICW)" else "น้ำในเซลล์ (ICW)", ext.intracellularWaterKg.value, ext.intracellularWaterKg.low, ext.intracellularWaterKg.high, unitSystem),
            compRow(if (isEn) "Extracellular water (ECW)" else "น้ำนอกเซลล์ (ECW)", ext.extracellularWaterKg.value, ext.extracellularWaterKg.low, ext.extracellularWaterKg.high, unitSystem),
            compRow(if (isEn) "Protein" else "โปรตีน", ext.proteinKg.value, ext.proteinKg.low, ext.proteinKg.high, unitSystem),
            compRow(if (isEn) "Minerals" else "แร่ธาตุ", ext.mineralsKg.value, ext.mineralsKg.low, ext.mineralsKg.high, unitSystem),
            compRow(if (isEn) "Bone mass" else "มวลกระดูก", ext.boneMassKg.value, ext.boneMassKg.low, ext.boneMassKg.high, unitSystem),
            compRow(if (isEn) "Fat mass" else "มวลไขมัน", ext.bodyFatMassKg.value, ext.bodyFatMassKg.low, ext.bodyFatMassKg.high, unitSystem),
            compRow(if (isEn) "Fat-Free Mass (FFM)" else "มวลไร้ไขมัน (FFM)", ext.fatFreeMassKg.value, ext.fatFreeMassKg.low, ext.fatFreeMassKg.high, unitSystem),
            compRow(if (isEn) "Muscle mass" else "มวลกล้ามเนื้อ", ext.muscleMassKg.value, ext.muscleMassKg.low, ext.muscleMassKg.high, unitSystem),
            compRow(if (isEn) "Skeletal Muscle Mass (SMM)" else "มวลกล้ามเนื้อโครงร่าง (SMM)", ext.skeletalMuscleKg.value, ext.skeletalMuscleKg.low, ext.skeletalMuscleKg.high, unitSystem),
            compRow("Body cell mass", ext.bodyCellMassKg.value, ext.bodyCellMassKg.low, ext.bodyCellMassKg.high, unitSystem),
            A4CompRow(
                label = "ECW ratio *",
                valueText = String.format(Locale.US, "%.3f", ecwRatio),
                rangeText = "0.360–0.390",
                status = rangeStatus(ecwRatio, 0.360, 0.390),
            ),
        )
    }

    private fun buildSegmentalPanels(
        seg: SegmentalSummary?,
        armBalanced: Boolean,
        legBalanced: Boolean,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): SegmentalPanels {
        val musclePanelTitle = when {
            armBalanced && legBalanced -> if (isEn) "Segmental muscle · left and right balanced" else "กล้ามเนื้อแยกส่วน · ซ้าย-ขวาสมดุล"
            else -> if (isEn) "Segmental muscle · slight L-R imbalance" else "กล้ามเนื้อแยกส่วน · ซ้าย-ขวาต่างกันเล็กน้อย"
        }
        val fatPanelTitle = if (seg != null) {
            val entries = listOf(
                (if (isEn) "right arm" else "แขนขวา") to seg.fatPctStandard.rightArm,
                (if (isEn) "left arm" else "แขนซ้าย") to seg.fatPctStandard.leftArm,
                (if (isEn) "the trunk" else "ลำตัว") to seg.fatPctStandard.trunk,
                (if (isEn) "right leg" else "ขาขวา") to seg.fatPctStandard.rightLeg,
                (if (isEn) "left leg" else "ขาซ้าย") to seg.fatPctStandard.leftLeg,
            )
            val topSeg = entries.maxByOrNull { it.second }?.first ?: if (isEn) "the trunk" else "ลำตัว"
            if (isEn) "Segmental fat · mostly on $topSeg" else "ไขมันแยกส่วน · สะสมที่${topSeg}มากสุด"
        } else {
            if (isEn) "Segmental fat" else "ไขมันแยกส่วน"
        }

        // Segmental order: Right Arm, Left Arm, Trunk, Right Leg, Left Leg (viewer-facing!)
        val musSegs = if (seg != null) {
            listOf(
                segItem(if (isEn) "Right arm" else "แขนขวา", seg.muscleKg.rightArm, seg.musclePctStandard.rightArm, true, unitSystem),
                segItem(if (isEn) "Left arm" else "แขนซ้าย", seg.muscleKg.leftArm, seg.musclePctStandard.leftArm, true, unitSystem),
                segItem(if (isEn) "Trunk" else "ลำตัว", seg.muscleKg.trunk, seg.musclePctStandard.trunk, true, unitSystem),
                segItem(if (isEn) "Right leg" else "ขาขวา", seg.muscleKg.rightLeg, seg.musclePctStandard.rightLeg, true, unitSystem),
                segItem(if (isEn) "Left leg" else "ขาซ้าย", seg.muscleKg.leftLeg, seg.musclePctStandard.leftLeg, true, unitSystem),
            )
        } else {
            emptyList()
        }
        val fatSegs = if (seg != null) {
            listOf(
                segItem(if (isEn) "Right arm" else "แขนขวา", seg.fatKg.rightArm, seg.fatPctStandard.rightArm, false, unitSystem),
                segItem(if (isEn) "Left arm" else "แขนซ้าย", seg.fatKg.leftArm, seg.fatPctStandard.leftArm, false, unitSystem),
                segItem(if (isEn) "Trunk" else "ลำตัว", seg.fatKg.trunk, seg.fatPctStandard.trunk, false, unitSystem),
                segItem(if (isEn) "Right leg" else "ขาขวา", seg.fatKg.rightLeg, seg.fatPctStandard.rightLeg, false, unitSystem),
                segItem(if (isEn) "Left leg" else "ขาซ้าย", seg.fatKg.leftLeg, seg.fatPctStandard.leftLeg, false, unitSystem),
            )
        } else {
            emptyList()
        }
        return SegmentalPanels(musclePanelTitle, fatPanelTitle, musSegs, fatSegs)
    }

    private fun buildWeightPlan(
        scan: CanonicalScan,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): List<A4TrainerMetric> {
        val ext = scan.extended ?: return emptyList()
        return listOf(
            A4TrainerMetric(if (isEn) "Target weight" else "น้ำหนักเป้าหมาย", UnitFormatter.formatWeight(ext.targetWeightKg, unitSystem)),
            A4TrainerMetric(if (isEn) "Weight change" else "คุมน้ำหนัก", ReportLocalization.formatControlWeight(ext.weightControlKg, unitSystem)),
            A4TrainerMetric(if (isEn) "Fat change" else "คุมไขมัน", ReportLocalization.formatControlWeight(ext.fatControlKg, unitSystem)),
            A4TrainerMetric(if (isEn) "Muscle change" else "คุมกล้ามเนื้อ", ReportLocalization.formatControlWeight(ext.muscleControlKg, unitSystem)),
            A4TrainerMetric(
                if (isEn) "Basal Metabolic Rate (BMR)" else "อัตราการเผาผลาญพื้นฐาน (BMR)",
                scan.bmrKcal?.let { ReportLocalization.formatKcal(it) } ?: "—",
            ),
            A4TrainerMetric(if (isEn) "Suggested energy per day" else "พลังงานแนะนำต่อวัน", ReportLocalization.formatKcal(ext.recommendedCaloriesKcal)),
        )
    }

    private fun buildIndices(
        scan: CanonicalScan,
        st: CoreStatuses,
        smiValue: Double?,
        smiCutoff: Double,
        smiStatus: ReportStatus,
        isEn: Boolean,
    ): List<A4IndexItem> {
        val ext = scan.extended ?: return emptyList()
        val fatRngStr = if (scan.bodyFatLowPct != null && scan.bodyFatHighPct != null) {
            "${scan.bodyFatLowPct!!.toInt()}–${scan.bodyFatHighPct!!.toInt()}"
        } else {
            "12–20"
        }
        val subRngStr = "${ext.subcutaneousFatPct.low.toInt()}–${ext.subcutaneousFatPct.high.toInt()}"
        val whrRngStr = "${UnitFormatter.formatTwoDecimals(ext.whr.low)}–${UnitFormatter.formatTwoDecimals(ext.whr.high)}"
        return listOf(
            A4IndexItem(
                if (isEn) "BMI (Asian ${UnitFormatter.formatOneDecimal(st.bmiLow)}–${UnitFormatter.formatOneDecimal(st.bmiHigh)})" else "BMI (เอเชีย ${UnitFormatter.formatOneDecimal(st.bmiLow)}–${UnitFormatter.formatOneDecimal(st.bmiHigh)})",
                UnitFormatter.formatOneDecimal(scan.bmi),
                st.bmiStatus,
            ),
            A4IndexItem(
                if (isEn) "% body fat ($fatRngStr)" else "% ไขมัน ($fatRngStr)",
                scan.bodyFatPct?.let { "${UnitFormatter.formatOneDecimal(it)}%" } ?: "—",
                st.fatStatus,
            ),
            A4IndexItem(
                if (isEn) "Subcutaneous fat ($subRngStr)" else "ไขมันใต้ผิวหนัง ($subRngStr)",
                "${UnitFormatter.formatOneDecimal(ext.subcutaneousFatPct.value)}%",
                rangeStatus(ext.subcutaneousFatPct.value, ext.subcutaneousFatPct.low, ext.subcutaneousFatPct.high),
            ),
            A4IndexItem(
                if (isEn) "Obesity degree (${ext.obesityDegreeLow}–${ext.obesityDegreeHigh})" else "ระดับความอ้วน (${ext.obesityDegreeLow}–${ext.obesityDegreeHigh})",
                "${UnitFormatter.formatOneDecimal(ext.obesityDegreePct)}%",
                rangeStatus(ext.obesityDegreePct, ext.obesityDegreeLow.toDouble(), ext.obesityDegreeHigh.toDouble()),
            ),
            A4IndexItem(
                if (isEn) "Visceral fat (${ext.visceralFatLow}–${ext.visceralFatHigh})" else "ไขมันช่องท้อง (${ext.visceralFatLow}–${ext.visceralFatHigh})",
                "level ${scan.visceralFatLevel ?: "—"}",
                st.viscStatus,
            ),
            A4IndexItem(
                if (isEn) "WHR, estimated ($whrRngStr)" else "WHR ประมาณ ($whrRngStr)",
                UnitFormatter.formatTwoDecimals(ext.whr.value),
                rangeStatus(ext.whr.value, ext.whr.low, ext.whr.high),
            ),
            A4IndexItem(
                if (isEn) {
                    "Skeletal Muscle Index (SMI ≥ ${UnitFormatter.formatOneDecimal(smiCutoff)})"
                } else {
                    "ดัชนีมวลกล้ามเนื้อโครงร่าง (SMI ≥ ${UnitFormatter.formatOneDecimal(smiCutoff)})"
                },
                smiValue?.let { UnitFormatter.formatOneDecimal(it) } ?: "—",
                smiStatus,
            ),
        )
    }

    private fun buildTargetLine(
        ext: ExtendedBodyMetrics?,
        unitSystem: UnitSystem,
        isEn: Boolean,
    ): String? {
        if (ext == null) return null
        val weightUnit = UnitFormatter.weightUnit(unitSystem)
        val fatAbs = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(abs(ext.fatControlKg), unitSystem))
        val musAbs = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(abs(ext.muscleControlKg), unitSystem))
        return if (isEn) {
            val fatVerb = if (ext.fatControlKg < -0.05) "lose $fatAbs $weightUnit fat" else if (ext.fatControlKg > 0.05) "gain $fatAbs $weightUnit fat" else "keep fat steady"
            val musVerb = if (ext.muscleControlKg > 0.05) "gain $musAbs $weightUnit muscle" else "maintain muscle"
            "Goal: $fatVerb, $musVerb · train 2–3 days a week, eat protein at each meal"
        } else {
            val fatVerb = if (ext.fatControlKg < -0.05) "ลดไขมัน $fatAbs $weightUnit" else if (ext.fatControlKg > 0.05) "เพิ่มไขมัน $fatAbs $weightUnit" else "คุมไขมันคงที่"
            val musVerb = if (ext.muscleControlKg > 0.05) "เพิ่มกล้ามเนื้อ $musAbs $weightUnit" else "รักษากล้ามเนื้อ"
            "เป้าหมาย: $fatVerb $musVerb · ฝึกแรงต้าน 2–3 วันต่อสัปดาห์ กินโปรตีนทุกมื้อ"
        }
    }

    private fun buildImpedanceRows(
        hz20: SegmentalValues,
        hz100: SegmentalValues,
        isEn: Boolean,
    ): List<A4ImpedanceRow> = listOf(
        A4ImpedanceRow(if (isEn) "Right arm" else "แขนขวา", UnitFormatter.formatOneDecimal(hz20.rightArm), UnitFormatter.formatOneDecimal(hz100.rightArm)),
        A4ImpedanceRow(if (isEn) "Left arm" else "แขนซ้าย", UnitFormatter.formatOneDecimal(hz20.leftArm), UnitFormatter.formatOneDecimal(hz100.leftArm)),
        A4ImpedanceRow(if (isEn) "Trunk" else "ลำตัว", UnitFormatter.formatOneDecimal(hz20.trunk), UnitFormatter.formatOneDecimal(hz100.trunk)),
        A4ImpedanceRow(if (isEn) "Right leg" else "ขาขวา", UnitFormatter.formatOneDecimal(hz20.rightLeg), UnitFormatter.formatOneDecimal(hz100.rightLeg)),
        A4ImpedanceRow(if (isEn) "Left leg" else "ขาซ้าย", UnitFormatter.formatOneDecimal(hz20.leftLeg), UnitFormatter.formatOneDecimal(hz100.leftLeg)),
    )

    private fun compRow(
        label: String,
        value: Double,
        low: Double,
        high: Double,
        unitSystem: UnitSystem,
    ): A4CompRow {
        val v = UnitFormatter.convertWeight(value, unitSystem)
        val lo = UnitFormatter.convertWeight(low, unitSystem)
        val hi = UnitFormatter.convertWeight(high, unitSystem)
        return A4CompRow(
            label = label,
            valueText = UnitFormatter.formatOneDecimal(v),
            rangeText = "${UnitFormatter.formatOneDecimal(lo)}–${UnitFormatter.formatOneDecimal(hi)}",
            status = ReportStatus.fromRange(value, low, high),
        )
    }

    private fun segItem(
        label: String,
        kg: Double,
        pctStandard: Double,
        isMuscle: Boolean,
        unitSystem: UnitSystem,
    ): A4SegmentItem {
        val status = if (isMuscle) {
            when {
                pctStandard < 90.0 -> ReportStatus.LOW
                pctStandard > 110.0 -> ReportStatus.HIGH
                else -> ReportStatus.OK
            }
        } else {
            when {
                pctStandard > 120.0 -> ReportStatus.HIGH
                pctStandard < 80.0 -> ReportStatus.LOW
                else -> ReportStatus.OK
            }
        }
        val pctNum = "${pctStandard.toInt()}%"
        return A4SegmentItem(
            label = label,
            kgText = UnitFormatter.formatWeight(kg, unitSystem),
            pctText = "${status.symbol()} $pctNum",
            status = status,
            pctNumberText = pctNum,
        )
    }

    private fun rangeStatus(value: Double?, low: Double?, high: Double?): ReportStatus =
        ReportStatus.fromRange(value, low, high)
}

object ThermalSlipModelBuilder {
    fun build(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        options: ReportRenderOptions,
        isGuest: Boolean = phoneNormalized == null,
    ): ThermalSlipModel = build(
        scan = scan,
        phoneNormalized = phoneNormalized,
        historyDesc = historyDesc,
        guidance = guidance,
        viewMode = options.viewMode,
        unitSystem = options.unitSystem,
        isEn = options.isEn,
        isGuest = isGuest,
        cloudR2Connected = options.cloudR2Connected,
        gymBranchLabel = options.gymBranchLabel,
        deviceModel = options.deviceModel,
        bmhFirmwareVersion = options.bmhFirmwareVersion,
    )

    fun build(
        scan: CanonicalScan,
        phoneNormalized: String?,
        historyDesc: List<CanonicalScan>,
        guidance: GuidanceResult,
        viewMode: ReportViewMode = ReportViewMode.NORMAL,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        isEn: Boolean = false,
        isGuest: Boolean = phoneNormalized == null,
        cloudR2Connected: Boolean = false,
        gymBranchLabel: String = "",
        deviceModel: String = "",
        bmhFirmwareVersion: String = "",
    ): ThermalSlipModel {
        val isFullBia = scan.scanMode == ScanMode.FULL_BIA
        val tzOffsetMs = TimeZone.getDefault().getOffset(scan.measuredAtEpochMs).toLong()
        val prev = if (isGuest) null else ScanHistoryRules.findPreviousDayScanFor(scan, historyDesc, tzOffsetMs)
        val ext = scan.extended
        val showCloudQr = cloudR2Connected && !isGuest

        val sexText = when (scan.sexAtScan) {
            Gender.MALE -> if (isEn) "Male" else "ชาย"
            Gender.FEMALE -> if (isEn) "Female" else "หญิง"
        }
        val roleLabel = if (isGuest) {
            if (isEn) "Guest" else "ผู้ใช้ทั่วไป"
        } else {
            if (isEn) "Member" else "สมาชิก"
        }
        val whoText = phoneNormalized?.let { PhoneNormalizer.mask(it) }
            ?: if (isEn) "No mobile registered" else "ไม่ระบุตัวตน"
        val demog = "$sexText · ${scan.ageAtScan} ${if (isEn) "yrs" else "ปี"} · ${UnitFormatter.formatHeight(scan.heightCmAtScan, unitSystem)}"

        val rows = buildList {
            add(
                ThermalSlipMetricRow(
                    label = if (isEn) "Weight" else "น้ำหนัก",
                    valueText = UnitFormatter.formatWeight(scan.weightKg, unitSystem),
                    prevDeltaText = prev?.let {
                        val was = UnitFormatter.formatWeight(it.weightKg, unitSystem)
                        if (isEn) "was $was" else "เดิม $was"
                    },
                    status = ReportStatus.OK,
                ),
            )
            if (isFullBia) {
                add(
                    ThermalSlipMetricRow(
                        label = if (isEn) "Body fat" else "ไขมัน",
                        valueText = scan.bodyFatPct?.let { "${UnitFormatter.formatOneDecimal(it)}%" } ?: "—",
                        prevDeltaText = prev?.bodyFatPct?.let {
                            if (isEn) "was ${UnitFormatter.formatOneDecimal(it)}%" else "เดิม ${UnitFormatter.formatOneDecimal(it)}%"
                        },
                        status = slipRangeStatus(scan.bodyFatPct, scan.bodyFatLowPct, scan.bodyFatHighPct),
                    ),
                )
                add(
                    ThermalSlipMetricRow(
                        label = if (isEn) "Muscle (SMM)" else "กล้ามเนื้อ (SMM)",
                        valueText = scan.muscleKg?.let { UnitFormatter.formatWeight(it, unitSystem) } ?: "—",
                        prevDeltaText = prev?.muscleKg?.let {
                            val was = UnitFormatter.formatWeight(it, unitSystem)
                            if (isEn) "was $was" else "เดิม $was"
                        },
                        status = slipRangeStatus(scan.muscleKg, scan.muscleLowKg, scan.muscleHighKg),
                    ),
                )
                val viscStatus = if (scan.visceralFatLevel != null && ext != null) {
                    slipRangeStatus(scan.visceralFatLevel!!.toDouble(), ext.visceralFatLow.toDouble(), ext.visceralFatHigh.toDouble())
                } else {
                    slipRangeStatus(scan.visceralFatLevel?.toDouble(), 1.0, 9.0)
                }
                add(
                    ThermalSlipMetricRow(
                        label = if (isEn) "Visceral fat" else "ไขมันช่องท้อง",
                        valueText = scan.visceralFatLevel?.let { "Lv.$it" } ?: "—",
                        prevDeltaText = prev?.visceralFatLevel?.let {
                            if (isEn) "was $it" else "เดิม $it"
                        },
                        status = viscStatus,
                    ),
                )
            }
        }

        val keyTiles = buildList {
            add(ThermalSlipKeyTile("BMI", UnitFormatter.formatOneDecimal(scan.bmi)))
            if (isFullBia) {
                add(ThermalSlipKeyTile("BMR", scan.bmrKcal?.let { "$it kcal" } ?: "—"))
                add(ThermalSlipKeyTile(if (isEn) "Body water" else "น้ำในร่างกาย", ext?.bodyWaterKg?.let { UnitFormatter.formatWeight(it.value, unitSystem) } ?: "—"))
                add(ThermalSlipKeyTile(if (isEn) "Bone mass" else "มวลกระดูก", ext?.boneMassKg?.let { UnitFormatter.formatWeight(it.value, unitSystem) } ?: "—"))
            }
        }

        val advLines = if (viewMode == ReportViewMode.ADVANCED && isFullBia) {
            buildList {
                ext?.let {
                    add("WHR ${UnitFormatter.formatTwoDecimals(it.whr.value)} | Body Age ${it.bodyAge}")
                }
                scan.segmental?.let { seg ->
                    val u = UnitFormatter.weightUnit(unitSystem)
                    val la = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(seg.muscleKg.leftArm, unitSystem))
                    val ra = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(seg.muscleKg.rightArm, unitSystem))
                    val ll = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(seg.muscleKg.leftLeg, unitSystem))
                    val rl = UnitFormatter.formatOneDecimal(UnitFormatter.convertWeight(seg.muscleKg.rightLeg, unitSystem))
                    add("${if (isEn) "Arms L/R" else "แขน ซ/ข"}: $la / $ra $u")
                    add("${if (isEn) "Legs L/R" else "ขา ซ/ข"}: $ll / $rl $u")
                }
            }
        } else {
            emptyList()
        }

        val storageTitle = when {
            showCloudQr -> if (isEn) "Cloud link ready" else "ดูผลออนไลน์พร้อมแล้ว"
            isGuest -> if (isEn) "This result was not saved" else "ไม่ได้บันทึกผลไว้ในเครื่อง"
            else -> if (isEn) "Saved offline on this kiosk" else "บันทึกผลในเครื่องนี้เรียบร้อย"
        }
        val storageSub = when {
            showCloudQr -> if (isEn) "Sign in with your mobile number" else "สแกนดูรายงานเต็ม และประวัติ"
            isGuest -> if (isEn) "Keep this slip to compare next time" else "เก็บสลิปนี้ไว้เทียบครั้งหน้า"
            else -> if (isEn) "Check history on screen via phone number" else "ใส่เบอร์เดิมที่หน้าตู้เพื่อดูประวัติ"
        }

        val nextDate = ReportLocalization.shortDate(scan.measuredAtEpochMs + 7L * 86_400_000L)
        val hardwareFooter = DeviceHardwareInfo.formatReportHardwareTag(deviceModel, bmhFirmwareVersion)
        return ThermalSlipModel(
            isEn = isEn,
            isGuest = isGuest,
            isFullBia = isFullBia,
            title = if (isEn) "Body composition result" else "ผลวัดองค์ประกอบร่างกาย",
            dateTimeText = ReportLocalization.dateTime(scan.measuredAtEpochMs, isEn),
            roleLabel = roleLabel,
            whoText = whoText,
            demogLine = demog,
            bodyScore = scan.bodyScore,
            rows = rows,
            keyTiles = keyTiles,
            advancedLines = advLines,
            guidanceHeadline = ReportLocalization.headline(scan, guidance, isEn),
            guidanceTip = ReportLocalization.tips(scan, guidance, isEn).firstOrNull(),
            deskCue = if (isEn) "Ask a trainer at the front desk" else "ปรึกษาเทรนเนอร์ได้ที่เคาน์เตอร์",
            showCloudQr = showCloudQr,
            storageNoticeTitle = storageTitle,
            storageNoticeSub = storageSub,
            nextRescanText = if (isEn) "Next scan: $nextDate (+7–14d)" else "นัดวัดครั้งหน้า: $nextDate (+7–14 วัน)",
            legendText = if (isEn) "✓ Normal   ▲ High   ▼ Low" else "✓ ปกติ   ▲ สูงกว่าเกณฑ์   ▼ ต่ำกว่าเกณฑ์",
            disclaimerText = if (isEn) "For tracking your health, not for diagnosis" else "ใช้ติดตามสุขภาพ ไม่ใช่การวินิจฉัยโรค",
            gymBranchLabel = gymBranchLabel.trim(),
            hardwareFooterText = hardwareFooter,
        )
    }

    private fun slipRangeStatus(value: Double?, low: Double?, high: Double?): ReportStatus =
        ReportStatus.fromRange(value, low, high)
}
