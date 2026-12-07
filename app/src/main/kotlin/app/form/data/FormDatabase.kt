package app.form.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.form.admin.KeystoreCrypto
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        UserEntity::class,
        ScanEntity::class,
        AuditLogEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class FormDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun scanDao(): ScanDao
    abstract fun auditLogDao(): AuditLogDao

    fun shrinkMemory() {
        runCatching {
            openHelper.writableDatabase.execSQL("PRAGMA shrink_memory;")
        }
    }

    companion object {
        private const val DB_NAME = "form_kiosk_enc.db"

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scans_measured_at_utc` ON `scans` (`measured_at_utc`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_log_created_at_utc` ON `audit_log` (`created_at_utc`)")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `pdpa_accepted_at_epoch_ms` INTEGER")
            }
        }

        fun create(context: Context): FormDatabase {
            val appContext = context.applicationContext
            System.loadLibrary("sqlcipher")
            val passphrase = KeystoreCrypto.getOrCreateDbPassphrase(appContext)
            try {
                val factory = SupportOpenHelperFactory(passphrase.copyOf())
                return Room.databaseBuilder(appContext, FormDatabase::class.java, DB_NAME)
                    .openHelperFactory(factory)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addCallback(
                        object : Callback() {
                            override fun onOpen(db: SupportSQLiteDatabase) {
                                super.onOpen(db)
                                db.execSQL("PRAGMA synchronous = FULL;")
                                db.execSQL("PRAGMA cache_size = -2000;")
                            }
                        },
                    )
                    .build()
            } finally {
                passphrase.fill(0)
            }
        }
    }
}
