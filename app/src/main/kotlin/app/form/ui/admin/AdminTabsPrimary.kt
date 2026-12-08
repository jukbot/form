package app.form.ui.admin

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.form.admin.AdminController
import app.form.admin.AppSettings
import app.form.admin.BackupCryptoManager
import app.form.admin.BackupOpState
import app.form.audio.LocalFormSound
import app.form.model.AuditLogEntry
import app.form.model.BackupConflictMode
import app.form.model.UnitFormatter
import app.form.model.UnitSystem
import app.form.theme.FormColors
import app.form.theme.FormNumericTypography
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormPdfPreviewPane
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

/**
 * Admin Tabs 01 (Cloud status), 02 (Encrypted SQLCipher Data & Backup), 03 (Units), 04 (Language).
 */
@Composable
fun AdminCloudTab(
    isEn: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
) {
    var endpointDraft by remember(settings.r2Endpoint) { mutableStateOf(settings.r2Endpoint) }
    var bucketDraft by remember(settings.r2Bucket) { mutableStateOf(settings.r2Bucket) }
    var publicDomainDraft by remember(settings.r2PublicDomain) { mutableStateOf(settings.r2PublicDomain) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }
    var syncActionNotice by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(FormIcons.Cloud, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            settings.isCloudR2Connected && isEn -> "Cloudflare R2 Connected"
                            settings.isCloudR2Connected -> "เชื่อมต่อ Cloudflare R2 แล้ว"
                            isEn -> "Offline Mode (Cloudflare R2 Not Connected)"
                            else -> "โหมดออฟไลน์สมบูรณ์ (ยังไม่เชื่อม Cloudflare R2)"
                        },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = if (settings.isCloudR2Connected) {
                            "Bucket: ${settings.r2Bucket}"
                        } else if (isEn) {
                            "Cloud upload & QR code are hidden until R2 is connected"
                        } else {
                            "ซ่อนปุ่มอัปโหลด Cloud + QR Code จนกว่าจะเชื่อม Cloudflare R2"
                        },
                        fontSize = 14.sp,
                        color = FormColors.InkSecondary,
                    )
                }
            }

            FormWarningBanner(
                text = if (settings.isCloudR2Connected) {
                    if (isEn) {
                        "Cloudflare R2 config saved. User data cloud sync will follow in the next rollout."
                    } else {
                        "บันทึกการตั้งค่า Cloudflare R2 แล้ว ระบบซิงค์ข้อมูลผู้ใช้ขึ้น Cloud จะตามมาในขั้นถัดไป"
                    }
                } else if (isEn) {
                    "All member profiles and scan histories stay strictly inside encrypted SQLCipher storage on this kiosk."
                } else {
                    "ข้อมูลสมาชิกและผลสแกนทั้งหมดถูกเก็บแบบเข้ารหัส SQLCipher ภายในเครื่องนี้เท่านั้น ไม่มีการส่งออกอินเทอร์เน็ต"
                },
            )

            OutlinedTextField(
                value = endpointDraft,
                onValueChange = {
                    endpointDraft = it
                    feedbackMsg = null
                },
                label = { Text(if (isEn) "Cloudflare R2 Endpoint" else "Cloudflare R2 Endpoint (S3 API URL)") },
                placeholder = { Text("https://<account_id>.r2.cloudflarestorage.com") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = bucketDraft,
                onValueChange = {
                    bucketDraft = it
                    feedbackMsg = null
                },
                label = { Text(if (isEn) "R2 Bucket Name" else "ชื่อ R2 Bucket") },
                placeholder = { Text("form-kiosk-reports") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = publicDomainDraft,
                onValueChange = {
                    publicDomainDraft = it
                    feedbackMsg = null
                },
                label = { Text(if (isEn) "R2 Public URL / Custom Domain (optional)" else "Public URL / Custom Domain สำหรับ QR (ถ้ามี)") },
                placeholder = { Text("https://reports.yourdomain.com") },
                colors = formOutlinedFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            feedbackMsg?.let { msg ->
                Text(
                    text = msg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (settings.isCloudR2Connected) FormColors.SuccessGreen else FormColors.Danger,
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FormPrimaryButton(
                    text = if (settings.isCloudR2Connected) {
                        if (isEn) "Update R2 Connection" else "บันทึกการเชื่อม Cloudflare R2"
                    } else if (isEn) {
                        "Connect Cloudflare R2"
                    } else {
                        "เชื่อมต่อ Cloudflare R2"
                    },
                    modifier = Modifier.weight(1f),
                    minHeight = 56.dp,
                    onClick = {
                        val ep = endpointDraft.trim()
                        val bkt = bucketDraft.trim()
                        val pub = publicDomainDraft.trim()
                        if (ep.isEmpty() || bkt.isEmpty()) {
                            feedbackMsg = if (isEn) {
                                "Enter both R2 Endpoint and Bucket Name."
                            } else {
                                "กรุณากรอก R2 Endpoint และชื่อ Bucket ให้ครบ"
                            }
                        } else {
                            onUpdateSettings(
                                settings.copy(
                                    r2Endpoint = ep,
                                    r2Bucket = bkt,
                                    r2PublicDomain = pub,
                                    r2Connected = true,
                                ),
                            )
                            feedbackMsg = if (isEn) "Cloudflare R2 connected." else "เชื่อมต่อ Cloudflare R2 เรียบร้อย"
                        }
                    },
                )
                if (settings.r2Connected) {
                    FormSecondaryButton(
                        text = if (isEn) "Disconnect R2" else "ตัดการเชื่อม",
                        minHeight = 56.dp,
                        onClick = {
                            onUpdateSettings(settings.copy(r2Connected = false))
                            syncActionNotice = null
                            feedbackMsg = if (isEn) {
                                "R2 disconnected · Cloud upload & QR hidden."
                            } else {
                                "ตัดการเชื่อม R2 แล้ว · ซ่อนปุ่ม Cloud + QR"
                            }
                        },
                    )
                }
            }
        }

        // Hidden whenever Cloudflare R2 is not connected; user cloud sync will follow R2 integration.
        if (settings.isCloudR2Connected) {
            FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
                Text(
                    text = if (isEn) "Cloud Upload & QR Code" else "อัปโหลดผลขึ้น Cloud + QR Code",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
                Text(
                    text = if (isEn) {
                        "A4 PDF and 58mm thermal slips now include the QR block. Automated member sync to R2 arrives in the next update."
                    } else {
                        "เปิดแสดงบล็อก QR บนใบรายงาน A4 และสลิป 58mm แล้ว ระบบซิงค์ข้อมูลผู้ใช้ขึ้น Cloudflare R2 อัตโนมัติจะอัปเดตตามหลัง"
                    },
                    fontSize = 14.sp,
                    color = FormColors.InkSecondary,
                )
                FormSecondaryButton(
                    text = if (isEn) "Upload Results to Cloud + QR" else "อัปโหลดผลขึ้น Cloud + สร้าง QR Code",
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 56.dp,
                    onClick = {
                        syncActionNotice = if (isEn) {
                            "R2 target ready (${settings.r2Bucket}) · User data cloud sync worker will follow after R2 setup."
                        } else {
                            "พร้อมส่งไป Bucket ${settings.r2Bucket} · ฟีเจอร์ซิงค์ข้อมูลผู้ใช้ขึ้น Cloud จะตามมาหลังเชื่อม R2"
                        }
                    },
                )
                syncActionNotice?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 13.sp,
                        color = FormColors.CharcoalInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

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
private fun AdminBackupExportSetupDialog(
    isEn: Boolean,
    onDismiss: () -> Unit,
    onConfirmExport: (String) -> Unit,
) {
    val sound = LocalFormSound.current
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = Auto Recovery Key, 1 = Custom Password
    var autoKey by remember { mutableStateOf(BackupCryptoManager.generateRecoveryKey()) }
    var customPassword by remember { mutableStateOf("") }
    var customConfirm by remember { mutableStateOf("") }

    val trimmedCustom = customPassword.trim()
    val customError = when {
        modeIdx != 1 -> null
        trimmedCustom.isEmpty() -> null
        trimmedCustom.length < 6 -> if (isEn) "Password must be at least 6 characters" else "รหัสผ่านต้องมีอย่างน้อย 6 ตัวอักษร"
        customConfirm.isNotEmpty() && trimmedCustom != customConfirm.trim() -> if (isEn) "Passwords do not match" else "รหัสผ่านทั้งสองช่องไม่ตรงกัน"
        else -> null
    }
    val canProceed = when (modeIdx) {
        0 -> autoKey.length >= 6
        else -> trimmedCustom.length >= 6 && trimmedCustom == customConfirm.trim()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FormSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(20.dp),
            borderStroke = BorderStroke(2.dp, FormColors.CharcoalInk),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Lock,
                    contentDescription = null,
                    tint = FormColors.CharcoalInk,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = if (isEn) "Backup Encryption Key" else "ตั้งรหัสผ่านไฟล์สำรองข้อมูล (.zip)",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            FormSegmentedControl(
                options = if (isEn) {
                    listOf("Auto Key" to null, "Custom Password" to null)
                } else {
                    listOf("สุ่มคีย์อัตโนมัติ" to null, "ตั้งรหัสผ่านเอง" to null)
                },
                selectedIndex = modeIdx,
                onSelect = {
                    sound.playButtonTap()
                    modeIdx = it
                },
            )

            if (modeIdx == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(FormColors.YellowSoft)
                        .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (isEn) "Generated Recovery Key" else "Recovery Key ที่ระบบสุ่มให้",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.InkSecondary,
                    )
                    Text(
                        text = autoKey,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }
                FormSecondaryButton(
                    text = if (isEn) "Generate New Key" else "สุ่มคีย์ใหม่",
                    icon = FormIcons.Reset,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp,
                    onClick = { autoKey = BackupCryptoManager.generateRecoveryKey() },
                )
            } else {
                OutlinedTextField(
                    value = customPassword,
                    onValueChange = { customPassword = it },
                    label = { Text(if (isEn) "Backup password (min 6 chars)" else "ตั้งรหัสผ่านไฟล์ Backup (อย่างน้อย 6 ตัว)") },
                    colors = formOutlinedFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customConfirm,
                    onValueChange = { customConfirm = it },
                    label = { Text(if (isEn) "Confirm password" else "ยืนยันรหัสผ่านอีกครั้ง") },
                    colors = formOutlinedFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                customError?.let { err ->
                    Text(
                        text = err,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FormColors.Danger,
                    )
                }
            }

            Text(
                text = if (isEn) {
                    "This password encrypts the .zip file (AES-256) and is NOT stored on the kiosk."
                } else {
                    "รหัสผ่านนี้ใช้เข้ารหัสไฟล์ .zip แบบ AES-256 และจะไม่ถูกบันทึกไว้ในเครื่อง กรุณาจดหรือจำไว้ใช้ตอนนำเข้า"
                },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = FormColors.InkMuted,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FormSecondaryButton(
                    text = if (isEn) "Cancel" else "ยกเลิก",
                    modifier = Modifier.weight(0.9f),
                    minHeight = 54.dp,
                    onClick = onDismiss,
                )
                FormPrimaryButton(
                    text = if (isEn) "Export (.zip)" else "เลือกที่เก็บ & ส่งออก",
                    enabled = canProceed,
                    icon = FormIcons.Database,
                    modifier = Modifier.weight(1.3f),
                    minHeight = 54.dp,
                    onClick = {
                        val chosen = if (modeIdx == 0) autoKey else trimmedCustom
                        onConfirmExport(chosen)
                    },
                )
            }
        }
    }
}

@Composable
private fun AdminExportKeyConfirmDialog(
    isEn: Boolean,
    exportSuccess: BackupOpState.ExportSuccess,
    onConfirmed: () -> Unit,
) {
    val sound = LocalFormSound.current
    var savedChecked by remember(exportSuccess) { mutableStateOf(false) }

    LaunchedEffect(exportSuccess) {
        sound.playMeasureFinished()
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        FormSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(20.dp),
            borderStroke = BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = FormIcons.Check,
                    contentDescription = null,
                    tint = FormColors.SuccessGreen,
                    modifier = Modifier.size(28.dp),
                )
                Column {
                    Text(
                        text = if (isEn) "Backup Exported!" else "ส่งออกไฟล์สำรองข้อมูลสำเร็จ!",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(
                        text = if (isEn) {
                            "${exportSuccess.users} users · ${exportSuccess.scans} scans"
                        } else {
                            "${exportSuccess.users} สมาชิก · ${exportSuccess.scans} ผลสแกน"
                        },
                        fontSize = 14.sp,
                        color = FormColors.InkSecondary,
                    )
                }
            }

            FormWarningBanner(
                text = if (isEn) {
                    "Take a photo or write down this Recovery Key now. The kiosk does NOT save this key — without it, this backup .zip cannot be restored."
                } else {
                    "กรุณาถ่ายรูปหรือจดรหัสผ่านนี้เก็บไว้ทันที ระบบไม่ได้บันทึกรหัสนี้ลงเครื่อง หากทำหายจะไม่สามารถเปิดไฟล์ .zip นี้ได้"
                },
                icon = FormIcons.Warning,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FormColors.YellowSoft)
                    .border(2.dp, FormColors.CharcoalInk, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = if (isEn) "RECOVERY KEY / BACKUP PASSWORD" else "RECOVERY KEY / รหัสผ่านไฟล์สำรอง",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.InkSecondary,
                )
                Text(
                    text = exportSuccess.recoveryKey,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = FormColors.CharcoalInk,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FormColors.CreamSoft)
                    .border(1.2.dp, FormColors.YellowBorder, RoundedCornerShape(14.dp))
                    .clickable {
                        sound.playButtonTap()
                        savedChecked = !savedChecked
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = savedChecked,
                    onCheckedChange = {
                        sound.playButtonTap()
                        savedChecked = it
                    },
                )
                Text(
                    text = if (isEn) {
                        "I have written down or photographed this key."
                    } else {
                        "ฉันได้จดหรือถ่ายรูปรหัสผ่านนี้เก็บไว้เรียบร้อยแล้ว"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FormColors.CharcoalInk,
                )
            }

            FormPrimaryButton(
                text = if (isEn) "Confirm & Close" else "ยืนยันและปิดหน้าต่าง",
                enabled = savedChecked,
                icon = FormIcons.Check,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 58.dp,
                onClick = onConfirmed,
            )
        }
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

@Composable
private fun AdminPdfPreviewDialog(
    row: AdminScanRow,
    settings: AppSettings,
    isEn: Boolean,
    controller: AdminController,
    onDismiss: () -> Unit,
) {
    var selectedPage by remember(row.scan.scanUuid) { mutableIntStateOf(0) }
    var pageCount by remember(row.scan.scanUuid) { mutableIntStateOf(1) }
    var bitmap by remember(row.scan.scanUuid) { mutableStateOf<Bitmap?>(null) }
    var sourceLabel by remember(row.scan.scanUuid) { mutableStateOf("") }
    var errMsg by remember(row.scan.scanUuid) { mutableStateOf<String?>(null) }

    LaunchedEffect(
        row.scan.scanUuid,
        selectedPage,
        settings.a4ColorMode,
        settings.unitSystem,
        settings.isCloudR2Connected,
        settings.gymHeaderLabel,
        settings.kioskCodeTag,
        isEn,
    ) {
        errMsg = null
        controller.renderAdminPreviewPage(
            scan = row.scan,
            phoneNormalized = row.phoneNormalized.takeUnless { it == "Guest" },
            pageIndex = selectedPage,
            isEn = isEn,
        ).fold(
            onSuccess = { pageRes ->
                sourceLabel = pageRes.sourceLabel
                pageCount = pageRes.rendered.pageCount
                if (selectedPage >= pageRes.rendered.pageCount) selectedPage = 0
                bitmap = pageRes.rendered.bitmap
            },
            onFailure = { e -> errMsg = e.message },
        )
    }

    // Do not call Bitmap.recycle() synchronously in DisposableEffect: Android RenderThread may still
    // draw the previous frame's ImageBitmap texture. Clearing state lets ART native GC collect safely.
    DisposableEffect(Unit) {
        onDispose {
            bitmap = null
            controller.clearPreviewCacheAsync()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FormSurfaceCard(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            cornerRadius = 24.dp,
            padding = PaddingValues(16.dp),
            borderStroke = BorderStroke(2.5.dp, FormColors.CharcoalInk),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${row.phoneMasked} · ${UnitFormatter.formatWeight(row.scan.weightKg, settings.unitSystem)}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                    Text(sourceLabel, fontSize = 12.sp, color = FormColors.InkMuted)
                }
                FormSecondaryButton(
                    text = if (isEn) "Close" else "ปิด",
                    onClick = onDismiss,
                    minHeight = 44.dp,
                )
            }
            FormPdfPreviewPane(
                isEn = isEn,
                pageCount = pageCount,
                selectedPage = selectedPage,
                onSelectPage = { selectedPage = it },
                bitmap = bitmap,
                errorMessage = errMsg,
                loadingText = if (isEn) "Rendering PDF..." else "กำลังเปิดไฟล์ PDF...",
            )
        }
    }
}

@Composable
fun AdminUnitsTab(
    isEn: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Display Measurement Units" else "หน่วยวัดที่แสดงบนจอและรายงาน",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            UnitOptionRow(
                title = if (isEn) "Metric (kg / cm)" else "เมตริก (kg / cm)",
                preview = "${UnitFormatter.formatWeight(68.4, UnitSystem.METRIC)} · ${UnitFormatter.formatHeight(172, UnitSystem.METRIC)}",
                selected = settings.unitSystem == UnitSystem.METRIC,
                onClick = { onUpdateSettings(settings.copy(unitSystem = UnitSystem.METRIC)) },
            )
            UnitOptionRow(
                title = if (isEn) "Imperial (lb / ft-in)" else "อิมพีเรียล (lb / ft-in)",
                preview = "${UnitFormatter.formatWeight(68.4, UnitSystem.IMPERIAL)} · ${UnitFormatter.formatHeight(172, UnitSystem.IMPERIAL)}",
                selected = settings.unitSystem == UnitSystem.IMPERIAL,
                onClick = { onUpdateSettings(settings.copy(unitSystem = UnitSystem.IMPERIAL)) },
            )
        }
    }
}

@Composable
fun AdminLanguageTab(
    isEn: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormSurfaceCard(cornerRadius = 22.dp, padding = PaddingValues(18.dp)) {
            Text(
                text = if (isEn) "Default Kiosk Language" else "ภาษาเริ่มต้นของเครื่อง Kiosk",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = FormColors.CharcoalInk,
            )
            UnitOptionRow(
                title = "ภาษาไทย (Thai Default)",
                preview = "เช็กร่างกายใน 45 วินาที · PDPA ไทย พ.ศ. 2562",
                selected = !settings.isEnglish,
                onClick = { onUpdateSettings(settings.copy(languageCode = "th")) },
            )
            UnitOptionRow(
                title = "English (International)",
                preview = "Body check in 45 seconds · English kiosk prompts",
                selected = settings.isEnglish,
                onClick = { onUpdateSettings(settings.copy(languageCode = "en")) },
            )
        }
    }
}

@Composable
private fun UnitOptionRow(
    title: String,
    preview: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val sound = LocalFormSound.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) FormColors.YellowPrimary else FormColors.CreamSoft)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) FormColors.CharcoalInk else FormColors.YellowBorder, RoundedCornerShape(18.dp))
            .clickable {
                sound.playButtonTap()
                onClick()
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = FormColors.CharcoalInk)
            Text(preview, fontFamily = SpaceGrotesk, fontSize = 14.sp, color = FormColors.InkSecondary)
        }
        if (selected) {
            Icon(FormIcons.Check, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(26.dp))
        }
    }
}
