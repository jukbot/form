package app.form.data

import androidx.room.withTransaction
import app.form.model.AuditAction
import app.form.model.AuditLogEntry
import app.form.model.BackupConflictMode
import app.form.model.BackupPayload
import app.form.model.BackupRestoreSummary
import app.form.model.CanonicalScan
import app.form.model.PhoneNormalizer
import app.form.model.ScanRepository
import app.form.model.UserLookupResult
import app.form.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

class RoomScanRepository(
    private val db: FormDatabase,
    private val onDeleteScanReports: (Collection<String>) -> Unit = {},
    private val onDeleteAllReports: () -> Unit = {},
) : ScanRepository {
    private val userDao = db.userDao()
    private val scanDao = db.scanDao()
    private val auditLogDao = db.auditLogDao()

    override suspend fun findUserByPhone(phoneNormalized: String): UserLookupResult? = withContext(Dispatchers.IO) {
        val normalized = PhoneNormalizer.normalize(phoneNormalized) ?: return@withContext null
        val user = userDao.findByPhone(normalized) ?: return@withContext null
        val latest = scanDao.latestTimestampForUser(user.userUuid)
        val count = scanDao.countForUser(user.userUuid)
        UserLookupResult(
            profile = user.toDomain(),
            maskedPhone = PhoneNormalizer.mask(user.phoneNormalized),
            latestScanEpochMs = latest,
            totalScans = count,
        )
    }

    override suspend fun upsertUser(profile: UserProfile, nowEpochMs: Long) = withContext(Dispatchers.IO) {
        val existing = userDao.findByUuid(profile.userUuid)
        val mergedProfile = if (profile.pdpaAcceptedAtEpochMs == null && existing?.pdpaAcceptedAtEpochMs != null) {
            profile.copy(pdpaAcceptedAtEpochMs = existing.pdpaAcceptedAtEpochMs)
        } else {
            profile
        }
        val entity = UserEntity.fromDomain(
            profile = mergedProfile,
            nowEpochMs = nowEpochMs,
            createdAtUtc = existing?.createdAtUtc ?: nowEpochMs,
        )
        userDao.upsert(entity)
    }

    override suspend fun saveScan(
        scan: CanonicalScan,
        overwriteScanUuid: String?,
        pdfLocalPath: String?,
    ): CanonicalScan = withContext(Dispatchers.IO) {
        val targetScan = if (overwriteScanUuid != null) {
            scan.copy(scanUuid = overwriteScanUuid)
        } else {
            scan
        }
        db.withTransaction {
            val user = userDao.findByUuid(targetScan.userUuid)
            if (user == null) {
                error("Cannot save scan for missing user ${targetScan.userUuid}")
            }
            scanDao.upsert(ScanEntity.fromDomain(targetScan, pdfLocalPath = pdfLocalPath))
        }
        targetScan
    }

    override suspend fun getScansForUser(userUuid: String, limit: Int): List<CanonicalScan> = withContext(Dispatchers.IO) {
        scanDao.listForUser(userUuid, limit).map { it.toDomain() }
    }

    override suspend fun getLatestScanEpochMs(): Long? = withContext(Dispatchers.IO) {
        scanDao.globalLatestTimestamp()
    }

    override suspend fun deleteScan(scanUuid: String, nowEpochMs: Long): Boolean = withContext(Dispatchers.IO) {
        val deleted = db.withTransaction {
            val existing = scanDao.findByUuid(scanUuid) ?: return@withTransaction false
            val removed = scanDao.deleteByUuid(scanUuid) > 0
            if (removed) {
                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.SCAN_DELETE.name,
                        sourceRef = scanUuid,
                        targetRef = existing.userUuid,
                        createdAtUtc = nowEpochMs,
                    ),
                )
            }
            removed
        }
        if (deleted) {
            runCatching { onDeleteScanReports(listOf(scanUuid)) }
        }
        deleted
    }

    override suspend fun deleteScans(scanUuids: Collection<String>, nowEpochMs: Long): Int = withContext(Dispatchers.IO) {
        val uniqueIds = scanUuids.distinct()
        if (uniqueIds.isEmpty()) return@withContext 0
        val deletedIds = db.withTransaction {
            val removedIds = ArrayList<String>(uniqueIds.size)
            for (chunk in uniqueIds.chunked(500)) {
                val existing = scanDao.findByUuids(chunk)
                if (existing.isEmpty()) continue
                val existingIds = existing.map { it.scanUuid }
                scanDao.deleteByUuids(existingIds)
                auditLogDao.insertAll(
                    existing.map { row ->
                        AuditLogEntity(
                            action = AuditAction.SCAN_DELETE.name,
                            sourceRef = row.scanUuid,
                            targetRef = row.userUuid,
                            createdAtUtc = nowEpochMs,
                        )
                    },
                )
                removedIds.addAll(existingIds)
            }
            removedIds
        }
        if (deletedIds.isNotEmpty()) {
            runCatching { onDeleteScanReports(deletedIds) }
        }
        deletedIds.size
    }

    override suspend fun deleteUserAndScans(userUuid: String, nowEpochMs: Long): List<String> = withContext(Dispatchers.IO) {
        val scanUuids = db.withTransaction {
            val user = userDao.findByUuid(userUuid) ?: return@withTransaction emptyList()
            val uuids = scanDao.listUuidsForUser(userUuid)
            scanDao.deleteForUser(userUuid)
            userDao.deleteByUuid(userUuid)
            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.USER_SELF_DELETE.name,
                    sourceRef = PhoneNormalizer.mask(user.phoneNormalized),
                    targetRef = "scans:${uuids.size}",
                    createdAtUtc = nowEpochMs,
                ),
            )
            uuids
        }
        if (scanUuids.isNotEmpty()) {
            runCatching { onDeleteScanReports(scanUuids) }
        }
        scanUuids
    }

    override suspend fun deleteAllData(nowEpochMs: Long) = withContext(Dispatchers.IO) {
        db.withTransaction {
            scanDao.deleteAll()
            userDao.deleteAll()
            auditLogDao.deleteAll()
            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.DELETE_ALL.name,
                    sourceRef = "ALL",
                    targetRef = "EMPTY",
                    createdAtUtc = nowEpochMs,
                ),
            )
        }
        runCatching { onDeleteAllReports() }
        Unit
    }

    override suspend fun renameOrMergePhone(
        oldPhoneRaw: String,
        newPhoneRaw: String,
        nowEpochMs: Long,
    ): Result<AuditAction> = withContext(Dispatchers.IO) {
        runCatching {
            val oldNorm = PhoneNormalizer.normalize(oldPhoneRaw)
                ?: error("เบอร์เดิมไม่ถูกต้อง")
            val newNorm = PhoneNormalizer.normalize(newPhoneRaw)
                ?: error("เบอร์ใหม่ไม่ถูกต้อง")
            require(oldNorm != newNorm) { "เบอร์เดิมและเบอร์ใหม่ต้องไม่ซ้ำกัน" }

            db.withTransaction {
                val oldMasked = PhoneNormalizer.mask(oldNorm)
                val newMasked = PhoneNormalizer.mask(newNorm)
                val sourceUser = userDao.findByPhone(oldNorm)
                    ?: error("ไม่พบประวัติของเบอร์ $oldMasked")
                val targetUser = userDao.findByPhone(newNorm)

                if (targetUser == null) {
                    userDao.updatePhone(sourceUser.userUuid, newNorm, nowEpochMs)
                    auditLogDao.insert(
                        AuditLogEntity(
                            action = AuditAction.PHONE_RENAME.name,
                            sourceRef = oldMasked,
                            targetRef = newMasked,
                            createdAtUtc = nowEpochMs,
                        ),
                    )
                    AuditAction.PHONE_RENAME
                } else {
                    if (targetUser.pdpaAcceptedAtEpochMs == null && sourceUser.pdpaAcceptedAtEpochMs != null) {
                        userDao.upsert(
                            targetUser.copy(
                                pdpaAcceptedAtEpochMs = sourceUser.pdpaAcceptedAtEpochMs,
                                updatedAtUtc = nowEpochMs,
                            ),
                        )
                    }
                    scanDao.reassignUserScans(sourceUser.userUuid, targetUser.userUuid)
                    userDao.deleteByUuid(sourceUser.userUuid)
                    auditLogDao.insert(
                        AuditLogEntity(
                            action = AuditAction.PHONE_MERGE.name,
                            sourceRef = "$oldMasked(${sourceUser.userUuid.take(8)})",
                            targetRef = "$newMasked(${targetUser.userUuid.take(8)})",
                            createdAtUtc = nowEpochMs,
                        ),
                    )
                    AuditAction.PHONE_MERGE
                }
            }
        }
    }

    override suspend fun reassignScan(
        scanUuid: String,
        targetPhoneRaw: String,
        nowEpochMs: Long,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val targetNorm = PhoneNormalizer.normalize(targetPhoneRaw)
                ?: error("เบอร์ปลายทางไม่ถูกต้อง")
            db.withTransaction {
                val scan = scanDao.findByUuid(scanUuid)
                    ?: error("ไม่พบรายการสแกน $scanUuid")
                val targetUser = userDao.findByPhone(targetNorm)
                    ?: UserEntity(
                        userUuid = UUID.randomUUID().toString(),
                        phoneNormalized = targetNorm,
                        gender = scan.sexAtScan,
                        birthYear = yearFromEpoch(nowEpochMs) - scan.ageAtScan,
                        heightCm = scan.heightCmAtScan,
                        createdAtUtc = nowEpochMs,
                        updatedAtUtc = nowEpochMs,
                    ).also { userDao.upsert(it) }

                scanDao.reassignSingleScan(scanUuid, targetUser.userUuid)
                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.SCAN_REASSIGN.name,
                        sourceRef = "${scanUuid.take(8)}:${scan.userUuid.take(8)}",
                        targetRef = "${PhoneNormalizer.mask(targetNorm)}:${targetUser.userUuid.take(8)}",
                        createdAtUtc = nowEpochMs,
                    ),
                )
            }
        }
    }

    override suspend fun getAuditLogs(limit: Int): List<AuditLogEntry> = withContext(Dispatchers.IO) {
        auditLogDao.listRecent(limit).map { row ->
            AuditLogEntry(
                logId = row.logId,
                action = AuditAction.valueOf(row.action),
                sourceRef = row.sourceRef,
                targetRef = row.targetRef,
                createdAtEpochMs = row.createdAtUtc,
            )
        }
    }

    override suspend fun listRecentScansWithUsers(
        limit: Int,
        query: String,
    ): Pair<List<CanonicalScan>, List<UserProfile>> =
        withContext(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val cleaned = query.trim().filter { it.isDigit() || it.isLetter() }
            val entities = if (cleaned.isEmpty()) {
                scanDao.listRecent(limit)
            } else {
                lookupScansByPhoneOrFallback(query = query, cleaned = cleaned, limit = limit)
            }
            val scans = entities.map { it.toDomain() }
            val userUuids = scans.map { it.userUuid }.distinct()
            val users = if (userUuids.isEmpty()) {
                emptyList()
            } else {
                userUuids.chunked(500).flatMap { chunk ->
                    userDao.findByUuids(chunk)
                }.map { it.toDomain(nowMs) }
            }
            scans to users
        }

    private suspend fun lookupScansByPhoneOrFallback(
        query: String,
        cleaned: String,
        limit: Int,
    ): List<ScanEntity> {
        val exactPhone = PhoneNormalizer.normalize(query)
        if (exactPhone != null) {
            userDao.findByPhone(exactPhone)?.let { user ->
                return scanDao.listForUser(user.userUuid, limit)
            }
        }
        if (cleaned.length in 3..9 && cleaned.startsWith('0') && cleaned.all { it.isDigit() }) {
            val upperBound = cleaned.dropLast(1) + (cleaned.last() + 1)
            val matchedUuids = userDao.findUuidsByPhonePrefix(cleaned, upperBound)
            if (matchedUuids.isNotEmpty() && matchedUuids.size <= 500) {
                return scanDao.listForUsers(matchedUuids, limit)
            }
        }
        return scanDao.searchByPhoneOrUuid("%$cleaned%", limit)
    }

    override suspend fun exportBackup(nowEpochMs: Long): BackupPayload = withContext(Dispatchers.IO) {
        db.withTransaction {
            val users = userDao.listAll().map { it.toDomain(nowEpochMs) }
            val scans = scanDao.listAll().map { it.toDomain() }
            val audits = getAuditLogs(limit = 500)
            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.BACKUP_EXPORT.name,
                    sourceRef = "users:${users.size}",
                    targetRef = "scans:${scans.size}",
                    createdAtUtc = nowEpochMs,
                ),
            )
            BackupPayload(
                backupSchemaVersion = 1,
                exportedAtEpochMs = nowEpochMs,
                users = users,
                scans = scans,
                auditLogs = audits,
            )
        }
    }

    override suspend fun importBackup(
        payload: BackupPayload,
        conflictMode: BackupConflictMode,
        nowEpochMs: Long,
    ): BackupRestoreSummary = withContext(Dispatchers.IO) {
        require(payload.backupSchemaVersion == SUPPORTED_BACKUP_SCHEMA_VERSION) {
            "Unsupported backup schema version: ${payload.backupSchemaVersion}"
        }
        val birthYearReferenceMs = payload.exportedAtEpochMs.takeIf { it > 0L } ?: nowEpochMs
        db.withTransaction {
            var usersImported = 0
            var usersMerged = 0
            var usersSkipped = 0
            var scansImported = 0
            val existingUsers = userDao.listAll()
            val existingByPhone = HashMap<String, UserEntity>(existingUsers.size + payload.users.size)
            val existingByUuid = HashMap<String, UserEntity>(existingUsers.size + payload.users.size)
            for (u in existingUsers) {
                existingByPhone[u.phoneNormalized] = u
                existingByUuid[u.userUuid] = u
            }

            val uuidMap = mutableMapOf<String, String>()
            val skippedUuids = mutableSetOf<String>()
            val usersToUpsert = ArrayList<UserEntity>(payload.users.size)

            for (profile in payload.users) {
                val norm = PhoneNormalizer.normalize(profile.phoneNormalized)
                if (norm == null) {
                    usersSkipped++
                    skippedUuids.add(profile.userUuid)
                    continue
                }
                val existingByPhoneMatch = existingByPhone[norm]
                if (existingByPhoneMatch != null) {
                    if (conflictMode == BackupConflictMode.SKIP) {
                        usersSkipped++
                        skippedUuids.add(profile.userUuid)
                    } else {
                        if (existingByPhoneMatch.pdpaAcceptedAtEpochMs == null && profile.pdpaAcceptedAtEpochMs != null) {
                            val updated = existingByPhoneMatch.copy(
                                pdpaAcceptedAtEpochMs = profile.pdpaAcceptedAtEpochMs,
                                updatedAtUtc = nowEpochMs,
                            )
                            usersToUpsert.add(updated)
                            existingByPhone[norm] = updated
                            existingByUuid[updated.userUuid] = updated
                        }
                        usersMerged++
                        uuidMap[profile.userUuid] = existingByPhoneMatch.userUuid
                    }
                } else {
                    val resolvedUuid = if (existingByUuid[profile.userUuid] == null) {
                        profile.userUuid
                    } else {
                        UUID.randomUUID().toString()
                    }
                    val createdEntity = UserEntity.fromDomain(
                        profile = profile.copy(userUuid = resolvedUuid, phoneNormalized = norm),
                        nowEpochMs = birthYearReferenceMs,
                        createdAtUtc = nowEpochMs,
                    ).copy(updatedAtUtc = nowEpochMs)
                    usersToUpsert.add(createdEntity)
                    existingByPhone[norm] = createdEntity
                    existingByUuid[resolvedUuid] = createdEntity
                    usersImported++
                    uuidMap[profile.userUuid] = resolvedUuid
                }
            }
            for (chunk in usersToUpsert.chunked(500)) {
                userDao.upsertAll(chunk)
            }

            val scansToInsert = ArrayList<ScanEntity>(payload.scans.size)
            for (scan in payload.scans) {
                if (scan.userUuid in skippedUuids) continue
                val targetUserUuid = uuidMap[scan.userUuid]
                    ?: scan.userUuid.takeIf { it in existingByUuid }
                    ?: continue
                scansToInsert.add(
                    ScanEntity.fromDomain(
                        scan = scan.copy(userUuid = targetUserUuid),
                        pdfLocalPath = null,
                    ),
                )
            }
            for (chunk in scansToInsert.chunked(500)) {
                val rowIds = scanDao.insertIgnoreAll(chunk)
                scansImported += rowIds.count { it != -1L }
            }

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.BACKUP_IMPORT.name,
                    sourceRef = conflictMode.name,
                    targetRef = "u:$usersImported/m:$usersMerged/s:$scansImported",
                    createdAtUtc = nowEpochMs,
                ),
            )

            BackupRestoreSummary(
                usersImported = usersImported,
                usersMerged = usersMerged,
                usersSkipped = usersSkipped,
                scansImported = scansImported,
            )
        }
    }

    companion object {
        private const val SUPPORTED_BACKUP_SCHEMA_VERSION = 1
    }
}
