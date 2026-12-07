package app.form.admin

import android.content.Context
import android.os.SystemClock
import app.form.hal.hexToBytes
import app.form.hal.toHexString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

interface PinStorage {
    var saltHex: String?
    var hashHex: String?
    var failedAttempts: Int
    var lockoutUntilMs: Long
    var lockoutLevel: Int
    var pinLength: Int
}

class SharedPrefsPinStorage(context: Context) : PinStorage {
    private val prefs = context.applicationContext.getSharedPreferences("form_admin_security", Context.MODE_PRIVATE)

    override var saltHex: String?
        get() = prefs.getString(KEY_SALT, null)
        set(value) { prefs.edit().putString(KEY_SALT, value).apply() }

    override var hashHex: String?
        get() = prefs.getString(KEY_HASH, null)
        set(value) { prefs.edit().putString(KEY_HASH, value).apply() }

    override var failedAttempts: Int
        get() = prefs.getInt(KEY_FAILED, 0)
        set(value) { prefs.edit().putInt(KEY_FAILED, value).apply() }

    override var lockoutUntilMs: Long
        get() = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        set(value) { prefs.edit().putLong(KEY_LOCKOUT_UNTIL, value).apply() }

    override var lockoutLevel: Int
        get() = prefs.getInt(KEY_LOCKOUT_LEVEL, 0)
        set(value) { prefs.edit().putInt(KEY_LOCKOUT_LEVEL, value).apply() }

    override var pinLength: Int
        get() = prefs.getInt(KEY_PIN_LENGTH, 0)
        set(value) { prefs.edit().putInt(KEY_PIN_LENGTH, value).apply() }

    companion object {
        private const val KEY_SALT = "pin_salt_hex"
        private const val KEY_HASH = "pin_hash_hex"
        private const val KEY_FAILED = "pin_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "pin_lockout_until_ms"
        private const val KEY_LOCKOUT_LEVEL = "pin_lockout_level"
        private const val KEY_PIN_LENGTH = "pin_length"
    }
}

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data class Invalid(val attemptsRemaining: Int) : PinVerifyResult
    data class LockedOut(val remainingMs: Long) : PinVerifyResult
}

/**
 * PBKDF2-HMAC-SHA256 admin PIN guard with monotonic lockout clock and 2-minute session timeout.
 */
class AdminPinManager(
    private val storage: PinStorage,
    private val clockMs: () -> Long = ::defaultMonotonicClockMs,
) {
    private val rng = SecureRandom()

    @Volatile
    private var lastAuthAtMs: Long = 0L

    fun isDefaultPin(): Boolean = storage.hashHex == null

    @Synchronized
    fun currentLockoutRemainingMs(): Long {
        val now = clockMs()
        val lockedUntil = normalizedLockoutUntil(now)
        return (lockedUntil - now).coerceAtLeast(0L)
    }

    fun autoLoginLength(): Int =
        if (isDefaultPin()) DEFAULT_PIN.length else storage.pinLength.takeIf { it in 4..8 } ?: 6

    suspend fun verifyAsync(pin: String): PinVerifyResult = withContext(Dispatchers.Default) {
        verify(pin)
    }

    suspend fun setPinAsync(newPin: String) = withContext(Dispatchers.Default) {
        setPin(newPin)
    }

    /**
     * Checks whether [pin] matches and enforces the exact same 5-strike exponential lockout
     * policy as [verify] so automated callers cannot brute-force PINs without throttling.
     */
    suspend fun trySilentMatch(pin: String): Boolean = withContext(Dispatchers.Default) {
        verify(pin) == PinVerifyResult.Success
    }

    @Synchronized
    fun verify(pin: String): PinVerifyResult {
        val now = clockMs()
        val lockedUntil = normalizedLockoutUntil(now)
        if (now < lockedUntil) {
            return PinVerifyResult.LockedOut(lockedUntil - now)
        }

        if (matchesPin(pin)) {
            storage.failedAttempts = 0
            storage.lockoutUntilMs = 0L
            storage.lockoutLevel = 0
            lastAuthAtMs = now
            return PinVerifyResult.Success
        }

        val failures = storage.failedAttempts + 1
        if (failures >= MAX_FAILURES) {
            val nextLevel = storage.lockoutLevel + 1
            val lockoutDurationMs = (BASE_LOCKOUT_MS shl (nextLevel - 1).coerceAtMost(4)).coerceAtMost(MAX_LOCKOUT_MS)
            storage.failedAttempts = 0
            storage.lockoutLevel = nextLevel
            storage.lockoutUntilMs = now + lockoutDurationMs
            return PinVerifyResult.LockedOut(lockoutDurationMs)
        }

        storage.failedAttempts = failures
        return PinVerifyResult.Invalid(MAX_FAILURES - failures)
    }

    @Synchronized
    fun setPin(newPin: String) {
        require(newPin.length in 4..8 && newPin.all { it.isDigit() }) {
            "Admin PIN must be 4–8 numeric digits"
        }
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val hash = pbkdf2(newPin, salt)
        storage.saltHex = salt.toHexString(separator = "")
        storage.hashHex = hash.toHexString(separator = "")
        storage.pinLength = newPin.length
        storage.failedAttempts = 0
        storage.lockoutUntilMs = 0L
        storage.lockoutLevel = 0
    }

    @Synchronized
    fun resetPinOffline(keepSessionActive: Boolean = false) {
        storage.saltHex = null
        storage.hashHex = null
        storage.pinLength = 0
        storage.failedAttempts = 0
        storage.lockoutUntilMs = 0L
        storage.lockoutLevel = 0
        lastAuthAtMs = if (keepSessionActive) clockMs() else 0L
    }

    fun isSessionActive(): Boolean = remainingSessionMs() > 0L

    fun remainingSessionMs(): Long {
        val authAt = lastAuthAtMs
        if (authAt <= 0L) return 0L
        return (SESSION_TIMEOUT_MS - (clockMs() - authAt)).coerceAtLeast(0L)
    }

    fun touchSession() {
        if (isSessionActive()) {
            lastAuthAtMs = clockMs()
        }
    }

    fun logout() {
        lastAuthAtMs = 0L
    }

    private fun normalizedLockoutUntil(now: Long): Long {
        val raw = storage.lockoutUntilMs
        if (raw <= 0L) return 0L
        // Monotonic elapsedRealtime resets across device reboot; clamp stale future timestamps.
        if (raw > now + MAX_LOCKOUT_MS) {
            val clamped = now + BASE_LOCKOUT_MS
            storage.lockoutUntilMs = clamped
            return clamped
        }
        return raw
    }

    private fun matchesPin(pin: String): Boolean = if (isDefaultPin()) {
        MessageDigest.isEqual(pin.toByteArray(Charsets.UTF_8), DEFAULT_PIN.toByteArray(Charsets.UTF_8))
    } else {
        val salt = runCatching { storage.saltHex?.hexToBytes() }.getOrNull()
        val expectedHash = runCatching { storage.hashHex?.hexToBytes() }.getOrNull()
        if (salt == null || expectedHash == null) {
            false
        } else {
            val actual = pbkdf2(pin, salt)
            MessageDigest.isEqual(actual, expectedHash)
        }
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        const val DEFAULT_PIN = "0000"
        const val MAX_FAILURES = 5
        const val BASE_LOCKOUT_MS = 5L * 60_000L
        const val MAX_LOCKOUT_MS = 60L * 60_000L
        const val SESSION_TIMEOUT_MS = 3L * 60_000L
        private const val ITERATIONS = 65_536
        private const val KEY_BITS = 256

        private fun defaultMonotonicClockMs(): Long =
            runCatching { SystemClock.elapsedRealtime() }.getOrElse { System.nanoTime() / 1_000_000L }
    }
}
