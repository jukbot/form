package app.form.hal

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ManagedSerialPort(
    private val portPath: String,
    private val baudRate: Int,
    private val beforeOpen: () -> Unit = {},
    private val opener: SerialTransportOpener = DefaultSerialTransportOpener,
) {
    private val mutex = Mutex()

    @Volatile
    private var transport: SerialTransport? = null

    val isOpen: Boolean
        get() = transport?.isOpen == true

    suspend fun ensureOpen(): SerialTransport? = mutex.withLock {
        val current = transport
        if (current != null && current.isOpen) return current
        val opened = opener(portPath, baudRate, beforeOpen)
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
