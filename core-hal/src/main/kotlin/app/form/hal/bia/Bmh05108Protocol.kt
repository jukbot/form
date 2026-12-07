package app.form.hal.bia

import app.form.model.Gender
import kotlin.math.roundToInt

/**
 * Protocol framing and checksum utilities for the BMH05108 8-electrode BIA chip (/dev/ttyS7 @ 38400 8N1).
 */
object Bmh05108Protocol {
    const val HEADER_TX: Byte = 0x55
    const val HEADER_RX: Byte = 0xAA.toByte()

    val CMD_RESET: ByteArray = byteArrayOf(0x55, 0x06, 0xB0.toByte(), 0x00, 0x00, 0xF5.toByte())
    val CMD_START_MEASUREMENT: ByteArray = byteArrayOf(0x55, 0x06, 0xB0.toByte(), 0x04, 0x00, 0xF1.toByte())
    val CMD_POLL_20KHZ: ByteArray = byteArrayOf(0x55, 0x05, 0xB1.toByte(), 0x31, 0xC4.toByte())
    val CMD_POLL_100KHZ: ByteArray = byteArrayOf(0x55, 0x05, 0xB1.toByte(), 0x61, 0x94.toByte())

    // Official Best Modules BMH05108 ISP Version Query commands (0xE0)
    val CMD_QUERY_VERSION_MASTER: ByteArray = byteArrayOf(0x55, 0x05, 0xE0.toByte(), 0x00, 0xC6.toByte())
    val CMD_QUERY_VERSION_BIA: ByteArray = byteArrayOf(0x55, 0x05, 0xE0.toByte(), 0x01, 0xC5.toByte())
    val CMD_QUERY_VERSION_WEIGHT: ByteArray = byteArrayOf(0x55, 0x05, 0xE0.toByte(), 0x02, 0xC4.toByte())

    const val VERSION_APP_MASTER = 0x00
    const val VERSION_APP_BIA = 0x01

    data class BmhFirmwareInfo(
        val appType: Int,
        val versionText: String,
    )

    /**
     * Parses a BMH05108 `0xE0` firmware version response (`AA <len> E0 <appType> <payload...> <chk>`).
     * Supports both printable ASCII strings (e.g. `"V1.04"`, `"1.4.2"`) and binary version byte tuples
     * (e.g. `[0x01, 0x04, 0x02]` -> `"v1.4.2"`).
     */
    fun parseE0VersionPacket(packet: ByteArray): BmhFirmwareInfo? {
        if (packet.size < 6) return null
        if (packet[0] != HEADER_RX) return null
        if ((packet[2].toInt() and 0xFF) != 0xE0) return null
        if (!verifyChecksum(packet)) return null

        val appType = packet[3].toInt() and 0xFF
        val rawPayload = packet.copyOfRange(4, packet.size - 1)
        if (rawPayload.isEmpty()) return null

        val trimmed = rawPayload.dropLastWhile { it == 0.toByte() }.toByteArray()
        val versionText = if (trimmed.size >= 2 && trimmed.all { b -> val c = b.toInt() and 0xFF; c in 0x20..0x7E }) {
            val ascii = String(trimmed, Charsets.US_ASCII).trim()
            if (ascii.isEmpty()) return null
            if (ascii.first().isDigit()) "v$ascii" else ascii
        } else {
            val nums = rawPayload.map { it.toInt() and 0xFF }
            if (nums.all { it == 0 }) return null
            val effective = if (nums.size > 2 && nums.last() == 0) nums.dropLastWhile { it == 0 } else nums
            "v${effective.take(4).joinToString(".")}"
        }
        return BmhFirmwareInfo(appType = appType, versionText = versionText)
    }

    // Official Best Modules BMH05108 0xB1 frequency codes (pkt[3])
    const val FREQ_CODE_20KHZ = 0x03
    const val FREQ_CODE_100KHZ = 0x06

    // Official Best Modules BMH05108 0xB1 status byte (pkt[4])
    const val STATUS_DETECTING_CONTACT = 0x01
    const val STATUS_MEASURING = 0x02
    const val STATUS_SUCCESS = 0x03
    const val STATUS_ERR_ABNORMAL_DATA = 0x04
    const val STATUS_ERR_POSTURE_CHANGED = 0x05
    const val STATUS_ERR_ABORTED = 0x06

    data class B1PollResponse(
        val freqCode: Int,
        val status: Int,
        val impedanceType: Int,
        val impedance10B: ByteArray?,
    )

    /**
     * Parses a 27-byte (`0x1B`) 8-electrode 0xB1 poll response:
     * `AA 1B B1 <freqCode> <status> <type> <5 x 4-byte LE segments> <chk>`
     *
     * When [status] == [STATUS_SUCCESS], extracts the first 2 bytes of each 4-byte segment
     * (bytes 6..7, 10..11, 14..15, 18..19, 22..23 -> 10 bytes total), matching LEKA's
     * `Bmh05108.processString(resmsg.substring(12, 52))` byte-for-byte.
     */
    fun parseB1Packet(packet: ByteArray): B1PollResponse? {
        if (packet.size < 27) return null
        if (packet[0] != HEADER_RX) return null
        if ((packet[2].toInt() and 0xFF) != 0xB1) return null
        if (!verifyChecksum(packet)) return null

        val freqCode = packet[3].toInt() and 0xFF
        val status = packet[4].toInt() and 0xFF
        val impType = packet[5].toInt() and 0xFF

        val impedance10B = if (status == STATUS_SUCCESS) {
            ByteArray(10).also { out ->
                for (seg in 0 until 5) {
                    val srcOffset = 6 + seg * 4
                    out[seg * 2] = packet[srcOffset]
                    out[seg * 2 + 1] = packet[srcOffset + 1]
                }
            }
        } else {
            null
        }

        return B1PollResponse(
            freqCode = freqCode,
            status = status,
            impedanceType = impType,
            impedance10B = impedance10B,
        )
    }

    /**
     * 2's complement checksum: ((~sum) + 1) & 0xFF
     */
    fun checksum(bytes: ByteArray, length: Int = bytes.size): Byte {
        var sum = 0
        for (i in 0 until length) {
            sum += bytes[i].toInt() and 0xFF
        }
        return ((sum.inv() + 1) and 0xFF).toByte()
    }

    fun verifyChecksum(packet: ByteArray): Boolean {
        if (packet.size < 4) return false
        val expected = checksum(packet, packet.size - 1)
        return packet[packet.size - 1] == expected
    }

    /**
     * Builds the 30-byte `55 1E D0 ...` body composition calculation command.
     *
     * Layout:
     * [0]=0x55, [1]=0x1E, [2]=0xD0, [3]=sex(1=Male,0=Female), [4]=0x00,
     * [5]=heightCm, [6]=age, [7..8]=weightKg*10 (uint16 LE),
     * [9..18]=pl20 (10B), [19..28]=pl100 (10B), [29]=checksum
     */
    fun buildD0Command(
        gender: Gender,
        heightCm: Int,
        age: Int,
        weightKg: Double,
        pl20: ByteArray,
        pl100: ByteArray,
    ): ByteArray {
        require(pl20.size == 10) { "pl20 must be exactly 10 bytes, got ${pl20.size}" }
        require(pl100.size == 10) { "pl100 must be exactly 10 bytes, got ${pl100.size}" }

        val out = ByteArray(30)
        out[0] = HEADER_TX
        out[1] = 0x1E
        out[2] = 0xD0.toByte()
        out[3] = if (gender == Gender.MALE) 0x01 else 0x00
        out[4] = 0x00
        out[5] = heightCm.coerceIn(50, 250).toByte()
        out[6] = age.coerceIn(5, 120).toByte()

        val weightTimes10 = (weightKg * 10.0).roundToInt().coerceIn(0, 65535)
        out[7] = (weightTimes10 and 0xFF).toByte()
        out[8] = ((weightTimes10 shr 8) and 0xFF).toByte()

        System.arraycopy(pl20, 0, out, 9, 10)
        System.arraycopy(pl100, 0, out, 19, 10)
        out[29] = checksum(out, 29)
        return out
    }
}

/**
 * Stateful frame extractor for BMH05108 RX packets: [0xAA, totalLen, cmd, ...payload..., checksum].
 * Rescans past false 0xAA sync bytes on invalid length or bad checksum, and drops stale partial
 * frames after [staleGapMs] of inter-byte silence.
 */
class BmhPacketExtractor(
    private val staleGapMs: Long = 500L,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val buffer = ByteArray(256)
    private var size = 0
    private var lastByteAtMs = 0L

    fun feed(data: ByteArray, length: Int = data.size): List<ByteArray> {
        val packets = mutableListOf<ByteArray>()
        val now = clockMs()
        if (size > 0 && lastByteAtMs > 0L && now - lastByteAtMs > staleGapMs) {
            size = 0
        }
        if (length > 0) {
            lastByteAtMs = now
        }
        for (i in 0 until length) {
            val b = data[i]
            if (size == 0) {
                if (b == Bmh05108Protocol.HEADER_RX) {
                    buffer[size++] = b
                }
                continue
            }

            if (size >= buffer.size) {
                resyncPastHeader(packets)
            }
            if (size == 0 && b != Bmh05108Protocol.HEADER_RX) {
                continue
            }
            buffer[size++] = b
            drainCompletedOrResync(packets)
        }
        return packets
    }

    private fun drainCompletedOrResync(packets: MutableList<ByteArray>) {
        while (size >= 2) {
            val expectedLen = buffer[1].toInt() and 0xFF
            if (expectedLen < 4 || expectedLen > buffer.size) {
                resyncPastHeader(packets)
                continue
            }
            if (size < expectedLen) return

            val packet = buffer.copyOfRange(0, expectedLen)
            if (Bmh05108Protocol.verifyChecksum(packet)) {
                packets.add(packet)
                val remaining = size - expectedLen
                if (remaining > 0) {
                    System.arraycopy(buffer, expectedLen, buffer, 0, remaining)
                    size = remaining
                    alignToHeader()
                } else {
                    size = 0
                }
            } else {
                resyncPastHeader(packets)
            }
        }
    }

    private fun resyncPastHeader(packets: MutableList<ByteArray>) {
        var nextHeader = -1
        for (idx in 1 until size) {
            if (buffer[idx] == Bmh05108Protocol.HEADER_RX) {
                nextHeader = idx
                break
            }
        }
        if (nextHeader == -1) {
            size = 0
            return
        }
        val remaining = size - nextHeader
        System.arraycopy(buffer, nextHeader, buffer, 0, remaining)
        size = remaining
    }

    private fun alignToHeader() {
        var nextHeader = -1
        for (idx in 0 until size) {
            if (buffer[idx] == Bmh05108Protocol.HEADER_RX) {
                nextHeader = idx
                break
            }
        }
        if (nextHeader == -1) {
            size = 0
        } else if (nextHeader > 0) {
            val remaining = size - nextHeader
            System.arraycopy(buffer, nextHeader, buffer, 0, remaining)
            size = remaining
        }
    }

    fun reset() {
        size = 0
        lastByteAtMs = 0L
    }
}
