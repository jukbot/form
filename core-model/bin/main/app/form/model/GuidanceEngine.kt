package app.form.model

import kotlin.math.abs
import kotlin.math.min

data class GuidanceResult(
    val headlineTh: String,
    val recommendationsTh: List<String>,
    val muscleTrend: TrendStatus?,
    val fatTrend: TrendStatus?,
    val timeOfDayVarianceNoteTh: String?,
    val headlineEn: String = headlineTh,
    val recommendationsEn: List<String> = recommendationsTh,
    val timeOfDayVarianceNoteEn: String? = timeOfDayVarianceNoteTh,
) {
    fun headline(isEn: Boolean): String = if (isEn) headlineEn else headlineTh
    fun recommendations(isEn: Boolean): List<String> = if (isEn) recommendationsEn else recommendationsTh
    fun timeOfDayVarianceNote(isEn: Boolean): String? = if (isEn) timeOfDayVarianceNoteEn else timeOfDayVarianceNoteTh

    companion object {
        const val DISCLAIMER_TH =
            "ข้อมูลเพื่อการติดตามสุขภาพและการออกกำลังกาย ไม่ใช่การวินิจฉัยทางการแพทย์"
    }
}

object GuidanceEngine {
    const val MUSCLE_DEADZONE_KG = 0.3
    const val FAT_DEADZONE_PCT = 0.5
    const val TIME_OF_DAY_DIFF_THRESHOLD_MIN = 240 // 4 hours

    fun evaluate(current: CanonicalScan, previous: CanonicalScan?): GuidanceResult {
        val tipsTh = mutableListOf<String>()
        val tipsEn = mutableListOf<String>()
        val isSenior = current.ageAtScan >= 60

        val fatPct = current.bodyFatPct
        val fatHigh = current.bodyFatHighPct
        val muscleKg = current.muscleKg
        val muscleLow = current.muscleLowKg
        val visceral = current.visceralFatLevel

        if (current.scanMode == ScanMode.WEIGHT_ONLY) {
            when {
                isSenior && current.bmi in 20.0..27.0 -> {
                    tipsTh += "น้ำหนักอยู่ในช่วงเหมาะสมสำหรับวัย 60+ ควรรักษาความแข็งแรงของกล้ามเนื้อสม่ำเสมอ"
                    tipsEn += "Weight is in a healthy range for age 60+; focus on daily strength."
                }
                current.bmi >= 25.0 -> {
                    tipsTh += "ค่า BMI สูงกว่าเกณฑ์มาตรฐาน แนะนำคุมอาหารร่วมกับการออกกำลังกายสม่ำเสมอ"
                    tipsEn += "BMI is above standard range; pair balanced meals with steady cardio."
                }
                current.bmi < 18.5 -> {
                    tipsTh += "ค่า BMI ต่ำกว่าเกณฑ์ แนะนำเพิ่มพลังงานและโปรตีนให้เพียงพอ"
                    tipsEn += "BMI is below standard range; increase nutrient-dense meals and protein."
                }
                else -> {
                    tipsTh += "น้ำหนักและค่า BMI อยู่ในเกณฑ์สมส่วน รักษาระดับการออกกำลังกายต่อเนื่อง"
                    tipsEn += "Weight and BMI sit in a balanced range; keep up active routines."
                }
            }
        } else {
            // Muscle guidance (always prioritized for age >= 60)
            if (muscleKg != null && muscleLow != null && muscleKg < muscleLow) {
                if (isSenior) {
                    tipsTh += "ควรเพิ่มการฝึกแรงต้านเบาๆ และรับโปรตีนให้เพียงพอ เพื่อรักษามวลกล้ามเนื้อ"
                    tipsEn += "Add light resistance exercises 2–3x/week and adequate protein at every meal."
                } else {
                    tipsTh += "มวลกล้ามเนื้อต่ำกว่าช่วงมาตรฐาน แนะนำเพิ่มเวทเทรนนิ่งและโปรตีน"
                    tipsEn += "Skeletal muscle is below target; prioritize strength training and daily protein."
                }
            } else if (muscleKg != null) {
                tipsTh += "มวลกล้ามเนื้ออยู่ในเกณฑ์ดี ควรฝึกความแข็งแรงต่อเนื่อง 2–3 ครั้ง/สัปดาห์"
                tipsEn += "Muscle mass looks solid; keep resistance exercise 2–3 days/week."
            }

            // Fat guidance with Senior BMI 20..27 weight-loss suppression guardrail
            val suppressWeightLoss = isSenior && current.bmi in 20.0..27.0
            if (fatPct != null && fatHigh != null && fatPct > fatHigh && !suppressWeightLoss) {
                tipsTh += "เปอร์เซ็นต์ไขมันสูงกว่าเกณฑ์ แนะนำเพิ่มคาร์ดิโอและลดอาหารหวานมัน"
                tipsEn += "Body fat is above standard range; trim added sugars and increase brisk walking."
            } else if (suppressWeightLoss) {
                tipsTh += "สำหรับอายุ 60 ปีขึ้นไป เน้นรักษามวลกล้ามเนื้อและคุมรอบเอวมากกว่ารีบลดน้ำหนัก"
                tipsEn += "For age 60+, prioritize muscle preservation and waist comfort over weight loss."
            }

            if (visceral != null && visceral >= 10) {
                tipsTh += "ไขมันช่องท้องระดับ $visceral ควรลดเครื่องดื่มหวานและเพิ่มการเดินเร็ว"
                tipsEn += "Visceral fat level $visceral: cut sugary drinks and add daily brisk walks."
            }
        }

        val muscleTrend = computeMuscleTrend(current.muscleKg, previous?.muscleKg)
        val fatTrend = computeFatTrend(current.bodyFatPct, previous?.bodyFatPct)

        val over4Hours = previous != null && isTimeOfDayDiffOver4Hours(current.localMinuteOfDay, previous.localMinuteOfDay)
        val timeNoteTh = if (over4Hours) {
            "วัดต่างช่วงเวลากับครั้งก่อนเกิน 4 ชั่วโมง ค่าอาจคลาดเคลื่อนเล็กน้อยจากระดับน้ำในร่างกาย"
        } else {
            null
        }
        val timeNoteEn = if (over4Hours) {
            "Measured >4 hours apart from last visit; hydration shifts may affect readings."
        } else {
            null
        }

        val (headlineTh, headlineEn) = when {
            current.scanMode == ScanMode.WEIGHT_ONLY ->
                "สรุปผลชั่งน้ำหนักและ BMI" to "Weight & BMI Summary"
            muscleTrend == TrendStatus.IMPROVED && fatTrend != TrendStatus.ATTENTION ->
                "แนวโน้มดีขึ้น มวลกล้ามเนื้อเพิ่มขึ้น" to "Progressing well: muscle gained"
            muscleTrend == TrendStatus.STABLE && fatTrend == TrendStatus.STABLE ->
                "ภาพรวมทรงตัว คงที่จากครั้งก่อน" to "Steady overall balance"
            isSenior ->
                "สรุปสุขภาพร่างกาย (เน้นรักษามวลกล้ามเนื้อ)" to "Senior wellness focus: preserve muscle"
            else ->
                "สรุปองค์ประกอบร่างกายปัจจุบัน" to "Current body composition summary"
        }

        return GuidanceResult(
            headlineTh = headlineTh,
            recommendationsTh = tipsTh.take(3),
            muscleTrend = muscleTrend,
            fatTrend = fatTrend,
            timeOfDayVarianceNoteTh = timeNoteTh,
            headlineEn = headlineEn,
            recommendationsEn = tipsEn.take(3),
            timeOfDayVarianceNoteEn = timeNoteEn,
        )
    }

    internal fun computeMuscleTrend(currentKg: Double?, previousKg: Double?): TrendStatus? {
        if (currentKg == null || previousKg == null) return null
        val delta = currentKg - previousKg
        return when {
            abs(delta) <= MUSCLE_DEADZONE_KG -> TrendStatus.STABLE
            delta > 0 -> TrendStatus.IMPROVED
            else -> TrendStatus.ATTENTION
        }
    }

    internal fun computeFatTrend(currentPct: Double?, previousPct: Double?): TrendStatus? {
        if (currentPct == null || previousPct == null) return null
        val delta = currentPct - previousPct
        return when {
            abs(delta) <= FAT_DEADZONE_PCT -> TrendStatus.STABLE
            delta < 0 -> TrendStatus.IMPROVED
            else -> TrendStatus.ATTENTION
        }
    }

    internal fun isTimeOfDayDiffOver4Hours(minA: Int, minB: Int): Boolean {
        val raw = abs(minA - minB)
        val circular = min(raw, 1440 - raw)
        return circular > TIME_OF_DAY_DIFF_THRESHOLD_MIN
    }
}
