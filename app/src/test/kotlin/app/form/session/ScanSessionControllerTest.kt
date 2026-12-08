package app.form.session

import app.form.hal.BiaDevice
import app.form.hal.BiaErrorReason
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
import app.form.model.KioskErrorCode
import app.form.model.PhoneNormalizer
import app.form.model.RawImpedanceCache
import app.form.model.ScanMode
import app.form.model.ScanRepository
import app.form.model.UserLookupResult
import app.form.model.UserProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanSessionControllerTest {

    private class FakeScaleDevice : ScaleDevice {
        val flow = MutableSharedFlow<ScaleEvent>(extraBufferCapacity = 16)
        val commands = mutableListOf<String>()
        var initialAwaitingAtStart: Boolean? = null
        var holdRecoveryGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        var awaitingAfterRelease: Boolean? = null
        override fun events(): Flow<ScaleEvent> = flow
        override suspend fun startWeighing(): Boolean {
            commands.add("start")
            return true
        }
        override suspend fun startWeighingWithRecovery(isAwaitingFirstWeight: () -> Boolean): Boolean {
            initialAwaitingAtStart = isAwaitingFirstWeight()
            val ok = startWeighing()
            holdRecoveryGate?.await()
            awaitingAfterRelease = isAwaitingFirstWeight()
            return ok
        }
        override suspend fun stopWeighing(): Boolean {
            commands.add("stop")
            return true
        }
        override suspend fun resetStandby(): Boolean = true
        override suspend fun closeForHandoff() = Unit
    }

    private class FakeBiaDevice : BiaDevice {
        var measureCalls = 0
        var recalculateCalls = 0
        var failNextWithDrySkin = false
        var customMeasureFlow: Flow<BiaEvent>? = null

        override suspend fun resetHandshake(): Boolean = true

        override fun measure(
            gender: Gender,
            heightCm: Int,
            age: Int,
            weightKg: Double,
            userUuid: String,
            measuredAtEpochMs: Long,
            localMinuteOfDay: Int,
        ): Flow<BiaEvent> =
            customMeasureFlow?.also { measureCalls++ } ?: flow {
                measureCalls++
                if (failNextWithDrySkin) {
                    failNextWithDrySkin = false
                    emit(BiaEvent.Error(BiaErrorReason.DRY_SKIN, 0x04, drySkinLikely = true, messageTh = "Dry skin"))
                    return@flow
                }
                val cache = RawImpedanceCache(
                    weightKg = weightKg,
                    pl20kHz = ByteArray(10),
                    pl100kHz = ByteArray(10),
                )
                emit(
                    BiaEvent.Completed(
                        scan = syntheticScan(
                            userUuid = userUuid,
                            gender = gender,
                            age = age,
                            heightCm = heightCm,
                            weightKg = weightKg,
                            score = if (gender == Gender.MALE) 88 else 82,
                            measuredAtEpochMs = measuredAtEpochMs,
                            localMinuteOfDay = localMinuteOfDay,
                        ),
                        impedance = cache,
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
        ): CanonicalScan {
            recalculateCalls++
            return syntheticScan(
                scanUuid = scanUuid,
                userUuid = userUuid,
                gender = gender,
                age = age,
                heightCm = heightCm,
                weightKg = cache.weightKg,
                score = if (gender == Gender.FEMALE) 91 else 85,
                measuredAtEpochMs = measuredAtEpochMs,
                localMinuteOfDay = localMinuteOfDay,
            )
        }

        override suspend fun closeForHandoff() = Unit
    }

    private class InMemoryScanRepository : ScanRepository {
        val usersByPhone = mutableMapOf<String, UserProfile>()
        val scans = mutableListOf<CanonicalScan>()
        val audits = mutableListOf<AuditLogEntry>()

        override suspend fun findUserByPhone(phoneNormalized: String): UserLookupResult? {
            val norm = PhoneNormalizer.normalize(phoneNormalized) ?: return null
            val u = usersByPhone[norm] ?: return null
            val userScans = scans.filter { it.userUuid == u.userUuid }.sortedByDescending { it.measuredAtEpochMs }
            return UserLookupResult(
                profile = u,
                maskedPhone = PhoneNormalizer.mask(norm),
                latestScanEpochMs = userScans.firstOrNull()?.measuredAtEpochMs,
                totalScans = userScans.size,
            )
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

        override suspend fun deleteScan(scanUuid: String, nowEpochMs: Long): Boolean =
            scans.removeAll { it.scanUuid == scanUuid }

        override suspend fun deleteUserAndScans(userUuid: String, nowEpochMs: Long): List<String> {
            val user = usersByPhone.values.firstOrNull { it.userUuid == userUuid } ?: return emptyList()
            val scanUuids = scans.filter { it.userUuid == userUuid }.map { it.scanUuid }
            scans.removeAll { it.userUuid == userUuid }
            usersByPhone.remove(user.phoneNormalized)
            audits.add(
                AuditLogEntry(
                    action = AuditAction.USER_SELF_DELETE,
                    sourceRef = PhoneNormalizer.mask(user.phoneNormalized),
                    targetRef = "scans:${scanUuids.size}",
                    createdAtEpochMs = nowEpochMs,
                ),
            )
            return scanUuids
        }

        override suspend fun deleteAllData(nowEpochMs: Long) {
            scans.clear()
            usersByPhone.clear()
        }

        override suspend fun renameOrMergePhone(oldPhoneRaw: String, newPhoneRaw: String, nowEpochMs: Long): Result<AuditAction> =
            Result.success(AuditAction.PHONE_RENAME)

        override suspend fun reassignScan(scanUuid: String, targetPhoneRaw: String, nowEpochMs: Long): Result<Unit> =
            Result.success(Unit)

        override suspend fun getAuditLogs(limit: Int): List<AuditLogEntry> = audits.take(limit)

        override suspend fun exportBackup(nowEpochMs: Long): BackupPayload = BackupPayload(
            exportedAtEpochMs = nowEpochMs,
            users = usersByPhone.values.toList(),
            scans = scans.toList(),
            auditLogs = audits.toList(),
        )

        override suspend fun importBackup(
            payload: BackupPayload,
            conflictMode: BackupConflictMode,
            nowEpochMs: Long,
        ): BackupRestoreSummary = BackupRestoreSummary(0, 0, 0, 0)
    }

    @Test
    fun `stand-on-first full BIA flow succeeds and stops music on result`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val musicEvents = mutableListOf<Boolean>()
        val controller = ScanSessionController(
            scaleDevice = scale,
            biaDevice = bia,
            repository = repo,
            scope = this,
            clockMs = { 1_700_050_000_000L },
            onMusicActiveChanged = { musicEvents.add(it) },
        )

        controller.startStandbyListening()
        advanceUntilIdle()
        scale.flow.tryEmit(ScaleEvent.StandOnDetected)
        advanceUntilIdle()
        assertTrue(controller.state.value.standingOnScale)

        controller.beginScan(ScanMode.FULL_BIA)
        controller.submitPhone("081-234-5678")
        advanceUntilIdle()
        assertEquals(SessionStage.PROFILE_INPUT, controller.state.value.stage)

        controller.submitProfile(Gender.MALE, 34, 175)
        advanceUntilIdle()
        assertEquals(SessionStage.WEIGHING, controller.state.value.stage)
        assertTrue(musicEvents.last())

        scale.flow.tryEmit(ScaleEvent.WeightLocked(68.5))
        runCurrent()

        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertEquals(88, controller.state.value.pendingScan?.bodyScore)
        assertEquals(1, bia.measureCalls)
        assertFalse(musicEvents.last())

        controller.toggleReportViewMode(ReportViewMode.ADVANCED)
        assertEquals(ReportViewMode.ADVANCED, controller.state.value.reportViewMode)

        controller.resetToStandby()
        assertEquals(ReportViewMode.NORMAL, controller.state.value.reportViewMode)
        assertEquals(SessionStage.STANDBY, controller.state.value.stage)
        controller.dispose()
    }

    @Test
    fun `WEIGHT_ONLY bypasses BIA device cleanly`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { 1_700_050_000_000L })

        controller.beginScan(ScanMode.WEIGHT_ONLY)
        controller.selectGuestMode()
        controller.submitProfile(Gender.FEMALE, 65, 158)
        advanceUntilIdle()

        scale.flow.tryEmit(ScaleEvent.WeightLocked(56.0))
        runCurrent()

        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertEquals(ScanMode.WEIGHT_ONLY, controller.state.value.pendingScan?.scanMode)
        assertEquals(0, bia.measureCalls)
        controller.dispose()
    }

    @Test
    fun `BIA dry-skin retry keeps locked weight and profile without re-weighing`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice().apply { failNextWithDrySkin = true }
        val repo = InMemoryScanRepository()
        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { 1_700_050_000_000L })

        controller.beginScan(ScanMode.FULL_BIA)
        controller.selectGuestMode()
        controller.submitProfile(Gender.FEMALE, 62, 160)
        advanceUntilIdle()

        scale.flow.tryEmit(ScaleEvent.WeightLocked(58.0))
        runCurrent()

        assertEquals(SessionStage.BIA_RETRY, controller.state.value.stage)
        assertEquals(58.0, controller.state.value.lockedWeightKg)

        controller.retryBiaOnly()
        runCurrent()

        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertEquals(2, bia.measureCalls)
        controller.dispose()
    }

    @Test
    fun `PlausibilityGuard triggers recalculation on phone rebind without re-standing`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val now = 1_700_050_000_000L
        val oldUser = UserProfile("usr-a", "0811111111", Gender.MALE, 30, 175)
        val otherUser = UserProfile("usr-b", "0822222222", Gender.FEMALE, 28, 162)
        repo.upsertUser(oldUser, now)
        repo.upsertUser(otherUser, now)
        repo.saveScan(
            CanonicalScan(
                scanUuid = "prev-1",
                userUuid = oldUser.userUuid,
                measuredAtEpochMs = now - 2 * 86_400_000L,
                localMinuteOfDay = 540,
                scanMode = ScanMode.FULL_BIA,
                sexAtScan = Gender.MALE,
                ageAtScan = 30,
                heightCmAtScan = 175,
                weightKg = 80.0,
                bmi = 26.1,
            ),
        )

        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { now })
        controller.beginScan(ScanMode.FULL_BIA)
        controller.submitPhone("0811111111")
        advanceUntilIdle()
        controller.confirmExistingUser()
        advanceUntilIdle()

        // Jump of -15 kg within 2 days -> triggers PlausibilityGuard
        scale.flow.tryEmit(ScaleEvent.WeightLocked(65.0))
        runCurrent()

        assertEquals(SessionStage.PLAUSIBILITY_CONFIRM, controller.state.value.stage)
        assertNotNull(controller.state.value.plausibilityWarning)

        controller.rebindPhoneAndRecalculate("0822222222")
        runCurrent()

        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertEquals(1, bia.recalculateCalls)
        assertEquals("usr-b", controller.state.value.pendingScan?.userUuid)
        assertEquals(91, controller.state.value.pendingScan?.bodyScore)
        controller.dispose()
    }

    @Test
    fun `inactivity timer shows countdown at 20s and resets session at 0`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val controller = ScanSessionController(
            scale,
            bia,
            repo,
            this,
            clockMs = { 1_700_050_000_000L },
            sessionTimeoutSec = 30,
        )

        controller.beginScan(ScanMode.WEIGHT_ONLY)
        controller.selectGuestMode()
        controller.submitProfile(Gender.MALE, 35, 170)
        advanceUntilIdle()
        scale.flow.tryEmit(ScaleEvent.WeightLocked(70.0))
        // Advance past the 10-second mark (30 - 11 = 19s left <= 20s banner threshold)
        advanceTimeBy(11_000L)
        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertTrue(controller.state.value.showCountdownBanner)

        advanceTimeBy(20_000L)
        assertEquals(SessionStage.STANDBY, controller.state.value.stage)
        controller.dispose()
    }

    @Test
    fun `invalid profile bounds set errorMessageTh without crashing and commitPendingScan is idempotent`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val soundEvents = mutableListOf<SessionSoundEvent>()
        val controller = ScanSessionController(
            scaleDevice = scale,
            biaDevice = bia,
            repository = repo,
            scope = this,
            clockMs = { 1_700_050_000_000L },
            onSoundEvent = { soundEvents += it },
        )

        controller.beginScan(ScanMode.WEIGHT_ONLY)
        controller.submitPhone("081-234-5678")
        advanceUntilIdle()
        assertEquals(SessionStage.PROFILE_INPUT, controller.state.value.stage)

        // Invalid age (150) stays cleanly on PROFILE_INPUT with Thai validation message
        controller.submitProfile(Gender.MALE, 150, 175)
        assertEquals(SessionStage.PROFILE_INPUT, controller.state.value.stage)
        assertNotNull(controller.state.value.errorMessageTh)

        controller.submitProfile(Gender.MALE, 35, 175)
        advanceUntilIdle()
        // Duplicate hardware WeightLocked + WeighingComplete frames claim lock and play audio only once
        scale.flow.tryEmit(ScaleEvent.WeightLocked(72.0))
        scale.flow.tryEmit(ScaleEvent.WeighingComplete(72.0))
        runCurrent()
        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertEquals(1, soundEvents.count { it is SessionSoundEvent.WeightLocked })

        // Rapid double commit (both fire-and-forget and suspend await) writes only once
        controller.commitPendingScan()
        assertTrue(controller.commitPendingScanAndAwait())
        runCurrent()
        assertTrue(controller.state.value.savedCommitCompleted)
        assertEquals(1, repo.scans.size)
        controller.dispose()
    }

    @Test
    fun `startWeighing delegates recovery sequence to ScaleDevice with live weight predicate`() = runTest {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val scale = FakeScaleDevice().apply { holdRecoveryGate = gate }
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { 1_700_050_000_000L })

        controller.startStandbyListening()
        controller.beginScan(ScanMode.FULL_BIA)
        controller.selectGuestMode()
        controller.submitProfile(Gender.MALE, 30, 175)
        runCurrent()

        assertEquals(listOf("start"), scale.commands)
        assertEquals(true, scale.initialAwaitingAtStart)

        // Once non-zero live weight arrives, predicate flips false so HAL recovery stops retrying
        scale.flow.tryEmit(ScaleEvent.LiveWeight(68.2))
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(false, scale.awaitingAfterRelease)
        controller.dispose()
    }

    @Test
    fun `software stability fallback locks steady live weight and sends stopWeighing on exit`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { 1_700_050_000_000L })

        controller.startStandbyListening()
        runCurrent()
        controller.beginScan(ScanMode.FULL_BIA)
        controller.selectGuestMode()
        controller.submitProfile(Gender.FEMALE, 29, 162)
        advanceTimeBy(200L)
        runCurrent()

        scale.flow.tryEmit(ScaleEvent.LiveWeight(70.2))
        runCurrent()
        advanceTimeBy(250L)
        runCurrent()

        scale.flow.tryEmit(ScaleEvent.LiveWeight(70.3))
        advanceTimeBy(2_750L)
        runCurrent()

        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertEquals(70.3, controller.state.value.lockedWeightKg)
        assertEquals(70.3, controller.state.value.pendingScan?.weightKg)
        assertEquals(listOf("start", "stop"), scale.commands)
        controller.dispose()
    }

    @Test
    fun `pdpa consent is stamped on first save and preserved on returning member edit`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        var nowMs = 1_700_050_000_000L
        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { nowMs })
        controller.startStandbyListening()
        runCurrent()

        // First visit: new phone -> no PDPA yet -> accepting PDPA stamps pdpaAcceptedAtEpochMs
        controller.beginScan(ScanMode.WEIGHT_ONLY)
        controller.submitPhone("0812345678")
        runCurrent()
        controller.submitProfile(Gender.MALE, 32, 175)
        advanceTimeBy(200L)
        runCurrent()
        scale.flow.tryEmit(ScaleEvent.WeightLocked(70.5))
        runCurrent()

        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        assertEquals(null, controller.state.value.activeProfile?.pdpaAcceptedAtEpochMs)

        val saved = controller.commitPendingScanAndAwait(recordPdpaConsent = true)
        assertTrue(saved)
        assertEquals(nowMs, controller.state.value.activeProfile?.pdpaAcceptedAtEpochMs)
        assertEquals(nowMs, repo.findUserByPhone("0812345678")?.profile?.pdpaAcceptedAtEpochMs)

        // Second visit: returning member confirms profile -> PDPA timestamp stays intact so PDPA is skipped
        nowMs += 86_400_000L
        controller.resetToStandby()
        controller.beginScan(ScanMode.WEIGHT_ONLY)
        controller.submitPhone("0812345678")
        runCurrent()
        controller.confirmExistingUser()
        advanceTimeBy(200L)
        runCurrent()
        scale.flow.tryEmit(ScaleEvent.WeightLocked(70.1))
        runCurrent()

        assertEquals(1_700_050_000_000L, controller.state.value.activeProfile?.pdpaAcceptedAtEpochMs)
        assertTrue(controller.commitPendingScanAndAwait(recordPdpaConsent = false))
        assertEquals(1_700_050_000_000L, repo.findUserByPhone("0812345678")?.profile?.pdpaAcceptedAtEpochMs)
        assertEquals(2, repo.getScansForUser(controller.state.value.activeProfile!!.userUuid).size)
        controller.dispose()
    }

    @Test
    fun `guest upgrade stamps pdpa once and user self delete cleans scans and reports`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val firstTs = 1_700_050_000_000L
        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { firstTs })
        controller.startStandbyListening()
        runCurrent()

        controller.beginScan(ScanMode.WEIGHT_ONLY)
        controller.selectGuestMode()
        controller.submitProfile(Gender.FEMALE, 27, 165)
        advanceTimeBy(200L)
        runCurrent()
        scale.flow.tryEmit(ScaleEvent.WeightLocked(55.4))
        runCurrent()

        assertTrue(controller.commitGuestUpgradeScan("0891112222", overwriteRecent = false, recordPdpaConsent = true))
        val savedUser = repo.findUserByPhone("0891112222")!!
        assertEquals(firstTs, savedUser.profile.pdpaAcceptedAtEpochMs)
        val savedScanId = repo.getScansForUser(savedUser.profile.userUuid).single().scanUuid

        // Verify selective report PDF cleanup alongside user self-delete
        val tmpRoot = kotlin.io.path.createTempDirectory("form_report_del_test").toFile()
        try {
            val mgr = app.form.report.ReportFileManager(
                reportsDir = java.io.File(tmpRoot, "reports"),
                guestTmpDir = java.io.File(tmpRoot, "guest_tmp"),
                freeSpaceProvider = { 10L * 1024L * 1024L * 1024L },
            )
            val userPdf = mgr.writeReportPdf(savedScanId, byteArrayOf(1, 2, 3), isGuest = false)
            val otherPdf = mgr.writeReportPdf("other-user-scan", byteArrayOf(4, 5, 6), isGuest = false)

            val deletedUuids = repo.deleteUserAndScans(savedUser.profile.userUuid, firstTs + 5_000L)
            assertEquals(listOf(savedScanId), deletedUuids)
            assertEquals(null, repo.findUserByPhone("0891112222"))
            assertEquals(0, repo.getScansForUser(savedUser.profile.userUuid).size)
            assertEquals(AuditAction.USER_SELF_DELETE, repo.getAuditLogs().last().action)

            assertEquals(1, mgr.deleteReports(deletedUuids))
            assertTrue(!userPdf.exists())
            assertTrue(otherPdf.exists())
        } finally {
            tmpRoot.deleteRecursively()
        }
        controller.dispose()
    }

    @Test
    fun `bia scan stays in WAITING_FOR_GRIP until hands contact then advances monotonically`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val biaStream = MutableSharedFlow<BiaEvent>(extraBufferCapacity = 16)
        bia.customMeasureFlow = biaStream
        val repo = InMemoryScanRepository()
        val sounds = mutableListOf<SessionSoundEvent>()
        val controller = ScanSessionController(
            scaleDevice = scale,
            biaDevice = bia,
            repository = repo,
            scope = this,
            clockMs = { 1_700_050_000_000L },
            onSoundEvent = { sounds.add(it) },
        )
        controller.startStandbyListening()
        runCurrent()

        controller.beginScan(ScanMode.FULL_BIA)
        controller.selectGuestMode()
        controller.submitProfile(Gender.FEMALE, 28, 165)
        advanceTimeBy(200L)
        runCurrent()
        scale.flow.tryEmit(ScaleEvent.WeightLocked(58.6))
        runCurrent()

        // Immediately enters BIA_SCANNING in WAITING_FOR_GRIP while waiting for both hands
        assertEquals(SessionStage.BIA_SCANNING, controller.state.value.stage)
        assertEquals(BiaScanPhase.WAITING_FOR_GRIP, controller.state.value.biaPhase)
        assertEquals(listOf(SessionSoundEvent.WeightLocked), sounds)

        // HAL reports WAITING_FOR_GRIP -> remains in WAITING_FOR_GRIP with no extra sound
        biaStream.tryEmit(BiaEvent.Status(BiaPhase.WAITING_FOR_GRIP, 20, "รอจับมือจับ"))
        runCurrent()
        assertEquals(BiaScanPhase.WAITING_FOR_GRIP, controller.state.value.biaPhase)
        assertEquals(listOf(SessionSoundEvent.WeightLocked), sounds)

        // Both hands grip -> 20 kHz -> enters MEASURING_20KHZ silently (no grip sound)
        biaStream.tryEmit(BiaEvent.Status(BiaPhase.MEASURING_20KHZ, 20, "กำลังวัด 20 kHz"))
        runCurrent()
        assertEquals(BiaScanPhase.MEASURING_20KHZ, controller.state.value.biaPhase)
        assertEquals(listOf(SessionSoundEvent.WeightLocked), sounds)

        // 100 kHz begins -> MEASURING_100KHZ
        biaStream.tryEmit(BiaEvent.Status(BiaPhase.MEASURING_100KHZ, 100, "กำลังวัด 100 kHz"))
        runCurrent()
        assertEquals(BiaScanPhase.MEASURING_100KHZ, controller.state.value.biaPhase)
        assertEquals(listOf(SessionSoundEvent.WeightLocked), sounds)

        // Stray WAITING_FOR_GRIP during 100 kHz never regresses phase backward
        biaStream.tryEmit(BiaEvent.Status(BiaPhase.WAITING_FOR_GRIP, 100, "ตรวจสัมผัส"))
        runCurrent()
        assertEquals(BiaScanPhase.MEASURING_100KHZ, controller.state.value.biaPhase)

        // D0 computing -> COMPUTING -> Completed transitions to RESULT
        biaStream.tryEmit(BiaEvent.Status(BiaPhase.COMPUTING, 100, "กำลังคำนวณผล"))
        runCurrent()
        assertEquals(BiaScanPhase.COMPUTING, controller.state.value.biaPhase)

        biaStream.tryEmit(
            BiaEvent.Completed(
                scan = syntheticScan(
                    userUuid = "guest",
                    gender = Gender.FEMALE,
                    age = 28,
                    heightCm = 165,
                    weightKg = 58.6,
                    score = 86,
                    measuredAtEpochMs = 1_700_050_000_000L,
                    localMinuteOfDay = 600,
                ),
                impedance = RawImpedanceCache(58.6, ByteArray(10), ByteArray(10)),
            ),
        )
        runCurrent()
        assertEquals(SessionStage.RESULT, controller.state.value.stage)
        controller.dispose()
    }

    @Test
    fun `editExistingUserProfile preserves phone and prefills profile instead of returning to keypad`() = runTest {
        val repo = InMemoryScanRepository()
        val member = UserProfile("u-edit", "0812345678", Gender.MALE, 35, 178, pdpaAcceptedAtEpochMs = 1_000L)
        repo.upsertUser(member, 1_000L)
        val controller = ScanSessionController(FakeScaleDevice(), FakeBiaDevice(), repo, this)
        controller.beginScan(ScanMode.FULL_BIA)
        controller.submitPhone("0812345678")
        runCurrent()

        controller.editExistingUserProfile()
        val st = controller.state.value
        assertEquals(SessionStage.PROFILE_INPUT, st.stage)
        assertEquals("0812345678", st.enteredPhone)
        assertEquals(member, st.activeProfile)
        assertFalse(st.isGuest)
        controller.dispose()
    }

    @Test
    fun `fallbackToWeightOnlyResult reuses locked weight and profile without restarting phone flow`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice().apply {
            customMeasureFlow = MutableSharedFlow(extraBufferCapacity = 4)
        }
        val repo = InMemoryScanRepository()
        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { 5_000_000L })
        controller.startStandbyListening()
        controller.beginScan(ScanMode.FULL_BIA)
        controller.selectGuestMode()
        controller.submitProfile(Gender.FEMALE, 28, 165)
        runCurrent()

        scale.flow.tryEmit(ScaleEvent.WeightLocked(60.0))
        runCurrent()
        assertEquals(SessionStage.BIA_SCANNING, controller.state.value.stage)

        controller.fallbackToWeightOnlyResult()
        runCurrent()
        val st = controller.state.value
        assertEquals(SessionStage.RESULT, st.stage)
        assertEquals(ScanMode.WEIGHT_ONLY, st.pendingScan?.scanMode)
        assertEquals(60.0, st.pendingScan?.weightKg)
        controller.dispose()
    }

    @Test
    fun `10-minute overwrite commit keeps resultSessionToken unchanged so UI does not jump back to summary`() = runTest {
        val scale = FakeScaleDevice()
        val bia = FakeBiaDevice()
        val repo = InMemoryScanRepository()
        val now = 20_000_000L
        val member = UserProfile("u-ow", "0812345678", Gender.MALE, 30, 175, pdpaAcceptedAtEpochMs = now - 86_400_000L)
        repo.upsertUser(member, now - 86_400_000L)
        repo.saveScan(
            CanonicalScan("old-within-10m", member.userUuid, now - 120_000L, 600, ScanMode.WEIGHT_ONLY, Gender.MALE, 30, 175, 70.0, 22.9),
        )

        val controller = ScanSessionController(scale, bia, repo, this, clockMs = { now })
        controller.startStandbyListening()
        controller.beginScan(ScanMode.WEIGHT_ONLY)
        controller.submitPhone("0812345678")
        runCurrent()
        controller.confirmExistingUser()
        runCurrent()
        scale.flow.tryEmit(ScaleEvent.WeightLocked(70.2))
        runCurrent()

        val tokenBefore = controller.state.value.resultSessionToken
        assertTrue(tokenBefore > 0L)
        assertNotNull(controller.state.value.recentScanWithin10Min)

        val ok = controller.commitPendingScanAndAwait(overwriteRecent = true)
        assertTrue(ok)
        assertEquals("old-within-10m", controller.state.value.pendingScan?.scanUuid)
        assertEquals(tokenBefore, controller.state.value.resultSessionToken)
        controller.dispose()
    }

    @Test
    fun `WeightLocked above 200kg triggers E-W04 and premature BIA EOF transitions to BIA_RETRY`() = runTest {
        val scale = FakeScaleDevice()
        val emptyBia = object : BiaDevice {
            override suspend fun queryFirmwareVersion(): String? = null
            override suspend fun resetHandshake(): Boolean = true
            override fun measure(
                gender: Gender,
                heightCm: Int,
                age: Int,
                weightKg: Double,
                userUuid: String,
                measuredAtEpochMs: Long,
                localMinuteOfDay: Int,
            ) = kotlinx.coroutines.flow.emptyFlow<BiaEvent>()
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
        val repo = InMemoryScanRepository()
        val controller = ScanSessionController(scale, emptyBia, repo, this)
        controller.startStandbyListening()
        controller.beginScan(ScanMode.FULL_BIA)
        controller.selectGuestMode()
        controller.submitProfile(Gender.MALE, 32, 180)
        runCurrent()

        // Over 200 kg hardware lock must trigger E-W04 instead of locking
        scale.flow.tryEmit(ScaleEvent.WeightLocked(215.0))
        runCurrent()
        assertEquals(KioskErrorCode.WEIGHING_OVER_LIMIT, controller.state.value.weighingErrorCode)
        assertNull(controller.state.value.lockedWeightKg)

        // Retry resets error; normal weight enters BIA, and empty BIA flow transitions cleanly to BIA_RETRY
        controller.retryWeighingMonitor()
        runCurrent()
        assertNull(controller.state.value.weighingErrorCode)

        scale.flow.tryEmit(ScaleEvent.WeightLocked(80.0))
        runCurrent()
        assertEquals(SessionStage.BIA_RETRY, controller.state.value.stage)
        controller.dispose()
    }

    @Test
    fun `standby listener automatically reconnects after unexpected scale stream close when FORM owns ports`() = runTest {
        var subscriptions = 0
        var allowReconnect = true
        val scale = object : ScaleDevice {
            override fun events(): Flow<ScaleEvent> = flow {
                subscriptions++
                if (subscriptions == 1) {
                    // Simulate unexpected port close (e.g. transient serial error or stale activity race)
                    return@flow
                }
                emit(ScaleEvent.StandOnDetected)
                kotlinx.coroutines.awaitCancellation()
            }
            override suspend fun startWeighing(): Boolean = true
            override suspend fun stopWeighing(): Boolean = true
            override suspend fun resetStandby(): Boolean = true
            override suspend fun closeForHandoff() = Unit
        }
        val controller = ScanSessionController(
            scaleDevice = scale,
            biaDevice = FakeBiaDevice(),
            repository = InMemoryScanRepository(),
            scope = this,
            shouldAutoReconnectScale = { allowReconnect },
            scaleReconnectDelayMs = 1_000L,
        )

        controller.startStandbyListening()
        runCurrent()
        assertEquals(1, subscriptions)
        assertFalse(controller.state.value.standingOnScale)

        advanceTimeBy(600L)
        runCurrent()
        assertEquals(2, subscriptions)
        assertTrue(controller.state.value.standingOnScale)

        allowReconnect = false
        controller.dispose()
    }

    companion object {
        private fun syntheticScan(
            userUuid: String,
            gender: Gender,
            age: Int,
            heightCm: Int,
            weightKg: Double,
            score: Int,
            measuredAtEpochMs: Long,
            localMinuteOfDay: Int,
            scanUuid: String = java.util.UUID.randomUUID().toString(),
        ): CanonicalScan = CanonicalScan(
            scanUuid = scanUuid,
            userUuid = userUuid,
            measuredAtEpochMs = measuredAtEpochMs,
            localMinuteOfDay = localMinuteOfDay,
            scanMode = ScanMode.FULL_BIA,
            sexAtScan = gender,
            ageAtScan = age,
            heightCmAtScan = heightCm,
            weightKg = weightKg,
            bmi = 22.0,
            bodyFatPct = 18.0,
            muscleKg = 31.0,
            visceralFatLevel = 6,
            bmrKcal = 1580,
            bodyScore = score,
        )
    }
}
