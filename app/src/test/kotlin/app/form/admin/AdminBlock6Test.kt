package app.form.admin

import app.form.model.AuditAction
import app.form.model.AuditLogEntry
import app.form.model.BackupConflictMode
import app.form.model.BackupPayload
import app.form.model.BackupRestoreSummary
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.model.UserLookupResult
import app.form.model.UserProfile
import app.form.power.KioskSystemController
import app.form.power.KioskWatchdog
import app.form.power.ShellExecutor
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class AdminBlock6Test {

    private class FakePinStorage : PinStorage {
        override var saltHex: String? = null
        override var hashHex: String? = null
        override var pinLength: Int = 0
        override var failedAttempts: Int = 0
        override var lockoutUntilMs: Long = 0L
        override var lockoutLevel: Int = 0
    }

    private class FakeScanRepository(
        private val initialPayload: BackupPayload,
    ) : ScanRepository {
        var importedPayload: BackupPayload? = null
        override suspend fun findUserByPhone(phoneNormalized: String): UserLookupResult? = null
        override suspend fun upsertUser(profile: UserProfile, nowEpochMs: Long) {}
        override suspend fun saveScan(scan: CanonicalScan, overwriteScanUuid: String?, pdfLocalPath: String?) = scan
        override suspend fun getScansForUser(userUuid: String, limit: Int): List<CanonicalScan> = emptyList()
        override suspend fun listRecentScansWithUsers(limit: Int, query: String): Pair<List<CanonicalScan>, List<UserProfile>> =
            initialPayload.scans.sortedByDescending { it.measuredAtEpochMs }.take(limit) to initialPayload.users
        override suspend fun getLatestScanEpochMs(): Long? = null
        override suspend fun deleteScan(scanUuid: String, nowEpochMs: Long): Boolean = false
        override suspend fun deleteUserAndScans(userUuid: String, nowEpochMs: Long): List<String> = emptyList()
        override suspend fun deleteAllData(nowEpochMs: Long) {}
        override suspend fun renameOrMergePhone(oldPhoneRaw: String, newPhoneRaw: String, nowEpochMs: Long) =
            Result.success(AuditAction.PHONE_RENAME)
        override suspend fun reassignScan(scanUuid: String, targetPhoneRaw: String, nowEpochMs: Long) = Result.success(Unit)
        override suspend fun getAuditLogs(limit: Int): List<AuditLogEntry> = emptyList()
        override suspend fun exportBackup(nowEpochMs: Long): BackupPayload = initialPayload
        override suspend fun importBackup(
            payload: BackupPayload,
            conflictMode: BackupConflictMode,
            nowEpochMs: Long,
        ): BackupRestoreSummary {
            importedPayload = payload
            return BackupRestoreSummary(
                usersImported = payload.users.size,
                usersMerged = 0,
                usersSkipped = 0,
                scansImported = payload.scans.size,
            )
        }
    }

    @Test
    fun `AppSettings defaults disable both 58mm and A4 printers`() {
        val defaults = AppSettings()
        assertFalse(defaults.enable58mmPrinter)
        assertFalse(defaults.autoPrint58mm)
        assertFalse(defaults.enableA4Printer)
        assertFalse(defaults.autoPrintA4)
        assertEquals(60, defaults.dimTimeoutSec)
        assertEquals(50, defaults.dimBrightnessPct)
        assertEquals(null, defaults.lockedUsbVendorId)
        assertEquals(null, defaults.lockedUsbProductId)
        assertTrue(defaults.nightScheduleEnabled)
        assertEquals(22, defaults.nightStartHour)
        assertEquals(6, defaults.nightEndHour)
        assertEquals(PortOwnerApp.FORM, defaults.preferredOwner)
    }

    @Test
    fun `AdminPinManager enforces PBKDF2 verification, 5-failure lockout, and 3-min session`() {
        var now = 1_000_000L
        val mgr = AdminPinManager(FakePinStorage(), clockMs = { now })

        assertTrue(mgr.isDefaultPin())
        assertEquals(PinVerifyResult.Success, mgr.verify("0000"))
        assertTrue(mgr.isSessionActive())

        now += 125_000L // still active before 3 minutes
        assertTrue(mgr.isSessionActive())

        now += 60_000L // > 3 minutes (185s)
        assertFalse(mgr.isSessionActive())

        mgr.setPin("2580")
        assertFalse(mgr.isDefaultPin())
        assertTrue(mgr.verify("9999") is PinVerifyResult.Invalid)
        repeat(3) { mgr.verify("9999") }
        val fifth = mgr.verify("9999")
        assertTrue(fifth is PinVerifyResult.LockedOut)

        // Still locked before 5 minutes expire
        now += 60_000L
        assertTrue(mgr.verify("2580") is PinVerifyResult.LockedOut)

        // Unlocked after 5 minutes
        now += 250_000L
        assertEquals(PinVerifyResult.Success, mgr.verify("2580"))
    }

    @Test
    fun `AdminPinManager autoLoginLength tracks PIN length and trySilentMatch counts toward lockout`() {
        var now = 2_000_000L
        val storage = FakePinStorage()
        val mgr = AdminPinManager(storage, clockMs = { now })

        assertEquals(4, mgr.autoLoginLength())
        mgr.setPin("654321")
        assertEquals(6, mgr.autoLoginLength())

        // Legacy custom hash without stored pinLength defaults to 6 digits
        storage.pinLength = 0
        assertEquals(6, mgr.autoLoginLength())

        // 5 wrong trySilentMatch calls must lock out subsequent silent or explicit attempts
        runBlocking {
            repeat(5) { assertFalse(mgr.trySilentMatch("000000")) }
            assertFalse(mgr.trySilentMatch("654321"))
        }
        assertTrue(mgr.verify("654321") is PinVerifyResult.LockedOut)
    }

    @Test
    fun `BackupTransferCoordinator round-trips encrypted stream and rejects oversized archive`(@TempDir dir: File) {
        val samplePayload = BackupPayload(
            exportedAtEpochMs = 1_700_060_000_000L,
            users = listOf(UserProfile("u-2", "0891112233", Gender.FEMALE, 29, 162)),
            scans = emptyList(),
        )
        val repo = FakeScanRepository(samplePayload)
        val key = BackupCryptoManager.generateRecoveryKey()
        val out = ByteArrayOutputStream()

        val exportRes = runBlocking {
            BackupTransferCoordinator.exportToStream(repo, out, key, dir, nowEpochMs = 100L)
        }
        assertTrue(exportRes.isSuccess)
        assertEquals(1, exportRes.getOrThrow().users)

        val importRes = runBlocking {
            BackupTransferCoordinator.importFromStream(
                repository = repo,
                inputStream = ByteArrayInputStream(out.toByteArray()),
                password = key,
                conflictMode = BackupConflictMode.MERGE,
                cacheDir = dir,
                nowEpochMs = 101L,
            )
        }
        assertTrue(importRes.isSuccess)
        assertEquals("0891112233", repo.importedPayload?.users?.single()?.phoneNormalized)

        val oversized = ByteArrayInputStream(ByteArray(2048))
        val rejected = runBlocking {
            BackupTransferCoordinator.importFromStream(
                repository = repo,
                inputStream = oversized,
                password = key,
                conflictMode = BackupConflictMode.MERGE,
                cacheDir = dir,
                nowEpochMs = 102L,
                maxZipBytes = 1024L,
            )
        }
        assertTrue(rejected.isFailure)
        assertFalse(File(dir, "import_tmp_102.zip").exists())
    }

    @Test
    fun `KioskWatchdog scrubPii masks Thai 10-digit phone numbers in crash traces`() {
        val raw = "IllegalStateException for phone 081-234-5678 and 0899998888 / 081 234 5678 at line 42"
        val scrubbed = KioskWatchdog.scrubPii(raw)
        assertFalse(scrubbed.contains("234"))
        assertFalse(scrubbed.contains("0899998888"))
        assertTrue(scrubbed.contains("0XX-XXX-XXXX"))
    }

    @Test
    fun `KioskSystemController honors injected ShellExecutor for takeover and restore`() {
        val commands = mutableListOf<String>()
        val okShell = ShellExecutor { cmd ->
            commands += cmd
            true to "FORM_TAKEOVER_OK\nLEKA_ENABLED_OK"
        }
        val takeover = runBlocking {
            KioskSystemController.claimKioskAsPrimary(
                context = null,
                shell = okShell,
                isZcBoard = { true },
            )
        }
        assertTrue(takeover.rootApplied)
        assertTrue(takeover.launcherSetToForm)
        assertTrue(commands.single().contains("set-home-activity app.form.kiosk/app.form.MainActivity"))

        val failTakeover = runBlocking {
            KioskSystemController.claimKioskAsPrimary(
                context = null,
                shell = ShellExecutor { false to "Permission denied" },
                isZcBoard = { true },
            )
        }
        assertFalse(failTakeover.rootApplied)

        val restored = runBlocking { KioskSystemController.restoreLekaForSwitch(shell = okShell) }
        assertTrue(restored)
    }

    @Test
    fun `KioskWatchdog crash-loop circuit breaker trips after more than 3 crashes within 60 seconds`() {
        val base = 1_700_100_000_000L
        var stamps = emptyList<Long>()
        stamps = KioskWatchdog.appendCrashTimestamp(stamps, base)
        stamps = KioskWatchdog.appendCrashTimestamp(stamps, base + 10_000L)
        stamps = KioskWatchdog.appendCrashTimestamp(stamps, base + 20_000L)
        assertFalse(KioskWatchdog.evaluateCrashLoop(stamps, base + 25_000L))

        // 4th crash within 60s trips Safe Recovery
        stamps = KioskWatchdog.appendCrashTimestamp(stamps, base + 30_000L)
        assertTrue(KioskWatchdog.evaluateCrashLoop(stamps, base + 35_000L))

        // After 61s from the oldest crashes, window clears cleanly
        assertFalse(KioskWatchdog.evaluateCrashLoop(stamps, base + 100_000L))
        assertEquals(stamps, KioskWatchdog.parseCrashTimestamps(stamps.joinToString(",")))
    }

    @Test
    fun `BackupCryptoManager exports and decrypts AES-256 zip round-trip`(@TempDir dir: File) {
        val key = BackupCryptoManager.generateRecoveryKey()
        assertTrue(key.startsWith("FORM-"))

        val payload = BackupPayload(
            exportedAtEpochMs = 1_700_050_000_000L,
            users = listOf(UserProfile("u-1", "0812345678", Gender.MALE, 35, 174)),
            scans = listOf(
                CanonicalScan(
                    scanUuid = "s-1",
                    userUuid = "u-1",
                    measuredAtEpochMs = 1_700_050_000_000L,
                    localMinuteOfDay = 540,
                    scanMode = ScanMode.FULL_BIA,
                    sexAtScan = Gender.MALE,
                    ageAtScan = 35,
                    heightCmAtScan = 174,
                    weightKg = 68.4,
                    bmi = 22.6,
                    bodyScore = 88,
                ),
            ),
        )

        val zipFile = File(dir, "FORM-backup.zip")
        val exported = BackupCryptoManager.exportEncryptedZip(payload, key, zipFile)
        assertTrue(exported.isSuccess)

        val wrongPw = BackupCryptoManager.importEncryptedZip(zipFile, "WRONG-PASSWORD")
        assertTrue(wrongPw.isFailure)

        val restored = BackupCryptoManager.importEncryptedZip(zipFile, key).getOrThrow()
        assertEquals(1, restored.users.size)
        assertEquals("0812345678", restored.users[0].phoneNormalized)
        assertEquals(88, restored.scans[0].bodyScore)

        val futurePayload = payload.copy(backupSchemaVersion = 99)
        val futureZip = File(dir, "FORM-backup-v99.zip")
        BackupCryptoManager.exportEncryptedZip(futurePayload, key, futureZip).getOrThrow()
        assertTrue(BackupCryptoManager.importEncryptedZip(futureZip, key).isFailure)
    }

    @Test
    fun `BackupTransferController supports custom backup password and rejects short passwords`(@TempDir dir: File) = runBlocking {
        val samplePayload = BackupPayload(
            exportedAtEpochMs = 1_700_070_000_000L,
            users = listOf(UserProfile("u-3", "0822223333", Gender.MALE, 31, 175)),
            scans = emptyList(),
        )
        val repo = FakeScanRepository(samplePayload)
        var userErrors = 0
        val controller = BackupTransferController(
            repository = repo,
            cacheDir = dir,
            scope = this,
            onUserError = { userErrors++ },
        )

        // Too-short custom password must be rejected
        assertEquals(null, controller.prepareExport("12345"))
        assertEquals(1, userErrors)
        assertTrue(controller.state.value is BackupOpState.Error)

        // Valid custom password encrypts zip and round-trips with that exact password
        val filename = controller.prepareExport("  MyGym2026!  ")
        assertTrue(filename != null && filename.startsWith("form-backup-") && filename.endsWith(".zip"))
        val out = ByteArrayOutputStream()
        controller.executeExport { out }?.join()
        val exportState = controller.state.value as BackupOpState.ExportSuccess
        assertEquals("MyGym2026!", exportState.recoveryKey)

        // Import using the same custom password succeeds
        assertTrue(controller.prepareImport("MyGym2026!", BackupConflictMode.MERGE))
        controller.executeImport { ByteArrayInputStream(out.toByteArray()) }?.join()
        assertTrue(controller.state.value is BackupOpState.ImportSuccess)
        assertEquals("0822223333", repo.importedPayload?.users?.single()?.phoneNormalized)
    }
}
