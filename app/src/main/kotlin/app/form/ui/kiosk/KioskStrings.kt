package app.form.ui.kiosk

import app.form.model.KioskErrorCode
import app.form.model.ScanMode
import app.form.ui.kit.FormIcons
import androidx.compose.ui.graphics.vector.ImageVector

data class KioskErrorSpec(
    val code: String,
    val title: String,
    val message: String,
    val voiceCaption: String,
    val icon: ImageVector,
    val signal: String,
    val primaryLabel: String,
    val secondaryLabel: String? = null,
    val isCountdown: Boolean = false,
)

data class PdpaSection(
    val heading: String,
    val body: String,
)

/**
 * Bilingual TH/EN strings mirroring mock/index.html Kiosk prototype + 15-code Error Playbook.
 */
object KioskCopy {
    fun stepLabel(isEn: Boolean, step: Int): String =
        if (isEn) "Step $step of 5" else "ขั้นตอน $step จาก 5"

    fun readyBadge(isEn: Boolean): String = if (isEn) "Ready" else "พร้อมใช้งาน"

    fun modeLabel(isEn: Boolean, isGuest: Boolean, isExistingMember: Boolean): String = when {
        isGuest -> if (isEn) "Guest" else "ไม่บันทึก (Guest)"
        isExistingMember -> if (isEn) "Member" else "สมาชิก"
        else -> if (isEn) "New user" else "ผู้ใช้ใหม่"
    }

    fun standbyHeadline(isEn: Boolean): String =
        if (isEn) "Body check\nin 45 seconds" else "เช็กร่างกาย\nใน 45 วินาที"

    fun standbySub(isEn: Boolean): String =
        if (isEn) "No app. Just stand and hold." else "ไม่ต้องมีแอป แค่ยืนและจับ"

    fun standbyTrustBar(isEn: Boolean): String =
        if (isEn) "8-point scan with a weak current you won't feel" else "วัด 8 จุดด้วยกระแสไฟฟ้าอ่อนมาก ไม่รู้สึกเจ็บ"

    fun standbyStep1(isEn: Boolean): String =
        if (isEn) "Take off your shoes and socks" else "ถอดรองเท้าและถุงเท้า"

    fun standbyStep2Title(isEn: Boolean): String =
        if (isEn) "Step onto the metal plates" else "ขึ้นยืนบนแท่นเหล็ก"

    fun standbyStep2Sub(isEn: Boolean): String =
        if (isEn) "The scan starts by itself" else "เครื่องจะเริ่มเองอัตโนมัติ"

    fun standbyStartBtn(isEn: Boolean): String =
        if (isEn) "Tap to start" else "แตะเพื่อเริ่ม"

    fun standbyHistoryBtn(isEn: Boolean): String =
        if (isEn) "See past results with your phone number" else "ดูผลย้อนหลังด้วยเบอร์มือถือ"

    fun cautionText(isEn: Boolean): String =
        if (isEn) {
            "Caution: not for people with a pacemaker, pregnant women, or anyone with metal implants. The scan uses a weak electric current."
        } else {
            "ข้อควรระวัง: ห้ามใช้ในผู้ที่ใส่เครื่องกระตุ้นหัวใจ (Pacemaker) หญิงตั้งครรภ์ และผู้ที่มีโลหะดามในร่างกาย เนื่องจากเครื่องใช้กระแสไฟฟ้าอ่อนในการตรวจวัด"
        }

    fun voiceCaption(isEn: Boolean, key: String): String = when (key) {
        "phone" -> if (isEn) "Enter your 10-digit mobile number, or measure without saving." else "กดเบอร์มือถือ 10 หลัก หรือกดวัดเลยแบบไม่บันทึกด้านล่างครับ"
        "confirm" -> if (isEn) "Are your details still right?" else "ข้อมูลของคุณถูกต้องไหมครับ"
        "profile" -> if (isEn) "Choose your sex, then set age and height." else "เลือกเพศ แล้วปรับอายุกับส่วนสูงครับ"
        "weigh" -> if (isEn) "Stand still with your arms at your sides." else "ยืนตรงนิ่งๆ ปล่อยแขนข้างลำตัวสักครู่ครับ"
        "scan" -> if (isEn) "Hold both handles with arms slightly out, and stand still." else "จับมือจับทั้งสองข้าง กางแขนเล็กน้อย แล้วยืนนิ่งครับ"
        "result" -> if (isEn) "All done. Tap Get my results below." else "วัดเสร็จแล้วครับ กดรับผลด้านล่าง"
        "detail" -> if (isEn) "Tap a tab at the top to switch views." else "รายละเอียดร่างกายของคุณ แตะแท็บด้านบนเพื่อสลับหมวดครับ"
        "save" -> if (isEn) "Choose whether to keep this result on the machine." else "เลือกว่าจะเก็บผลนี้ไว้ในเครื่องหรือไม่ครับ"
        "consent" -> if (isEn) "Read how we store your data, then tap Accept terms." else "อ่านเงื่อนไขการเก็บข้อมูล แล้วกดยอมรับข้อตกลงครับ"
        "printpick" -> if (isEn) "Choose a printout or finish without printing." else "เลือกแบบที่ต้องการพิมพ์ หรือกดไม่พิมพ์ได้เลยครับ"
        "a4" -> if (isEn) "Check the preview, then tap Print it." else "ตรวจตัวอย่างรายงาน แล้วกดยืนยันพิมพ์ครับ"
        "print" -> if (isEn) "Sending to printer..." else "กำลังส่งคำสั่งพิมพ์ครับ"
        "done" -> if (isEn) "You can step off now." else "ลงจากแท่นได้เลย ขอบคุณที่ใช้บริการครับ"
        "history" -> if (isEn) "Here are your past results stored on this machine." else "นี่คือผลการวัดย้อนหลังของคุณในเครื่องนี้ครับ"
        else -> ""
    }

    fun pdpaSections(isEn: Boolean): List<PdpaSection> = if (isEn) {
        listOf(
            PdpaSection("1. What we store", "Your mobile number, sex, age, height and body composition measurements. Body measurements are sensitive health data under the Thai PDPA B.E. 2562."),
            PdpaSection("2. How we use it", "To show your results and history on this machine, compare against past visits, and print reports for you and your trainer."),
            PdpaSection("3. Storage & retention", "Stored offline only inside encrypted storage on this kiosk. Re-scanning within 10 minutes can replace your latest same-day scan."),
            PdpaSection("4. Who can see it", "Only you and authorized facility staff assisting at the desk. Data is not uploaded or shared externally in offline mode."),
            PdpaSection("5. Your rights", "You may inspect, export, reassign, or delete your data at any time through facility staff."),
            PdpaSection("6. Terms of use", "BIA metrics are wellness estimates, not medical diagnosis. Confirm your details belong to you before saving."),
        )
    } else {
        listOf(
            PdpaSection("1. ข้อมูลที่เราเก็บ", "เบอร์มือถือ เพศ อายุ ส่วนสูง และผลวัดองค์ประกอบร่างกาย ซึ่งเป็นข้อมูลสุขภาพที่มีความอ่อนไหวตาม พ.ร.บ.คุ้มครองข้อมูลส่วนบุคคล พ.ศ. 2562 (PDPA)"),
            PdpaSection("2. วัตถุประสงค์การใช้ข้อมูล", "เพื่อแสดงผล เปรียบเทียบความเปลี่ยนแปลงย้อนหลัง และจัดพิมพ์รายงานผลให้คุณและเทรนเนอร์ที่ดูแลคุณ"),
            PdpaSection("3. สถานที่และระยะเวลาจัดเก็บ", "เก็บรักษาแบบออฟไลน์ภายในฐานข้อมูลเข้ารหัสบนเครื่องนี้เท่านั้น จนกว่าคุณจะขอลบข้อมูลผ่านเจ้าหน้าที่"),
            PdpaSection("4. ผู้ที่เข้าถึงข้อมูลได้", "คุณและเจ้าหน้าที่ดูแลเครื่องเท่านั้น ไม่มีผลส่งออกภายนอกโดยอัตโนมัติในโหมดออฟไลน์"),
            PdpaSection("5. สิทธิของเจ้าของข้อมูล", "คุณสามารถขอดู ย้ายเบอร์ ส่งออก หรือลบข้อมูลทั้งหมดออกจากเครื่องได้ทุกเมื่อที่เคาน์เตอร์"),
            PdpaSection("6. ข้อตกลงการใช้งาน", "ผลจากเครื่องเป็นค่าประมาณเพื่อติดตามสุขภาพและการออกกำลังกาย ไม่ใช่การวินิจฉัยโรค และผู้ใช้รับรองว่าใช้เบอร์มือถือของตนเอง"),
        )
    }

    fun errorSpec(code: KioskErrorCode, isEn: Boolean, scanMode: ScanMode = ScanMode.FULL_BIA): KioskErrorSpec = when (code) {
        KioskErrorCode.WEIGHING_NO_WEIGHT -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "No weight yet" else "ยังไม่พบน้ำหนัก",
            message = if (isEn) "Stand with both bare feet flat on the metal plates." else "ขึ้นยืนบนแท่นเหล็กให้เต็มเท้า แล้วยืนนิ่งๆ",
            voiceCaption = voiceCaption(isEn, "weigh"),
            icon = FormIcons.Accessibility,
            signal = "ttyS9: no weight",
            primaryLabel = if (isEn) "Try weighing again" else "ยืนแล้ว วัดต่อ",
            secondaryLabel = if (isEn) "Back to home" else "กลับหน้าแรก",
        )
        KioskErrorCode.WEIGHING_UNSTABLE -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Weight is moving" else "น้ำหนักยังไม่นิ่ง",
            message = if (isEn) "Stand straight with arms relaxed at your sides." else "ยืนตรง ปล่อยแขนข้างลำตัว ยังไม่ต้องจับมือจับ",
            voiceCaption = voiceCaption(isEn, "weigh"),
            icon = FormIcons.Scale,
            signal = "ttyS9: unlock timeout",
            primaryLabel = if (isEn) "Try again" else "ลองอีกครั้ง",
        )
        KioskErrorCode.WEIGHING_STEPPED_OFF -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "You stepped off" else "คุณก้าวลงจากแท่น",
            message = if (isEn) "Step back onto the plates to continue." else "กลับขึ้นยืนได้เลย ข้อมูลยังอยู่",
            voiceCaption = if (isEn) "Please step back on." else "กรุณากลับขึ้นยืนบนแท่นครับ",
            icon = FormIcons.Accessibility,
            signal = "ttyS9: weight dropped",
            primaryLabel = if (isEn) "Continue" else "ขึ้นยืนแล้ว",
            secondaryLabel = if (isEn) "Cancel" else "ยกเลิก",
        )
        KioskErrorCode.WEIGHING_OVER_LIMIT -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Weight over 200 kg limit" else "น้ำหนักเกินพิกัด 200 กก.",
            message = if (isEn) "Exceeds BIA scan limit (200 kg). Use Weight + BMI mode or ask staff." else "เกินพิกัดการสแกนไขมัน 200 กก. ใช้โหมดชั่งน้ำหนัก + BMI หรือเรียกเจ้าหน้าที่ครับ",
            voiceCaption = if (isEn) "Over 200 kilograms. Weight only available." else "น้ำหนักเกินพิกัด 200 กิโลกรัมครับ",
            icon = FormIcons.Warning,
            signal = "ttyS9 > 200.0 kg",
            primaryLabel = if (isEn) "Weight + BMI only" else "ดูเฉพาะน้ำหนัก + BMI",
            secondaryLabel = if (isEn) "Back to home" else "กลับหน้าแรก",
        )
        KioskErrorCode.BIA_CONTACT_INCOMPLETE -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Feet contact issue" else "เท้ายังไม่แนบแผ่นเหล็ก",
            message = if (isEn) "Take off socks and place bare heels and toes flat on the plates." else "ถอดถุงเท้า วางส้นเท้าและปลายเท้าเปล่าแนบแผ่นโลหะ",
            voiceCaption = if (isEn) "Check bare feet on plates." else "กรุณาถอดถุงเท้าและวางเท้าเปล่าแนบแผ่นเหล็กครับ",
            icon = FormIcons.Barefoot,
            signal = "BIA 0xB1 status 0x04",
            primaryLabel = if (isEn) "Measure BIA again" else "วัดอีกครั้ง",
            secondaryLabel = if (scanMode == ScanMode.FULL_BIA) (if (isEn) "Use Weight + BMI only" else "ดูผลน้ำหนัก + BMI แทน") else null,
        )
        KioskErrorCode.BIA_DRY_SKIN -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Poor hand contact" else "มือสัมผัสไม่ดี",
            message = if (isEn) "Wipe palms/feet lightly with a damp cloth, thumbs on the metal strips." else "เช็ดฝ่ามือ/เท้าให้ชื้นเล็กน้อย แล้วจับให้นิ้วโป้งแตะแถบโลหะ",
            voiceCaption = if (isEn) "Wipe hands lightly and hold both handles." else "กรุณาเช็ดมือเล็กน้อย แล้วจับมือจับให้แนบสนิทครับ",
            icon = FormIcons.TouchApp,
            signal = "BIA 0x04 · high impedance",
            primaryLabel = if (isEn) "Retry BIA only" else "วัดไขมันใหม่อีกครั้ง",
            secondaryLabel = if (isEn) "Use Weight + BMI only" else "รับผลน้ำหนัก + BMI แทน",
        )
        KioskErrorCode.BIA_POSTURE_LOST -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Hands moved off handles" else "มือหลุดหรือขยับระหว่างวัด",
            message = if (isEn) "Hold both handles steadily. Your weight is already saved." else "จับใหม่ให้มั่นคง เครื่องจะวัดต่อเฉพาะขั้นนี้ (น้ำหนักเดิมยังอยู่)",
            voiceCaption = if (isEn) "Hold both handles steady." else "กรุณาจับมือจับทั้ง 2 ข้างให้นิ่งครับ",
            icon = FormIcons.Bolt,
            signal = "BIA 0x05 / 0x06",
            primaryLabel = if (isEn) "Holding, retry" else "จับแล้ว วัดต่อ",
            secondaryLabel = if (isEn) "Back to home" else "ยกเลิก",
        )
        KioskErrorCode.BIA_FAILED_3X -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "BIA failed 3 times" else "วัดไขมันไม่สำเร็จ 3 ครั้ง",
            message = if (isEn) "You can take Weight + BMI results now or ask staff for assistance." else "รับผลน้ำหนักและ BMI ก่อนได้ หรือเรียกเจ้าหน้าที่ช่วยจัดท่า",
            voiceCaption = if (isEn) "Take weight + BMI or ask staff." else "เลือกรับผลน้ำหนัก + BMI หรือเรียกเจ้าหน้าที่ครับ",
            icon = FormIcons.Warning,
            signal = "BIA 3 consecutive failures",
            primaryLabel = if (isEn) "View Weight + BMI" else "รับผลน้ำหนัก + BMI",
            secondaryLabel = if (isEn) "Back to home" else "กลับหน้าแรก",
        )
        KioskErrorCode.IDLE_TIMEOUT -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Still there?" else "ยังใช้งานอยู่ไหม?",
            message = if (isEn) "No touch detected. Screen clears automatically for your privacy." else "ไม่มีการใช้งานสักครู่ เครื่องจะล้างข้อมูลหน้าจอเพื่อความเป็นส่วนตัว",
            voiceCaption = if (isEn) "Tap screen to continue." else "แตะหน้าจอเพื่อดูผลต่อครับ",
            icon = FormIcons.Timer,
            signal = "Idle timeout warning",
            primaryLabel = if (isEn) "Tap to keep reading (+60s)" else "แตะเพื่อใช้ต่อ (+60 วิ)",
            secondaryLabel = if (isEn) "Finish & clear now" else "เสร็จสิ้น ล้างหน้าจอ",
            isCountdown = true,
        )
        KioskErrorCode.PRINTER_UNAVAILABLE -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Printer unavailable" else "เครื่องพิมพ์ไม่พร้อม",
            message = if (isEn) "Check paper roll or cable. Your scan is still saved locally." else "ตรวจสอบกระดาษหรือสายเครื่องพิมพ์ ข้อมูลที่บันทึกไว้ยังปลอดภัย",
            voiceCaption = if (isEn) "Printer unavailable." else "เครื่องพิมพ์ไม่พร้อมในขณะนี้ครับ",
            icon = FormIcons.Print,
            signal = "PrintOutcome.Failed",
            primaryLabel = if (isEn) "Continue to done" else "เข้าใจแล้ว เสร็จสิ้น",
        )
        KioskErrorCode.PROFILE_OUT_OF_RANGE -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Profile out of sensor range" else "อายุหรือส่วนสูงเกินช่วงวัด",
            message = if (isEn) "BIA scanner supports age 6–99 and height 90–220 cm." else "โมดูลสแกนรองรับอายุ 6–99 ปี และส่วนสูง 90–220 ซม. กรุณาแก้ไขข้อมูลครับ",
            voiceCaption = if (isEn) "Please check age or height." else "กรุณาตรวจสอบอายุและส่วนสูงอีกครั้งครับ",
            icon = FormIcons.Edit,
            signal = "D0 byte4 = 0x01 / 0x02",
            primaryLabel = if (isEn) "Edit profile" else "กลับไปแก้ข้อมูล",
            secondaryLabel = if (isEn) "Back to home" else "กลับหน้าแรก",
        )
        KioskErrorCode.LIMB_INCOMPLETE -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Incomplete limb reading" else "วัดแขนหรือขาบางข้างไม่ได้",
            message = if (isEn) "Dry skin or loose grip on one limb. You can retry BIA or view Weight + BMI." else "แขนหรือขาข้างหนึ่งสัมผัสไม่สม่ำเสมอ ลองวัดใหม่หรือดูน้ำหนัก + BMI",
            voiceCaption = if (isEn) "Hold handles firmly and try again." else "ลองจับมือจับให้แน่นเท่ากันทั้งสองข้างอีกครั้งครับ",
            icon = FormIcons.TouchApp,
            signal = "D0 byte4 = 0x09..0x0D",
            primaryLabel = if (isEn) "Retry BIA" else "วัดไขมันอีกครั้ง",
            secondaryLabel = if (isEn) "View Weight + BMI" else "ดูเฉพาะน้ำหนัก + BMI",
        )
        // Phase II: Cloud R2 offline/network fallback notice.
        KioskErrorCode.OFFLINE_MODE -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Offline kiosk mode" else "เครื่องทำงานแบบออฟไลน์",
            message = if (isEn) "Cloud upload is not enabled in Phase 1. Data is safely saved locally." else "ปิดการซิงค์คลาวด์ไว้ ข้อมูลถูกเก็บในฐานข้อมูลเข้ารหัสบนเครื่องนี้แทนครับ",
            voiceCaption = if (isEn) "Saved offline on this kiosk." else "บันทึกข้อมูลในเครื่องแบบออฟไลน์แล้วครับ",
            icon = FormIcons.Cloud,
            signal = "Offline-first Phase 1",
            primaryLabel = if (isEn) "Continue" else "เข้าใจแล้ว ทำต่อ",
        )
        KioskErrorCode.INVALID_PHONE -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "Invalid mobile number" else "เบอร์มือถือไม่ถูกต้อง",
            message = if (isEn) "Enter a valid 10-digit Thai mobile number starting with 0." else "กรุณากรอกเบอร์มือถือ 10 หลักที่ขึ้นต้นด้วย 0 ครับ",
            voiceCaption = if (isEn) "Check your 10-digit number." else "กรุณาตรวจสอบเบอร์มือถือ 10 หลักอีกครั้งครับ",
            icon = FormIcons.Smartphone,
            signal = "PhoneNormalizer rejected",
            primaryLabel = if (isEn) "Fix number" else "กลับไปแก้เบอร์",
            secondaryLabel = if (isEn) "Measure as Guest" else "วัดแบบไม่บันทึก",
        )
        KioskErrorCode.SENSOR_BUSY -> KioskErrorSpec(
            code = code.code,
            title = if (isEn) "BIA sensor busy" else "โมดูลวัดไขมันขัดข้อง",
            message = if (isEn) "You can still view your Weight + BMI results or retry." else "ยังชั่งน้ำหนักและดูค่า BMI ได้ตามปกติ หรือกดลองวัดใหม่",
            voiceCaption = if (isEn) "Sensor busy." else "เซนเซอร์ขัดข้องชั่วคราว กรุณาลองใหม่หรือรับผลน้ำหนักครับ",
            icon = FormIcons.Warning,
            signal = "/dev/ttyS7 D0 error",
            primaryLabel = if (isEn) "Retry BIA" else "ลองวัด BIA ใหม่",
            secondaryLabel = if (isEn) "View Weight + BMI" else "ดูน้ำหนัก + BMI",
        )
    }
}
