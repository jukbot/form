package app.form.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.admin.AppSettings
import app.form.theme.FormColors
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormSecondaryButton
import app.form.ui.kit.FormSurfaceCard
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.formOutlinedFieldColors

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
