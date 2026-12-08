package app.form.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AdminController
import app.form.admin.AppSettings
import app.form.report.PrintTarget
import app.form.theme.FormColors
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSplitButton
import app.form.ui.kit.FormSplitMenuItem
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.formOutlinedFieldColors
import java.util.Locale

@Composable
fun AdminPrintTab(
    isEn: Boolean,
    settings: AppSettings,
    controller: AdminController,
    onRequestUsbPermission: () -> Unit,
) {
    val console by controller.state.collectAsState()
    var lanHostDraft by remember(settings.lanA4Host) { mutableStateOf(settings.lanA4Host) }

    LaunchedEffect(Unit) {
        controller.refreshUsbPrinters(isEn = isEn, showFeedback = false)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        console.printStatusText?.let { msg ->
            FormWarningBanner(text = msg)
        }

        // 58mm Thermal Card (OFF by default)
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(FormIcons.Receipt, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(26.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val thermalPortLabel = settings.effectiveThermalPort.ifBlank {
                        if (isEn) "None" else "ไม่มีพอร์ต"
                    }
                    Text(
                        text = if (isEn) "58mm Thermal Slip ($thermalPortLabel)" else "เครื่องพิมพ์สลิป 58mm ($thermalPortLabel)",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = if (!settings.hasThermalPort) {
                            if (isEn) {
                                "No 58mm port configured · configure in Device > Live Hardware Ports if attached"
                            } else {
                                "ยังไม่ได้ตั้งพอร์ต 58mm · ตั้งค่าได้ที่แท็บ อุปกรณ์ > สถานะพอร์ตฮาร์ดแวร์สด หากมีการต่อเครื่องพิมพ์"
                            }
                        } else if (isEn) {
                            "Default is OFF per configuration"
                        } else {
                            "ค่าเริ่มต้นคือ ปิดใช้งาน (OFF)"
                        },
                        fontSize = 13.sp,
                        color = FormColors.InkMuted,
                    )
                }
            }

            AdminSwitchRow(
                title = if (isEn) "Enable 58mm Thermal Printer" else "เปิดใช้งานเครื่องพิมพ์สลิป 58mm",
                subtitle = if (isEn) "Show 58mm option on Kiosk print picker" else "แสดงตัวเลือกพิมพ์สลิป 58mm หลังวัดเสร็จ",
                checked = settings.hasThermalPort && settings.enable58mmPrinter,
                enabled = settings.hasThermalPort,
                onCheckedChange = { enabled ->
                    controller.updateSettings(
                        settings.copy(
                            enable58mmPrinter = enabled,
                            autoPrint58mm = if (enabled) settings.autoPrint58mm else false,
                        ),
                    )
                },
            )
            // Phase II: Enable Auto-print 58mm switch once automatic post-scan printing is wired.
            AdminSwitchRow(
                title = if (isEn) "Auto-print 58mm (Phase II)" else "พิมพ์สลิปอัตโนมัติ (Phase II)",
                subtitle = if (isEn) "Coming in Phase II · manual print is active when 58mm is enabled" else "พร้อมใช้งานใน Phase II · ปัจจุบันสั่งพิมพ์จากหน้าจอหลังวัดเสร็จ",
                checked = settings.autoPrint58mm,
                enabled = false,
                onCheckedChange = { auto -> controller.updateSettings(settings.copy(autoPrint58mm = auto)) },
            )

            FormSplitButton(
                text = when {
                    console.printingSlip && isEn -> "Printing..."
                    console.printingSlip -> "กำลังพิมพ์..."
                    isEn -> "Test Print 58mm"
                    else -> "ทดสอบพิมพ์สลิป 58mm"
                },
                onPrimaryClick = { controller.runTestPrint(PrintTarget.THERMAL_58MM, isEn) },
                icon = FormIcons.Receipt,
                isPrimary = true,
                enabled = !console.printingSlip,
                loading = console.printingSlip,
                minHeight = 58.dp,
                trailingWidth = 58.dp,
                cornerRadius = 20.dp,
                fontSize = 18.sp,
                iconSize = 24.dp,
                trailingContentDescription = if (isEn) "More 58mm printer actions" else "คำสั่งพิมพ์ 58mm เพิ่มเติม",
                menuItems = listOf(
                    FormSplitMenuItem(
                        label = if (isEn) "Print Head Pattern" else "พิมพ์ลายทดสอบหัวพิมพ์",
                        subtitle = if (isEn) "Verify thermal dots & paper alignment" else "ตรวจสอบจุดความร้อนและแนวกระดาษ",
                        icon = FormIcons.Tune,
                        enabled = !console.printingSlip,
                        onClick = { controller.runThermalHeadPattern(isEn) },
                    ),
                ),
            )
        }

        // A4 Printer Card (OFF by default)
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(FormIcons.Print, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(26.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEn) "A4 Report Printer (USB IPP / LAN)" else "เครื่องพิมพ์ A4 (USB / LAN IPP)",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = if (isEn) "Default is OFF per configuration" else "ค่าเริ่มต้นคือ ปิดใช้งาน (OFF)",
                        fontSize = 13.sp,
                        color = FormColors.InkMuted,
                    )
                }
            }

            AdminSwitchRow(
                title = if (isEn) "Enable A4 Printer" else "เปิดใช้งานเครื่องพิมพ์ A4",
                subtitle = if (isEn) "Allow USB IPP / LAN A4 printing on Kiosk" else "เปิดให้สั่งพิมพ์ A4 จริงจากหน้าตัวอย่างรายงาน",
                checked = settings.enableA4Printer,
                onCheckedChange = { enabled ->
                    controller.updateSettings(
                        settings.copy(
                            enableA4Printer = enabled,
                            autoPrintA4 = if (enabled) settings.autoPrintA4 else false,
                        ),
                    )
                },
            )
            // Phase II: Enable Auto-print A4 switch once automatic post-scan printing is wired.
            AdminSwitchRow(
                title = if (isEn) "Auto-print A4 (Phase II)" else "พิมพ์ A4 อัตโนมัติ (Phase II)",
                subtitle = if (isEn) "Coming in Phase II · manual print is active from A4 preview" else "พร้อมใช้งานใน Phase II · ปัจจุบันสั่งพิมพ์จากหน้าตัวอย่าง A4",
                checked = settings.autoPrintA4,
                enabled = false,
                onCheckedChange = { auto -> controller.updateSettings(settings.copy(autoPrintA4 = auto)) },
            )

            AdminSwitchRow(
                title = if (isEn) "Color Print" else "พิมพ์สี",
                subtitle = if (isEn) "Off uses black & white laser mode" else "เปิดเพื่อพิมพ์สี (เหลือง-ดำ FORM) · ปิดเพื่อพิมพ์ขาวดำ",
                checked = settings.a4ColorMode != "BW",
                onCheckedChange = { colorOn ->
                    controller.updateSettings(settings.copy(a4ColorMode = if (colorOn) "COLOR" else "BW"))
                },
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = lanHostDraft,
                    onValueChange = { lanHostDraft = it },
                    label = { Text(if (isEn) "LAN A4 IP (optional)" else "IP เครื่องพิมพ์ LAN (ถ้ามี)") },
                    colors = formOutlinedFieldColors(),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FormSecondaryButton(
                    text = if (isEn) "Save IP" else "บันทึก IP",
                    minHeight = 56.dp,
                    onClick = { controller.saveLanHost(lanHostDraft, isEn) },
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormSecondaryButton(
                    text = if (isEn) "Scan USB" else "ค้นหา USB",
                    modifier = Modifier.weight(1f),
                    minHeight = 52.dp,
                    onClick = { controller.refreshUsbPrinters(isEn = isEn, showFeedback = true) },
                )
                FormSecondaryButton(
                    text = if (isEn) "USB Perm" else "ขอสิทธิ์ USB",
                    modifier = Modifier.weight(1f),
                    minHeight = 52.dp,
                    onClick = onRequestUsbPermission,
                )
            }

            settings.lockedUsbVendorId?.let { vid ->
                val pid = settings.lockedUsbProductId ?: 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = String.format(Locale.US, "Locked VID:%04X PID:%04X", vid, pid),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = FormColors.CharcoalInk,
                    )
                    FormSecondaryButton(
                        text = if (isEn) "Clear Lock" else "ปลดล็อก VID/PID",
                        minHeight = 44.dp,
                        onClick = controller::clearUsbPrinterLock,
                    )
                }
            }

            console.usbPrinters.forEach { p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(FormColors.CreamSoft)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.productName ?: p.deviceName, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            String.format(Locale.US, "VID:%04X PID:%04X · Perm=${p.hasPermission}", p.vendorId, p.productId),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = FormColors.InkMuted,
                        )
                    }
                    FormSecondaryButton(
                        text = if (isEn) "Lock" else "ล็อกเครื่องนี้",
                        minHeight = 44.dp,
                        onClick = { controller.lockUsbPrinter(p) },
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormSecondaryButton(
                    text = "Probe IPP",
                    enabled = !console.printingA4,
                    modifier = Modifier.weight(1f),
                    minHeight = 56.dp,
                    onClick = controller::probeUsbIpp,
                )
                FormPrimaryButton(
                    text = when {
                        console.printingA4 && isEn -> "Printing..."
                        console.printingA4 -> "กำลังพิมพ์..."
                        isEn -> "Test Print"
                        else -> "ทดสอบพิมพ์"
                    },
                    icon = FormIcons.Print,
                    enabled = !console.printingA4,
                    loading = console.printingA4,
                    modifier = Modifier.weight(1.3f),
                    minHeight = 56.dp,
                    onClick = { controller.runTestPrint(PrintTarget.A4, isEn) },
                )
            }
        }
    }
}
