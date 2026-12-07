package app.form.hal

private val HEX_CHARS = charArrayOf(
    '0', '1', '2', '3', '4', '5', '6', '7',
    '8', '9', 'A', 'B', 'C', 'D', 'E', 'F',
)

fun ByteArray.toHexString(separator: String = " "): String =
    toHexString(offset = 0, length = size, separator = separator)

fun ByteArray.toHexString(offset: Int, length: Int, separator: String = " "): String {
    if (length <= 0) return ""
    val sepLen = separator.length
    val out = CharArray(length * 2 + (length - 1) * sepLen)
    var pos = 0
    for (i in 0 until length) {
        if (i > 0 && sepLen > 0) {
            for (s in 0 until sepLen) {
                out[pos++] = separator[s]
            }
        }
        val v = this[offset + i].toInt() and 0xFF
        out[pos++] = HEX_CHARS[v ushr 4]
        out[pos++] = HEX_CHARS[v and 0x0F]
    }
    return String(out)
}

fun String.hexToBytes(): ByteArray {
    val clean = buildString(length) {
        for (c in this@hexToBytes) {
            if (c != ' ' && c != '\n' && c != '\r') append(c)
        }
    }
    require(clean.length % 2 == 0) { "Hex string must have even length" }
    return ByteArray(clean.length / 2) { idx ->
        clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
}
