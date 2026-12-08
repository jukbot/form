package app.form.report

import app.form.model.CanonicalScan
import app.form.model.ClinicalBand
import app.form.model.GuidanceResult
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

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
