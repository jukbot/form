package app.form.data

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import app.form.admin.AdminPinManager
import app.form.admin.BackupCryptoManager
import app.form.admin.PinStorage
import app.form.admin.PinVerifyResult
import app.form.model.AuditAction
import app.form.model.BackupConflictMode
import app.form.model.BackupPayload
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.ScanMode
import app.form.model.UserProfile
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RoomScanRepositoryTest {
    private lateinit var db: FormDatabase
    private lateinit var repo: RoomScanRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, FormDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RoomScanRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleUser(
        uuid: String = "user-1",
        phone: String = "0812345678",
        age: Int = 34,
        pdpaAt: Long? = 1_700_000_000_000L,
    ) = UserProfile(
        userUuid = uuid,
        phoneNormalized = phone,
        gender = Gender.MALE,
        age = age,
        heightCm = 175,
        pdpaAcceptedAtEpochMs = pdpaAt,
    )

    private fun sampleScan(
        scanUuid: String,
        userUuid: String = "user-1",
        measuredAtMs: Long,
        weightKg: Double = 70.0,
    ) = CanonicalScan(
        scanUuid = scanUuid,
        userUuid = userUuid,
        measuredAtEpochMs = measuredAtMs,
        localMinuteOfDay = 540,
        scanMode = ScanMode.FULL_BIA,
        sexAtScan = Gender.MALE,
        ageAtScan = 34,
        heightCmAtScan = 175,
        weightKg = weightKg,
        bmi = 22.9,
    )

    @Test
    fun `upsertUser on returning member does NOT cascade-delete historical scans`() = runBlocking {
        val t1 = 1_700_000_000_000L
        val t2 = t1 + 86_400_000L
        val user = sampleUser()

        repo.upsertUser(user, t1)
        repo.saveScan(sampleScan("scan-1", user.userUuid, t1, 72.0))
        repo.saveScan(sampleScan("scan-2", user.userUuid, t1 + 3_600_000L, 71.5))

        // Returning visit updates user profile and saves scan-3; prior scans MUST survive.
        repo.upsertUser(user.copy(heightCm = 176, pdpaAcceptedAtEpochMs = null), t2)
        repo.saveScan(sampleScan("scan-3", user.userUuid, t2, 71.0))

        val scans = repo.getScansForUser(user.userUuid, limit = 10)
        assertEquals(listOf("scan-3", "scan-2", "scan-1"), scans.map { it.scanUuid })

        val lookup = repo.findUserByPhone("0812345678")
        assertNotNull(lookup)
        assertEquals(3, lookup!!.totalScans)
        assertEquals(176, lookup.profile.heightCm)
        // Existing PDPA timestamp must be preserved when re-upserting with null.
        assertEquals(t1, lookup.profile.pdpaAcceptedAtEpochMs)
    }

    @Test
    fun `renameOrMergePhone preserves target scans, merges PDPA consent, and masks phone in audit log`() = runBlocking {
        val t1 = 1_700_000_000_000L
        val source = sampleUser(uuid = "u-src", phone = "0811111111", pdpaAt = t1)
        val target = sampleUser(uuid = "u-tgt", phone = "0822222222", pdpaAt = null)

        repo.upsertUser(source, t1)
        repo.upsertUser(target, t1)
        repo.saveScan(sampleScan("s-src-1", source.userUuid, t1))
        repo.saveScan(sampleScan("s-tgt-1", target.userUuid, t1 + 1_000L))

        val mergeRes = repo.renameOrMergePhone("0811111111", "0822222222", t1 + 5_000L)
        assertTrue(mergeRes.isSuccess)
        assertEquals(AuditAction.PHONE_MERGE, mergeRes.getOrNull())

        val targetScans = repo.getScansForUser(target.userUuid, limit = 10)
        assertEquals(2, targetScans.size)
        assertTrue(targetScans.any { it.scanUuid == "s-src-1" })
        assertTrue(targetScans.any { it.scanUuid == "s-tgt-1" })

        val mergedLookup = repo.findUserByPhone("0822222222")!!
        assertEquals(t1, mergedLookup.profile.pdpaAcceptedAtEpochMs)

        val audits = repo.getAuditLogs(10)
        val mergeAudit = audits.first { it.action == AuditAction.PHONE_MERGE }
        assertFalse("Raw source phone leaked into audit log", mergeAudit.sourceRef.contains("0811111111"))
        assertFalse("Raw target phone leaked into audit log", mergeAudit.targetRef.contains("0822222222"))
    }

    @Test
    fun `deleteUserAndScans removes user and scans cleanly while deleteAllData purges prior audit entries`() = runBlocking {
        val t1 = 1_700_000_000_000L
        val user = sampleUser()
        repo.upsertUser(user, t1)
        repo.saveScan(sampleScan("scan-a", user.userUuid, t1))
        repo.saveScan(sampleScan("scan-b", user.userUuid, t1 + 1_000L))

        val deletedUuids = repo.deleteUserAndScans(user.userUuid, t1 + 2_000L)
        assertEquals(setOf("scan-a", "scan-b"), deletedUuids.toSet())
        assertNull(repo.findUserByPhone(user.phoneNormalized))
        assertTrue(repo.getScansForUser(user.userUuid).isEmpty())

        repo.deleteAllData(t1 + 3_000L)
        val audits = repo.getAuditLogs(10)
        assertEquals(1, audits.size)
        assertEquals(AuditAction.DELETE_ALL, audits.first().action)
    }

    @Test
    fun `search query in listRecentScansWithUsers finds older members beyond recent page limit`() = runBlocking {
        val base = 1_700_000_000_000L
        val oldUser = sampleUser(uuid = "u-old", phone = "0899990001")
        val newUser = sampleUser(uuid = "u-new", phone = "0810000002")
        repo.upsertUser(oldUser, base)
        repo.upsertUser(newUser, base)
        repo.saveScan(sampleScan("scan-old-1", oldUser.userUuid, base))
        repeat(5) { idx ->
            repo.saveScan(sampleScan("scan-new-$idx", newUser.userUuid, base + (idx + 1) * 1_000L))
        }

        val (foundScans, foundUsers) = repo.listRecentScansWithUsers(limit = 3, query = "0899990001")
        assertEquals(listOf("scan-old-1"), foundScans.map { it.scanUuid })
        assertEquals(listOf("u-old"), foundUsers.map { it.userUuid })
    }

    @Test
    fun `importBackup preserves existing scans on MERGE, skips invalid-phone scans, and anchors birthYear to export time`() = runBlocking {
        val exportTime2024 = 1_717_200_000_000L // 2024-06-01
        val importTime2026 = 1_780_272_000_000L // 2026-06-01 (~2 years later)

        val localUser = sampleUser(uuid = "u-local", phone = "0812345678", pdpaAt = null)
        repo.upsertUser(localUser, exportTime2024)
        repo.saveScan(sampleScan("s-local-existing", localUser.userUuid, exportTime2024))

        val payload = BackupPayload(
            backupSchemaVersion = 1,
            exportedAtEpochMs = exportTime2024,
            users = listOf(
                sampleUser(uuid = "u-remote-merge", phone = "0812345678", pdpaAt = exportTime2024),
                sampleUser(uuid = "u-fresh", phone = "0891112222", age = 30, pdpaAt = exportTime2024),
                UserProfile("u-local", "INVALID", Gender.MALE, 40, 170),
            ),
            scans = listOf(
                sampleScan("s-remote-new", "u-remote-merge", exportTime2024 + 10_000L),
                sampleScan("s-invalid-orphan", "u-local", exportTime2024 + 20_000L),
            ),
        )

        val summary = repo.importBackup(payload, BackupConflictMode.MERGE, importTime2026)
        assertEquals(1, summary.usersImported)
        assertEquals(1, summary.usersMerged)
        assertEquals(1, summary.usersSkipped)
        assertEquals(1, summary.scansImported)

        // Existing local scan must NOT be wiped during MERGE PDPA update, and invalid-phone scan must be skipped.
        val localScans = repo.getScansForUser("u-local", 10).map { it.scanUuid }.toSet()
        assertEquals(setOf("s-local-existing", "s-remote-new"), localScans)

        // Fresh user aged 30 in 2024 should have birthYear = 1994 (so age in 2026 is 32, not 30).
        val freshEntity = db.userDao().findByPhone("0891112222")!!
        assertEquals(yearFromEpoch(exportTime2024) - 30, freshEntity.birthYear)
    }

    @Test
    fun `MIGRATION_1_2 and MIGRATION_2_3 preserve existing data on real SQLite schema`() {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migration_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        if (dbFile.exists()) dbFile.delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `users` (
                                    `user_uuid` TEXT NOT NULL PRIMARY KEY,
                                    `phone_normalized` TEXT NOT NULL,
                                    `gender` TEXT NOT NULL,
                                    `birth_year` INTEGER NOT NULL,
                                    `height_cm` INTEGER NOT NULL,
                                    `preferred_unit` TEXT NOT NULL,
                                    `created_at_utc` INTEGER NOT NULL,
                                    `updated_at_utc` INTEGER NOT NULL
                                )
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE UNIQUE INDEX `index_users_phone_normalized` ON `users` (`phone_normalized`)")
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `scans` (
                                    `scan_uuid` TEXT NOT NULL PRIMARY KEY,
                                    `user_uuid` TEXT NOT NULL,
                                    `measured_at_utc` INTEGER NOT NULL,
                                    `local_minute_of_day` INTEGER NOT NULL,
                                    `scan_mode` TEXT NOT NULL,
                                    `guidance_version` TEXT NOT NULL,
                                    `sex_at_scan` TEXT NOT NULL,
                                    `age_at_scan` INTEGER NOT NULL,
                                    `height_cm_at_scan` INTEGER NOT NULL,
                                    `weight_kg` REAL NOT NULL,
                                    `bmi` REAL NOT NULL,
                                    `body_fat_pct` REAL,
                                    `body_fat_low_pct` REAL,
                                    `body_fat_high_pct` REAL,
                                    `muscle_kg` REAL,
                                    `muscle_low_kg` REAL,
                                    `muscle_high_kg` REAL,
                                    `visceral_fat` INTEGER,
                                    `bmr_kcal` INTEGER,
                                    `body_score` INTEGER,
                                    `segmental_summary_json` TEXT,
                                    `extended_metrics_json` TEXT,
                                    `pdf_local_path` TEXT,
                                    FOREIGN KEY(`user_uuid`) REFERENCES `users`(`user_uuid`) ON UPDATE NO ACTION ON DELETE CASCADE
                                )
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE INDEX `index_scans_user_uuid_measured_at_utc` ON `scans` (`user_uuid`, `measured_at_utc`)")
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `audit_log` (
                                    `log_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                    `action` TEXT NOT NULL,
                                    `source_ref` TEXT NOT NULL,
                                    `target_ref` TEXT NOT NULL,
                                    `created_at_utc` INTEGER NOT NULL
                                )
                                """.trimIndent(),
                            )
                            db.execSQL(
                                "INSERT INTO users VALUES ('u1','0812345678','MALE',1990,175,'METRIC',1000,1000)",
                            )
                            db.execSQL(
                                "INSERT INTO scans VALUES ('s1','u1',2000,500,'FULL_BIA','1.0','MALE',34,175,70.0,22.9,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL)",
                            )
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    },
                )
                .build(),
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, FormDatabase::class.java, dbName)
            .addMigrations(FormDatabase.MIGRATION_1_2, FormDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                val migratedUser = migratedDb.userDao().findByPhone("0812345678")
                assertNotNull(migratedUser)
                assertNull(migratedUser!!.pdpaAcceptedAtEpochMs)
                val migratedScans = migratedDb.scanDao().listForUser("u1", 10)
                assertEquals(1, migratedScans.size)
                assertEquals("s1", migratedScans.first().scanUuid)
            }
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `BackupCryptoManager rejects unencrypted plaintext ZIP archive`() {
        val tmp = File.createTempFile("plain_backup_", ".zip")
        try {
            tmp.delete()
            val payloadJson = """{"backupSchemaVersion":1,"exportedAtEpochMs":1000,"users":[],"scans":[]}"""
            ZipFile(tmp).use { zip ->
                zip.addStream(
                    ByteArrayInputStream(payloadJson.toByteArray()),
                    ZipParameters().apply { fileNameInZip = "export.json" },
                )
            }
            val result = BackupCryptoManager.importEncryptedZip(tmp, "FORM-AAAA-BBBB-CCCC")
            assertTrue("Plaintext ZIP must be rejected", result.isFailure)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `AdminPinManager handles corrupted hex prefs safely and preserves session on keepSessionActive reset`() {
        var now = 10_000L
        val storage = object : PinStorage {
            override var saltHex: String? = "NOT_HEX!"
            override var hashHex: String? = "ZZZZ"
            override var failedAttempts: Int = 0
            override var lockoutUntilMs: Long = 0L
            override var lockoutLevel: Int = 0
            override var pinLength: Int = 6
        }
        val mgr = AdminPinManager(storage, clockMs = { now })

        // Corrupted hex must return Invalid instead of throwing NumberFormatException.
        val res = mgr.verify("123456")
        assertTrue(res is PinVerifyResult.Invalid)

        mgr.resetPinOffline(keepSessionActive = true)
        assertTrue(mgr.isDefaultPin())
        assertTrue("Session must stay active after keepSessionActive reset", mgr.isSessionActive())
    }

    @Test
    fun `RoomScanRepository atomically deletes matching PDF artifacts on deleteScan, deleteUserAndScans, and deleteAllData`() = runBlocking {
        val tmpRoot = File.createTempFile("repo_pdf_", "").apply { delete(); mkdirs() }
        try {
            val fileMgr = app.form.report.ReportFileManager(
                reportsDir = File(tmpRoot, "reports"),
                guestTmpDir = File(tmpRoot, "guest_tmp"),
                freeSpaceProvider = { 10L * 1024L * 1024L * 1024L },
            )
            val atomicRepo = RoomScanRepository(
                db = db,
                onDeleteScanReports = { uuids -> fileMgr.deleteReports(uuids) },
                onDeleteAllReports = { fileMgr.deleteAllReports() },
            )
            val u1 = UserProfile("u-pdf-1", "0811111111", Gender.MALE, 32, 175)
            val u2 = UserProfile("u-pdf-2", "0822222222", Gender.FEMALE, 29, 162)
            atomicRepo.upsertUser(u1, 1_000L)
            atomicRepo.upsertUser(u2, 1_000L)
            atomicRepo.saveScan(sampleScan("s-p1", u1.userUuid, 2_000L, 70.0))
            atomicRepo.saveScan(sampleScan("s-p2", u1.userUuid, 3_000L, 71.0))
            atomicRepo.saveScan(sampleScan("s-p3", u2.userUuid, 4_000L, 55.0))

            val f1 = fileMgr.writeReportPdf("s-p1", "%PDF-1".toByteArray(), isGuest = false)
            val f2 = fileMgr.writeReportPdf("s-p2", "%PDF-2".toByteArray(), isGuest = false)
            val f3 = fileMgr.writeReportPdf("s-p3", "%PDF-3".toByteArray(), isGuest = false)
            assertTrue(f1.exists() && f2.exists() && f3.exists())

            // Single scan delete removes only f1
            assertTrue(atomicRepo.deleteScan("s-p1", 5_000L))
            assertFalse(f1.exists())
            assertTrue(f2.exists() && f3.exists())

            // User delete removes remaining user scan f2, preserving u2's f3
            val removedUuids = atomicRepo.deleteUserAndScans(u1.userUuid, 6_000L)
            assertEquals(listOf("s-p2"), removedUuids)
            assertFalse(f2.exists())
            assertTrue(f3.exists())

            // Delete all removes f3
            atomicRepo.deleteAllData(7_000L)
            assertFalse(f3.exists())
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun `BackupTransferController owns BackupOpState and executes encrypted export and restore end to end`() = runBlocking {
        val tmpCache = File.createTempFile("backup_ctrl_", "").apply { delete(); mkdirs() }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined)
        try {
            val u = UserProfile("u-b1", "0891234567", Gender.MALE, 35, 178, pdpaAcceptedAtEpochMs = 1_000L)
            repo.upsertUser(u, 1_000L)
            repo.saveScan(sampleScan("s-b1", u.userUuid, 2_000L, 74.5))

            val ctrl = app.form.admin.BackupTransferController(
                repository = repo,
                cacheDir = tmpCache,
                scope = scope,
                ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
                clockMs = { 10_000L },
            )

            // Reject short password before opening picker
            assertFalse(ctrl.prepareImport("123", BackupConflictMode.MERGE))
            assertTrue(ctrl.state.value is app.form.admin.BackupOpState.Error)

            // Export to memory buffer
            val filename = ctrl.prepareExportFilename()
            assertTrue(filename.startsWith("form-backup-") && filename.endsWith(".zip"))
            val outBuf = java.io.ByteArrayOutputStream()
            ctrl.executeExport { outBuf }?.join()

            val exportState = ctrl.state.value as app.form.admin.BackupOpState.ExportSuccess
            assertEquals(1, exportState.users)
            assertEquals(1, exportState.scans)
            val recoveryKey = exportState.recoveryKey

            // Wipe DB and restore via controller
            repo.deleteAllData(11_000L)
            assertNull(repo.findUserByPhone("0891234567"))

            assertTrue(ctrl.prepareImport(recoveryKey, BackupConflictMode.MERGE))
            ctrl.executeImport { ByteArrayInputStream(outBuf.toByteArray()) }?.join()

            val importState = ctrl.state.value as app.form.admin.BackupOpState.ImportSuccess
            assertEquals(1, importState.summary.usersImported)
            assertEquals(1, importState.summary.scansImported)
            assertNotNull(repo.findUserByPhone("0891234567"))

            ctrl.resetState()
            assertEquals(app.form.admin.BackupOpState.Idle, ctrl.state.value)
        } finally {
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `listRecentScansWithUsers supports exact phone, phone prefix, suffix digits, and scan uuid`() = runBlocking {
        val u1 = sampleUser(uuid = "u-1", phone = "0812345678")
        val u2 = sampleUser(uuid = "u-2", phone = "0899991111")
        repo.upsertUser(u1, 1_000L)
        repo.upsertUser(u2, 1_000L)
        repo.saveScan(sampleScan("scn-alpha-111", u1.userUuid, 2_000L, 70.0))
        repo.saveScan(sampleScan("scn-beta-222", u2.userUuid, 3_000L, 62.0))

        // Exact phone (formatted with hyphens -> fast-path via UNIQUE phone_normalized)
        val (exactScans, exactUsers) = repo.listRecentScansWithUsers(limit = 50, query = "081-234-5678")
        assertEquals(listOf("scn-alpha-111"), exactScans.map { it.scanUuid })
        assertEquals(listOf("u-1"), exactUsers.map { it.userUuid })

        // Phone prefix (3..9 digits starting with 0 -> fast-path B-tree range scan)
        val (prefixScans, _) = repo.listRecentScansWithUsers(limit = 50, query = "0899")
        assertEquals(listOf("scn-beta-222"), prefixScans.map { it.scanUuid })

        // Last 4 digits suffix (falls back cleanly to LIKE scan)
        val (suffixScans, _) = repo.listRecentScansWithUsers(limit = 50, query = "5678")
        assertEquals(listOf("scn-alpha-111"), suffixScans.map { it.scanUuid })

        // Scan UUID fragment (falls back cleanly to LIKE scan)
        val (uuidScans, _) = repo.listRecentScansWithUsers(limit = 50, query = "beta-222")
        assertEquals(listOf("scn-beta-222"), uuidScans.map { it.scanUuid })
    }

    @Test
    fun `batch importBackup and deleteScans preserve exact counts, audit entries, and report cleanup`() = runBlocking {
        val deletedReportCalls = mutableListOf<List<String>>()
        val trackedRepo = RoomScanRepository(
            db = db,
            onDeleteScanReports = { ids -> deletedReportCalls.add(ids.toList()) },
        )
        val baseTime = 1_700_000_000_000L
        val users = (0 until 400).map { i ->
            sampleUser(
                uuid = "u-$i",
                phone = "08" + i.toString().padStart(8, '0'),
                pdpaAt = if (i % 2 == 0) baseTime else null,
            )
        }
        val scans = (0 until 800).map { i ->
            sampleScan(
                scanUuid = "scn-$i",
                userUuid = "u-${i % 400}",
                measuredAtMs = baseTime + i * 1_000L,
                weightKg = 60.0 + (i % 25),
            )
        }
        val payload = BackupPayload(
            backupSchemaVersion = 1,
            exportedAtEpochMs = baseTime,
            users = users,
            scans = scans,
            auditLogs = emptyList(),
        )

        val tImportStart = System.nanoTime()
        val summary = trackedRepo.importBackup(payload, BackupConflictMode.MERGE, baseTime + 900_000L)
        val importMs = (System.nanoTime() - tImportStart) / 1_000_000.0
        assertEquals(400, summary.usersImported)
        assertEquals(800, summary.scansImported)

        val toDelete = (0 until 200).map { "scn-$it" } + listOf("scn-missing-999", "scn-0")
        val tDeleteStart = System.nanoTime()
        val deletedCount = trackedRepo.deleteScans(toDelete, baseTime + 1_000_000L)
        val deleteMs = (System.nanoTime() - tDeleteStart) / 1_000_000.0

        println("PERF_BENCHMARK import400u800s=${"%.1f".format(importMs)}ms delete200s=${"%.1f".format(deleteMs)}ms reportCallbacks=${deletedReportCalls.size}")
        assertEquals(200, deletedCount)
        assertEquals(600, db.scanDao().listAll().size)
        assertEquals(1, deletedReportCalls.size)
        assertEquals(200, deletedReportCalls.single().distinct().size)
    }
}
