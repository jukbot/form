package app.form

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.print.PrintManager
import android.provider.Settings
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import app.form.admin.AdminController
import app.form.admin.AppSettings
import app.form.admin.BackupTransferController
import app.form.admin.DefaultAdminPrinterDiagnostics
import app.form.audio.LocalFormSound
import app.form.harness.HardwareHarnessScreen
import app.form.model.BackupConflictMode
import app.form.model.ScanHistoryRules
import app.form.power.IdlePowerController
import app.form.power.KioskSystemController
import app.form.power.KioskWatchdog
import app.form.power.LockTaskController
import app.form.power.LockTaskStatus
import app.form.report.PdfFilePrintAdapter
import app.form.report.ReportPipeline
import app.form.session.ScanSessionController
import app.form.session.SessionSoundEvent
import app.form.theme.FormColors
import app.form.theme.FormTheme
import app.form.ui.LaunchMicroAnimation
import app.form.ui.SafeRecoveryScreen
import app.form.ui.admin.AdminHostIntents
import app.form.ui.admin.AdminScreen
import app.form.ui.kiosk.KioskRootScreen
import app.form.ui.kit.FormMotion
import app.form.ui.kit.rememberReducedMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private enum class AppSurface {
    KIOSK,
    ADMIN,
    HARNESS,
    SAFE_RECOVERY,
}

class MainActivity : ComponentActivity() {

    private lateinit var container: FormAppContainer
    private lateinit var powerController: IdlePowerController
    private lateinit var sessionController: ScanSessionController
    private lateinit var kioskFlowController: app.form.session.KioskFlowController
    private lateinit var adminController: AdminController
    private lateinit var backupController: BackupTransferController
    private lateinit var reportPipeline: ReportPipeline

    private var lastCrashLog by mutableStateOf<String?>(null)
    private val lockTaskStatusFlow = MutableStateFlow(LockTaskStatus())
    @Volatile
    private var currentSurface = AppSurface.KIOSK
    private var adminTouchTick by mutableLongStateOf(0L)

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) {
            backupController.clearPendingExport()
        } else {
            backupController.executeExport { contentResolver.openOutputStream(uri) }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            backupController.clearPendingImport()
        } else {
            backupController.executeImport { contentResolver.openInputStream(uri) }
        }
    }

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_USB_PERMISSION) {
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                Toast.makeText(
                    context,
                    if (granted) "USB Printer permission granted" else "USB Printer permission denied",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeActivityCount.incrementAndGet()
        enableImmersiveKioskMode()

        container = (application as FormApplication).container
        lastCrashLog = KioskWatchdog.readLastCrash(this)
        val startInSafeRecovery = KioskWatchdog.isSafeRecoveryRequired(this)
        val recentCrashCount = KioskWatchdog.recentCrashCount(this)

        val initialSettings = container.settingsStore.load()
        container.music.setVolume(initialSettings.audioVolumePct / 100f)

        powerController = IdlePowerController(
            activity = this,
            scope = lifecycleScope,
            isPersonStanding = {
                ::sessionController.isInitialized &&
                    (sessionController.state.value.standingOnScale || sessionController.liveWeightKg.value >= 1.0)
            },
        )
        powerController.start(initialSettings)
        lifecycleScope.launch {
            container.settingsStore.settings.collect { updated ->
                powerController.updateConfig(updated)
                syncLockTaskState(updated)
            }
        }

        reportPipeline = container.createReportPipeline(
            onAndroidPrintManagerFallback = { jobTitle, pdfFile ->
                launchAndroidPrintManager(jobTitle, pdfFile)
            },
        )

        sessionController = ScanSessionController(
            scaleDevice = container.scaleDevice,
            biaDevice = container.biaDevice,
            repository = container.repository,
            scope = lifecycleScope,
            onMusicActiveChanged = { active ->
                container.music.setChannelActive("session", active && container.settingsStore.load().bgmEnabled)
            },
            onSoundEvent = { event -> handleSessionSoundEvent(event) },
            onStandbyReset = {
                lifecycleScope.launch(Dispatchers.IO) {
                    container.reportFileManager.cleanupGuestTmp()
                    reportPipeline.clearPreviewCache()
                }
            },
            shouldAutoReconnectScale = {
                container.settingsStore.load().preferredOwner == app.form.admin.PortOwnerApp.FORM
            },
        )
        container.scaleDevice.canAutoRecover = {
            val st = sessionController.state.value
            st.stage == app.form.session.SessionStage.STANDBY &&
                !st.standingOnScale &&
                sessionController.liveWeightKg.value < 1.0
        }

        backupController = BackupTransferController(
            repository = container.repository,
            cacheDir = cacheDir,
            scope = lifecycleScope,
            onUserError = { container.soundManager.playUserError() },
            onSystemError = { container.soundManager.playSystemError() },
        )

        kioskFlowController = app.form.session.KioskFlowController(
            sessionController = sessionController,
            repository = container.repository,
            reportPipeline = reportPipeline,
            settingsProvider = { container.settingsStore.load() },
            scope = lifecycleScope,
            onUserActivity = { reason -> powerController.onUserActivity(reason) },
            onSoundEvent = { event -> handleSessionSoundEvent(event) },
            onMeasureFinishedSound = { container.soundManager.playMeasureFinished() },
        )

        adminController = AdminController(
            adminPinManager = container.adminPinManager,
            repository = container.repository,
            reportPipeline = reportPipeline,
            scaleDevice = container.scaleDevice,
            biaDevice = container.biaDevice,
            printerDiagnostics = DefaultAdminPrinterDiagnostics(
                thermalPrinter = container.thermalPrinter,
                usbA4Printer = container.usbA4Printer,
            ),
            settingsProvider = { container.settingsStore.load() },
            saveSettings = { updated -> container.settingsStore.save(updated) },
            scope = lifecycleScope,
            sound = container.soundManager,
            buildTimeMs = BuildConfig.BUILD_TIME_MS,
        )

        ContextCompat.registerReceiver(
            this,
            usbPermissionReceiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        lifecycleScope.launch(Dispatchers.IO) {
            container.reportFileManager.cleanupGuestTmp()
        }

        if (!startInSafeRecovery && initialSettings.preferredOwner == app.form.admin.PortOwnerApp.FORM) {
            lifecycleScope.launch(Dispatchers.IO) {
                delay(800L)
                val now = System.currentTimeMillis()
                val latestScan = runCatching { container.repository.getLatestScanEpochMs() }.getOrNull()
                if (!ScanHistoryRules.isClockSuspicious(now, BuildConfig.BUILD_TIME_MS, latestScan)) {
                    try {
                        container.scaleDevice.syncRtc(now)
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        setContent {
            val backupState by backupController.state.collectAsState()
            val settings by container.settingsStore.settings.collectAsState()
            var surface by remember {
                mutableStateOf(if (startInSafeRecovery) AppSurface.SAFE_RECOVERY else AppSurface.KIOSK)
            }
            LaunchedEffect(surface) {
                currentSurface = surface
                if (surface == AppSurface.KIOSK) {
                    backupController.resetState()
                }
                syncLockTaskState()
            }

            // Enforce 5-minute inactivity timeout in Hardware Harness so debug tools never stay open unattended.
            LaunchedEffect(surface, adminTouchTick) {
                if (surface == AppSurface.HARNESS) {
                    delay(5L * 60_000L)
                    container.adminPinManager.logout()
                    backupController.resetState()
                    surface = AppSurface.KIOSK
                }
            }

            val launchExport: (String?) -> Unit = { customPassword ->
                val filename = backupController.prepareExport(customPassword)
                if (filename != null) {
                    lockTaskStatusFlow.value = LockTaskController.stopLockTaskIfActive(this@MainActivity)
                    exportBackupLauncher.launch(filename)
                }
            }

            val launchImport: (String, BackupConflictMode) -> Unit = { password, mode ->
                if (backupController.prepareImport(password, mode)) {
                    lockTaskStatusFlow.value = LockTaskController.stopLockTaskIfActive(this@MainActivity)
                    importBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                }
            }

            val adminHostIntents = remember {
                AdminHostIntents(
                    onClearLastCrash = {
                        KioskWatchdog.clearLastCrash(this@MainActivity)
                        lastCrashLog = null
                    },
                    onRequestUsbPermission = { requestUsbPrinterPermission() },
                    onSwitchToForm = { switchToFormAndClaimPorts() },
                    onSwitchToLeka = { switchToLekaCleanly() },
                    onLaunchBackupExport = launchExport,
                    onLaunchBackupImport = launchImport,
                    onOpenAndroidSettings = { openAndroidSettings() },
                    onOpenHardwareHarness = { surface = AppSurface.HARNESS },
                    onExitToKiosk = { surface = AppSurface.KIOSK },
                    onExitToAndroid = { exitToAndroidCleanly() },
                    onPreviewAudioVolume = { pct -> container.music.setVolume(pct / 100f) },
                    onTestAudioPulse = { _ ->
                        val cur = container.settingsStore.load()
                        container.music.setVolume(cur.audioVolumePct / 100f)
                        if (cur.bgmEnabled) {
                            container.music.setChannelActive("admin_test", true)
                            try {
                                delay(1_400L)
                            } finally {
                                container.music.setChannelActive("admin_test", false)
                            }
                        }
                    },
                    onForcePowerTier = { tier, reason -> powerController.forceTier(tier, reason) },
                    onWakeDisplay = { reason -> powerController.onUserActivity(reason) },
                    onRequestDeviceOwner = { provisionDeviceOwnerViaRoot() },
                    onRefreshLockTaskStatus = { refreshLockTaskStatus() },
                )
            }

            val reduceMotion = rememberReducedMotion()
            CompositionLocalProvider(LocalFormSound provides container.soundManager) {
                FormTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = surface,
                            transitionSpec = {
                                if (reduceMotion) {
                                    fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                                } else {
                                    fadeIn(tween(180, easing = FormMotion.EaseOutStrong)) togetherWith
                                        fadeOut(tween(140, easing = FormMotion.EaseOutStrong))
                                }
                            },
                            label = "app_surface_transition",
                        ) { activeSurface ->
                            when (activeSurface) {
                                AppSurface.KIOSK -> KioskRootScreen(
                                    flowController = kioskFlowController,
                                    settings = settings,
                                    isEn = settings.isEnglish,
                                    onToggleLang = {
                                        powerController.onUserActivity("Toggle language")
                                        sessionController.touchActivity()
                                        container.settingsStore.save(
                                            settings.copy(languageCode = if (settings.isEnglish) "th" else "en"),
                                        )
                                    },
                                    onOpenAdmin = {
                                        powerController.onUserActivity("Admin secret tap")
                                        surface = AppSurface.ADMIN
                                    },
                                )

                                AppSurface.ADMIN -> {
                                    val sessionSt by sessionController.state.collectAsState()
                                    AdminScreen(
                                        controller = adminController,
                                        settings = settings,
                                        standingOnScale = sessionSt.standingOnScale,
                                        liveWeightKgFlow = sessionController.liveWeightKg,
                                        powerStatusFlow = powerController.status,
                                        boardWatchdogStatusFlow = container.boardWatchdog.status,
                                        lockTaskStatusFlow = lockTaskStatusFlow,
                                        backupOpState = backupState,
                                        lastCrashLog = lastCrashLog,
                                        hostIntents = adminHostIntents,
                                        adminTouchTick = adminTouchTick,
                                    )
                                }

                                AppSurface.HARNESS -> Column(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(FormColors.CharcoalInk)
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(FormColors.YellowPrimary)
                                                .clickable {
                                                    container.soundManager.playButtonTap()
                                                    surface = AppSurface.KIOSK
                                                }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = "← Kiosk Home",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = FormColors.CharcoalInk,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(FormColors.SurfaceWhite)
                                                .clickable {
                                                    container.soundManager.playButtonTap()
                                                    surface = AppSurface.ADMIN
                                                }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = "Admin",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = FormColors.CharcoalInk,
                                            )
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Text(
                                            text = "Hardware Harness",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = FormColors.OnDarkSecondary,
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        HardwareHarnessScreen(
                                            scaleDevice = container.scaleDevice,
                                            biaDevice = container.biaDevice,
                                            thermalPrinter = container.thermalPrinter,
                                            usbA4Printer = container.usbA4Printer,
                                            powerController = powerController,
                                            settings = settings,
                                            sessionController = sessionController,
                                            reportPipeline = reportPipeline,
                                            onRequestUsbPermission = { requestUsbPrinterPermission() },
                                            onSwitchToLeka = { switchToLekaCleanly() },
                                            music = container.music,
                                        )
                                    }
                                }

                                AppSurface.SAFE_RECOVERY -> SafeRecoveryScreen(
                                    isEn = settings.isEnglish,
                                    adminPinManager = container.adminPinManager,
                                    recentCrashCount = recentCrashCount,
                                    lastCrashLog = lastCrashLog,
                                    backupOpState = backupState,
                                    onRetryKiosk = {
                                        KioskWatchdog.clearSafeRecovery(this@MainActivity)
                                        container.adminPinManager.logout()
                                        backupController.resetState()
                                        surface = AppSurface.KIOSK
                                    },
                                    onExportBackup = { launchExport(null) },
                                    onOpenAndroidSettings = { openAndroidSettings() },
                                    onClearCrashLog = {
                                        KioskWatchdog.clearLastCrash(this@MainActivity)
                                        lastCrashLog = null
                                    },
                                )
                            }
                        }
                        if (!startInSafeRecovery) {
                            LaunchMicroAnimation(isEn = settings.isEnglish)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveKioskMode()
        isActivityActive = true
        container.boardWatchdog.setForegroundActive(true)
        syncLockTaskState()
        if (currentSurface != AppSurface.SAFE_RECOVERY &&
            container.settingsStore.load().preferredOwner == app.form.admin.PortOwnerApp.FORM
        ) {
            sessionController.startStandbyListening()
        }
    }

    override fun onPause() {
        isActivityActive = false
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveKioskMode()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            powerController.onUserActivity("Touch")
            if (::sessionController.isInitialized) {
                sessionController.touchActivity()
            }
            if (currentSurface == AppSurface.ADMIN || currentSurface == AppSurface.HARNESS) {
                adminTouchTick += 1L
                container.adminPinManager.touchSession()
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onStop() {
        super.onStop()
        container.boardWatchdog.setForegroundActive(false)
        container.music.stop()
        container.soundManager.stopEffect()
        container.soundManager.stopVoiceOver()
    }

    override fun onDestroy() {
        super.onDestroy()
        val remainingActivities = activeActivityCount.decrementAndGet()
        backupController.resetState()
        unregisterReceiver(usbPermissionReceiver)
        adminController.dispose()
        kioskFlowController.dispose()
        sessionController.dispose()
        powerController.release()
        container.music.stop()
        container.soundManager.stopEffect()
        container.soundManager.stopVoiceOver()
        if (isFinishing && remainingActivities <= 0) {
            container.boardWatchdog.disarmForShutdown()
            // Close hardware FDs on an uncancelled IO scope because lifecycleScope is cancelled in onDestroy.
            // Guarded by remainingActivities <= 0 so a finishing old MainActivity instance never rips
            // /dev/ttyS9 out from under a newly created replacement MainActivity in the same process.
            CoroutineScope(Dispatchers.IO).launch {
                container.closeAllHardwareForHandoff()
            }
        }
    }

    private fun handleSessionSoundEvent(event: SessionSoundEvent) {
        when (event) {
            SessionSoundEvent.WeightLocked -> container.soundManager.playMeasureFinished()
            is SessionSoundEvent.ScanCompleted -> container.soundManager.playScanResultSequence(event.scan)
            is SessionSoundEvent.KioskError -> container.soundManager.playKioskErrorCode(event.code)
            SessionSoundEvent.UserError -> container.soundManager.playUserError()
            SessionSoundEvent.HardwareError -> container.soundManager.playHardwareError()
            SessionSoundEvent.SystemError -> container.soundManager.playSystemError()
        }
    }

    private fun launchAndroidPrintManager(jobTitle: String, pdfFile: File): Boolean = runCatching {
        val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
        val trigger: () -> Unit = {
            lockTaskStatusFlow.value = LockTaskController.stopLockTaskIfActive(this)
            pm.print(jobTitle, PdfFilePrintAdapter(pdfFile, jobTitle), null)
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            trigger()
        } else {
            runOnUiThread {
                try {
                    trigger()
                } catch (_: Throwable) {
                }
            }
        }
        true
    }.getOrDefault(false)

    private fun requestUsbPrinterPermission() {
        val usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        val device = container.usbA4Printer.findFirstIppDevice()
        if (device == null) {
            container.soundManager.playHardwareError()
            Toast.makeText(this, "No IPP-over-USB printer attached", Toast.LENGTH_SHORT).show()
            return
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pi = PendingIntent.getBroadcast(
            this,
            0,
            Intent(ACTION_USB_PERMISSION).setPackage(packageName),
            flags,
        )
        usbManager.requestPermission(device, pi)
    }

    private suspend fun switchToFormAndClaimPorts(): String {
        val result = KioskSystemController.switchToFormAndClaimPorts(
            context = applicationContext,
            container = container,
            onPortsReady = {
                if (::sessionController.isInitialized) {
                    sessionController.restartStandbyListening()
                }
            },
        )
        withContext(Dispatchers.Main) {
            syncLockTaskState()
        }
        return result.summaryText
    }

    private fun switchToLekaCleanly() {
        lifecycleScope.launch {
            lockTaskStatusFlow.value = LockTaskController.stopLockTaskIfActive(this@MainActivity)
            KioskSystemController.switchToLekaCleanly(container, applicationContext)
            val launchIntent = packageManager.getLaunchIntentForPackage(LEKA_PACKAGE)
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                container.soundManager.playSystemError()
                Toast.makeText(
                    this@MainActivity,
                    "LEKA ($LEKA_PACKAGE) is disabled or not installed",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun openAndroidSettings() {
        lockTaskStatusFlow.value = LockTaskController.stopLockTaskIfActive(this)
        runCatching {
            startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            Toast.makeText(this, "Cannot open Android Settings", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exitToAndroidCleanly() {
        container.boardWatchdog.disarmForShutdown()
        container.settingsStore.update { it.copy(lockTaskModeEnabled = false) }
        LockTaskController.clearPersistentHomeIfDeviceOwner(this)
        lockTaskStatusFlow.value = LockTaskController.stopLockTaskIfActive(this)
        runCatching {
            startActivity(LockTaskController.buildExitToAndroidIntent(this))
        }.onFailure {
            openAndroidSettings()
        }
    }

    private suspend fun provisionDeviceOwnerViaRoot(): app.form.power.DeviceOwnerProvisionResult {
        val result = LockTaskController.provisionDeviceOwnerViaRoot(this)
        refreshLockTaskStatus()
        return result
    }

    private fun refreshLockTaskStatus(): LockTaskStatus {
        LockTaskController.configureLockTaskIfDeviceOwner(this)
        syncLockTaskState()
        return lockTaskStatusFlow.value
    }

    private fun syncLockTaskState(settings: AppSettings = container.settingsStore.load()) {
        val shouldLock = settings.lockTaskModeEnabled &&
            settings.preferredOwner == app.form.admin.PortOwnerApp.FORM &&
            currentSurface != AppSurface.SAFE_RECOVERY
        lockTaskStatusFlow.value = LockTaskController.applyLockTaskPolicy(this, enabled = shouldLock)
    }

    private fun enableImmersiveKioskMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    companion object {
        @Volatile
        var isActivityActive: Boolean = false
            private set

        private val activeActivityCount = AtomicInteger(0)

        private const val ACTION_USB_PERMISSION = "app.form.kiosk.USB_PERMISSION"
        private const val LEKA_PACKAGE = FormAppContainer.LEKA_PACKAGE
    }
}
