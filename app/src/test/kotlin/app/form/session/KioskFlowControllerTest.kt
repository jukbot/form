package app.form.session

import app.form.admin.AppSettings
import app.form.hal.BiaDevice
import app.form.hal.BiaEvent
import app.form.hal.ScaleDevice
import app.form.hal.ScaleEvent
import app.form.hal.printer.EscPosBandEncoder
import app.form.model.AuditAction
import app.form.model.AuditLogEntry
import app.form.model.BackupConflictMode
import app.form.model.BackupPayload
import app.form.model.BackupRestoreSummary
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.PhoneNormalizer
import app.form.model.RawImpedanceCache
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.model.UserLookupResult
import app.form.model.UserProfile
import app.form.report.ReportFileManager
import app.form.report.ReportPipeline
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class KioskFlowControllerTest {

    private class FakeScale : ScaleDevice {
        val stream = MutableSharedFlow<ScaleEvent>(extraBufferCapacity = 16)
        override fun events(): Flow<ScaleEvent> = stream
        override suspend fun startWeighing(): Boolean = true
        override suspend fun stopWeighing(): Boolean = true
        override suspend fun resetStandby(): Boolean = true
        override suspend fun closeForHandoff() = Unit
    }

    private class FakeBia : BiaDevice {
        val stream = MutableSharedFlow<BiaEvent>(extraBufferCapacity = 16)
        override suspend fun resetHandshake(): Boolean = true
        override fun measure(
            gender: Gender,
            heightCm: Int,
            age: Int,
            weightKg: Double,
            userUuid: String,
            measuredAtEpochMs: Long,
            localMinuteOfDay: Int,
        ): Flow<BiaEvent> = stream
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

    private class InMemRepo : ScanRepository {
        val usersByPhone = mutableMapOf<String, UserProfile>()
        val scans = mutableListOf<CanonicalScan>()

        override suspend fun findUserByPhone(phoneNormalized: String): UserLookupResult? {
            val norm = PhoneNormalizer.normalize(phoneNormalized) ?: return null
            val u = usersByPhone[norm] ?: return null
            val list = scans.filter { it.userUuid == u.userUuid }.sortedByDescending { it.measuredAtEpochMs }
            return UserLookupResult(u, PhoneNormalizer.mask(norm), list.firstOrNull()?.measuredAtEpochMs, list.size)
        }

        override suspend fun upsertUser(profile: UserProfile, nowEpochMs: Long) {
            val existing = usersByPhone.values.firstOrNull { it.userUuid == profile.userUuid }
            val merged = if (profile.pdpaAcceptedAtEpochMs == null && existing?.pdpaAcceptedAtEpochMs != null) {
                profile.copy(pdpaAcceptedAtEpochMs = existing.pdpaAcceptedAtEpochMs)
            } else {
                profile
            }
            usersByPhone[merged.phoneNormalized] = merged
        }

        override suspend fun saveScan(scan: CanonicalScan, overwriteScanUuid: String?, pdfLocalPath: String?): CanonicalScan {
            val target = if (overwriteScanUuid != null) scan.copy(scanUuid = overwriteScanUuid) else scan
            scans.removeAll { it.scanUuid == target.scanUuid }
            scans.add(target)
            return target
        }

        override suspend fun getScansForUser(userUuid: String, limit: Int): List<CanonicalScan> =
            scans.filter { it.userUuid == userUuid }.sortedByDescending { it.measuredAtEpochMs }.take(limit)

        override suspend fun listRecentScansWithUsers(limit: Int, query: String): Pair<List<CanonicalScan>, List<UserProfile>> =
            scans.sortedByDescending { it.measuredAtEpochMs }.take(limit) to usersByPhone.values.toList()

        override suspend fun getLatestScanEpochMs(): Long? = scans.maxOfOrNull { it.measuredAtEpochMs }
        override suspend fun deleteScan(scanUuid: String, nowEpochMs: Long): Boolean = scans.removeAll { it.scanUuid == scanUuid }
        override suspend fun deleteUserAndScans(userUuid: String, nowEpochMs: Long): List<String> {
            val u = usersByPhone.values.firstOrNull { it.userUuid == userUuid } ?: return emptyList()
            val uuids = scans.filter { it.userUuid == userUuid }.map { it.scanUuid }
            scans.removeAll { it.userUuid == userUuid }
            usersByPhone.remove(u.phoneNormalized)
            return uuids
        }

        override suspend fun deleteAllData(nowEpochMs: Long) {
            scans.clear(); usersByPhone.clear()
        }

        override suspend fun renameOrMergePhone(oldPhoneRaw: String, newPhoneRaw: String, nowEpochMs: Long) =
            Result.success(AuditAction.PHONE_RENAME)

        override suspend fun reassignScan(scanUuid: String, targetPhoneRaw: String, nowEpochMs: Long) = Result.success(Unit)
        override suspend fun getAuditLogs(limit: Int): List<AuditLogEntry> = emptyList()
        override suspend fun exportBackup(nowEpochMs: Long) = BackupPayload(exportedAtEpochMs = nowEpochMs, users = emptyList(), scans = emptyList())
        override suspend fun importBackup(payload: BackupPayload, conflictMode: BackupConflictMode, nowEpochMs: Long) =
            BackupRestoreSummary(0, 0, 0, 0)
    }

    private data class Fixture(
        val flow: KioskFlowController,
        val session: ScanSessionController,
        val scale: FakeScale,
        val repo: InMemRepo,
    ) {
        fun dispose() {
            flow.dispose()
            session.dispose()
        }
    }

    private fun TestScope.buildFixture(
        settings: AppSettings = AppSettings(),
        nowMs: () -> Long = { 20_000_000L },
        deletedReportsSink: MutableList<List<String>> = mutableListOf(),
    ): Fixture {
        val scale = FakeScale()
        val bia = FakeBia()
        val repo = InMemRepo()
        val dummyUsbPrinter = object : app.form.hal.ReportPrinter {
            override val name: String = "FakeUSB"
            override suspend fun isAvailable(): Boolean = false
            override suspend fun printBytes(payload: ByteArray): Result<Unit> = Result.success(Unit)
            override suspend fun closeForHandoff() = Unit
        }
        val tmpBase = File(System.getProperty("java.io.tmpdir"), "form-kiosk-flow-test")
        val pipeline = ReportPipeline(
            settingsProvider = { settings },
            renderA4WithOptions = { _, _, _, _, _ -> byteArrayOf(0x25, 0x50, 0x44, 0x46) },
            renderThermalWithOptions = { _, _, _, _, _, _ ->
                EscPosBandEncoder.EncodedJob(
                    chunks = emptyList(),
                    totalBytes = 0,
                    skippedBlankRows = 0,
                    rasterBands = 0,
                )
            },
            fileManager = ReportFileManager(File(tmpBase, "reports"), File(tmpBase, "guest_tmp")),
            previewCacheDir = File(tmpBase, "preview"),
            usbA4Printer = dummyUsbPrinter,
            printThermalJob = { Result.success(5L) },
        )
        val session = ScanSessionController(
            scaleDevice = scale,
            biaDevice = bia,
            repository = repo,
            scope = this,
            clockMs = nowMs,
        )
        session.startStandbyListening()
        val flow = KioskFlowController(
            sessionController = session,
            repository = repo,
            reportPipeline = pipeline,
            settingsProvider = { settings },
            scope = this,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clockMs = nowMs,
            historyIdleTimeoutMs = 60_000L,
            onDeleteUserReports = { deletedReportsSink.add(it) },
        )
        return Fixture(flow, session, scale, repo)
    }

    @Test
    fun `history lookup auto-clears PII after 60s inactivity and self-delete purges scans and PDFs`() = runTest {
        val deletedReports = mutableListOf<List<String>>()
        val fx = buildFixture(deletedReportsSink = deletedReports)
        val flow = fx.flow
        val repo = fx.repo
        val user = UserProfile("u-hist", "0812345678", Gender.MALE, 34, 175, pdpaAcceptedAtEpochMs = 1_000L)
        repo.upsertUser(user, 1_000L)
        repo.saveScan(CanonicalScan("scn-1", user.userUuid, 10_000L, 500, ScanMode.WEIGHT_ONLY, Gender.MALE, 34, 175, 70.0, 22.9))
        repo.saveScan(CanonicalScan("scn-2", user.userUuid, 20_000L, 500, ScanMode.WEIGHT_ONLY, Gender.MALE, 34, 175, 70.5, 23.0))

        flow.openHistoryLookup()
        assertEquals(StandbyRoute.HISTORY_PHONE, flow.flowState.value.standbyRoute)

        flow.submitHistoryPhone("081-234-5678")
        runCurrent()
        assertEquals(StandbyRoute.HISTORY_VIEW, flow.flowState.value.standbyRoute)
        assertEquals(2, flow.flowState.value.history.scansDesc.size)

        // Open detail & navigate older/newer
        flow.openHistoryDetail(0)
        assertEquals(StandbyRoute.HISTORY_DETAIL, flow.flowState.value.standbyRoute)
        flow.navigateHistoryOlder()
        assertEquals(1, flow.flowState.value.history.selectedIndex)
        flow.backFromHistoryDetail()
        assertEquals(StandbyRoute.HISTORY_VIEW, flow.flowState.value.standbyRoute)

        // 60s idle clears PII and returns HOME
        advanceTimeBy(60_500L)
        runCurrent()
        assertEquals(StandbyRoute.HOME, flow.flowState.value.standbyRoute)
        assertTrue(flow.flowState.value.history.scansDesc.isEmpty())
        assertEquals("", flow.flowState.value.history.phoneMasked)

        // Lookup again & self-delete all data
        flow.openHistoryLookup()
        flow.submitHistoryPhone("0812345678")
        runCurrent()
        flow.deleteHistoryUserData()
        runCurrent()
        assertTrue(flow.flowState.value.history.deletedBanner)
        assertNull(repo.findUserByPhone("0812345678"))
        assertEquals(setOf("scn-1", "scn-2"), deletedReports.single().toSet())
        fx.dispose()
    }

    @Test
    fun `first-time user sees PDPA once while returning member with consent skips PDPA and saves directly to DONE`() = runTest {
        val now = 20_000_000L
        val fx = buildFixture(settings = AppSettings(enable58mmPrinter = false, enableA4Printer = false), nowMs = { now })
        val flow = fx.flow
        val scale = fx.scale
        val repo = fx.repo

        // First-time user: goes SAVE_CHOICE -> PDPA_CONSENT -> DONE
        flow.startScan(ScanMode.WEIGHT_ONLY)
        flow.submitPhone("0891112222")
        runCurrent()
        flow.submitProfile(Gender.FEMALE, 29, 162)
        runCurrent()
        scale.stream.tryEmit(ScaleEvent.WeightLocked(55.0))
        runCurrent()
        assertEquals(SessionStage.RESULT, flow.sessionState.value.stage)

        flow.openSaveChoice()
        flow.chooseLocalSave(overwrite = false)
        assertEquals(ResultSubRoute.PDPA_CONSENT, flow.flowState.value.resultRoute)

        flow.acceptPdpaConsent()
        runCurrent()
        assertEquals(ResultSubRoute.DONE, flow.flowState.value.resultRoute)
        assertEquals(now, repo.findUserByPhone("0891112222")!!.profile.pdpaAcceptedAtEpochMs)

        // Returning visit (within 10 min, overwrite = true): skips PDPA and stays on DONE (no jump back to SUMMARY!)
        flow.resetToStandby()
        runCurrent()
        flow.startScan(ScanMode.WEIGHT_ONLY)
        flow.submitPhone("0891112222")
        runCurrent()
        flow.confirmExistingUser()
        runCurrent()
        scale.stream.tryEmit(ScaleEvent.WeightLocked(55.1))
        runCurrent()

        flow.openSaveChoice()
        flow.chooseLocalSave(overwrite = true)
        runCurrent()
        assertEquals(ResultSubRoute.DONE, flow.flowState.value.resultRoute)
        assertEquals(1, repo.scans.size)
        fx.dispose()
    }

    @Test
    fun `guest upgrade to already-consented member phone skips PDPA and saves directly`() = runTest {
        val fx = buildFixture(settings = AppSettings(enable58mmPrinter = true, enableA4Printer = false))
        val flow = fx.flow
        val scale = fx.scale
        val repo = fx.repo
        repo.upsertUser(UserProfile("u-consented", "0819998888", Gender.MALE, 31, 174, pdpaAcceptedAtEpochMs = 5_000L), 5_000L)

        flow.startScan(ScanMode.WEIGHT_ONLY)
        flow.selectGuestMode()
        flow.submitProfile(Gender.MALE, 31, 174)
        runCurrent()
        scale.stream.tryEmit(ScaleEvent.WeightLocked(72.0))
        runCurrent()

        flow.openSaveChoice()
        flow.chooseLocalSave(overwrite = false)
        assertEquals(ResultSubRoute.GUEST_SAVE_PHONE, flow.flowState.value.resultRoute)

        flow.submitGuestSavePhone("081-999-8888")
        runCurrent()
        // Printer enabled -> skips PDPA straight to PRINT_PICK!
        assertEquals(ResultSubRoute.PRINT_PICK, flow.flowState.value.resultRoute)
        assertTrue(flow.uiState.value.isSaved)
        assertEquals(1, repo.getScansForUser("u-consented").size)

        // Print 58mm -> wait briefly for Dispatchers.IO print job to complete -> DONE
        flow.pickPrint58mm()
        val deadline = System.currentTimeMillis() + 2_000L
        while (flow.flowState.value.resultRoute != ResultSubRoute.DONE && System.currentTimeMillis() < deadline) {
            runCurrent()
            Thread.sleep(10)
        }
        assertEquals(ResultSubRoute.DONE, flow.flowState.value.resultRoute)
        assertFalse(flow.flowState.value.printSummaryText.isNullOrBlank())
        fx.dispose()
    }
}
