package app.form.model

object PhoneNormalizer {
    /**
     * Normalizes Thai mobile input to 10 digits (e.g. "+66 81-234-5678" -> "0812345678").
     * Returns null if the resulting digit string is not a valid 10-digit Thai mobile number.
     */
    fun normalize(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val local = when {
            digits.startsWith("66") && digits.length == 11 -> "0" + digits.drop(2)
            digits.length == 10 -> digits
            else -> return null
        }
        return if (local.startsWith("0")) local else null
    }

    /**
     * Masks middle digits for kiosk screen/photo privacy: "0812345678" -> "08x-xxx-5678".
     */
    fun mask(normalized10: String): String {
        if (normalized10.length != 10) return normalized10
        return "${normalized10.take(2)}x-xxx-${normalized10.takeLast(4)}"
    }
}
