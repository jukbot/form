package app.form.hal.printer

import app.form.hal.DefaultSerialTransportOpener
import app.form.hal.ManagedSerialPort
import app.form.hal.SerialTransportOpener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 58mm thermal ESC/POS printer on /dev/ttyS5 @ 4800 baud.
 * Paces chunk writes to match 4800 baud (~480 bytes/sec) so the printer SRAM buffer never overflows.
 */
class EscPos58mmPrinter(
    portPath: String = DEFAULT_PORT_PATH,
    private val baudRate: Int = DEFAULT_BAUD_RATE,
    beforeOpen: () -> Unit = {},
    opener: SerialTransportOpener = DefaultSerialTransportOpener,
) {
    private val serial = ManagedSerialPort(portPath, baudRate, beforeOpen, opener)
    private val printMutex = Mutex()

    val currentPortPath: String
        get() = serial.currentPortPath

    val name: String
        get() = if (currentPortPath.isBlank()) {
            "58mm Thermal (None)"
        } else {
            "58mm Thermal ($currentPortPath @ $baudRate)"
        }

    suspend fun updatePortPath(newPath: String) {
        serial.updatePortPath(newPath)
    }

    suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        val path = currentPortPath
        path.isNotBlank() && File(path).exists()
    }

    suspend fun printEncodedJob(job: EscPosBandEncoder.EncodedJob): Result<Long> = printMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val path = currentPortPath
                if (path.isBlank()) {
                    error("58mm thermal printer port is not configured (None)")
                }
                val startedAt = System.nanoTime() / 1_000_000L
                val port = serial.ensureOpen()
                    ?: error("Cannot open thermal printer port $path @ $baudRate")
                for (chunk in job.chunks) {
                    val written = port.write(chunk, 0, chunk.size)
                    if (written != chunk.size) {
                        serial.invalidate(port)
                        error("Short chunk write on $path: expected ${chunk.size}, wrote $written")
                    }
                    delay(pacingDelayMs(chunk.size))
                }
                (System.nanoTime() / 1_000_000L) - startedAt
            }
        }
    }

    suspend fun closeForHandoff() {
        serial.close()
    }

    private fun pacingDelayMs(bytesSent: Int): Long {
        val wireMs = (bytesSent * 10_000L) / baudRate
        return wireMs + 15L
    }

    companion object {
        const val DEFAULT_PORT_PATH = "/dev/ttyS5"
        const val DEFAULT_BAUD_RATE = 4800
    }
}
