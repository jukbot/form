package app.form.hal.printer

import app.form.hal.ReportPrinter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

enum class LanPrintMode {
    IPP_631,
    RAW_TCP_9100,
}

/**
 * Fallback LAN A4 printer supporting driverless IPP (port 631, `application/pdf`)
 * and Raw TCP (port 9100) for clinics/gyms using network A4 printers instead of USB.
 */
class LanA4Printer(
    private val host: String,
    private val port: Int = DEFAULT_IPP_PORT,
    private val mode: LanPrintMode = LanPrintMode.IPP_631,
    private val ippPath: String = "/ipp/print",
) : ReportPrinter {

    private val printMutex = Mutex()

    override val name: String = "LAN A4 ($host:$port ${mode.name})"

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        if (!isValidLanHost(host) || port !in 1..65535) return@withContext false
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host.trim(), port), PROBE_TIMEOUT_MS)
                true
            }
        }.getOrDefault(false)
    }

    override suspend fun printBytes(payload: ByteArray): Result<Unit> = printMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                require(isValidLanHost(host)) { "Invalid LAN printer host: $host" }
                require(port in 1..65535) { "Invalid LAN printer port: $port" }
                when (mode) {
                    LanPrintMode.RAW_TCP_9100 -> sendRawTcp(payload)
                    LanPrintMode.IPP_631 -> sendIppHttp(payload)
                }
            }
        }
    }

    override suspend fun closeForHandoff() = Unit

    private fun sendRawTcp(payload: ByteArray) {
        val safeHost = host.trim()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(safeHost, port), IO_TIMEOUT_MS)
            socket.soTimeout = IO_TIMEOUT_MS
            socket.getOutputStream().use { out ->
                out.write(payload)
                out.flush()
            }
        }
    }

    private fun sendIppHttp(pdfBytes: ByteArray) {
        val safeHost = host.trim()
        require(isValidLanHost(safeHost)) { "Invalid LAN printer host: $host" }
        val cleanPath = if (ippPath.startsWith("/")) ippPath else "/$ippPath"
        val url = URL("http://$safeHost:$port$cleanPath")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = PROBE_TIMEOUT_MS
            readTimeout = IO_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/ipp")
        }
        try {
            val ippBody = IppRequestBuilder.buildPrintJob(
                printerUri = url.toString().replaceFirst("http://", "ipp://"),
                pdfBytes = pdfBytes,
                requestId = 1,
            )
            conn.setFixedLengthStreamingMode(ippBody.size)
            conn.outputStream.use { it.write(ippBody) }
            val code = conn.responseCode
            if (code !in 200..299) {
                error("LAN IPP Print-Job HTTP $code: ${conn.responseMessage}")
            }
            val ippResp = runCatching { conn.inputStream.use { it.readBytes() } }.getOrNull()
            val ippStatus = ippResp?.let { IppRequestBuilder.parseIppStatusCode(it) }
            if (ippStatus != null && !IppRequestBuilder.isIppSuccess(ippStatus)) {
                error("LAN IPP Print-Job rejected with IPP status 0x${ippStatus.toString(16).padStart(4, '0')}")
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_IPP_PORT = 631
        private const val PROBE_TIMEOUT_MS = 2_000
        private const val IO_TIMEOUT_MS = 10_000
        private val HOSTNAME_REGEX = Regex(
            "^(?=.{1,253}$)[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$"
        )

        fun isValidLanHost(raw: String): Boolean {
            val host = raw.trim()
            if (host.isEmpty()) return false
            if (host.any { it.isWhitespace() || it in "/\\@?#:;" }) return false
            val parts = host.split('.')
            if (parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.all { it.isDigit() } }) {
                return parts.all { it.toIntOrNull() in 0..255 }
            }
            return HOSTNAME_REGEX.matches(host)
        }
    }
}
