package app.form.ui.admin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import app.form.admin.BackupOpState
import app.form.audio.LocalFormSound
import app.form.model.AuditLogEntry
import app.form.model.BackupConflictMode
import app.form.model.UnitFormatter
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSegmentedControl
import app.form.ui.kit.FormSplitButton
import app.form.ui.kit.FormSplitMenuItem
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.FormWavyProgressBar
import app.form.ui.kit.formOutlinedFieldColors
import app.form.ui.kit.rememberReducedMotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun AdminDataTab(
    isEn: Boolean,
    controller: AdminController,
    settings: AppSettings,
    backupOpState: BackupOpState,
    onLaunchBackupExport: (String?) -> Unit,
    onLaunchBackupImport: (String, BackupConflictMode) -> Unit,
) {
    val repository = controller.repository
    val sound = LocalFormSound.current
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<AdminScanRow>>(emptyList()) }
    var userCount by remember { mutableIntStateOf(0) }
    var auditLogs by remember { mutableStateOf<List<AuditLogEntry>>(emptyList()) }
    var page by remember(searchQuery) { mutableIntStateOf(0) }
    var reloadTick by remember { mutableIntStateOf(0) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var previewRow by remember { mutableStateOf<AdminScanRow?>(null) }
    var reassignScanUuid by remember { mutableStateOf("") }

    val dayFmt = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale.US) }

    LaunchedEffect(searchQuery, reloadTick, backupOpState) {
        if (searchQuery.isNotEmpty()) kotlinx.coroutines.delay(200L)
        val (loadedRows, loadedUsers) = AdminDataHelper.loadRecentRows(repository, searchQuery, limit = 100)
        rows = loadedRows
        userCount = loadedUsers.size
        auditLogs = repository.getAuditLogs(20)
    }

    previewRow?.let { targetRow ->
        AdminPdfPreviewDialog(
            row = targetRow,
            settings = settings,
            isEn = isEn,
            controller = controller,
            onDismiss = { previewRow = null },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AdminDataDatabaseCard(
            isEn = isEn,
            settings = settings,
            rows = rows,
            userCount = userCount,
            auditCount = auditLogs.size,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            statusMsg = statusMsg,
            page = page,
            onPageChange = { page = it },
            selectedIds = selectedIds,
            onToggleSelect = { scanUuid, checked ->
                if (checked) {
                    if (scanUuid !in selectedIds) selectedIds.add(scanUuid)
                } else {
                    selectedIds.remove(scanUuid)
                }
            },
            onRowClicked = { scanUuid -> reassignScanUuid = scanUuid },
            onPreviewRow = { previewRow = it },
            confirmDeleteAll = confirmDeleteAll,
            onDeleteSelected = {
                val toDelete = selectedIds.toList()
                scope.launch {
                    val deletedCount = controller.deleteScansWithReports(toDelete)
                    selectedIds.clear()
                    reloadTick += 1
                    sound.playMeasureFinished()
                    statusMsg = if (isEn) "Deleted $deletedCount record(s)." else "ลบข้อมูลแล้ว $deletedCount รายการ"
                }
            },
            onDeleteAllClick = {
                if (!confirmDeleteAll) {
                    sound.playUserError()
                    confirmDeleteAll = true
                } else {
                    confirmDeleteAll = false
                    scope.launch {
                        controller.deleteAllDataWithReports()
                        selectedIds.clear()
                        reloadTick += 1
                        sound.playMeasureFinished()
                        statusMsg = if (isEn) "All local data and reports deleted." else "ลบข้อมูลและไฟล์รายงานทั้งหมดแล้ว"
                    }
                }
            },
            dayFmt = dayFmt,
        )

        AdminMemberPhoneToolsCard(
            isEn = isEn,
            reassignScanUuid = reassignScanUuid,
            onReassignScanUuidChange = { reassignScanUuid = it },
            onRenameOrMerge = { oldPhone, newPhone ->
                scope.launch {
                    val res = repository.renameOrMergePhone(oldPhone, newPhone, System.currentTimeMillis())
                    res.fold(
                        onSuccess = { act ->
                            statusMsg = if (isEn) "Done: $act" else "สำเร็จ: $act"
                            reloadTick += 1
                        },
                        onFailure = { e -> statusMsg = e.message },
                    )
                }
            },
            onReassignScan = { scanUuid, targetPhone ->
                scope.launch {
                    val res = repository.reassignScan(scanUuid.trim(), targetPhone, System.currentTimeMillis())
                    res.fold(
                        onSuccess = {
                            statusMsg = if (isEn) "Scan reassigned." else "ย้ายเจ้าของผลสแกนสำเร็จ"
                            reloadTick += 1
                        },
                        onFailure = { e -> statusMsg = e.message },
                    )
                }
            },
        )

        AdminBackupRestoreCard(
            isEn = isEn,
            backupOpState = backupOpState,
            onLaunchBackupExport = onLaunchBackupExport,
            onLaunchBackupImport = onLaunchBackupImport,
        )

        AdminAuditLogCard(
            isEn = isEn,
            auditLogs = auditLogs,
            dayFmt = dayFmt,
        )
    }
}

@Composable
private fun AdminDataDatabaseCard(
    isEn: Boolean,
    settings: AppSettings,
    rows: List<AdminScanRow>,
    userCount: Int,
    auditCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    statusMsg: String?,
    page: Int,
    onPageChange: (Int) -> Unit,
    selectedIds: List<String>,
    onToggleSelect: (String, Boolean) -> Unit,
    onRowClicked: (String) -> Unit,
    onPreviewRow: (AdminScanRow) -> Unit,
    confirmDeleteAll: Boolean,
    onDeleteSelected: () -> Unit,
    onDeleteAllClick: () -> Unit,
    dayFmt: SimpleDateFormat,
) {
    val sound = LocalFormSound.current
    val pageSize = 10
    val totalPages = ((rows.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = page.coerceIn(0, totalPages - 1)
    val pageRows = rows.drop(safePage * pageSize).take(pageSize)

    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isEn) "Encrypted Database (${rows.size})" else "ข้อมูลในเครื่อง (${rows.size} รายการ · $userCount คน)",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            Text(
                text = "Audit: $auditCount",
                fontFamily = SpaceGrotesk,
                fontSize = 13.sp,
                color = FormColors.InkMuted,
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text(if (isEn) "Search phone or scan UUID" else "ค้นหาด้วยเบอร์มือถือ หรือ Scan ID") },
            colors = formOutlinedFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        statusMsg?.let { msg ->
            FormWarningBanner(text = msg)
        }

        if (pageRows.isEmpty()) {
            Text(
                text = if (isEn) "No matching scan records." else "ไม่พบข้อมูลที่ค้นหา",
                fontSize = 15.sp,
                color = FormColors.InkMuted,
            )
        } else {
            pageRows.forEachIndexed { idx, item ->
                val checked = item.scan.scanUuid in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            sound.playButtonTap()
                            onToggleSelect(item.scan.scanUuid, !checked)
                            onRowClicked(item.scan.scanUuid)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { want ->
                            sound.playButtonTap()
                            onToggleSelect(item.scan.scanUuid, want)
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.phoneMasked} (${item.phoneNormalized})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                        Text(
                            text = "${dayFmt.format(Date(item.scan.measuredAtEpochMs))} · ID: ${item.scan.scanUuid.take(8)}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = FormColors.InkMuted,
                        )
                    }
                    Text(
                        text = UnitFormatter.formatWeight(item.scan.weightKg, settings.unitSystem),
                        style = FormNumericTypography.metricMedium,
                        color = FormColors.CharcoalInk,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(FormColors.YellowSoft)
                            .border(1.dp, FormColors.CharcoalInk, RoundedCornerShape(10.dp))
                            .clickable {
                                sound.playButtonTap()
                                onPreviewRow(item)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(FormIcons.Receipt, contentDescription = "PDF", tint = FormColors.CharcoalInk, modifier = Modifier.size(16.dp))
                            Text("PDF", fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
                        }
                    }
                }
                if (idx < pageRows.lastIndex) {
                    HorizontalDivider(color = FormColors.DividerWarm)
                }
            }
        }

        if (totalPages > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Prev" else "ก่อนหน้า",
                    enabled = safePage > 0,
                    minHeight = 44.dp,
                    onClick = { onPageChange((safePage - 1).coerceAtLeast(0)) },
                )
                Text(
                    text = if (isEn) "Page ${safePage + 1} / $totalPages" else "หน้า ${safePage + 1} / $totalPages",
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                FormSecondaryButton(
                    text = if (isEn) "Next" else "ถัดไป",
                    enabled = safePage < totalPages - 1,
                    minHeight = 44.dp,
                    onClick = { onPageChange((safePage + 1).coerceAtMost(totalPages - 1)) },
                )
            }
        }

        FormSplitButton(
            text = when {
                confirmDeleteAll && isEn -> "Tap again: Wipe ALL"
                confirmDeleteAll -> "กดซ้ำ: ยืนยันลบทั้งหมด!"
                isEn -> "Delete selected (${selectedIds.size})"
                else -> "ลบที่เลือก (${selectedIds.size})"
            },
            onPrimaryClick = if (confirmDeleteAll) onDeleteAllClick else onDeleteSelected,
            icon = if (confirmDeleteAll) FormIcons.Warning else FormIcons.Delete,
            isPrimary = false,
            darkArmed = confirmDeleteAll,
            leadingEnabled = confirmDeleteAll || selectedIds.isNotEmpty(),
            trailingEnabled = true,
            minHeight = 58.dp,
            trailingWidth = 58.dp,
            cornerRadius = 20.dp,
            fontSize = 18.sp,
            iconSize = 22.dp,
            trailingContentDescription = if (isEn) "More delete options" else "ตัวเลือกการลบเพิ่มเติม",
            menuItems = listOf(
                FormSplitMenuItem(
                    label = when {
                        confirmDeleteAll && isEn -> "Confirm Wipe ALL Data"
                        confirmDeleteAll -> "ยืนยันล้างข้อมูลทั้งหมด"
                        isEn -> "Delete ALL data (2-step)..."
                        else -> "ล้างข้อมูลทั้งหมด (ยืนยัน 2 ขั้น)..."
                    },
                    subtitle = if (isEn) {
                        "Permanently removes every member & scan record"
                    } else {
                        "ลบข้อมูลสมาชิกและประวัติการวัดทั้งหมดออกจากเครื่อง"
                    },
                    icon = FormIcons.Warning,
                    destructive = true,
                    onClick = onDeleteAllClick,
                ),
            ),
        )
    }
}

@Composable
private fun AdminMemberPhoneToolsCard(
    isEn: Boolean,
    reassignScanUuid: String,
    onReassignScanUuidChange: (String) -> Unit,
    onRenameOrMerge: (String, String) -> Unit,
    onReassignScan: (String, String) -> Unit,
) {
    var oldPhone by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var reassignTargetPhone by remember { mutableStateOf("") }

    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(16.dp)) {
        Text(
            text = if (isEn) "Member Phone Tools" else "จัดการเบอร์สมาชิก & ย้ายผลสแกน",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = oldPhone,
                onValueChange = { oldPhone = it },
                label = { Text(if (isEn) "Old phone" else "เบอร์เดิม") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = newPhone,
                onValueChange = { newPhone = it },
                label = { Text(if (isEn) "New phone" else "เบอร์ใหม่") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        FormSecondaryButton(
            text = if (isEn) "Rename / Merge Phone" else "เปลี่ยนเบอร์ / รวมประวัติเบอร์",
            modifier = Modifier.fillMaxWidth(),
            minHeight = 54.dp,
            onClick = { onRenameOrMerge(oldPhone, newPhone) },
        )

        HorizontalDivider(color = FormColors.DividerWarm)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = reassignScanUuid,
                onValueChange = onReassignScanUuidChange,
                label = { Text("Scan UUID") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = reassignTargetPhone,
                onValueChange = { reassignTargetPhone = it },
                label = { Text(if (isEn) "Target phone" else "ย้ายไปเบอร์") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        FormSecondaryButton(
            text = if (isEn) "Reassign Scan Owner" else "ย้ายผลสแกนไปยังเบอร์ปลายทาง",
            modifier = Modifier.fillMaxWidth(),
            minHeight = 54.dp,
            onClick = { onReassignScan(reassignScanUuid, reassignTargetPhone) },
        )
    }
}

@Composable
private fun AdminBackupRestoreCard(
    isEn: Boolean,
    backupOpState: BackupOpState,
    onLaunchBackupExport: (String?) -> Unit,
    onLaunchBackupImport: (String, BackupConflictMode) -> Unit,
) {
    var importPassword by remember { mutableStateOf("") }
    val conflictModes = remember { BackupConflictMode.entries }
    var selectedConflictIdx by remember { mutableIntStateOf(0) }
    var showExportSetupDialog by remember { mutableStateOf(false) }
    var acknowledgedExportSuccess by remember { mutableStateOf<BackupOpState.ExportSuccess?>(null) }

    val activeExportSuccess = backupOpState as? BackupOpState.ExportSuccess

    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(16.dp)) {
        Text(
            text = if (isEn) "Encrypted Backup & Restore (AES-256 ZIP)" else "สำรอง & กู้คืนข้อมูล (ZIP เข้ารหัส AES-256)",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )

        val reduceMotion = rememberReducedMotion()
        AnimatedContent(
            targetState = backupOpState,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(tween(FormMotion.DURATION_TOGGLE_MS, easing = FormMotion.EaseOutStrong)) +
                        scaleIn(tween(FormMotion.DURATION_TOGGLE_MS, easing = FormMotion.EaseOutStrong), initialScale = 0.97f)) togetherWith
                        fadeOut(tween(120, easing = FormMotion.EaseOutStrong))
                }
            },
            label = "backup_op_state",
        ) { opState ->
            when (opState) {
                BackupOpState.Idle -> Unit
                is BackupOpState.InProgress -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FormWarningBanner(text = opState.messageTh)
                    FormWavyProgressBar(
                        color = FormColors.CharcoalInk,
                        trackColor = FormColors.YellowSoft,
                        strokeWidth = 4.dp,
                        wavelength = 26.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is BackupOpState.ExportSuccess -> FormWarningBanner(
                    text = "Export สำเร็จ (${opState.users} คน, ${opState.scans} ผล) · Recovery Key: ${opState.recoveryKey}",
                )
                is BackupOpState.ImportSuccess -> FormWarningBanner(
                    text = if (isEn) "Restore complete: ${opState.summary}" else "กู้คืนสำเร็จ: ${opState.summary}",
                )
                is BackupOpState.Error -> FormWarningBanner(text = opState.messageTh, icon = FormIcons.Warning)
            }
        }

        FormPrimaryButton(
            text = if (isEn) "Export Encrypted Backup (.zip)" else "ส่งออกไฟล์สำรองข้อมูล (.zip)",
            onClick = { showExportSetupDialog = true },
            icon = FormIcons.Database,
            minHeight = 62.dp,
        )

        HorizontalDivider(color = FormColors.DividerWarm)

        OutlinedTextField(
            value = importPassword,
            onValueChange = { importPassword = it },
            label = { Text(if (isEn) "Recovery Key / Password" else "กรอก Recovery Key หรือรหัสผ่านเพื่อนำเข้า") },
            colors = formOutlinedFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        FormSegmentedControl(
            options = conflictModes.map { mode -> mode.name to null },
            selectedIndex = selectedConflictIdx.coerceIn(0, conflictModes.lastIndex),
            onSelect = { selectedConflictIdx = it },
        )

        FormSecondaryButton(
            text = if (isEn) "Import Backup File" else "เลือกไฟล์สำรองเพื่อนําเข้า",
            modifier = Modifier.fillMaxWidth(),
            minHeight = 56.dp,
            onClick = {
                val mode = conflictModes.getOrNull(selectedConflictIdx) ?: BackupConflictMode.MERGE
                onLaunchBackupImport(importPassword.trim(), mode)
            },
        )
    }

    if (showExportSetupDialog) {
        AdminBackupExportSetupDialog(
            isEn = isEn,
            onDismiss = { showExportSetupDialog = false },
            onConfirmExport = { chosenPassword ->
                showExportSetupDialog = false
                onLaunchBackupExport(chosenPassword)
            },
        )
    }

    if (activeExportSuccess != null && activeExportSuccess != acknowledgedExportSuccess) {
        AdminExportKeyConfirmDialog(
            isEn = isEn,
            exportSuccess = activeExportSuccess,
            onConfirmed = { acknowledgedExportSuccess = activeExportSuccess },
        )
    }
}

@Composable
private fun AdminAuditLogCard(
    isEn: Boolean,
    auditLogs: List<AuditLogEntry>,
    dayFmt: SimpleDateFormat,
) {
    FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(16.dp)) {
        Text(
            text = if (isEn) "Audit Log (Latest ${auditLogs.size})" else "ประวัติการแก้ไขข้อมูล (${auditLogs.size} รายการล่าสุด)",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )
        if (auditLogs.isEmpty()) {
            Text(
                text = if (isEn) "No audit actions recorded yet." else "ยังไม่มีบันทึกการเปลี่ยนแปลง",
                fontSize = 14.sp,
                color = FormColors.InkMuted,
            )
        } else {
            auditLogs.forEachIndexed { idx, entry ->
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = entry.action.name,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = FormColors.CharcoalInk,
                        )
                        Text(
                            text = dayFmt.format(Date(entry.createdAtEpochMs)),
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.sp,
                            color = FormColors.InkMuted,
                        )
                    }
                    Text(
                        text = "${entry.sourceRef} -> ${entry.targetRef}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = FormColors.InkSecondary,
                    )
                }
                if (idx < auditLogs.lastIndex) {
                    HorizontalDivider(color = FormColors.DividerWarm)
                }
            }
        }
    }
}
