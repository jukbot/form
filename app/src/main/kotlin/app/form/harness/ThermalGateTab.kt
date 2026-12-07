package app.form.harness

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.form.hal.printer.EscPos58mmPrinter
import app.form.hal.printer.EscPosBandEncoder
import kotlinx.coroutines.launch

@Composable
fun ThermalGateTab(
    thermalPrinter: EscPos58mmPrinter,
    printerEnabled: Boolean,
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Ready (/dev/ttyS5 @ 4800)") }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Gate 1A-3: 58mm Thermal (/dev/ttyS5 @ 4800)", style = MaterialTheme.typography.titleMedium)
        Text("Tests ESC J blank-row skip + 16-row GS v 0 band chunking.", style = MaterialTheme.typography.bodyMedium)
        Text(
            text = if (printerEnabled) "Settings: 58mm Printer ENABLED" else "Settings: 58mm Printer OFF by default (เปิดใช้งานได้ที่แท็บ Settings)",
            style = MaterialTheme.typography.labelMedium,
            color = if (printerEnabled) Color(0xFF1B5E20) else MaterialTheme.colorScheme.error,
        )

        HarnessCard {
            Text(
                text = status,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Button(
            enabled = !busy,
            onClick = {
                scope.launch {
                    busy = true
                    val avail = thermalPrinter.isAvailable()
                    if (!avail) {
                        status = "Port /dev/ttyS5 not found on this device."
                        busy = false
                        return@launch
                    }
                    val rows = EscPosBandEncoder.buildDiagnosticTestRows()
                    val job = EscPosBandEncoder.encodeMonochromeRows(rows, maxBandRows = 16)
                    status = "Printing ${job.totalBytes} B (${job.rasterBands} bands, ${job.skippedBlankRows} blank rows skipped)..."
                    val res = thermalPrinter.printEncodedJob(job)
                    status = res.fold(
                        onSuccess = { elapsed ->
                            "PASS: Printed in ${elapsed} ms\n" +
                                "Bytes: ${job.totalBytes}, Bands: ${job.rasterBands}, Skipped blank rows: ${job.skippedBlankRows}"
                        },
                        onFailure = { e -> "FAIL: ${e.message}" },
                    )
                    busy = false
                }
            },
        ) {
            Text(if (busy) "Printing..." else "Print Banded Test Pattern")
        }
    }
}
