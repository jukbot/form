package app.form.harness

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.form.admin.AppSettings
import app.form.model.Gender
import app.form.model.PlausibilityOutcome
import app.form.model.ScanMode
import app.form.model.UnitFormatter
import app.form.power.IdlePowerController
import app.form.report.PrintOutcome
import app.form.report.PrintRequest
import app.form.report.PrintTarget
import app.form.report.ReportPrintCoordinator
import app.form.session.ReportViewMode
import app.form.session.ScanSessionController
import app.form.session.ScanSessionState
import app.form.session.SessionStage
import kotlinx.coroutines.launch

@Composable
fun SessionDebugTab(
    controller: ScanSessionController,
    printCoordinator: ReportPrintCoordinator,
    powerController: IdlePowerController,
    settings: AppSettings,
) {
    val state by controller.state.collectAsState()
    val liveWeightKg by controller.liveWeightKg.collectAsState()
    val remainingSec by controller.inactivityRemainingSec.collectAsState()

    LaunchedEffect(state.standingOnScale) {
        if (state.standingOnScale) {
            powerController.onUserActivity("Session Stand-On (0063)")
        }
    }

    val outlinedColors = harnessOutlinedButtonColors()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Phase 1 Live Session Debug Flow", style = MaterialTheme.typography.titleMedium)

        SessionStatusHeaderCard(
            state = state,
            liveWeightKg = liveWeightKg,
            remainingSec = remainingSec,
            settings = settings,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(colors = outlinedColors, onClick = { controller.startStandbyListening() }) {
                Text("Listen 0063")
            }
            Button(onClick = { controller.beginScan(ScanMode.FULL_BIA) }) { Text("Start BIA") }
            OutlinedButton(colors = outlinedColors, onClick = { controller.beginScan(ScanMode.WEIGHT_ONLY) }) {
                Text("Weight Only")
            }
            OutlinedButton(colors = outlinedColors, onClick = { controller.resetToStandby() }) { Text("Reset") }
        }

        when (state.stage) {
            SessionStage.STANDBY -> HarnessCard(title = "Standby") {
                Text("กด 'Listen 0063' แล้วยืนบนเครื่อง หรือกด 'Start BIA' เพื่อเริ่ม flow")
            }

            SessionStage.IDENTIFY -> IdentifyStageCard(
                lookupResult = state.lookupResult,
                onSubmitPhone = controller::submitPhone,
                onGuest = controller::selectGuestMode,
                onConfirmMember = controller::confirmExistingUser,
                onRejectMember = controller::rejectExistingUser,
            )

            SessionStage.PROFILE_INPUT -> ProfileStageCard(
                onSubmitProfile = controller::submitProfile,
            )

            SessionStage.WEIGHING -> HarnessCard(title = "Weighing (/dev/ttyS9)") {
                Text(
                    UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem),
                    style = app.form.theme.FormNumericTypography.metricLarge,
                )
                Text("ยืนนิ่งบนแท่นชั่งเพื่อล็อกน้ำหนักอัตโนมัติ")
            }

            SessionStage.BIA_SCANNING -> HarnessCard(title = "8-Point BIA Scanning (/dev/ttyS7)") {
                Text(state.biaStatusMessageTh)
            }

            SessionStage.BIA_RETRY -> HarnessCard(title = "BIA Retry Needed") {
                state.biaError?.let { err ->
                    Text(err.messageTh, color = MaterialTheme.colorScheme.error)
                    if (err.drySkinLikely) {
                        Text("คำแนะนำ: ถอดถุงเท้า / เช็ดมือและเท้าให้ชื้นเล็กน้อย")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = controller::retryBiaOnly) { Text("วัด BIA ใหม่อีกครั้ง") }
                    OutlinedButton(colors = outlinedColors, onClick = controller::resetToStandby) {
                        Text("ยกเลิก")
                    }
                }
            }

            SessionStage.PLAUSIBILITY_CONFIRM -> PlausibilityStageCard(
                warning = state.plausibilityWarning,
                settings = settings,
                onAcceptOverride = controller::acceptPlausibleOverride,
                onRebindPhone = controller::rebindPhoneAndRecalculate,
            )

            SessionStage.RESULT -> ResultStageCard(
                state = state,
                settings = settings,
                printCoordinator = printCoordinator,
                onToggleViewMode = controller::toggleReportViewMode,
                onExtendTimeout = { controller.extendTimeout(60) },
                onCommitScan = { overwrite -> controller.commitPendingScan(overwriteRecent = overwrite) },
            )
        }
    }
}

@Composable
private fun SessionStatusHeaderCard(
    state: ScanSessionState,
    liveWeightKg: Double,
    remainingSec: Int,
    settings: AppSettings,
) {
    HarnessCard(title = "Stage: ${state.stage.name}") {
        Text(
            "Mode: ${state.scanMode} | View: ${state.reportViewMode} | Guest: ${state.isGuest}",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            "Standing: ${state.standingOnScale} | Live: ${UnitFormatter.formatWeight(liveWeightKg, settings.unitSystem)} | Locked: ${state.lockedWeightKg?.let { UnitFormatter.formatWeight(it, settings.unitSystem) } ?: "-"}",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            "Timeout: ${remainingSec}s${if (state.showCountdownBanner) " [BANNER ON]" else ""}",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelMedium,
        )
        if (state.biaStatusMessageTh.isNotBlank()) {
            Text("BIA: ${state.biaStatusMessageTh}", style = MaterialTheme.typography.bodyMedium)
        }
        state.errorMessageTh?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun IdentifyStageCard(
    lookupResult: app.form.model.UserLookupResult?,
    onSubmitPhone: (String) -> Unit,
    onGuest: () -> Unit,
    onConfirmMember: () -> Unit,
    onRejectMember: () -> Unit,
) {
    var phoneInput by remember { mutableStateOf("") }
    val outlinedColors = harnessOutlinedButtonColors()

    HarnessCard(title = "Identify Phone / Guest") {
        OutlinedTextField(
            value = phoneInput,
            onValueChange = { phoneInput = it },
            label = { Text("เบอร์มือถือ 10 หลัก") },
            colors = harnessFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSubmitPhone(phoneInput) }) { Text("ค้นหาเบอร์") }
            OutlinedButton(colors = outlinedColors, onClick = onGuest) { Text("Guest Mode") }
        }
        lookupResult?.let { found ->
            Text(
                "พบสมาชิก ${found.maskedPhone} (สแกนแล้ว ${found.totalScans} ครั้ง, สูง ${found.profile.heightCm} cm)",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirmMember) { Text("ยืนยันตัวตน") }
                OutlinedButton(colors = outlinedColors, onClick = onRejectMember) { Text("ไม่ใช่ฉัน") }
            }
        }
    }
}

@Composable
private fun ProfileStageCard(
    onSubmitProfile: (Gender, Int, Int) -> Unit,
) {
    var gender by remember { mutableStateOf(Gender.MALE) }
    var ageText by remember { mutableStateOf("32") }
    var heightText by remember { mutableStateOf("172") }
    val outlinedColors = harnessOutlinedButtonColors()
    val fieldColors = harnessFieldColors()

    HarnessCard(title = "Profile Input") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { gender = Gender.MALE }, colors = outlinedColors) {
                Text(if (gender == Gender.MALE) "[ชาย]" else "ชาย")
            }
            OutlinedButton(onClick = { gender = Gender.FEMALE }, colors = outlinedColors) {
                Text(if (gender == Gender.FEMALE) "[หญิง]" else "หญิง")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it },
                label = { Text("อายุ") },
                colors = fieldColors,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = heightText,
                onValueChange = { heightText = it },
                label = { Text("ส่วนสูง cm") },
                colors = fieldColors,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Button(
            onClick = {
                val age = ageText.toIntOrNull()?.coerceIn(6, 99) ?: 30
                val height = heightText.toIntOrNull()?.coerceIn(90, 220) ?: 170
                onSubmitProfile(gender, age, height)
            },
        ) { Text("เริ่มชั่งน้ำหนัก") }
    }
}

@Composable
private fun PlausibilityStageCard(
    warning: PlausibilityOutcome.SuspiciousWeightJump?,
    settings: AppSettings,
    onAcceptOverride: () -> Unit,
    onRebindPhone: (String) -> Unit,
) {
    var rebindPhoneInput by remember { mutableStateOf("") }

    HarnessCard(title = "Plausibility Check Warning") {
        warning?.let { w ->
            Text(
                "น้ำหนักเปลี่ยน ${UnitFormatter.formatWeightDelta(w.deltaKg, settings.unitSystem)} ภายใน ${w.daysBetween} วัน",
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(onClick = onAcceptOverride) { Text("ยืนยันว่าวัดถูกต้อง (ดูผลลัพธ์)") }
        OutlinedTextField(
            value = rebindPhoneInput,
            onValueChange = { rebindPhoneInput = it },
            label = { Text("หรือระบุเบอร์อื่นเพื่อคำนวณ D0 ใหม่") },
            colors = harnessFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            colors = harnessOutlinedButtonColors(),
            onClick = { onRebindPhone(rebindPhoneInput) },
        ) { Text("ย้ายเบอร์ + คำนวณ D0 ใหม่") }
    }
}

@Composable
private fun ResultStageCard(
    state: ScanSessionState,
    settings: AppSettings,
    printCoordinator: ReportPrintCoordinator,
    onToggleViewMode: (ReportViewMode) -> Unit,
    onExtendTimeout: () -> Unit,
    onCommitScan: (Boolean) -> Unit,
) {
    val scan = state.pendingScan ?: return
    val guidance = state.guidance ?: return
    val scope = rememberCoroutineScope()
    var overwriteRecent by remember(scan.scanUuid) { mutableStateOf(false) }
    var printStatus by remember(scan.scanUuid) { mutableStateOf<String?>(null) }
    val outlinedColors = harnessOutlinedButtonColors()

    HarnessCard(title = "Scan Result (${scan.scanMode})") {
        Text(
            "น้ำหนัก ${UnitFormatter.formatWeight(scan.weightKg, settings.unitSystem)} | BMI ${UnitFormatter.formatOneDecimal(scan.bmi)}",
            style = app.form.theme.FormNumericTypography.metricMedium,
        )
        if (scan.scanMode == ScanMode.FULL_BIA) {
            Text(
                "กล้ามเนื้อ: ${scan.muscleKg?.let { UnitFormatter.formatWeight(it, settings.unitSystem) } ?: "-"} | " +
                    "ไขมัน: ${scan.bodyFatPct?.let { "${UnitFormatter.formatOneDecimal(it)}%" } ?: "-"} | " +
                    "ช่องท้อง: Lv.${scan.visceralFatLevel ?: "-"} | Score: ${scan.bodyScore ?: "-"}",
            )
        }
        Text(guidance.headlineTh, style = MaterialTheme.typography.titleMedium)
        guidance.recommendationsTh.forEach { tip ->
            Text("• $tip", style = MaterialTheme.typography.bodyMedium)
        }
        state.milestone?.let { m ->
            Text("Milestone: ${m.badgeTh}", style = MaterialTheme.typography.labelMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                colors = outlinedColors,
                onClick = {
                    val nextMode = if (state.reportViewMode == ReportViewMode.NORMAL) {
                        ReportViewMode.ADVANCED
                    } else {
                        ReportViewMode.NORMAL
                    }
                    onToggleViewMode(nextMode)
                },
            ) {
                Text("สลับโหมด: ${state.reportViewMode}")
            }
            Button(onClick = onExtendTimeout) { Text("+60s") }
        }

        if (!state.isGuest) {
            state.recentScanWithin10Min?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = overwriteRecent, onCheckedChange = { overwriteRecent = it })
                    Text("เขียนทับผลเดิมภายใน 10 นาที", style = MaterialTheme.typography.labelMedium)
                }
            }
            Button(
                enabled = !state.savedCommitCompleted,
                onClick = { onCommitScan(overwriteRecent) },
            ) {
                Text(if (state.savedCommitCompleted) "บันทึกแล้ว" else "บันทึกลงฐานข้อมูล")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun triggerPrint(target: PrintTarget) {
                scope.launch {
                    printStatus = "กำลังส่งพิมพ์ (${target.name})..."
                    val outcome = printCoordinator.print(
                        PrintRequest(
                            scan = scan,
                            phoneNormalized = state.activeProfile?.phoneNormalized?.takeUnless { state.isGuest },
                            historyDesc = state.recentScans,
                            guidance = guidance,
                            viewMode = state.reportViewMode,
                            isGuest = state.isGuest,
                            target = target,
                        ),
                    )
                    printStatus = when (outcome) {
                        is PrintOutcome.Disabled -> outcome.reasonTh
                        is PrintOutcome.Printed -> "พิมพ์สำเร็จ (${outcome.channel})"
                        is PrintOutcome.Failed -> outcome.reasonTh
                    }
                }
            }
            OutlinedButton(colors = outlinedColors, onClick = { triggerPrint(PrintTarget.AUTO) }) { Text("Print Auto") }
            OutlinedButton(colors = outlinedColors, onClick = { triggerPrint(PrintTarget.A4) }) { Text("Print A4") }
            OutlinedButton(colors = outlinedColors, onClick = { triggerPrint(PrintTarget.THERMAL_58MM) }) { Text("Print 58mm") }
        }
        printStatus?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium)
        }
    }
}
