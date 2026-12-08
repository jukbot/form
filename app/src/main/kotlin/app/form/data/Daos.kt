package app.form.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE phone_normalized = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): UserEntity?

    @Query("SELECT user_uuid FROM users WHERE phone_normalized >= :prefix AND phone_normalized < :upperBound")
    suspend fun findUuidsByPhonePrefix(prefix: String, upperBound: String): List<String>

    @Query("SELECT * FROM users WHERE user_uuid = :userUuid LIMIT 1")
    suspend fun findByUuid(userUuid: String): UserEntity?

    @Query("SELECT * FROM users WHERE user_uuid IN (:uuids)")
    suspend fun findByUuids(uuids: List<String>): List<UserEntity>

    @Query("SELECT * FROM users ORDER BY created_at_utc ASC")
    suspend fun listAll(): List<UserEntity>

    // Must use @Upsert (INSERT ... ON CONFLICT DO UPDATE), NEVER REPLACE:
    // SQLite REPLACE executes DELETE+INSERT which triggers ON DELETE CASCADE on scans.
    @Upsert
    suspend fun upsert(user: UserEntity)

    @Upsert
    suspend fun upsertAll(users: List<UserEntity>)

    @Query("UPDATE users SET phone_normalized = :newPhone, updated_at_utc = :nowUtc WHERE user_uuid = :userUuid")
    suspend fun updatePhone(userUuid: String, newPhone: String, nowUtc: Long)

    @Query("DELETE FROM users WHERE user_uuid = :userUuid")
    suspend fun deleteByUuid(userUuid: String)

    @Query("DELETE FROM users")
    suspend fun deleteAll()
}

@Dao
interface ScanDao {
    @Upsert
    suspend fun upsert(scan: ScanEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(scans: List<ScanEntity>): List<Long>

    @Query("SELECT * FROM scans WHERE user_uuid = :userUuid ORDER BY measured_at_utc DESC LIMIT :limit")
    suspend fun listForUser(userUuid: String, limit: Int): List<ScanEntity>

    @Query("SELECT * FROM scans WHERE user_uuid IN (:userUuids) ORDER BY measured_at_utc DESC LIMIT :limit")
    suspend fun listForUsers(userUuids: List<String>, limit: Int): List<ScanEntity>

    @Query("SELECT scan_uuid FROM scans WHERE user_uuid = :userUuid")
    suspend fun listUuidsForUser(userUuid: String): List<String>

    @Query("SELECT * FROM scans ORDER BY measured_at_utc DESC LIMIT :limit")
    suspend fun listRecent(limit: Int): List<ScanEntity>

    @Query(
        """
        SELECT s.* FROM scans s
        LEFT JOIN users u ON s.user_uuid = u.user_uuid
        WHERE u.phone_normalized LIKE :pattern
           OR s.scan_uuid LIKE :pattern
           OR REPLACE(s.scan_uuid, '-', '') LIKE :pattern
        ORDER BY s.measured_at_utc DESC
        LIMIT :limit
        """,
    )
    suspend fun searchByPhoneOrUuid(pattern: String, limit: Int): List<ScanEntity>

    @Query("SELECT * FROM scans ORDER BY measured_at_utc DESC")
    suspend fun listAll(): List<ScanEntity>

    @Query("SELECT * FROM scans WHERE scan_uuid = :scanUuid LIMIT 1")
    suspend fun findByUuid(scanUuid: String): ScanEntity?

    @Query("SELECT * FROM scans WHERE scan_uuid IN (:scanUuids)")
    suspend fun findByUuids(scanUuids: List<String>): List<ScanEntity>

    @Query("SELECT COUNT(*) FROM scans WHERE user_uuid = :userUuid")
    suspend fun countForUser(userUuid: String): Int

    @Query("SELECT MAX(measured_at_utc) FROM scans WHERE user_uuid = :userUuid")
    suspend fun latestTimestampForUser(userUuid: String): Long?

    @Query("SELECT MAX(measured_at_utc) FROM scans")
    suspend fun globalLatestTimestamp(): Long?

    @Query("UPDATE scans SET user_uuid = :targetUserUuid WHERE user_uuid = :sourceUserUuid")
    suspend fun reassignUserScans(sourceUserUuid: String, targetUserUuid: String): Int

    @Query("UPDATE scans SET user_uuid = :targetUserUuid WHERE scan_uuid = :scanUuid")
    suspend fun reassignSingleScan(scanUuid: String, targetUserUuid: String): Int

    @Query("DELETE FROM scans WHERE scan_uuid = :scanUuid")
    suspend fun deleteByUuid(scanUuid: String): Int

    @Query("DELETE FROM scans WHERE scan_uuid IN (:scanUuids)")
    suspend fun deleteByUuids(scanUuids: List<String>): Int

    @Query("DELETE FROM scans WHERE user_uuid = :userUuid")
    suspend fun deleteForUser(userUuid: String): Int

    @Query("DELETE FROM scans")
    suspend fun deleteAll()
}

@Dao
interface AuditLogDao {
    @Insert
    suspend fun insert(entry: AuditLogEntity)

    @Insert
    suspend fun insertAll(entries: List<AuditLogEntity>)

    @Query("SELECT * FROM audit_log ORDER BY created_at_utc DESC, log_id DESC LIMIT :limit")
    suspend fun listRecent(limit: Int): List<AuditLogEntity>

    @Query("DELETE FROM audit_log")
    suspend fun deleteAll()
}
