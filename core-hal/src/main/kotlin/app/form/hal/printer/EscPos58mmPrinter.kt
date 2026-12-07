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
    private val portPath: String = DEFAULT_PORT_PATH,
    private val baudRate: Int = DEFAULT_BAUD_RATE,
    beforeOpen: () -> Unit = {},
    opener: SerialTransportOpener = DefaultSerialTransportOpener,
) {
    val name: String = "58mm Thermal ($portPath @ $baudRate)"

    private val serial = ManagedSerialPort(portPath, baudRate, beforeOpen, opener)
    private val printMutex = Mutex()

    suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        File(portPath).exists()
    }

    suspend fun printEncodedJob(job: EscPosBandEncoder.EncodedJob): Result<Long> = printMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val startedAt = System.nanoTime() / 1_000_000L
                val port = serial.ensureOpen()
                    ?: error("Cannot open thermal printer port $portPath @ $baudRate")
                for (chunk in job.chunks) {
                    val written = port.write(chunk, 0, chunk.size)
                    if (written != chunk.size) {
                        serial.invalidate(port)
                        error("Short chunk write on $portPath: expected ${chunk.size}, wrote $written")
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
