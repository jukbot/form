package app.form.model

import kotlinx.serialization.Serializable
import kotlin.math.floor

@Serializable
enum class AuditAction {
    PHONE_RENAME,
    PHONE_MERGE,
    SCAN_REASSIGN,
    SCAN_DELETE,
    USER_SELF_DELETE,
    DELETE_ALL,
    BACKUP_EXPORT,
    BACKUP_IMPORT,
}

@Serializable
data class AuditLogEntry(
    val logId: Long = 0L,
    val action: AuditAction,
    val sourceRef: String,
    val targetRef: String,
    val createdAtEpochMs: Long,
)

@Serializable
data class BackupPayload(
    val backupSchemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val users: List<UserProfile>,
    val scans: List<CanonicalScan>,
    val auditLogs: List<AuditLogEntry> = emptyList(),
)

enum class BackupConflictMode {
    MERGE,
    SKIP,
}

data class BackupRestoreSummary(
    val usersImported: Int,
    val usersMerged: Int,
    val usersSkipped: Int,
    val scansImported: Int,
)

data class UserLookupResult(
    val profile: UserProfile,
    val maskedPhone: String,
    val latestScanEpochMs: Long?,
    val totalScans: Int,
)

data class ConsistencyMilestone(
    val totalScans: Int,
    val scansInLast30Days: Int,
    val badgeTh: String,
    val badgeEn: String = badgeTh,
)

data class SameDayCheckResult(
    val recentScanWithin10Min: CanonicalScan?,
    val previousDayLatestScan: CanonicalScan?,
)

object ScanHistoryRules {
    const val SAME_SCAN_OVERWRITE_WINDOW_MS = 10L * 60_000L
    private const val MS_PER_DAY = 86_400_000L

    fun checkSameDay(
        scansDesc: List<CanonicalScan>,
        nowEpochMs: Long,
        tzOffsetMs: Long,
    ): SameDayCheckResult {
        val recent = scansDesc.firstOrNull { scan ->
            val diff = nowEpochMs - scan.measuredAtEpochMs
            diff in 0L..SAME_SCAN_OVERWRITE_WINDOW_MS
        }
        val todayDay = localDayIndex(nowEpochMs, tzOffsetMs)
        val prevDay = scansDesc.firstOrNull { scan ->
            localDayIndex(scan.measuredAtEpochMs, tzOffsetMs) < todayDay
        }
        return SameDayCheckResult(
            recentScanWithin10Min = recent,
            previousDayLatestScan = prevDay,
        )
    }

    /**
     * Finds the most recent scan strictly on an earlier local calendar day than [targetScan].
     * For [ScanMode.FULL_BIA] targets, prefers the most recent earlier-day FULL_BIA scan with
     * extended composition data so historical detail deltas populate even if a weight-only scan
     * occurred in between.
     */
    fun findPreviousDayScanFor(
        targetScan: CanonicalScan,
        scansDesc: List<CanonicalScan>,
        tzOffsetMs: Long,
    ): CanonicalScan? {
        val targetDay = localDayIndex(targetScan.measuredAtEpochMs, tzOffsetMs)
        val earlierDays = scansDesc.filter { scan ->
            scan.scanUuid != targetScan.scanUuid &&
                localDayIndex(scan.measuredAtEpochMs, tzOffsetMs) < targetDay
        }
        if (targetScan.scanMode == ScanMode.FULL_BIA) {
            earlierDays.firstOrNull { it.scanMode == ScanMode.FULL_BIA && it.extended != null }
                ?.let { return it }
        }
        return earlierDays.firstOrNull()
    }

    fun computeMilestone(scansDesc: List<CanonicalScan>, nowEpochMs: Long): ConsistencyMilestone {
        val total = scansDesc.size
        val windowStart = nowEpochMs - 30L * MS_PER_DAY
        val in30Days = scansDesc.count { it.measuredAtEpochMs >= windowStart }
        val (badgeTh, badgeEn) = when {
            total <= 1 -> "บันทึกผลครั้งที่ 1 เรียบร้อย — ครั้งหน้าใส่เบอร์เดิม ระบบจะเปรียบเทียบให้" to
                "1st scan saved — enter the same mobile number next visit to track trends"
            in30Days >= 3 -> "วัดต่อเนื่องสม่ำเสมอ ($in30Days ครั้งใน 30 วัน)" to
                "Consistent tracking ($in30Days scans in 30 days)"
            else -> "ปลดล็อกการเปรียบเทียบผลแล้ว (ครั้งที่ $total)" to
                "Progress comparison unlocked (Visit #$total)"
        }
        return ConsistencyMilestone(
            totalScans = total,
            scansInLast30Days = in30Days,
            badgeTh = badgeTh,
            badgeEn = badgeEn,
        )
    }

    fun isClockSuspicious(
        nowEpochMs: Long,
        buildTimeMs: Long,
        latestScanEpochMs: Long?,
    ): Boolean {
        if (nowEpochMs < buildTimeMs) return true
        if (latestScanEpochMs != null && nowEpochMs < latestScanEpochMs) return true
        return false
    }

    private fun localDayIndex(epochMs: Long, tzOffsetMs: Long): Long =
        floor((epochMs + tzOffsetMs).toDouble() / MS_PER_DAY).toLong()
}

interface ScanRepository {
    suspend fun findUserByPhone(phoneNormalized: String): UserLookupResult?
    suspend fun upsertUser(profile: UserProfile, nowEpochMs: Long)
    suspend fun saveScan(
        scan: CanonicalScan,
        overwriteScanUuid: String? = null,
        pdfLocalPath: String? = null,
    ): CanonicalScan
    suspend fun getScansForUser(userUuid: String, limit: Int = 50): List<CanonicalScan>
    suspend fun listRecentScansWithUsers(
        limit: Int = 100,
        query: String = "",
    ): Pair<List<CanonicalScan>, List<UserProfile>>
    suspend fun getLatestScanEpochMs(): Long?
    suspend fun deleteScan(scanUuid: String, nowEpochMs: Long): Boolean
    suspend fun deleteScans(scanUuids: Collection<String>, nowEpochMs: Long): Int {
        var deleted = 0
        for (id in scanUuids) {
            if (deleteScan(id, nowEpochMs)) deleted++
        }
        return deleted
    }
    suspend fun deleteUserAndScans(userUuid: String, nowEpochMs: Long): List<String>
    suspend fun deleteAllData(nowEpochMs: Long)
    suspend fun renameOrMergePhone(
        oldPhoneRaw: String,
        newPhoneRaw: String,
        nowEpochMs: Long,
    ): Result<AuditAction>
    suspend fun reassignScan(
        scanUuid: String,
        targetPhoneRaw: String,
        nowEpochMs: Long,
    ): Result<Unit>
    suspend fun getAuditLogs(limit: Int = 100): List<AuditLogEntry>
    suspend fun exportBackup(nowEpochMs: Long): BackupPayload
    suspend fun importBackup(
        payload: BackupPayload,
        conflictMode: BackupConflictMode,
        nowEpochMs: Long,
    ): BackupRestoreSummary
}
