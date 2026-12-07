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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.form.hal.BiaEvent
import app.form.hal.ScaleEvent
import app.form.hal.bia.Bmh05108Device
import app.form.hal.scale.A70ScaleDevice
import app.form.hal.toHexString
import app.form.model.Gender
import app.form.model.UnitFormatter
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val STAND_WAIT_TIMEOUT_MS = 60_000L

@Composable
fun BiaGateTab(
    scaleDevice: A70ScaleDevice,
    biaDevice: Bmh05108Device,
    defaultWeightKg: Double,
    isStandingOnScale: Boolean,
    onRunningChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var gender by remember { mutableStateOf(Gender.MALE) }
    var heightText by remember { mutableStateOf("170") }
    var ageText by remember { mutableStateOf("35") }
    var weightText by remember { mutableStateOf(UnitFormatter.formatOneDecimal(defaultWeightKg)) }
    var statusText by remember { mutableStateOf("Ready (/dev/ttyS7 @ 38400)") }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) { onRunningChange(running) }
    DisposableEffect(Unit) { onDispose { onRunningChange(false) } }

    val packetLogs = remember { mutableStateListOf<LogEntry>() }
    var nextPacketLogId by remember { mutableLongStateOf(0L) }
    fun appendPacketLog(text: String) {
        packetLogs.add(0, LogEntry(nextPacketLogId++, text))
        if (packetLogs.size > 120) packetLogs.removeAt(packetLogs.lastIndex)
    }

    fun runBiaScan(weightKg: Double) {
        val h = heightText.toIntOrNull() ?: 170
        val a = ageText.toIntOrNull() ?: 35
        packetLogs.clear()
        running = true
        scope.launch {
            biaDevice.measure(gender, h, a, weightKg)
                .catch { e ->
                    statusText = "Exception: ${e.message}"
                    running = false
                }
                .collect { ev ->
                    when (ev) {
                        is BiaEvent.Status -> statusText = ev.messageTh
                        is BiaEvent.RawPacket -> appendPacketLog("[${ev.tag}] ${ev.hex}")
                        is BiaEvent.Completed -> {
                            statusText = "DONE! Received ${ev.packetCount} D0 packets (score=${ev.scan.bodyScore})"
                            appendPacketLog("pl_20  = ${ev.impedance.pl20kHz.toHexString()}")
                            appendPacketLog("pl_100 = ${ev.impedance.pl100kHz.toHexString()}")
                            running = false
                        }
                        is BiaEvent.Error -> {
                            statusText = "ERROR (${ev.code}): ${ev.messageTh}"
                            running = false
                        }
                    }
                }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Gate 1A-2: BMH05108 /dev/ttyS7 & Golden Vector Dump", style = MaterialTheme.typography.titleMedium)
        Text("Status: $statusText", color = MaterialTheme.colorScheme.onSurface)

        val outlinedColors = harnessOutlinedButtonColors()
        val fieldColors = harnessFieldColors()

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { gender = Gender.MALE }, colors = outlinedColors) {
                Text(if (gender == Gender.MALE) "[Male]" else "Male")
            }
            OutlinedButton(onClick = { gender = Gender.FEMALE }, colors = outlinedColors) {
                Text(if (gender == Gender.FEMALE) "[Female]" else "Female")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = heightText,
                onValueChange = { heightText = it },
                label = { Text("Height cm") },
                colors = fieldColors,
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it },
                label = { Text("Age") },
                colors = fieldColors,
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = weightText,
                onValueChange = { weightText = it },
                label = { Text("Weight kg") },
                colors = fieldColors,
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = !running,
                colors = outlinedColors,
                onClick = {
                    scope.launch {
                        running = true
                        statusText = "Testing Reset Handshake..."
                        val ok = biaDevice.resetHandshake()
                        statusText = if (ok) "Handshake OK (AA 05 B0 00 A1)" else "Handshake FAILED"
                        appendPacketLog("RESET HANDSHAKE -> $ok")
                        running = false
                    }
                },
            ) { Text("Reset Handshake") }

            Button(
                enabled = !running,
                onClick = {
                    val w = weightText.toDoubleOrNull() ?: 70.0
                    runBiaScan(w)
                },
            ) { Text("Run BIA Now") }

            OutlinedButton(
                enabled = !running,
                colors = outlinedColors,
                onClick = {
                    packetLogs.clear()
                    running = true
                    statusText = "รอขึ้นยืนบนแท่น (/dev/ttyS9) เพื่อล็อกน้ำหนักก่อนเริ่ม BIA 8 จุด..."
                    scope.launch {
                        scaleDevice.startWeighing()
                        val matched = withTimeoutOrNull(STAND_WAIT_TIMEOUT_MS) {
                            scaleDevice.events()
                                .catch { e ->
                                    statusText = "Scale error: ${e.message}"
                                    running = false
                                }
                                .firstOrNull { ev ->
                                    when (ev) {
                                        is ScaleEvent.StandOnDetected -> {
                                            statusText = "ตรวจพบคนยืนบนแท่น (0063) — กำลังชั่งน้ำหนัก..."
                                            appendPacketLog("[SCALE] Stand-On (0063)")
                                            false
                                        }
                                        is ScaleEvent.LiveWeight -> {
                                            statusText = "กำลังชั่ง: ${UnitFormatter.formatOneDecimal(ev.weightKg)} kg"
                                            false
                                        }
                                        is ScaleEvent.WeightLocked -> ev.weightKg >= 10.0
                                        is ScaleEvent.WeighingComplete -> ev.finalWeightKg >= 10.0
                                        else -> false
                                    }
                                }
                        }
                        val kg = when (matched) {
                            is ScaleEvent.WeightLocked -> matched.weightKg
                            is ScaleEvent.WeighingComplete -> matched.finalWeightKg
                            else -> null
                        }
                        if (kg != null) {
                            weightText = UnitFormatter.formatOneDecimal(kg)
                            appendPacketLog("[SCALE] Locked ${UnitFormatter.formatOneDecimal(kg)} kg -> เริ่ม BIA 8 จุด")
                            runBiaScan(kg)
                        } else {
                            if (running) statusText = "ไม่ได้น้ำหนัก (รอเกิน ${STAND_WAIT_TIMEOUT_MS / 1000} วิ หรือพอร์ตถูกปิด) กดเริ่มใหม่ได้"
                            running = false
                        }
                    }
                },
            ) { Text(if (isStandingOnScale) "Stand+Grip BIA" else "Wait Stand -> BIA") }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(packetLogs, key = { it.id }) { entry ->
                Text(entry.text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
