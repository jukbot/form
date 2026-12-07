package app.form.hal.scale

import app.form.hal.ScaleEvent
import app.form.hal.toHexString

/**
 * Stateful parser for ZC-356 / LEKA A70 scale frames on /dev/ttyS9 (19200 8N1).
 *
 * Frame layout: [0x5A, 0xA5, len, payload[0..len-1]]
 * Resets on invalid length (outside 1..32) or inter-byte gap > [interByteTimeoutMs].
 */
class A70FrameParser(
    private val interByteTimeoutMs: Long = 200L,
    private val shouldEmitRawFrames: () -> Boolean,
) {
    constructor(
        interByteTimeoutMs: Long = 200L,
        emitRawFrames: Boolean = true,
    ) : this(interByteTimeoutMs = interByteTimeoutMs, shouldEmitRawFrames = { emitRawFrames })

    private enum class State { WAIT_5A, WAIT_A5, WAIT_LEN, READ_PAYLOAD }

    private var state = State.WAIT_5A
    private var expectedLen = 0
    private val frameBuf = ByteArray(3 + MAX_PAYLOAD_LEN).apply {
        this[0] = 0x5A
        this[1] = 0xA5.toByte()
    }
    private var payloadIndex = 0
    private var lastByteAtMs = 0L
    private var lastWeightKg = 0.0

    fun feed(bytes: ByteArray, length: Int = bytes.size, nowMs: Long = System.currentTimeMillis()): List<ScaleEvent> {
        if (length <= 0) return emptyList()
        var events: MutableList<ScaleEvent>? = null
        if (state != State.WAIT_5A && lastByteAtMs > 0L && (nowMs - lastByteAtMs) > interByteTimeoutMs) {
            reset()
        }
        lastByteAtMs = nowMs

        for (i in 0 until length) {
            val b = bytes[i].toInt() and 0xFF
            when (state) {
                State.WAIT_5A -> {
                    if (b == 0x5A) state = State.WAIT_A5
                }
                State.WAIT_A5 -> {
                    state = when (b) {
                        0xA5 -> State.WAIT_LEN
                        0x5A -> State.WAIT_A5
                        else -> State.WAIT_5A
                    }
                }
                State.WAIT_LEN -> {
                    if (b in 1..MAX_PAYLOAD_LEN) {
                        expectedLen = b
                        frameBuf[2] = b.toByte()
                        payloadIndex = 0
                        state = State.READ_PAYLOAD
                    } else {
                        reset()
                    }
                }
                State.READ_PAYLOAD -> {
                    frameBuf[3 + payloadIndex] = b.toByte()
                    payloadIndex++
                    if (payloadIndex == expectedLen) {
                        if (shouldEmitRawFrames()) {
                            val list = events ?: mutableListOf<ScaleEvent>().also { events = it }
                            list.add(ScaleEvent.RawFrame(frameBuf.toHexString(0, 3 + expectedLen)))
                        }
                        decodeFrame(frameBuf, 3, expectedLen)?.let { ev ->
                            val list = events ?: mutableListOf<ScaleEvent>().also { events = it }
                            list.add(ev)
                        }
                        reset()
                    }
                }
            }
        }
        return events ?: emptyList()
    }

    fun reset() {
        state = State.WAIT_5A
        expectedLen = 0
        payloadIndex = 0
    }

    private fun decodeFrame(buf: ByteArray, offset: Int, len: Int): ScaleEvent? {
        if (len < 3) return null
        val cmd = buf[offset].toInt() and 0xFF
        val addrHi = buf[offset + 1].toInt() and 0xFF
        val addrLo = buf[offset + 2].toInt() and 0xFF

        if (cmd != 0x82) return null

        // Page/status switch frames: 82 00 84 5A 01 00 <code:1B>
        if (addrHi == 0x00 && addrLo == 0x84 && len >= 7) {
            val code = buf[offset + 6].toInt() and 0xFF
            return when (code) {
                0x63 -> ScaleEvent.StandOnDetected
                0x02, 0x22 -> ScaleEvent.WeighingInProgress
                0x24 -> ScaleEvent.WeighingComplete(lastWeightKg)
                else -> null
            }
        }

        // Live weight: 82 10 05 <hi> <lo> (0.1 kg units, big-endian)
        if (addrHi == 0x10 && addrLo == 0x05 && len >= 5) {
            val raw = ((buf[offset + 3].toInt() and 0xFF) shl 8) or (buf[offset + 4].toInt() and 0xFF)
            val kg = raw / 10.0
            lastWeightKg = kg
            return ScaleEvent.LiveWeight(kg)
        }

        // Weight lock signal: 82 10 02 00 00
        if (addrHi == 0x10 && addrLo == 0x02 && len >= 5) {
            return ScaleEvent.WeightLocked(lastWeightKg)
        }

        // Countdown ticks if board emits 82 10 07 <hi> <lo> (A70.java) or 82 10 04 <hi> <lo>
        if (addrHi == 0x10 && (addrLo == 0x07 || addrLo == 0x04) && len >= 5) {
            val secs = ((buf[offset + 3].toInt() and 0xFF) shl 8) or (buf[offset + 4].toInt() and 0xFF)
            return ScaleEvent.Countdown(secs)
        }

        return null
    }

    companion object {
        const val MAX_PAYLOAD_LEN = 32
    }
}
