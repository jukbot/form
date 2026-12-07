package app.form.admin

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware/OS-backed AndroidKeyStore AES-256-GCM envelope for wrapping secrets at rest
 * (such as the SQLCipher database passphrase) without relying on deprecated EncryptedSharedPreferences.
 */
object KeystoreCrypto {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "form_kiosk_master_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private const val PREFS_DB_KEY = "form_db_key_store"
    private const val KEY_WRAPPED_DB_PASS = "wrapped_db_passphrase_v1"

    fun encrypt(plaintext: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): ByteArray? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size < 2 + GCM_IV_BYTES) return null
        val ivLen = combined[0].toInt() and 0xFF
        if (ivLen != GCM_IV_BYTES || combined.size <= 1 + ivLen) return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_BITS, combined, 1, ivLen)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
        cipher.doFinal(combined, 1 + ivLen, combined.size - 1 - ivLen)
    }.getOrNull()

    /**
     * Loads or generates a 32-byte SQLCipher passphrase wrapped with AndroidKeyStore.
     * Caller should zero the returned byte array immediately after opening the database.
     * Refuses to overwrite an existing wrapped passphrase on unwrap failure so encrypted DB data is never silently orphaned.
     */
    fun getOrCreateDbPassphrase(context: Context): ByteArray {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_DB_KEY, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_WRAPPED_DB_PASS, null)
        if (existing != null) {
            val decrypted = decrypt(existing)
            if (decrypted != null && decrypted.size == 32) {
                return decrypted
            }
            decrypted?.fill(0)
            error("Stored database passphrase could not be decrypted by AndroidKeyStore")
        }
        val fresh = ByteArray(32)
        SecureRandom().nextBytes(fresh)
        prefs.edit().putString(KEY_WRAPPED_DB_PASS, encrypt(fresh)).commit()
        return fresh
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }
}
