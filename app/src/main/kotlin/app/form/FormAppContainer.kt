package app.form

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import app.form.admin.AdminPinManager
import app.form.admin.AppSettingsStore
import app.form.admin.DeviceHardwareInfo
import app.form.admin.PortOwnerApp
import app.form.admin.SharedPrefsPinStorage
import app.form.audio.FormSoundManager
import app.form.audio.MeasureMusic
import app.form.data.FormDatabase
import app.form.data.RoomScanRepository
import app.form.hal.bia.Bmh05108Device
import app.form.hal.printer.EscPos58mmPrinter
import app.form.hal.printer.UsbIppA4Printer
import app.form.hal.scale.A70ScaleDevice
import app.form.power.BoardWatchdogController
import app.form.report.A4PdfReportRenderer
import app.form.report.ReportFileManager
import app.form.report.ReportPipeline
import app.form.report.Thermal58mmReportRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Process-wide dependency graph pinned to `applicationContext` so singletons,
 * SQLCipher DB, UART drivers, audio pools, and font caches never leak Activity instances.
 */
class FormAppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsStore = AppSettingsStore(appContext)
    val adminPinManager = AdminPinManager(SharedPrefsPinStorage(appContext))

    val reportFileManager = ReportFileManager(
        reportsDir = File(appContext.filesDir, "reports"),
        guestTmpDir = File(appContext.cacheDir, "guest_tmp"),
    )

    private val databaseLazy = lazy { FormDatabase.create(appContext) }
    val database: FormDatabase by databaseLazy
    val repository: RoomScanRepository by lazy {
        RoomScanRepository(
            db = database,
            onDeleteScanReports = { scanUuids -> reportFileManager.deleteReports(scanUuids) },
            onDeleteAllReports = { reportFileManager.deleteAllReports() },
        )
    }
    val a4Renderer = A4PdfReportRenderer(appContext)
    val thermalRenderer = Thermal58mmReportRenderer(appContext)

    private val stopLeka: () -> Unit = {
        val am = appContext.getSystemService(ActivityManager::class.java)
        am?.killBackgroundProcesses(LEKA_PACKAGE)
    }

    private val initialSettingsSnapshot = settingsStore.load()

    val scaleDevice = A70ScaleDevice(
        portPath = initialSettingsSnapshot.effectiveScalePort,
        beforeOpen = stopLeka,
    )
    val biaDevice = Bmh05108Device(
        portPath = initialSettingsSnapshot.effectiveBiaPort,
        beforeOpen = stopLeka,
    )
    val thermalPrinter = EscPos58mmPrinter(
        portPath = initialSettingsSnapshot.effectiveThermalPort,
        beforeOpen = stopLeka,
    )
    val usbA4Printer = UsbIppA4Printer(context = appContext)
    val music = MeasureMusic(appContext)
    val soundManager = FormSoundManager(appContext) { settingsStore.load() }
    val boardWatchdog = BoardWatchdogController.createDefault(
        context = appContext,
        isReleaseBuild = !BuildConfig.DEBUG,
        scope = backgroundScope,
    )

    init {
        val initial = settingsStore.load()
        applyPrinterLockFromSettings()
        music.setVolume(initial.audioVolumePct / 100f)
        boardWatchdog.updatePolicy(
            enabled = initial.hardwareWatchdogEnabled,
            isFormOwner = initial.preferredOwner == PortOwnerApp.FORM,
        )
        // Reactive settings propagation: any settingsStore.save/update automatically syncs
        // USB printer lock, audio volume/BGM, and board hardware watchdog policy.
        backgroundScope.launch {
            settingsStore.settings.collect { s ->
                usbA4Printer.setLockedDevice(s.lockedUsbVendorId, s.lockedUsbProductId)
                music.setVolume(s.audioVolumePct / 100f)
                if (!s.bgmEnabled) {
                    music.stop()
                }
                boardWatchdog.updatePolicy(
                    enabled = s.hardwareWatchdogEnabled,
                    isFormOwner = s.preferredOwner == PortOwnerApp.FORM,
                )
                scaleDevice.updatePortPath(s.effectiveScalePort)
                biaDevice.updatePortPath(s.effectiveBiaPort)
                thermalPrinter.updatePortPath(s.effectiveThermalPort)
            }
        }
        // Warm SQLCipher + Keystore off the main thread so cold start stays responsive.
        backgroundScope.launch {
            try {
                database
            } catch (_: Throwable) {
            }
        }
    }

    fun applyPrinterLockFromSettings() {
        val s = settingsStore.load()
        usbA4Printer.setLockedDevice(s.lockedUsbVendorId, s.lockedUsbProductId)
    }

    fun createReportPipeline(
        onAndroidPrintManagerFallback: ((jobTitle: String, pdfFile: File) -> Boolean)? = null,
    ): ReportPipeline = ReportPipeline(
        settingsProvider = { settingsStore.load() },
        renderA4WithOptions = { scan, phone, history, guidance, options ->
            a4Renderer.render(
                scan = scan,
                phoneNormalized = phone,
                historyDesc = history,
                guidance = guidance,
                options = options,
            )
        },
        renderThermalWithOptions = { scan, phone, history, guidance, options, isGuest ->
            thermalRenderer.render(
                scan = scan,
                phoneNormalized = phone,
                historyDesc = history,
                guidance = guidance,
                options = options,
                isGuest = isGuest,
            )
        },
        fileManager = reportFileManager,
        previewCacheDir = File(appContext.cacheDir, "pdf_preview"),
        usbA4Printer = usbA4Printer,
        printThermalJob = { job -> thermalPrinter.printEncodedJob(job) },
        onAndroidPrintManagerFallback = onAndroidPrintManagerFallback,
        firmwareVersionProvider = { biaDevice.cachedFirmwareVersion },
    )

    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            backgroundScope.launch {
                reportFileManager.cleanupGuestTmp()
                reportFileManager.evictLruIfBelowCap()
                if (databaseLazy.isInitialized()) {
                    database.shrinkMemory()
                }
            }
        }
    }

    suspend fun closeAllHardwareForHandoff() {
        scaleDevice.closeForHandoff()
        biaDevice.closeForHandoff()
        thermalPrinter.closeForHandoff()
        usbA4Printer.closeForHandoff()
    }

    companion object {
        const val LEKA_PACKAGE = "yzhua.guanggao"
    }
}
