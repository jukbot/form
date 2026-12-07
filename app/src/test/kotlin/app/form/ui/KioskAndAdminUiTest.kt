package app.form.ui

import app.form.admin.AdminPinManager
import app.form.admin.PinStorage
import app.form.admin.PinVerifyResult
import app.form.model.AuditAction
import app.form.model.AuditLogEntry
import app.form.model.BackupConflictMode
import app.form.model.BackupPayload
import app.form.model.BackupRestoreSummary
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.KioskErrorCode
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.model.UserLookupResult
import app.form.model.UserProfile
import app.form.audio.BodyTypeEffect
import app.form.audio.BodyTypeEffectMapper
import app.form.report.ReportFileManager
import app.form.ui.admin.AdminDataHelper
import app.form.ui.admin.AdminTab
import app.form.ui.kiosk.KioskCopy
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class KioskAndAdminUiTest {

    @Test
    fun `KioskCopy covers all 15 error codes in TH and EN with E-I01 countdown flag`() {
        assertEquals(15, KioskErrorCode.entries.size)
        for (code in KioskErrorCode.entries) {
            val th = KioskCopy.errorSpec(code, isEn = false)
            val en = KioskCopy.errorSpec(code, isEn = true)
            assertEquals(code.code, th.code)
            assertEquals(code.code, en.code)
            assertTrue(th.title.isNotBlank() && th.message.isNotBlank() && th.primaryLabel.isNotBlank())
            assertTrue(en.title.isNotBlank() && en.message.isNotBlank() && en.primaryLabel.isNotBlank())
            if (code == KioskErrorCode.IDLE_TIMEOUT) {
                assertTrue(th.isCountdown)
                assertTrue(en.isCountdown)
            } else {
                assertFalse(th.isCountdown)
            }
        }
    }

    @Test
    fun `KioskCopy PDPA sections contain all 6 non-blank clauses in both languages`() {
        val th = KioskCopy.pdpaSections(isEn = false)
        val en = KioskCopy.pdpaSections(isEn = true)
        assertEquals(6, th.size)
        assertEquals(6, en.size)
        assertTrue(th.all { it.heading.isNotBlank() && it.body.isNotBlank() })
        assertTrue(en.all { it.heading.isNotBlank() && it.body.isNotBlank() })
    }

    @Test
    fun `AdminTab enum defines all 8 panels with non-blank TH and EN labels`() {
        assertEquals(8, AdminTab.entries.size)
        assertTrue(AdminTab.entries.all { it.labelTh.isNotBlank() && it.labelEn.isNotBlank() })
    }

    @Test
    fun `BodyTypeEffectMapper maps all 9 body types to ACK, AWW, or SHOCK`() {
        fun scanWith(fatPct: Double, musKg: Double) = CanonicalScan(
            scanUuid = "s",
            userUuid = "u",
            measuredAtEpochMs = 1_000L,
            localMinuteOfDay = 600,
            scanMode = ScanMode.FULL_BIA,
            sexAtScan = Gender.MALE,
            ageAtScan = 30,
            heightCmAtScan = 175,
            weightKg = 70.0,
            bmi = 22.9,
            bodyFatPct = fatPct,
            bodyFatLowPct = 10.0,
            bodyFatHighPct = 20.0,
            muscleKg = musKg,
            muscleLowKg = 28.0,
            muscleHighKg = 35.0,
        )
        // High fat (row 0): low muscle -> SHOCK, normal -> ACK, high -> ACK
        assertEquals(BodyTypeEffect.SHOCK, BodyTypeEffectMapper.effectForScan(scanWith(25.0, 25.0)))
        assertEquals(BodyTypeEffect.ACK, BodyTypeEffectMapper.effectForScan(scanWith(25.0, 31.0)))
        assertEquals(BodyTypeEffect.ACK, BodyTypeEffectMapper.effectForScan(scanWith(25.0, 38.0)))
        // Normal fat (row 1): low muscle -> SHOCK, normal -> AWW, high -> AWW
        assertEquals(BodyTypeEffect.SHOCK, BodyTypeEffectMapper.effectForScan(scanWith(15.0, 25.0)))
        assertEquals(BodyTypeEffect.AWW, BodyTypeEffectMapper.effectForScan(scanWith(15.0, 31.0)))
        assertEquals(BodyTypeEffect.AWW, BodyTypeEffectMapper.effectForScan(scanWith(15.0, 38.0)))
        // Low fat (row 2): low muscle -> SHOCK, normal -> AWW, high -> AWW
        assertEquals(BodyTypeEffect.SHOCK, BodyTypeEffectMapper.effectForScan(scanWith(8.0, 25.0)))
        assertEquals(BodyTypeEffect.AWW, BodyTypeEffectMapper.effectForScan(scanWith(8.0, 31.0)))
        assertEquals(BodyTypeEffect.AWW, BodyTypeEffectMapper.effectForScan(scanWith(8.0, 38.0)))
    }

    @Test
    fun `AdminPinManager trySilentMatch unlocks on valid 6-8 digit PIN and counts failed attempts toward lockout`() = runTest {
        val storage = object : PinStorage {
            override var saltHex: String? = null
            override var hashHex: String? = null
            override var pinLength: Int = 0
            override var failedAttempts: Int = 0
            override var lockoutUntilMs: Long = 0L
            override var lockoutLevel: Int = 0
        }
        val mgr = AdminPinManager(storage, clockMs = { 5_000_000L })
        mgr.setPin("246810")

        assertFalse(mgr.trySilentMatch("111111"))
        assertFalse(mgr.trySilentMatch("1111112"))
        assertEquals(2, storage.failedAttempts)
        assertFalse(mgr.isSessionActive())

        assertTrue(mgr.trySilentMatch("246810"))
        assertTrue(mgr.isSessionActive())
        assertEquals(0, storage.failedAttempts)
    }

    @Test
    fun `AdminDataHelper queries listRecentScansWithUsers without invoking exportBackup`() = runTest {
        var exportBackupCalls = 0
        val repo = object : ScanRepository {
            val users = listOf(
                UserProfile("u-1", "0812345678", Gender.MALE, 34, 175),
            )
            val scans = listOf(
                CanonicalScan("scn-old-111", "u-1", 1_000L, 500, ScanMode.FULL_BIA, Gender.MALE, 34, 175, 70.0, 22.9),
                CanonicalScan("scn-new-222", "missing-u", 3_000L, 510, ScanMode.WEIGHT_ONLY, Gender.FEMALE, 29, 162, 54.0, 20.6),
                CanonicalScan("scn-mid-333", "u-1", 2_000L, 520, ScanMode.FULL_BIA, Gender.MALE, 34, 175, 70.5, 23.0),
            )

            override suspend fun listRecentScansWithUsers(limit: Int, query: String): Pair<List<CanonicalScan>, List<UserProfile>> =
                scans.sortedByDescending { it.measuredAtEpochMs }.take(limit) to users

            override suspend fun exportBackup(nowEpochMs: Long): BackupPayload {
                exportBackupCalls += 1
                return BackupPayload(exportedAtEpochMs = nowEpochMs, users = users, scans = scans)
            }

            override suspend fun findUserByPhone(phoneNormalized: String): UserLookupResult? = null
            override suspend fun upsertUser(profile: UserProfile, nowEpochMs: Long) = Unit
            override suspend fun saveScan(scan: CanonicalScan, overwriteScanUuid: String?, pdfLocalPath: String?) = scan
            override suspend fun getScansForUser(userUuid: String, limit: Int): List<CanonicalScan> = emptyList()
            override suspend fun getLatestScanEpochMs(): Long? = null
            override suspend fun deleteScan(scanUuid: String, nowEpochMs: Long): Boolean = false
            override suspend fun deleteUserAndScans(userUuid: String, nowEpochMs: Long): List<String> = emptyList()
            override suspend fun deleteAllData(nowEpochMs: Long) = Unit
            override suspend fun renameOrMergePhone(oldPhoneRaw: String, newPhoneRaw: String, nowEpochMs: Long): Result<AuditAction> =
                Result.success(AuditAction.PHONE_RENAME)
            override suspend fun reassignScan(scanUuid: String, targetPhoneRaw: String, nowEpochMs: Long): Result<Unit> =
                Result.success(Unit)
            override suspend fun getAuditLogs(limit: Int): List<AuditLogEntry> = emptyList()
            override suspend fun importBackup(payload: BackupPayload, conflictMode: BackupConflictMode, nowEpochMs: Long) =
                BackupRestoreSummary(0, 0, 0, 0)
        }

        val (allRows, allUsers) = AdminDataHelper.loadRecentRows(repo, query = "")
        assertEquals(0, exportBackupCalls)
        assertEquals(1, allUsers.size)
        assertEquals(listOf("scn-new-222", "scn-mid-333", "scn-old-111"), allRows.map { it.scan.scanUuid })
        assertEquals("Guest", allRows[0].phoneMasked)
        assertEquals("08x-xxx-5678", allRows[1].phoneMasked)

        val (phoneFiltered, _) = AdminDataHelper.loadRecentRows(repo, query = "081-234")
        assertEquals(2, phoneFiltered.size)

        val (uuidFiltered, _) = AdminDataHelper.loadRecentRows(repo, query = "scnnew222")
        assertEquals(listOf("scn-new-222"), uuidFiltered.map { it.scan.scanUuid })

        val (hyphenUuidFiltered, _) = AdminDataHelper.loadRecentRows(repo, query = "scn-new-222")
        assertEquals(listOf("scn-new-222"), hyphenUuidFiltered.map { it.scan.scanUuid })
    }

    @Test
    fun `AdminPinManager 6-digit PIN set, verify, logout, and offline reset work cleanly`() {
        val storage = object : PinStorage {
            override var saltHex: String? = null
            override var hashHex: String? = null
            override var pinLength: Int = 0
            override var failedAttempts: Int = 0
            override var lockoutUntilMs: Long = 0L
            override var lockoutLevel: Int = 0
        }
        val mgr = AdminPinManager(storage, clockMs = { 5_000_000L })

        assertTrue(mgr.isDefaultPin())
        assertEquals(4, mgr.autoLoginLength())
        mgr.setPin("123456")
        assertFalse(mgr.isDefaultPin())
        assertEquals(6, mgr.autoLoginLength())
        assertEquals(PinVerifyResult.Success, mgr.verify("123456"))
        assertTrue(mgr.isSessionActive())

        mgr.logout()
        assertFalse(mgr.isSessionActive())

        mgr.resetPinOffline()
        assertTrue(mgr.isDefaultPin())
        assertEquals(4, mgr.autoLoginLength())
        assertFalse(mgr.isSessionActive())
    }

    @Test
    fun `ReportFileManager findReportFile returns existing member PDF and null otherwise`(@TempDir tmpDir: File) {
        val manager = ReportFileManager(
            reportsDir = File(tmpDir, "reports"),
            guestTmpDir = File(tmpDir, "guest"),
        )
        assertNull(manager.findReportFile("missing-uuid"))
        manager.writeReportPdf("scan-abc", "%PDF-1.4".toByteArray(), isGuest = false)
        assertNotNull(manager.findReportFile("scan-abc"))
    }
}
