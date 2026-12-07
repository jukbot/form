package app.form.harness

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.form.hal.printer.IppProbeResult
import app.form.hal.printer.UsbIppA4Printer
import app.form.hal.printer.UsbPrinterInfo
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun UsbA4GateTab(
    usbA4Printer: UsbIppA4Printer,
    printerEnabled: Boolean,
    onRequestUsbPermission: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var printers by remember { mutableStateOf<List<UsbPrinterInfo>>(emptyList()) }
    var probeResult by remember { mutableStateOf<IppProbeResult?>(null) }
    var status by remember { mutableStateOf("Press Refresh to scan USB printers") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        printers = usbA4Printer.discoverPrinters()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Gate 1A-4: Driverless USB A4 (IPP-over-USB 0x07/0x01/0x04)", style = MaterialTheme.typography.titleMedium)
        Text(
            text = if (printerEnabled) "Settings: A4 Printer ENABLED" else "Settings: A4 Printer OFF by default (เปิดใช้งานได้ที่แท็บ Settings)",
            style = MaterialTheme.typography.labelMedium,
            color = if (printerEnabled) Color(0xFF1B5E20) else MaterialTheme.colorScheme.error,
        )

        val outlinedColors = harnessOutlinedButtonColors()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                colors = outlinedColors,
                onClick = {
                    printers = usbA4Printer.discoverPrinters()
                    status = "Found ${printers.size} USB printer(s)"
                },
            ) { Text("Refresh USB") }

            OutlinedButton(onClick = onRequestUsbPermission, colors = outlinedColors) {
                Text("Request Permission")
            }
        }

        HarnessCard {
            if (printers.isEmpty()) {
                Text("No USB Printer (class 0x07) detected.")
            } else {
                printers.forEach { p ->
                    val vidHex = String.format(Locale.US, "%04X", p.vendorId)
                    val pidHex = String.format(Locale.US, "%04X", p.productId)
                    Text(
                        "${p.productName ?: p.deviceName} (VID:$vidHex PID:$pidHex)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Class=${p.interfaceClass}/${p.interfaceSubclass}/${p.interfaceProtocol} | IPP-USB=${p.isIppOverUsb} | Perm=${p.hasPermission}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        status = "Sending IPP Get-Printer-Attributes..."
                        usbA4Printer.probeAttributes().fold(
                            onSuccess = { res ->
                                probeResult = res
                                status = "HTTP: ${res.httpStatusLine} | application/pdf = ${res.supportsPdf}"
                            },
                            onFailure = { e -> status = "Probe failed: ${e.message}" },
                        )
                        busy = false
                    }
                },
            ) { Text("Probe IPP Attributes") }

            Button(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        status = "Generating & printing test A4 PDF..."
                        val pdf = MinimalPdfGenerator.buildGate1A4TestPdf()
                        usbA4Printer.printBytes(pdf).fold(
                            onSuccess = { status = "PASS: Sent ${pdf.size} B A4 PDF via IPP Print-Job" },
                            onFailure = { e -> status = "Print-Job failed: ${e.message}" },
                        )
                        busy = false
                    }
                },
            ) { Text("Print Test A4 PDF") }
        }

        Text("Status: $status", color = MaterialTheme.colorScheme.onSurface)

        probeResult?.let { res ->
            Spacer(Modifier.height(4.dp))
            Text(
                res.rawSnippet,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(10.dp),
            )
        }
    }
}
