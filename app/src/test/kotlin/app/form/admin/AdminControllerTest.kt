package app.form.admin

import app.form.hal.BiaDevice
import app.form.hal.BiaEvent
import app.form.hal.BiaPhase
import app.form.hal.ScaleDevice
import app.form.hal.ScaleEvent
import app.form.model.AuditAction
import app.form.model.AuditLogEntry
import app.form.model.BackupConflictMode
import app.form.model.BackupPayload
import app.form.model.BackupRestoreSummary
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.RawImpedanceCache
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.model.UserLookupResult
import app.form.model.UserProfile
import app.form.report.ReportFileManager
import app.form.report.ReportPrintCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class AdminControllerTest {

    private class FakePinStorage : PinStorage {
        override var saltHex: String? = null
        override var hashHex: String? = null
        override var failedAttempts: Int = 0
        override var lockoutUntilMs: Long = 0L
        override var lockoutLevel: Int = 0
        override var pinLength: Int = 4
    }

    private class FakeScale : ScaleDevice {
        var tareCalls = 0
        var rtcSyncedAt: Long? = null
        override fun events(): Flow<ScaleEvent> = emptyFlow()
        override suspend fun startWeighing(): Boolean = true
        override suspend fun stopWeighing(): Boolean = true
        override suspend fun resetStandby(): Boolean {
            tareCalls++
            return true
        }
        override suspend fun syncRtc(epochMs: Long, timeZone: TimeZone): Boolean {
            rtcSyncedAt = epochMs
            return true
        }
        override suspend fun closeForHandoff() = Unit
    }

    private class FakeBia(private val fw: String = "V2.1.0") : BiaDevice {
        override suspend fun resetHandshake(): Boolean = true
        override suspend fun queryFirmwareVersion(): String = fw
        override fun measure(
            gender: Gender,
            heightCm: Int,
            age: Int,
            weightKg: Double,
            userUuid: String,
            measuredAtEpochMs: Long,
            localMinuteOfDay: Int,
        ): Flow<BiaEvent> = flow {
            emit(BiaEvent.Status(BiaPhase.MEASURING_20KHZ, 20, "Measuring..."))
            emit(
                BiaEvent.Completed(
                    scan = CanonicalScan("scn-test", userUuid, measuredAtEpochMs, localMinuteOfDay, ScanMode.FULL_BIA, gender, age, heightCm, weightKg, 22.0),
                    impedance = RawImpedanceCache(weightKg, ByteArray(10), ByteArray(10)),
                ),
            )
        }
        override suspend fun recalculateOnChip(
            userUuid: String,
            gender: Gender,
            heightCm: Int,
            age: Int,
            cache: RawImpedanceCache,
            measuredAtEpochMs: Long,
            localMinuteOfDay: Int,
            scanUuid: String,
        ): CanonicalScan? = null
        override suspend fun closeForHandoff() = Unit
    }

    private class FakePrinterDiag : AdminPrinterDiagnostics {
        var thermalAvailable = true
        var usbPrinters = listOf(AdminUsbPrinterItem("/dev/bus/usb/001", "HP LaserJet", 0x03F0, 0x1234, true))
        override suspend fun isThermalAvailable(): Boolean = thermalAvailable
        override suspend fun printThermalDiagnosticPattern(): Result<Long> = Result.success(420L)
        override fun discoverUsbPrinters(): List<AdminUsbPrinterItem> = usbPrinters
        override suspend fun probeUsbIpp(): Result<String> = Result.success("IPP HTTP/1.1 200 OK · PDF=true")
    }

    private class StubRepo : ScanRepository {
        val scans = mutableMapOf<String, CanonicalScan>()
        override suspend fun findUserByPhone(phoneNormalized: String): UserLookupResult? = null
        override suspend fun upsertUser(profile: UserProfile, nowEpochMs: Long) = Unit
        override suspend fun saveScan(scan: CanonicalScan, overwriteScanUuid: String?, pdfLocalPath: String?): CanonicalScan {
            scans[scan.scanUuid] = scan
            return scan
        }
        override suspend fun getScansForUser(userUuid: String, limit: Int): List<CanonicalScan> = emptyList()
        override suspend fun listRecentScansWithUsers(limit: Int, query: String): Pair<List<CanonicalScan>, List<UserProfile>> =
            scans.values.toList() to emptyList()
        override suspend fun getLatestScanEpochMs(): Long? = scans.values.maxOfOrNull { it.measuredAtEpochMs }
        override suspend fun deleteScan(scanUuid: String, nowEpochMs: Long): Boolean = scans.remove(scanUuid) != null
        override suspend fun deleteUserAndScans(userUuid: String, nowEpochMs: Long): List<String> = emptyList()
        override suspend fun deleteAllData(nowEpochMs: Long) { scans.clear() }
        override suspend fun renameOrMergePhone(oldPhoneRaw: String, newPhoneRaw: String, nowEpochMs: Long): Result<AuditAction> =
            Result.success(AuditAction.PHONE_RENAME)
        override suspend fun reassignScan(scanUuid: String, targetPhoneRaw: String, nowEpochMs: Long): Result<Unit> =
            Result.success(Unit)
        override suspend fun getAuditLogs(limit: Int): List<AuditLogEntry> = emptyList()
        override suspend fun exportBackup(nowEpochMs: Long): BackupPayload = BackupPayload(
            exportedAtEpochMs = nowEpochMs,
            users = emptyList(),
            scans = emptyList(),
            auditLogs = emptyList(),
        )
        override suspend fun importBackup(payload: BackupPayload, conflictMode: BackupConflictMode, nowEpochMs: Long): BackupRestoreSummary =
            BackupRestoreSummary(0, 0, 0, 0)
    }

    @Test
    fun `AdminController probes hardware, runs electrode test, validates LAN host, and deletes scans with PDFs`(
        @TempDir tmpDir: File,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var settings = AppSettings()
        val scale = FakeScale()
        val bia = FakeBia(fw = "V2.4.1")
        val printerDiag = FakePrinterDiag()
        val repo = StubRepo()
        val fileMgr = ReportFileManager(File(tmpDir, "reports"), File(tmpDir, "guest_tmp"))
        val printCoord = ReportPrintCoordinator(
            settingsProvider = { settings },
            renderA4Pdf = { _, _, _, _, _, _ -> byteArrayOf(1, 2, 3) },
            renderThermal58mm = { _, _, _, _, _, _ -> throw UnsupportedOperationException() },
            savePdfArtifact = { id, bytes, guest -> fileMgr.writeReportPdf(id, bytes, guest) },
            usbA4Printer = object : app.form.hal.ReportPrinter {
                override val name: String = "StubUSB"
                override suspend fun isAvailable(): Boolean = false
                override suspend fun printBytes(payload: ByteArray): Result<Unit> = Result.success(Unit)
                override suspend fun closeForHandoff() = Unit
            },
            printThermalJob = { Result.success(100L) },
        )
        val controller = AdminController(
            adminPinManager = AdminPinManager(FakePinStorage()),
            repository = repo,
            printCoordinator = printCoord,
            reportFileManager = fileMgr,
            scaleDevice = scale,
            biaDevice = bia,
            printerDiagnostics = printerDiag,
            settingsProvider = { settings },
            saveSettings = { settings = it },
            scope = this,
            ioDispatcher = dispatcher,
            clockMs = { 1_800_000_000_000L },
            buildTimeMs = 1_700_000_000_000L,
        )

        // 1. Device probe auto-detects thermal, USB printers, and BMH firmware & persists FW to settings
        controller.refreshDeviceProbe()
        advanceUntilIdle()
        assertEquals(true, controller.state.value.thermalReady)
        assertEquals(1, controller.state.value.usbPrinters.size)
        assertEquals("V2.4.1", controller.state.value.detectedBmhFw)
        assertEquals("V2.4.1", settings.bmhFirmwareVersion)

        // 2. Electrode self-test transitions to PASS
        controller.runElectrodeSelfTest(liveWeightKg = 68.0, isEn = true)
        advanceUntilIdle()
        assertEquals(ElectrodeTestState.PASS, controller.state.value.electrodeStatus)
        assertFalse(controller.state.value.selfTestRunning)

        // 3. Invalid LAN host rejected; valid IPv4 saved
        controller.saveLanHost("http://192.168.1.50/ipp", isEn = true)
        assertEquals("", settings.lanA4Host)
        controller.saveLanHost("192.168.1.50", isEn = true)
        assertEquals("192.168.1.50", settings.lanA4Host)

        // 4. RTC sync writes current clock when healthy
        controller.runRtcSync(isEn = true)
        advanceUntilIdle()
        assertEquals(1_800_000_000_000L, scale.rtcSyncedAt)

        // 5. Batch scan delete delegates cleanly to repository (which owns atomic DB + PDF cleanup)
        val scan = CanonicalScan("scn-del-1", "u1", 1_750_000_000_000L, 600, ScanMode.WEIGHT_ONLY, Gender.MALE, 30, 175, 70.0, 22.9)
        repo.saveScan(scan)

        val deleted = controller.deleteScansWithReports(listOf("scn-del-1"))
        assertEquals(1, deleted)
        assertTrue(repo.scans.isEmpty())

        controller.dispose()
    }
}
