package app.form.admin

import app.form.model.BackupPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

/**
 * Exports and imports portable `export.json` backups wrapped inside AES-256 encrypted `.zip`
 * archives via `zip4j`, avoiding raw `.db` dumps or redundant PDF archives.
 */
object BackupCryptoManager {
    private const val EXPORT_ENTRY_NAME = "export.json"
    private const val SUPPORTED_SCHEMA_VERSION = 1
    private const val MAX_EXPORT_JSON_BYTES = 16 * 1024 * 1024 // 16 MB decompression cap on 2 GB RAM
    private const val KEY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    fun generateRecoveryKey(): String {
        val rng = SecureRandom()
        fun chunk(): String = buildString(4) {
            repeat(4) { append(KEY_ALPHABET[rng.nextInt(KEY_ALPHABET.length)]) }
        }
        return "FORM-${chunk()}-${chunk()}-${chunk()}"
    }

    fun exportEncryptedZip(
        payload: BackupPayload,
        password: String,
        outputZip: File,
    ): Result<File> = runCatching {
        require(password.length >= 6) { "Recovery password must be at least 6 characters" }
        outputZip.parentFile?.let { if (!it.exists()) it.mkdirs() }
        if (outputZip.exists()) outputZip.delete()

        val jsonBytes = json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8)
        val params = ZipParameters().apply {
            fileNameInZip = EXPORT_ENTRY_NAME
            isEncryptFiles = true
            encryptionMethod = EncryptionMethod.AES
            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        }

        val pwChars = password.toCharArray()
        try {
            ZipFile(outputZip, pwChars).use { zipFile ->
                ByteArrayInputStream(jsonBytes).use { stream ->
                    zipFile.addStream(stream, params)
                }
            }
        } finally {
            pwChars.fill('\u0000')
        }
        outputZip
    }

    fun importEncryptedZip(
        inputZip: File,
        password: String,
    ): Result<BackupPayload> = runCatching {
        require(inputZip.exists()) { "Backup file not found: ${inputZip.absolutePath}" }
        val pwChars = password.toCharArray()
        val rawBytes = try {
            ZipFile(inputZip, pwChars).use { zipFile ->
                val header = zipFile.getFileHeader(EXPORT_ENTRY_NAME)
                    ?: error("Missing $EXPORT_ENTRY_NAME in backup archive")
                require(header.isEncrypted && header.encryptionMethod == EncryptionMethod.AES) {
                    "Backup archive must be AES encrypted"
                }
                zipFile.getInputStream(header).use { input ->
                    readBoundedUtf8Bytes(input, MAX_EXPORT_JSON_BYTES)
                }
            }
        } finally {
            pwChars.fill('\u0000')
        }
        val payload = json.decodeFromString<BackupPayload>(rawBytes.toString(StandardCharsets.UTF_8))
        require(payload.backupSchemaVersion == SUPPORTED_SCHEMA_VERSION) {
            "Unsupported backup schema version: ${payload.backupSchemaVersion}"
        }
        payload
    }

    private fun readBoundedUtf8Bytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            require(total <= maxBytes) { "Backup JSON exceeds ${maxBytes / (1024 * 1024)} MB safety limit" }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }
}
