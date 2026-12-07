package app.form.hal.printer

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import app.form.hal.ReportPrinter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

data class UsbPrinterInfo(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val productName: String?,
    val interfaceClass: Int,
    val interfaceSubclass: Int,
    val interfaceProtocol: Int,
    val isIppOverUsb: Boolean,
    val hasPermission: Boolean,
)

data class IppProbeResult(
    val httpStatusLine: String,
    val supportsPdf: Boolean,
    val rawSnippet: String,
)

/**
 * Driverless IPP-over-USB (USB Class 0x07 / Subclass 0x01 / Protocol 0x04) A4 PDF printer driver.
 * Supports optional VID:PID locking and zero-copy chunked `bulkTransfer`.
 */
class UsbIppA4Printer(
    context: Context,
) : ReportPrinter {

    private val usbManager = context.applicationContext.getSystemService(Context.USB_SERVICE) as UsbManager
    private val printMutex = Mutex()

    @Volatile
    var lockedVendorId: Int? = null

    @Volatile
    var lockedProductId: Int? = null

    override val name: String = "USB IPP A4 Printer"

    fun setLockedDevice(vendorId: Int?, productId: Int?) {
        lockedVendorId = vendorId
        lockedProductId = productId
    }

    fun discoverPrinters(): List<UsbPrinterInfo> {
        val result = mutableListOf<UsbPrinterInfo>()
        for (device in usbManager.deviceList.values) {
            val match = findPrinterInterface(device) ?: continue
            result.add(
                UsbPrinterInfo(
                    deviceName = device.deviceName,
                    vendorId = device.vendorId,
                    productId = device.productId,
                    productName = device.productName,
                    interfaceClass = match.interfaceClass,
                    interfaceSubclass = match.interfaceSubclass,
                    interfaceProtocol = match.interfaceProtocol,
                    isIppOverUsb = match.interfaceProtocol == PROTOCOL_IPP_USB,
                    hasPermission = usbManager.hasPermission(device),
                ),
            )
        }
        return result
    }

    fun findFirstIppDevice(): UsbDevice? {
        val vid = lockedVendorId
        val pid = lockedProductId
        val ippDevices = usbManager.deviceList.values.filter { dev ->
            val iface = findPrinterInterface(dev)
            iface != null && iface.interfaceProtocol == PROTOCOL_IPP_USB
        }
        if (vid != null && pid != null) {
            return ippDevices.firstOrNull { it.vendorId == vid && it.productId == pid }
        }
        return ippDevices.firstOrNull()
    }

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        val dev = findFirstIppDevice() ?: return@withContext false
        usbManager.hasPermission(dev)
    }

    suspend fun probeAttributes(): Result<IppProbeResult> = printMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val ippBody = IppRequestBuilder.buildGetPrinterAttributes()
                val response = sendIppOverUsb(ippBody)
                val responseText = response.toString(StandardCharsets.ISO_8859_1)
                val firstLine = responseText.lineSequence().firstOrNull().orEmpty()
                val supportsPdf = responseText.contains("application/pdf", ignoreCase = true)
                IppProbeResult(
                    httpStatusLine = firstLine.ifBlank { "(empty response)" },
                    supportsPdf = supportsPdf,
                    rawSnippet = responseText.take(600),
                )
            }
        }
    }

    override suspend fun printBytes(payload: ByteArray): Result<Unit> = printMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val ippBody = IppRequestBuilder.buildPrintJob(
                    printerUri = "ipp://localhost/ipp/print",
                    pdfBytes = payload,
                    requestId = 2,
                )
                val response = sendIppOverUsb(ippBody)
                val header = response.toString(StandardCharsets.ISO_8859_1).lineSequence().firstOrNull().orEmpty()
                if (!header.contains("200")) {
                    error("IPP Print-Job failed: $header")
                }
                val body = IppRequestBuilder.extractHttpBody(response)
                val statusCode = body?.let { IppRequestBuilder.parseIppStatusCode(it) }
                if (statusCode != null && !IppRequestBuilder.isIppSuccess(statusCode)) {
                    error("IPP Print-Job rejected with IPP status 0x${statusCode.toString(16).padStart(4, '0')}")
                }
            }
        }
    }

    override suspend fun closeForHandoff() {
        // Connections are opened/closed per job to avoid holding exclusive USB interface claims.
    }

    private fun sendIppOverUsb(ippBody: ByteArray): ByteArray {
        val device = findFirstIppDevice()
            ?: error("No matching IPP-over-USB printer (class 0x07/0x01/0x04) attached")
        if (!usbManager.hasPermission(device)) {
            error("Missing USB permission for ${device.productName ?: device.deviceName}")
        }
        val iface = findPrinterInterface(device)
            ?: error("Printer interface not found on ${device.deviceName}")

        var bulkOut: UsbEndpoint? = null
        var bulkIn: UsbEndpoint? = null
        for (i in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(i)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                if (ep.direction == UsbConstants.USB_DIR_OUT) bulkOut = ep
                if (ep.direction == UsbConstants.USB_DIR_IN) bulkIn = ep
            }
        }
        val outEp = bulkOut ?: error("Bulk OUT endpoint missing")
        val inEp = bulkIn ?: error("Bulk IN endpoint missing")

        val conn = usbManager.openDevice(device) ?: error("Unable to open USB device")
        try {
            check(conn.claimInterface(iface, true)) { "Unable to claim IPP-over-USB interface" }

            val httpHeaders = buildString {
                append("POST /ipp/print HTTP/1.1\r\n")
                append("Host: localhost\r\n")
                append("Content-Type: application/ipp\r\n")
                append("Content-Length: ${ippBody.size}\r\n")
                append("Connection: close\r\n\r\n")
            }.toByteArray(StandardCharsets.US_ASCII)

            val fullReq = ByteArray(httpHeaders.size + ippBody.size)
            System.arraycopy(httpHeaders, 0, fullReq, 0, httpHeaders.size)
            System.arraycopy(ippBody, 0, fullReq, httpHeaders.size, ippBody.size)

            var offset = 0
            while (offset < fullReq.size) {
                val slice = minOf(16_384, fullReq.size - offset)
                // Zero-copy slice transfer directly from fullReq via offset/length overload (API 18+).
                val sent = conn.bulkTransfer(outEp, fullReq, offset, slice, 5_000)
                if (sent <= 0) error("USB bulkTransfer OUT failed ($sent) at offset $offset")
                offset += sent
            }

            val rxOut = ByteArrayOutputStream()
            val rxBuf = ByteArray(4096)
            val deadlineNs = System.nanoTime() + 5_000_000_000L
            var headerEndOffset = -1
            var expectedContentLength = -1
            while (System.nanoTime() < deadlineNs) {
                val read = conn.bulkTransfer(inEp, rxBuf, rxBuf.size, 1_500)
                if (read <= 0) break
                rxOut.write(rxBuf, 0, read)
                val current = rxOut.toByteArray()
                if (headerEndOffset < 0) {
                    val body = IppRequestBuilder.extractHttpBody(current)
                    if (body != null) {
                        headerEndOffset = current.size - body.size
                        val headerText = String(current, 0, headerEndOffset, StandardCharsets.ISO_8859_1)
                        expectedContentLength = headerText.lineSequence()
                            .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                            ?.substringAfter(':')
                            ?.trim()
                            ?.toIntOrNull()
                            ?: -1
                    }
                }
                if (headerEndOffset >= 0 && expectedContentLength >= 0 &&
                    (current.size - headerEndOffset) >= expectedContentLength
                ) {
                    break
                }
            }
            return rxOut.toByteArray()
        } finally {
            conn.releaseInterface(iface)
            conn.close()
        }
    }

    private fun findPrinterInterface(device: UsbDevice): UsbInterface? {
        var fallback: UsbInterface? = null
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_PRINTER && iface.interfaceSubclass == 1) {
                if (iface.interfaceProtocol == PROTOCOL_IPP_USB) return iface
                if (fallback == null) fallback = iface
            }
        }
        return fallback
    }

    companion object {
        const val PROTOCOL_IPP_USB = 4
    }
}
