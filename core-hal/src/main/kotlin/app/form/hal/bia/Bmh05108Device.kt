package app.form.hal.bia

import app.form.hal.BiaDevice
import app.form.hal.BiaErrorReason
import app.form.hal.BiaEvent
import app.form.hal.BiaPhase
import app.form.hal.DefaultSerialTransportOpener
import app.form.hal.ManagedSerialPort
import app.form.hal.SerialTransport
import app.form.hal.SerialTransportOpener
import app.form.hal.toHexString
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.RawImpedanceCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Hardware driver for BMH05108 8-electrode BIA chip on /dev/ttyS7 (38400 8N1).
 *
 * Implements the hardware timing & retry contract:
 * - Reset handshake (`55 06 B0 00 00 F5` -> `AA 05 B0 00 A1`): 500 ms timeout, 2 retries
 * - Grip wait: 30 s total timeout
 * - 20 kHz / 100 kHz polling: 15 s timeout per frequency
 * - D0 calculation: 3 s packet-read timeout, 2 retries
 */
class Bmh05108Device(
    portPath: String = DEFAULT_PORT_PATH,
    baudRate: Int = DEFAULT_BAUD_RATE,
    beforeOpen: () -> Unit = {},
    opener: SerialTransportOpener = DefaultSerialTransportOpener,
) : BiaDevice {

    private val serial = ManagedSerialPort(portPath, baudRate, beforeOpen, opener)
    private val ioMutex = Mutex()

    val currentPortPath: String
        get() = serial.currentPortPath

    suspend fun updatePortPath(newPath: String) {
        serial.updatePortPath(newPath)
    }

    private fun monotonicNowMs(): Long = System.nanoTime() / 1_000_000L

    @Volatile
    override var cachedFirmwareVersion: String? = null
        private set

    override suspend fun queryFirmwareVersion(): String? = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            val port = serial.ensureOpen() ?: return@withContext cachedFirmwareVersion
            val extractor = BmhPacketExtractor()
            val buf = ByteArray(64)
            val cmds = listOf(
                Bmh05108Protocol.CMD_QUERY_VERSION_MASTER,
                Bmh05108Protocol.CMD_QUERY_VERSION_BIA,
            )
            for (cmd in cmds) {
                repeat(2) {
                    val activePort = serial.ensureOpen() ?: return@withContext cachedFirmwareVersion
                    extractor.reset()
                    if (activePort.write(cmd) < 0) {
                        serial.invalidate(activePort)
                        return@repeat
                    }
                    val deadline = monotonicNowMs() + 450L
                    while (monotonicNowMs() < deadline) {
                        val n = activePort.read(buf, timeoutMs = 100)
                        if (n < 0) {
                            serial.invalidate(activePort)
                            break
                        }
                        if (n > 0) {
                            val packets = extractor.feed(buf, n)
                            for (pkt in packets) {
                                val parsed = Bmh05108Protocol.parseE0VersionPacket(pkt)
                                if (parsed != null) {
                                    cachedFirmwareVersion = parsed.versionText
                                    return@withContext parsed.versionText
                                }
                            }
                        }
                    }
                    delay(80)
                }
            }
            cachedFirmwareVersion
        }
    }

    override suspend fun resetHandshake(): Boolean = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            resetHandshakeLocked()
        }
    }

    private suspend fun resetHandshakeLocked(): Boolean {
        val extractor = BmhPacketExtractor()
        val buf = ByteArray(64)

        repeat(3) {
            val port = serial.ensureOpen() ?: return false
            extractor.reset()
            if (port.write(Bmh05108Protocol.CMD_RESET) < 0) {
                serial.invalidate(port)
                delay(80)
                return@repeat
            }
            val deadline = monotonicNowMs() + 500L
            while (monotonicNowMs() < deadline) {
                val n = port.read(buf, timeoutMs = 100)
                if (n < 0) {
                    serial.invalidate(port)
                    break
                }
                if (n > 0) {
                    val packets = extractor.feed(buf, n)
                    for (pkt in packets) {
                        val cmd = pkt[2].toInt() and 0xFF
                        val status = pkt[3].toInt() and 0xFF
                        if (cmd == 0xB0 && status == 0x00) {
                            return true
                        }
                    }
                }
            }
            delay(80)
        }
        return false
    }

    override fun measure(
        gender: Gender,
        heightCm: Int,
        age: Int,
        weightKg: Double,
        userUuid: String,
        measuredAtEpochMs: Long,
        localMinuteOfDay: Int,
    ): Flow<BiaEvent> = flow {
        ioMutex.withLock {
            val port = serial.ensureOpen()
            if (port == null) {
                emit(BiaEvent.Error(BiaErrorReason.HARDWARE_IO, -1, false, "เปิดพอร์ต BIA ($currentPortPath) ไม่ได้"))
                return@withLock
            }

            emit(BiaEvent.Status(BiaPhase.WAITING_FOR_GRIP, 0, "กำลังรีเซ็ตโมดูล BIA..."))
            if (!resetHandshakeLocked()) {
                emit(BiaEvent.Error(BiaErrorReason.HARDWARE_IO, -2, false, "โมดูล BIA ไม่ตอบสนอง Handshake"))
                return@withLock
            }

            val activePort = serial.ensureOpen()
            if (activePort == null || activePort.write(Bmh05108Protocol.CMD_START_MEASUREMENT) < 0) {
                activePort?.let { serial.invalidate(it) }
                emit(BiaEvent.Error(BiaErrorReason.HARDWARE_IO, -4, false, "พอร์ต BIA หลุดการเชื่อมต่อก่อนเริ่มวัด"))
                return@withLock
            }
            emit(BiaEvent.Status(BiaPhase.WAITING_FOR_GRIP, 20, "กรุณายืนเท้าเปล่าบนแท่นและจับมือจับทั้ง 2 ข้าง..."))

            val pl20Result = pollFrequency(
                port = activePort,
                pollCmd = Bmh05108Protocol.CMD_POLL_20KHZ,
                expectedFreqCode = Bmh05108Protocol.FREQ_CODE_20KHZ,
                freqKhz = 20,
                timeoutMs = 30_000L,
            ) { ev -> emit(ev) }
            val pl20 = when (pl20Result) {
                is PollOutcome.Success -> pl20Result.impedance10B
                is PollOutcome.Failed -> {
                    emit(pl20Result.error)
                    return@withLock
                }
            }

            emit(BiaEvent.Status(BiaPhase.MEASURING_100KHZ, 100, "จับครบแล้ว กำลังวัดความถี่ 100 kHz..."))
            val pl100Result = pollFrequency(
                port = activePort,
                pollCmd = Bmh05108Protocol.CMD_POLL_100KHZ,
                expectedFreqCode = Bmh05108Protocol.FREQ_CODE_100KHZ,
                freqKhz = 100,
                timeoutMs = 15_000L,
            ) { ev -> emit(ev) }
            val pl100 = when (pl100Result) {
                is PollOutcome.Success -> pl100Result.impedance10B
                is PollOutcome.Failed -> {
                    emit(pl100Result.error)
                    return@withLock
                }
            }

            val cache = RawImpedanceCache(
                weightKg = weightKg,
                pl20kHz = pl20,
                pl100kHz = pl100,
            )

            emit(BiaEvent.Status(BiaPhase.COMPUTING, 100, "กำลังคำนวณองค์ประกอบร่างกาย (D0)..."))
            val d0Packets = executeD0WithRetry(activePort, gender, heightCm, age, weightKg, pl20, pl100) { tag, pkt ->
                emit(BiaEvent.RawPacket(tag, pkt.toHexString()))
            }

            if (d0Packets == null) {
                emit(BiaEvent.Error(BiaErrorReason.HARDWARE_IO, -5, false, "อ่านผลคำนวณ D0 51–55 ไม่ครบ"))
                return@withLock
            }

            val decoded = Bmh05108D0Decoder.decode(
                rawPackets = d0Packets,
                cache = cache,
                userUuid = userUuid,
                gender = gender,
                age = age,
                heightCm = heightCm,
                measuredAtEpochMs = measuredAtEpochMs,
                localMinuteOfDay = localMinuteOfDay,
            )
            decoded.fold(
                onSuccess = { scan ->
                    emit(
                        BiaEvent.Completed(
                            scan = scan,
                            impedance = cache,
                            packetCount = d0Packets.size,
                        ),
                    )
                },
                onFailure = { err ->
                    emit(classifyDecodeError(err))
                },
            )
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun recalculateOnChip(
        userUuid: String,
        gender: Gender,
        heightCm: Int,
        age: Int,
        cache: RawImpedanceCache,
        measuredAtEpochMs: Long,
        localMinuteOfDay: Int,
        scanUuid: String,
    ): CanonicalScan? = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            val port = serial.ensureOpen() ?: return@withContext null
            val packets = executeD0WithRetry(
                port = port,
                gender = gender,
                heightCm = heightCm,
                age = age,
                weightKg = cache.weightKg,
                pl20 = cache.pl20kHz,
                pl100 = cache.pl100kHz,
            ) { _, _ -> } ?: return@withContext null
            Bmh05108D0Decoder.decode(
                rawPackets = packets,
                cache = cache,
                userUuid = userUuid,
                gender = gender,
                age = age,
                heightCm = heightCm,
                measuredAtEpochMs = measuredAtEpochMs,
                localMinuteOfDay = localMinuteOfDay,
                scanUuid = scanUuid,
            ).getOrNull()
        }
    }

    override suspend fun closeForHandoff() {
        serial.close()
    }

    private sealed interface PollOutcome {
        data class Success(val impedance10B: ByteArray) : PollOutcome
        data class Failed(val error: BiaEvent.Error) : PollOutcome
    }

    private suspend fun pollFrequency(
        port: SerialTransport,
        pollCmd: ByteArray,
        expectedFreqCode: Int,
        freqKhz: Int,
        timeoutMs: Long,
        onEvent: suspend (BiaEvent) -> Unit,
    ): PollOutcome {
        val extractor = BmhPacketExtractor()
        val buf = ByteArray(128)
        val deadline = monotonicNowMs() + timeoutMs
        var lastReportedStatus = -1

        while (monotonicNowMs() < deadline) {
            if (port.write(pollCmd) < 0) {
                serial.invalidate(port)
                return PollOutcome.Failed(
                    BiaEvent.Error(BiaErrorReason.HARDWARE_IO, -4, false, "พอร์ต BIA หลุดการเชื่อมต่อระหว่างวัด"),
                )
            }
            val pollWindowEnd = monotonicNowMs() + 250L
            while (monotonicNowMs() < pollWindowEnd) {
                val n = port.read(buf, timeoutMs = 80)
                if (n < 0) {
                    serial.invalidate(port)
                    return PollOutcome.Failed(
                        BiaEvent.Error(BiaErrorReason.HARDWARE_IO, -4, false, "พอร์ต BIA ปิดหรืออ่านค่าไม่ได้ระหว่างวัด"),
                    )
                }
                if (n > 0) {
                    val packets = extractor.feed(buf, n)
                    for (pkt in packets) {
                        onEvent(BiaEvent.RawPacket("B1_${freqKhz}k", pkt.toHexString()))
                        val parsed = Bmh05108Protocol.parseB1Packet(pkt) ?: continue
                        if (parsed.freqCode != expectedFreqCode) continue

                        if (parsed.status != lastReportedStatus) {
                            lastReportedStatus = parsed.status
                            when (parsed.status) {
                                Bmh05108Protocol.STATUS_DETECTING_CONTACT -> onEvent(
                                    BiaEvent.Status(
                                        phase = BiaPhase.WAITING_FOR_GRIP,
                                        frequencyKhz = freqKhz,
                                        messageTh = "กำลังตรวจการสัมผัสมือจับและเท้าเปล่า (0x01) — กรุณาจับให้แน่นและยืนนิ่ง",
                                    ),
                                )
                                Bmh05108Protocol.STATUS_MEASURING -> onEvent(
                                    BiaEvent.Status(
                                        phase = if (freqKhz == 100) BiaPhase.MEASURING_100KHZ else BiaPhase.MEASURING_20KHZ,
                                        frequencyKhz = freqKhz,
                                        messageTh = "สัมผัสครบ 8 จุดแล้ว กำลังวัด ${freqKhz} kHz (0x02)...",
                                    ),
                                )
                            }
                        }

                        when (parsed.status) {
                            Bmh05108Protocol.STATUS_SUCCESS -> {
                                val imp = parsed.impedance10B
                                if (imp != null) return PollOutcome.Success(imp)
                            }
                            Bmh05108Protocol.STATUS_ERR_ABNORMAL_DATA -> {
                                return PollOutcome.Failed(
                                    BiaEvent.Error(
                                        reason = BiaErrorReason.DRY_SKIN,
                                        code = parsed.status,
                                        drySkinLikely = true,
                                        messageTh = "สัญญาณสัมผัสไม่ผ่าน (0x04) — กรุณาถอดถุงเท้า เช็ดฝ่ามือ/เท้าให้ชื้นเล็กน้อยแล้วลองใหม่",
                                    ),
                                )
                            }
                            Bmh05108Protocol.STATUS_ERR_POSTURE_CHANGED -> {
                                return PollOutcome.Failed(
                                    BiaEvent.Error(
                                        reason = BiaErrorReason.POSTURE_LOST,
                                        code = parsed.status,
                                        drySkinLikely = false,
                                        messageTh = "มือหลุดหรือขยับตัวระหว่างวัด (0x05) — กรุณาจับมือจับทั้ง 2 ข้างให้นิ่งแล้วลองใหม่",
                                    ),
                                )
                            }
                            Bmh05108Protocol.STATUS_ERR_ABORTED -> {
                                return PollOutcome.Failed(
                                    BiaEvent.Error(
                                        reason = BiaErrorReason.POSTURE_LOST,
                                        code = parsed.status,
                                        drySkinLikely = false,
                                        messageTh = "การวัดถูกยกเลิก (0x06)",
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            delay(150)
        }
        return PollOutcome.Failed(
            BiaEvent.Error(
                reason = BiaErrorReason.TIMEOUT,
                code = -3,
                drySkinLikely = true,
                messageTh = "หมดเวลารอวัด ${freqKhz} kHz (ยังจับมือจับหรือยืนบนแท่นไม่ครบ 8 จุด)",
            ),
        )
    }

    private fun classifyDecodeError(err: Throwable): BiaEvent.Error {
        if (err is BmhD0StatusException) {
            return when (err.statusCode) {
                0x01, 0x02 -> BiaEvent.Error(
                    reason = BiaErrorReason.PROFILE_OUT_OF_RANGE,
                    code = err.statusCode,
                    drySkinLikely = false,
                    messageTh = "อายุหรือส่วนสูงอยู่นอกช่วงที่โมดูลรองรับ (${String.format(Locale.US, "0x%02X", err.statusCode)})",
                )
                in 0x09..0x0D -> BiaEvent.Error(
                    reason = BiaErrorReason.LIMB_INCOMPLETE,
                    code = err.statusCode,
                    drySkinLikely = true,
                    messageTh = "วัดค่าความต้านทานแขนหรือขาบางข้างไม่ได้ (${String.format(Locale.US, "0x%02X", err.statusCode)})",
                )
                else -> BiaEvent.Error(
                    reason = BiaErrorReason.DECODE_FAILED,
                    code = err.statusCode,
                    drySkinLikely = false,
                    messageTh = "ถอดรหัสผล BIA ไม่สำเร็จ: ${err.message}",
                )
            }
        }
        return BiaEvent.Error(
            reason = BiaErrorReason.DECODE_FAILED,
            code = -6,
            drySkinLikely = false,
            messageTh = "ถอดรหัสผล BIA ไม่สำเร็จ: ${err.message}",
        )
    }

    private suspend fun executeD0WithRetry(
        port: SerialTransport,
        gender: Gender,
        heightCm: Int,
        age: Int,
        weightKg: Double,
        pl20: ByteArray,
        pl100: ByteArray,
        onPacket: suspend (String, ByteArray) -> Unit,
    ): Map<String, ByteArray>? {
        val d0Cmd = Bmh05108Protocol.buildD0Command(gender, heightCm, age, weightKg, pl20, pl100)
        val expectedSubCmds = setOf(0x51, 0x52, 0x53, 0x54, 0x55)

        repeat(3) {
            val collected = linkedMapOf<String, ByteArray>()
            val extractor = BmhPacketExtractor()
            val buf = ByteArray(256)

            if (port.write(d0Cmd) < 0) {
                serial.invalidate(port)
                return null
            }
            val deadline = monotonicNowMs() + 3_000L
            while (monotonicNowMs() < deadline && collected.size < expectedSubCmds.size) {
                val n = port.read(buf, timeoutMs = 150)
                if (n < 0) {
                    serial.invalidate(port)
                    return null
                }
                if (n > 0) {
                    val packets = extractor.feed(buf, n)
                    for (pkt in packets) {
                        val cmd = pkt[2].toInt() and 0xFF
                        val sub = pkt[3].toInt() and 0xFF
                        if (cmd == 0xD0 && sub in expectedSubCmds) {
                            val tag = "D0_${String.format(Locale.US, "%02X", sub)}"
                            collected[tag] = pkt
                            onPacket(tag, pkt)
                        }
                    }
                }
            }

            if (collected.size == expectedSubCmds.size) {
                return collected
            }
            delay(120)
        }
        return null
    }

    companion object {
        const val DEFAULT_PORT_PATH = "/dev/ttyS7"
        const val DEFAULT_BAUD_RATE = 38400
    }
}
