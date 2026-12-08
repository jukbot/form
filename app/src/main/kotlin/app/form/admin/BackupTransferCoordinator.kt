package app.form.admin

import app.form.model.BackupConflictMode
import app.form.model.BackupRestoreSummary
import app.form.model.ScanRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupExportSummary(
    val recoveryKey: String,
    val users: Int,
    val scans: Int,
)

/**
 * Coordinates bounded-stream AES-256 backup export/import across temp zip storage so
 * activities stay free of disk/crypto orchestration and imports cannot exhaust storage.
 */
object BackupTransferCoordinator {
    const val MAX_IMPORT_ZIP_BYTES = 20L * 1024L * 1024L

    suspend fun exportToStream(
        repository: ScanRepository,
        outputStream: OutputStream,
        recoveryKey: String,
        cacheDir: File,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Result<BackupExportSummary> = runCatching {
        val tmpZip = File(cacheDir, "export_tmp_$nowEpochMs.zip")
        try {
            outputStream.use { dst ->
                val payload = repository.exportBackup(nowEpochMs)
                BackupCryptoManager.exportEncryptedZip(payload, recoveryKey, tmpZip).getOrThrow()
                tmpZip.inputStream().use { src -> src.copyTo(dst) }
                BackupExportSummary(
                    recoveryKey = recoveryKey,
                    users = payload.users.size,
                    scans = payload.scans.size,
                )
            }
        } finally {
            if (tmpZip.exists()) tmpZip.delete()
        }
    }

    suspend fun importFromStream(
        repository: ScanRepository,
        inputStream: InputStream,
        password: String,
        conflictMode: BackupConflictMode,
        cacheDir: File,
        nowEpochMs: Long = System.currentTimeMillis(),
        maxZipBytes: Long = MAX_IMPORT_ZIP_BYTES,
    ): Result<BackupRestoreSummary> = runCatching {
        val tmpZip = File(cacheDir, "import_tmp_$nowEpochMs.zip")
        try {
            inputStream.use { src ->
                tmpZip.outputStream().use { dst ->
                    copyBounded(src, dst, maxZipBytes)
                }
            }
            val payload = BackupCryptoManager.importEncryptedZip(tmpZip, password).getOrThrow()
            repository.importBackup(payload, conflictMode, nowEpochMs)
        } finally {
            if (tmpZip.exists()) tmpZip.delete()
        }
    }

    internal fun copyBounded(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        val buf = ByteArray(16_384)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= maxBytes) {
                "Backup archive exceeds ${maxBytes / (1024L * 1024L)} MB limit"
            }
            output.write(buf, 0, n)
        }
        return total
    }
}

/**
 * Stateful lifecycle owner for SAF backup export/import flows.
 * Owns [BackupOpState] and transient recovery keys/passwords so [app.form.MainActivity]
 * holds zero backup state or crypto orchestration.
 */
class BackupTransferController(
    private val repository: ScanRepository,
    private val cacheDir: File,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val onUserError: () -> Unit = {},
    private val onSystemError: () -> Unit = {},
) {
    private val _state = MutableStateFlow<BackupOpState>(BackupOpState.Idle)
    val state: StateFlow<BackupOpState> = _state.asStateFlow()

    @Volatile
    private var pendingExportKey: String? = null

    @Volatile
    private var pendingImportPassword: String = ""

    @Volatile
    private var pendingImportMode: BackupConflictMode = BackupConflictMode.MERGE

    fun prepareExportFilename(): String = prepareExport(customPassword = null)!!

    /**
     * Prepares a backup export filename and stores the transient encryption password.
     * Passing `null` generates a random `FORM-XXXX-XXXX-XXXX` recovery key; passing a non-null
     * custom password enforces the 6-character minimum and reports an error state if invalid.
     */
    fun prepareExport(customPassword: String?): String? {
        val resolvedKey = if (customPassword == null) {
            BackupCryptoManager.generateRecoveryKey()
        } else {
            val trimmed = customPassword.trim()
            if (trimmed.length < 6) {
                onUserError()
                _state.value = BackupOpState.Error("กรุณาตั้งรหัสผ่านสำรองข้อมูลอย่างน้อย 6 ตัวอักษร")
                return null
            }
            trimmed
        }
        pendingExportKey = resolvedKey
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(clockMs()))
        return "form-backup-$stamp.zip"
    }

    fun prepareImport(password: String, mode: BackupConflictMode): Boolean {
        if (password.length < 6) {
            onUserError()
            _state.value = BackupOpState.Error("กรุณากรอก Recovery Key / Password อย่างน้อย 6 ตัวอักษร")
            return false
        }
        pendingImportPassword = password
        pendingImportMode = mode
        return true
    }

    fun executeExport(openOutputStream: () -> OutputStream?): Job? {
        val recoveryKey = pendingExportKey
        pendingExportKey = null
        if (recoveryKey == null) return null

        _state.value = BackupOpState.InProgress("กำลังส่งออกไฟล์สำรองข้อมูลเข้ารหัส AES-256...")
        return scope.launch(ioDispatcher) {
            runCatching {
                val out = openOutputStream()
                    ?: error("ไม่สามารถเปิดปลายทางสำหรับเขียนไฟล์ได้")
                BackupTransferCoordinator.exportToStream(
                    repository = repository,
                    outputStream = out,
                    recoveryKey = recoveryKey,
                    cacheDir = cacheDir,
                    nowEpochMs = clockMs(),
                ).getOrThrow()
            }.onSuccess { summary ->
                _state.value = BackupOpState.ExportSuccess(
                    recoveryKey = summary.recoveryKey,
                    users = summary.users,
                    scans = summary.scans,
                )
            }.onFailure { t ->
                onSystemError()
                _state.value = BackupOpState.Error("Export ล้มเหลว: ${t.message}")
            }
        }
    }

    fun executeImport(openInputStream: () -> InputStream?): Job? {
        val password = pendingImportPassword
        val mode = pendingImportMode
        pendingImportPassword = ""
        if (password.isEmpty()) return null

        _state.value = BackupOpState.InProgress("กำลังถอดรหัสและนำเข้าข้อมูล...")
        return scope.launch(ioDispatcher) {
            runCatching {
                val input = openInputStream()
                    ?: error("ไม่สามารถเปิดไฟล์สำรองข้อมูลได้")
                BackupTransferCoordinator.importFromStream(
                    repository = repository,
                    inputStream = input,
                    password = password,
                    conflictMode = mode,
                    cacheDir = cacheDir,
                    nowEpochMs = clockMs(),
                ).getOrThrow()
            }.onSuccess { summary ->
                _state.value = BackupOpState.ImportSuccess(summary)
            }.onFailure { t ->
                onSystemError()
                _state.value = BackupOpState.Error("Import ล้มเหลว: ${t.message}")
            }
        }
    }

    fun clearPendingExport() {
        pendingExportKey = null
    }

    fun clearPendingImport() {
        pendingImportPassword = ""
    }

    fun resetState() {
        pendingExportKey = null
        pendingImportPassword = ""
        _state.value = BackupOpState.Idle
    }
}
