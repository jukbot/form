package app.form.hal

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ManagedSerialPort(
    portPath: String,
    private val baudRate: Int,
    private val beforeOpen: () -> Unit = {},
    private val opener: SerialTransportOpener = DefaultSerialTransportOpener,
) {
    private val mutex = Mutex()

    @Volatile
    private var activePortPath: String = portPath.trim()

    @Volatile
    private var transport: SerialTransport? = null

    val currentPortPath: String
        get() = activePortPath

    val isOpen: Boolean
        get() = transport?.isOpen == true

    suspend fun updatePortPath(newPath: String) {
        val normalized = newPath.trim()
        mutex.withLock {
            if (normalized != activePortPath) {
                runCatching { transport?.close() }
                transport = null
                activePortPath = normalized
            }
        }
    }

    suspend fun ensureOpen(): SerialTransport? = mutex.withLock {
        val path = activePortPath
        if (path.isBlank()) return null
        val current = transport
        if (current != null && current.isOpen) return current
        val opened = opener(path, baudRate, beforeOpen)
        transport = opened
        opened
    }

    suspend fun invalidate(failed: SerialTransport) {
        mutex.withLock {
            if (transport === failed) {
                runCatching { failed.close() }
                transport = null
            }
        }
    }

    suspend fun close() {
        mutex.withLock {
            transport?.close()
            transport = null
        }
    }
}
