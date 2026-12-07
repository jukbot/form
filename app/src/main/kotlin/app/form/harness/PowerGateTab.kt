package app.form.harness

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.form.power.IdlePowerController
import app.form.power.PowerTier

@Composable
fun PowerGateTab(
    powerController: IdlePowerController,
    scaleRunning: Boolean,
    onEnsureScaleListening: () -> Unit,
) {
    val powerStatus by powerController.status.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Gate 1A-5: Idle Power Management & UART 0063 Wake", style = MaterialTheme.typography.titleMedium)

        HarnessCard(title = "Current Tier: ${powerStatus.tier.labelTh}") {
            Text("Brightness: ${(powerStatus.appliedBrightnessFraction * 100).toInt()}% (Dim config: ${powerStatus.dimBrightnessPct}%)")
            Text("Schedule: Dim @ ${powerStatus.dimTimeoutSec}s | Deep @ ${powerStatus.deepIdleTimeoutSec}s | Night ${if (powerStatus.nightScheduleEnabled) "${powerStatus.nightStartHour}:00–${powerStatus.nightEndHour}:00" else "OFF"}")
            Text("Last Transition: ${powerStatus.lastWakeReason}")
            Text(
                "Last Wake Latency: ${powerStatus.lastWakeLatencyMs?.let { "$it ms (target < 300 ms)" } ?: "—"}",
                fontFamily = FontFamily.Monospace,
            )
            Text("Scale Listener (/dev/ttyS9): ${if (scaleRunning) "ACTIVE" else "STOPPED"}")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                onEnsureScaleListening()
                powerController.forceTier(PowerTier.DIM, "Manual test: Dim 80%")
            }) { Text("Force Dim 80%") }

            Button(onClick = {
                onEnsureScaleListening()
                powerController.forceTier(PowerTier.DEEP_IDLE, "Manual test: Deep Idle 1%")
            }) { Text("Force Deep Idle 1%") }

            OutlinedButton(
                colors = harnessOutlinedButtonColors(),
                onClick = {
                    powerController.onUserActivity("Manual Touch Wake")
                },
            ) { Text("Wake 100%") }
        }

        Text(
            "วิธีทดสอบ Gate 1A-5: กด 'Force Deep Idle 1%' แล้วลองขึ้นยืนบนเครื่องชั่ง — หน้าจอต้องสว่างกลับเป็น 100% จากสัญญาณ 0063 ภายใน < 300 ms",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
