package app.form.hal.printer

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Shared IPP 2.0 binary request encoder used by both IPP-over-USB and LAN IPP A4 drivers.
 */
object IppRequestBuilder {
    private const val IPP_VERSION_MAJOR = 0x02
    private const val IPP_VERSION_MINOR = 0x00

    private const val OP_PRINT_JOB = 0x0002
    private const val OP_GET_PRINTER_ATTRIBUTES = 0x000B

    private const val TAG_OPERATION_ATTRIBUTES = 0x01
    private const val TAG_END_OF_ATTRIBUTES = 0x03

    private const val ATTR_NAME_WITHOUT_LANGUAGE = 0x42
    private const val ATTR_KEYWORD = 0x44
    private const val ATTR_URI = 0x45
    private const val ATTR_CHARSET = 0x47
    private const val ATTR_NATURAL_LANGUAGE = 0x48
    private const val ATTR_MIME_MEDIA_TYPE = 0x49

    fun buildGetPrinterAttributes(
        printerUri: String = "ipp://localhost/ipp/print",
        requestId: Int = 1,
    ): ByteArray {
        val out = ByteArrayOutputStream(160)
        writeHeader(out, opId = OP_GET_PRINTER_ATTRIBUTES, reqId = requestId)
        out.write(TAG_OPERATION_ATTRIBUTES)
        writeAttr(out, ATTR_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, ATTR_NATURAL_LANGUAGE, "attributes-natural-language", "en")
        writeAttr(out, ATTR_URI, "printer-uri", printerUri)
        writeAttr(out, ATTR_KEYWORD, "requested-attributes", "document-format-supported")
        out.write(TAG_END_OF_ATTRIBUTES)
        return out.toByteArray()
    }

    fun buildPrintJob(
        printerUri: String,
        pdfBytes: ByteArray,
        requestingUser: String = "form-kiosk",
        requestId: Int = 1,
    ): ByteArray {
        val out = ByteArrayOutputStream(256 + pdfBytes.size)
        writeHeader(out, opId = OP_PRINT_JOB, reqId = requestId)
        out.write(TAG_OPERATION_ATTRIBUTES)
        writeAttr(out, ATTR_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, ATTR_NATURAL_LANGUAGE, "attributes-natural-language", "en")
        writeAttr(out, ATTR_URI, "printer-uri", printerUri)
        writeAttr(out, ATTR_NAME_WITHOUT_LANGUAGE, "requesting-user-name", requestingUser)
        writeAttr(out, ATTR_MIME_MEDIA_TYPE, "document-format", "application/pdf")
        out.write(TAG_END_OF_ATTRIBUTES)
        out.write(pdfBytes)
        return out.toByteArray()
    }

    fun extractHttpBody(rawHttpResponse: ByteArray): ByteArray? {
        for (i in 0..(rawHttpResponse.size - 4)) {
            if (rawHttpResponse[i] == '\r'.code.toByte() &&
                rawHttpResponse[i + 1] == '\n'.code.toByte() &&
                rawHttpResponse[i + 2] == '\r'.code.toByte() &&
                rawHttpResponse[i + 3] == '\n'.code.toByte()
            ) {
                val bodyStart = i + 4
                return rawHttpResponse.copyOfRange(bodyStart, rawHttpResponse.size)
            }
        }
        return null
    }

    /**
     * Parses RFC 8010 IPP response status-code (big-endian uint16 at bytes [2..3]).
     * Values in `0x0000..0x00FF` are successful; `>= 0x0400` indicate client/server error.
     */
    fun parseIppStatusCode(ippBody: ByteArray): Int? {
        if (ippBody.size < 8) return null
        return ((ippBody[2].toInt() and 0xFF) shl 8) or (ippBody[3].toInt() and 0xFF)
    }

    fun isIppSuccess(statusCode: Int): Boolean = statusCode in 0x0000..0x00FF

    private fun writeHeader(out: ByteArrayOutputStream, opId: Int, reqId: Int) {
        out.write(IPP_VERSION_MAJOR)
        out.write(IPP_VERSION_MINOR)
        out.write((opId shr 8) and 0xFF)
        out.write(opId and 0xFF)
        out.write((reqId shr 24) and 0xFF)
        out.write((reqId shr 16) and 0xFF)
        out.write((reqId shr 8) and 0xFF)
        out.write(reqId and 0xFF)
    }

    private fun writeAttr(out: ByteArrayOutputStream, tag: Int, name: String, value: String) {
        val nameBytes = name.toByteArray(StandardCharsets.US_ASCII)
        val valBytes = value.toByteArray(StandardCharsets.UTF_8)
        out.write(tag)
        out.write((nameBytes.size shr 8) and 0xFF)
        out.write(nameBytes.size and 0xFF)
        out.write(nameBytes)
        out.write((valBytes.size shr 8) and 0xFF)
        out.write(valBytes.size and 0xFF)
        out.write(valBytes)
    }
}
