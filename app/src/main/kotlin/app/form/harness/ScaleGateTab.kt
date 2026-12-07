package app.form.harness

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.form.hal.scale.A70ScaleDevice
import app.form.model.UnitFormatter

@Composable
fun ScaleGateTab(
    scaleDevice: A70ScaleDevice,
    running: Boolean,
    status: String,
    liveWeightKg: Double,
    logs: List<LogEntry>,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onSendStart: () -> Unit,
    onSendStop: () -> Unit,
    onSendReset: () -> Unit,
) {
    // Enable hex raw frame emission only while viewing this debug tab to keep normal standby zero-alloc.
    DisposableEffect(scaleDevice) {
        scaleDevice.emitRawFrames = true
        onDispose {
            scaleDevice.emitRawFrames = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HarnessCard(title = "Gate 1A-1: Scale /dev/ttyS9 @ 19200") {
            Text("Status: $status", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${UnitFormatter.formatOneDecimal(liveWeightKg)} kg",
                style = app.form.theme.FormNumericTypography.metricLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        val outlinedColors = harnessOutlinedButtonColors()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = if (running) onStopListening else onStartListening) {
                Text(if (running) "Stop Port" else "Open /dev/ttyS9")
            }
            OutlinedButton(onClick = onSendStart, colors = outlinedColors) { Text("Start (A3)") }
            OutlinedButton(onClick = onSendStop, colors = outlinedColors) { Text("Stop (16)") }
            OutlinedButton(onClick = onSendReset, colors = outlinedColors) { Text("Reset (DD)") }
        }

        Text("Live Frame Log (5A A5):", style = MaterialTheme.typography.labelMedium)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(logs, key = { it.id }) { entry ->
                Text(entry.text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
