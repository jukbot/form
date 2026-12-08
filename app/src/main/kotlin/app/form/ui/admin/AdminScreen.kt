package app.form.ui.admin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.BuildConfig
import app.form.admin.AdminController
import app.form.admin.AdminPinManager
import app.form.admin.AppSettings
import app.form.admin.BackupOpState
import app.form.admin.PinVerifyResult
import app.form.audio.LocalFormSound
import app.form.power.BoardWatchdogStatus
import app.form.power.LockTaskStatus
import app.form.power.PowerStatus
import app.form.theme.FormColors
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormIcons
import app.form.ui.kit.FormMotion
import app.form.ui.kit.FormNumericKeypad
import app.form.ui.kit.FormPrimaryButton
import app.form.ui.kit.FormWarningBanner
import app.form.ui.kit.KeypadMode
import app.form.ui.kit.rememberReducedMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AdminViewMode {
    PIN_GATE,
    CHANGE_PIN,
    CONSOLE,
}

@Composable
fun AdminScreen(
    controller: AdminController,
    settings: AppSettings,
    standingOnScale: Boolean,
    liveWeightKgFlow: StateFlow<Double>,
    powerStatusFlow: StateFlow<PowerStatus>,
    backupOpState: BackupOpState,
    lastCrashLog: String?,
    hostIntents: AdminHostIntents,
    modifier: Modifier = Modifier,
    adminTouchTick: Long = 0L,
    boardWatchdogStatusFlow: StateFlow<BoardWatchdogStatus> = remember {
        MutableStateFlow(BoardWatchdogStatus(isReleaseBuild = !BuildConfig.DEBUG))
    },
    lockTaskStatusFlow: StateFlow<LockTaskStatus> = remember {
        MutableStateFlow(LockTaskStatus())
    },
) {
    val adminPinManager = controller.adminPinManager
    val isEn = settings.isEnglish
    val sound = LocalFormSound.current
    val reduceMotion = rememberReducedMotion()
    var pinUnlocked by remember { mutableStateOf(adminPinManager.isSessionActive()) }
    var activeTab by remember { mutableStateOf(AdminTab.DATA) }
    var showChangePinScreen by remember { mutableStateOf(false) }

    // Return to Kiosk home automatically after 3 minutes of inactivity anywhere in Admin.
    LaunchedEffect(pinUnlocked, adminTouchTick) {
        val timeoutMs = if (pinUnlocked) {
            adminPinManager.remainingSessionMs().coerceAtLeast(1_000L)
        } else {
            AdminPinManager.SESSION_TIMEOUT_MS
        }
        delay(timeoutMs)
        if (pinUnlocked) {
            adminPinManager.logout()
            showChangePinScreen = false
            pinUnlocked = false
        }
        hostIntents.onExitToKiosk()
    }

    val viewMode = when {
        !pinUnlocked -> AdminViewMode.PIN_GATE
        showChangePinScreen -> AdminViewMode.CHANGE_PIN
        else -> AdminViewMode.CONSOLE
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FormColors.CreamBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FormColors.CharcoalInk)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(FormColors.YellowPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FormIcons.Admin, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(22.dp))
                }
                Column {
                    Text(
                        text = if (isEn) "Admin Panel" else "จัดการเครื่อง (Admin)",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.SurfaceWhite,
                    )
                    Text(
                        text = when (viewMode) {
                            AdminViewMode.PIN_GATE -> if (isEn) "PIN Locked" else "รอใส่รหัส PIN"
                            AdminViewMode.CHANGE_PIN -> if (isEn) "Change Admin PIN" else "เปลี่ยนรหัส PIN"
                            AdminViewMode.CONSOLE -> if (isEn) activeTab.labelEn else activeTab.labelTh
                        },
                        fontSize = 13.sp,
                        color = FormColors.OnDarkSecondary,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(FormColors.YellowPrimary)
                        .clickable {
                            sound.playButtonTap()
                            controller.updateSettings(settings.copy(languageCode = if (isEn) "th" else "en"))
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isEn) "TH" else "EN",
                        fontFamily = SpaceGrotesk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormColors.CharcoalInk,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(FormColors.SurfaceWhite)
                        .clickable {
                            sound.playButtonTap()
                            adminPinManager.logout()
                            hostIntents.onExitToKiosk()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FormIcons.ExitDoor,
                        contentDescription = if (isEn) "Exit to Kiosk" else "ออกจากหน้าผู้ดูแล",
                        tint = FormColors.CharcoalInk,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        AnimatedContent(
            targetState = viewMode,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                FormMotion.directionalSlideSpec(
                    reduceMotion = reduceMotion,
                    forward = targetState.ordinal >= initialState.ordinal,
                    slideDivisor = 16,
                )
            },
            label = "admin_mode_transition",
        ) { mode ->
            when (mode) {
                AdminViewMode.PIN_GATE -> AdminPinGateContent(
                    isEn = isEn,
                    adminPinManager = adminPinManager,
                    onUnlocked = { pinUnlocked = true },
                )

                AdminViewMode.CHANGE_PIN -> AdminChangePinScreen(
                    isEn = isEn,
                    adminPinManager = adminPinManager,
                    onDoneBack = { showChangePinScreen = false },
                    modifier = Modifier.fillMaxSize(),
                )

                AdminViewMode.CONSOLE -> Column(modifier = Modifier.fillMaxSize()) {
                    // 4x2 Admin Navigation Grid without numeric prefixes, bold icon + label filling each tile.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FormColors.CreamSoft)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AdminTab.entries.chunked(4).forEach { rowTabs ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowTabs.forEach { tab ->
                                    val selected = tab == activeTab
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(56.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) FormColors.YellowPrimary else FormColors.SurfaceWhite)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.2.dp,
                                                color = if (selected) FormColors.CharcoalInk else FormColors.YellowBorder,
                                                shape = RoundedCornerShape(14.dp),
                                            )
                                            .clickable {
                                                sound.playButtonTap()
                                                activeTab = tab
                                            }
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            tint = FormColors.CharcoalInk,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            text = if (isEn) tab.labelEn else tab.labelTh,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = FormColors.CharcoalInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = activeTab,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        transitionSpec = {
                            if (reduceMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(tween(150, easing = FormMotion.EaseOutStrong)) togetherWith
                                    fadeOut(tween(110, easing = FormMotion.EaseOutStrong))
                            }
                        },
                        label = "admin_tab_transition",
                    ) { currentTab ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                        ) {
                            when (currentTab) {
                                AdminTab.CLOUD -> AdminCloudTab(
                                    isEn = isEn,
                                    settings = settings,
                                    onUpdateSettings = controller::updateSettings,
                                )
                                AdminTab.DATA -> AdminDataTab(
                                    isEn = isEn,
                                    controller = controller,
                                    settings = settings,
                                    backupOpState = backupOpState,
                                    onLaunchBackupExport = hostIntents.onLaunchBackupExport,
                                    onLaunchBackupImport = hostIntents.onLaunchBackupImport,
                                )
                                AdminTab.UNITS -> AdminUnitsTab(
                                    isEn = isEn,
                                    settings = settings,
                                    onUpdateSettings = controller::updateSettings,
                                )
                                AdminTab.LANG -> AdminLanguageTab(
                                    isEn = isEn,
                                    settings = settings,
                                    onUpdateSettings = controller::updateSettings,
                                )
                                AdminTab.AUDIO -> AdminAudioTab(
                                    isEn = isEn,
                                    settings = settings,
                                    onUpdateSettings = controller::updateSettings,
                                    onAudioVolumePreview = controller::previewAudioVolume,
                                    onTestAudioPulse = controller::testAudioPulse,
                                )
                                AdminTab.PRINT -> AdminPrintTab(
                                    isEn = isEn,
                                    settings = settings,
                                    controller = controller,
                                    onRequestUsbPermission = hostIntents.onRequestUsbPermission,
                                )
                                AdminTab.RESET -> AdminResetTab(
                                    isEn = isEn,
                                    settings = settings,
                                    onUpdateSettings = controller::updateSettings,
                                    onResetDefaults = controller::resetSettingsToDefault,
                                    onLockAdmin = {
                                        adminPinManager.logout()
                                        pinUnlocked = false
                                    },
                                )
                                AdminTab.DEVICE -> {
                                    val liveWeightKg by liveWeightKgFlow.collectAsState()
                                    val powerStatus by powerStatusFlow.collectAsState()
                                    val boardWatchdogStatus by boardWatchdogStatusFlow.collectAsState()
                                    val lockTaskStatus by lockTaskStatusFlow.collectAsState()
                                    AdminDeviceTab(
                                        isEn = isEn,
                                        controller = controller,
                                        settings = settings,
                                        standingOnScale = standingOnScale,
                                        liveWeightKg = liveWeightKg,
                                        powerStatus = powerStatus,
                                        boardWatchdogStatus = boardWatchdogStatus,
                                        lockTaskStatus = lockTaskStatus,
                                        lastCrashLog = lastCrashLog,
                                        hostIntents = hostIntents,
                                        onOpenChangePin = { showChangePinScreen = true },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminPinGateContent(
    isEn: Boolean,
    adminPinManager: AdminPinManager,
    onUnlocked: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sound = LocalFormSound.current
    val isDefaultPin = remember { adminPinManager.isDefaultPin() }
    var pinDigits by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    val autoLoginLen = remember(isDefaultPin) { adminPinManager.autoLoginLength() }
    var lockoutRemainingSec by rememberLockoutCountdownSec(adminPinManager)

    fun verifyExplicitly(candidate: String) {
        if (isVerifying || lockoutRemainingSec > 0) return
        isVerifying = true
        feedback = null
        scope.launch {
            val res = adminPinManager.verifyAsync(candidate)
            isVerifying = false
            when (res) {
                PinVerifyResult.Success -> {
                    feedback = null
                    lockoutRemainingSec = 0
                    onUnlocked()
                }
                is PinVerifyResult.Invalid -> {
                    sound.playUserError()
                    pinDigits = ""
                    feedback = if (isEn) {
                        "Incorrect PIN (${res.attemptsRemaining} attempts remaining)"
                    } else {
                        "รหัส PIN ไม่ถูกต้อง (เหลือโอกาสอีก ${res.attemptsRemaining} ครั้ง)"
                    }
                }
                is PinVerifyResult.LockedOut -> {
                    sound.playUserError()
                    pinDigits = ""
                    lockoutRemainingSec = ((res.remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                    feedback = null
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(FormIcons.Lock, contentDescription = null, tint = FormColors.CharcoalInk, modifier = Modifier.size(44.dp))
        Text(
            text = if (isEn) "Enter Admin PIN (6–8 digits)" else "ใส่รหัสผ่านผู้ดูแล (6–8 หลัก)",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = FormColors.CharcoalInk,
        )

        if (isDefaultPin) {
            FormWarningBanner(
                text = if (isEn) {
                    "Default PIN is 0000. Change it in Device settings."
                } else {
                    "รหัสเริ่มต้นคือ 0000 แนะนำเปลี่ยนรหัสผ่านในหน้า อุปกรณ์"
                },
            )
        }

        AdminPinDotsCard(digitCount = pinDigits.length)

        if (lockoutRemainingSec > 0) {
            val mmss = String.format(Locale.US, "%02d:%02d", lockoutRemainingSec / 60, lockoutRemainingSec % 60)
            FormWarningBanner(
                text = if (isEn) "Too many wrong attempts. Try again in $mmss" else "ใส่รหัสผิดครบ 5 ครั้ง ล็อกชั่วคราวเหลือเวลา $mmss",
                icon = FormIcons.Warning,
            )
        } else {
            feedback?.let { msg ->
                FormWarningBanner(text = msg, icon = FormIcons.Warning)
            }
        }

        FormNumericKeypad(
            mode = KeypadMode.PIN,
            clearLabel = if (isEn) "Clear" else "ล้าง",
            backspaceActive = pinDigits.isNotEmpty(),
            onDigit = { ch ->
                if (!isVerifying && lockoutRemainingSec == 0 && pinDigits.length < 8) {
                    val next = pinDigits + ch
                    pinDigits = next
                    feedback = null
                    if (next.length == autoLoginLen) {
                        verifyExplicitly(next)
                    }
                }
            },
            onBackspace = {
                if (!isVerifying && pinDigits.isNotEmpty()) {
                    pinDigits = pinDigits.dropLast(1)
                }
            },
            onClearOrConfirm = {
                if (!isVerifying) {
                    pinDigits = ""
                    feedback = null
                }
            },
        )

        FormPrimaryButton(
            text = when {
                isVerifying && isEn -> "Verifying PIN..."
                isVerifying -> "กำลังตรวจสอบ PIN..."
                isEn -> "Unlock Admin"
                else -> "ยืนยันปลดล็อก"
            },
            enabled = lockoutRemainingSec == 0 && pinDigits.length in 4..8,
            loading = isVerifying,
            onClick = { verifyExplicitly(pinDigits) },
            icon = FormIcons.Check,
            minHeight = 68.dp,
        )

        Spacer(Modifier.weight(1f))

        Text(
            text = "FORM v${BuildConfig.VERSION_NAME}",
            fontFamily = SpaceGrotesk,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = FormColors.InkMuted,
        )
    }
}
