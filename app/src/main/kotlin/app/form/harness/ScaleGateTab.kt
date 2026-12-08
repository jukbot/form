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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    onSendMcuRestart: () -> Unit,
) {
    var showMcuRestartDialog by remember { mutableStateOf(false) }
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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { showMcuRestartDialog = true },
                colors = outlinedColors,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("รีเซ็ตบอร์ดชั่ง / Reset Scale MCU (00FF)")
            }
        }
        Text(
            text = "คำเตือน 00FF: รีบูตบอร์ดชั่ง A70 MCU ใหม่ (~8–10 วิ + เสียงติ๊ด 1 ครั้ง) ต้องเคลียร์แท่นให้ว่างก่อนกด · Watchdog 00EE ยิงทุก 6 วิ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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

    if (showMcuRestartDialog) {
        AlertDialog(
            onDismissRequest = { showMcuRestartDialog = false },
            title = { Text("รีเซ็ตบอร์ดชั่ง (Reset Scale MCU · 00FF)") },
            text = {
                Text(
                    "คำสั่ง 5AA5 06 83 1000 01 00FF จะสั่งรีบูตบอร์ดชั่ง A70 MCU (/dev/ttyS9) ใหม่ทั้งหมด\n\n" +
                        "• ใช้เวลาบูตและตั้งศูนย์ ~8–10 วินาที และจะมีเสียงติ๊ด 1 ครั้ง\n" +
                        "• ห้ามมีคนยืนหรือมีของวางบนแท่นชั่ง (น้ำหนักตอนนี้: ${UnitFormatter.formatOneDecimal(liveWeightKg)} kg)",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMcuRestartDialog = false
                        onSendMcuRestart()
                    },
                ) {
                    Text("ยืนยันส่ง 00FF")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMcuRestartDialog = false }) {
                    Text("ยกเลิก")
                }
            },
        )
    }
}
