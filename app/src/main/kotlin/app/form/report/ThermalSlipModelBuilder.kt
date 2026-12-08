package app.form.report

import app.form.admin.DeviceHardwareInfo
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.GuidanceResult
import app.form.model.PhoneNormalizer
import app.form.model.ScanHistoryRules
import app.form.model.ScanMode
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.session.ReportViewMode
import java.util.Date
import java.util.TimeZone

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
                        status = ReportStatus.fromRange(scan.bodyFatPct, scan.bodyFatLowPct, scan.bodyFatHighPct),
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
                        status = ReportStatus.fromRange(scan.muscleKg, scan.muscleLowKg, scan.muscleHighKg),
                    ),
                )
                val viscStatus = if (scan.visceralFatLevel != null && ext != null) {
                    ReportStatus.fromRange(scan.visceralFatLevel!!.toDouble(), ext.visceralFatLow.toDouble(), ext.visceralFatHigh.toDouble())
                } else {
                    ReportStatus.fromRange(scan.visceralFatLevel?.toDouble(), 1.0, 9.0)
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

    private fun ReportStatus.fromRange(value: Double?, low: Double?, high: Double?): ReportStatus =
        ReportStatus.fromRange(value, low, high)
}
