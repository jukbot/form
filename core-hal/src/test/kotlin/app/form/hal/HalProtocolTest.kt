package app.form.hal

import app.form.hal.bia.Bmh05108D0Decoder
import app.form.hal.bia.Bmh05108Device
import app.form.hal.bia.Bmh05108Protocol
import app.form.hal.bia.BmhPacketExtractor
import app.form.hal.printer.EscPosBandEncoder
import app.form.hal.printer.IppRequestBuilder
import app.form.hal.printer.LanA4Printer
import app.form.hal.scale.A70FrameParser
import app.form.hal.scale.A70ScaleDevice
import app.form.model.Gender
import java.util.Calendar
import java.util.TimeZone
import app.form.model.RawImpedanceCache
import app.form.model.ScanMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HalProtocolTest {

    @Test
    fun `A70FrameParser decodes stand-on, live weight, lock, and done across fragmented chunks`() {
        val parser = A70FrameParser(interByteTimeoutMs = 200L)
        val stream = (
            "5AA5078200845A010063" + // stand-on
                "5AA50582100502D5" + // 0x02D5 = 725 -> 72.5 kg
                "5AA5058210020000" + // lock
                "5AA5078200845A010024" // done
            ).hexToBytes()

        val allEvents = mutableListOf<ScaleEvent>()
        // Feed 3 bytes at a time to verify stateful reassembly
        var i = 0
        while (i < stream.size) {
            val end = minOf(i + 3, stream.size)
            allEvents.addAll(parser.feed(stream.copyOfRange(i, end), nowMs = 1_000L + i))
            i = end
        }

        assertTrue(allEvents.any { it is ScaleEvent.StandOnDetected })
        assertTrue(allEvents.any { it is ScaleEvent.LiveWeight && it.weightKg == 72.5 })
        assertTrue(allEvents.any { it is ScaleEvent.WeightLocked && it.weightKg == 72.5 })
        assertTrue(allEvents.any { it is ScaleEvent.WeighingComplete && it.finalWeightKg == 72.5 })
    }

    @Test
    fun `A70FrameParser resets cleanly on inter-byte timeout`() {
        val parser = A70FrameParser(interByteTimeoutMs = 200L)
        parser.feed("5AA50782".hexToBytes(), nowMs = 1_000L)
        val events = parser.feed("5AA5078200845A010063".hexToBytes(), nowMs = 1_500L)
        assertTrue(events.any { it is ScaleEvent.StandOnDetected })
    }

    @Test
    fun `BMH05108 checksum matches verified hardware frames`() {
        assertTrue(Bmh05108Protocol.verifyChecksum(Bmh05108Protocol.CMD_RESET))
        assertTrue(Bmh05108Protocol.verifyChecksum(Bmh05108Protocol.CMD_START_MEASUREMENT))
        assertTrue(Bmh05108Protocol.verifyChecksum(Bmh05108Protocol.CMD_POLL_20KHZ))
        assertTrue(Bmh05108Protocol.verifyChecksum(Bmh05108Protocol.CMD_POLL_100KHZ))
        assertTrue(Bmh05108Protocol.verifyChecksum(Bmh05108Protocol.CMD_QUERY_VERSION_MASTER))
        assertTrue(Bmh05108Protocol.verifyChecksum(Bmh05108Protocol.CMD_QUERY_VERSION_BIA))
        assertTrue(Bmh05108Protocol.verifyChecksum(Bmh05108Protocol.CMD_QUERY_VERSION_WEIGHT))
        assertTrue(Bmh05108Protocol.verifyChecksum("AA05B000A1".hexToBytes()))
        assertFalse(Bmh05108Protocol.verifyChecksum("AA05B000A2".hexToBytes()))
    }

    @Test
    fun `BMH05108 parseE0VersionPacket parses ASCII and binary firmware payloads`() {
        val asciiBody = "V1.4.2".toByteArray(Charsets.US_ASCII)
        val asciiPkt = ByteArray(5 + asciiBody.size).apply {
            this[0] = 0xAA.toByte()
            this[1] = size.toByte()
            this[2] = 0xE0.toByte()
            this[3] = 0x00
            System.arraycopy(asciiBody, 0, this, 4, asciiBody.size)
            this[size - 1] = Bmh05108Protocol.checksum(this, size - 1)
        }
        val parsedAscii = Bmh05108Protocol.parseE0VersionPacket(asciiPkt)!!
        assertEquals(Bmh05108Protocol.VERSION_APP_MASTER, parsedAscii.appType)
        assertEquals("V1.4.2", parsedAscii.versionText)

        val binPkt = ByteArray(8).apply {
            this[0] = 0xAA.toByte()
            this[1] = 8
            this[2] = 0xE0.toByte()
            this[3] = 0x01
            this[4] = 1
            this[5] = 4
            this[6] = 2
            this[7] = Bmh05108Protocol.checksum(this, 7)
        }
        val parsedBin = Bmh05108Protocol.parseE0VersionPacket(binPkt)!!
        assertEquals(Bmh05108Protocol.VERSION_APP_BIA, parsedBin.appType)
        assertEquals("v1.4.2", parsedBin.versionText)
    }

    @Test
    fun `BMH05108 buildD0Command produces valid 30-byte LE weight packet`() {
        val pl20 = ByteArray(10) { (it + 1).toByte() }
        val pl100 = ByteArray(10) { (it + 11).toByte() }
        val cmd = Bmh05108Protocol.buildD0Command(
            gender = Gender.MALE,
            heightCm = 175,
            age = 34,
            weightKg = 72.5, // 725 = 0x02D5 -> LE [0xD5, 0x02]
            pl20 = pl20,
            pl100 = pl100,
        )
        assertEquals(30, cmd.size)
        assertEquals(0x55.toByte(), cmd[0])
        assertEquals(0x1E.toByte(), cmd[1])
        assertEquals(0xD0.toByte(), cmd[2])
        assertEquals(0x01.toByte(), cmd[3])
        assertEquals(175.toByte(), cmd[5])
        assertEquals(34.toByte(), cmd[6])
        assertEquals(0xD5.toByte(), cmd[7])
        assertEquals(0x02.toByte(), cmd[8])
        assertTrue(Bmh05108Protocol.verifyChecksum(cmd))
    }

    @Test
    fun `BmhPacketExtractor recovers valid packets from noisy stream`() {
        val extractor = BmhPacketExtractor()
        val noisy = "00FFAA05B000A1AA05B000A1".hexToBytes()
        val pkts = extractor.feed(noisy)
        assertEquals(2, pkts.size)
        assertEquals("AA 05 B0 00 A1", pkts[0].toHexString())
    }

    @Test
    fun `BmhPacketExtractor returns all five D0 result packets including the 80-byte D0 51`() {
        // Lengths of the chip's D0 replies: AA50D051, AA2ED052, AA3AD053, AA16D054, AA16D055.
        fun packet(len: Int, sub: Int): ByteArray {
            val p = ByteArray(len)
            p[0] = 0xAA.toByte(); p[1] = len.toByte(); p[2] = 0xD0.toByte(); p[3] = sub.toByte()
            p[len - 1] = Bmh05108Protocol.checksum(p, len - 1)
            return p
        }
        val stream = listOf(0x50 to 0x51, 0x2E to 0x52, 0x3A to 0x53, 0x16 to 0x54, 0x16 to 0x55)
            .map { (len, sub) -> packet(len, sub) }
            .reduce { a, b -> a + b }

        val subs = BmhPacketExtractor().feed(stream).map { it[3].toInt() and 0xFF }

        assertEquals(listOf(0x51, 0x52, 0x53, 0x54, 0x55), subs)
    }

    @Test
    fun `BMH05108 parseB1Packet decodes real ZC-356 contact-detect and measuring frames`() {
        // Real captured frames from ZC-356 /dev/ttyS7
        val contactDetect = "AA1BB1030101000000000000000000000000000000000000000085".hexToBytes()
        val parsed1 = Bmh05108Protocol.parseB1Packet(contactDetect)!!
        assertEquals(Bmh05108Protocol.FREQ_CODE_20KHZ, parsed1.freqCode)
        assertEquals(Bmh05108Protocol.STATUS_DETECTING_CONTACT, parsed1.status)
        assertEquals(null, parsed1.impedance10B)

        val measuring = "AA1BB1030201000000000000000000000000000000000000000084".hexToBytes()
        val parsed2 = Bmh05108Protocol.parseB1Packet(measuring)!!
        assertEquals(Bmh05108Protocol.STATUS_MEASURING, parsed2.status)
        assertEquals(null, parsed2.impedance10B)
    }

    @Test
    fun `BMH05108 parseB1Packet extracts first 2 bytes of each 4-byte segment on status 0x03`() {
        val raw = ByteArray(27)
        raw[0] = 0xAA.toByte()
        raw[1] = 0x1B
        raw[2] = 0xB1.toByte()
        raw[3] = Bmh05108Protocol.FREQ_CODE_20KHZ.toByte()
        raw[4] = Bmh05108Protocol.STATUS_SUCCESS.toByte()
        raw[5] = 0x01
        // 5 segments x 4 bytes: [lo, hi, phaseLo, phaseHi]
        val segments = byteArrayOf(
            0x11, 0x22, 0xAA.toByte(), 0xBB.toByte(),
            0x33, 0x44, 0xCC.toByte(), 0xDD.toByte(),
            0x55, 0x66, 0xEE.toByte(), 0xFF.toByte(),
            0x77, 0x88.toByte(), 0x10, 0x20,
            0x99.toByte(), 0x01, 0x30, 0x40,
        )
        System.arraycopy(segments, 0, raw, 6, 20)
        raw[26] = Bmh05108Protocol.checksum(raw, 26)

        val parsed = Bmh05108Protocol.parseB1Packet(raw)!!
        assertEquals(Bmh05108Protocol.STATUS_SUCCESS, parsed.status)
        assertEquals("11 22 33 44 55 66 77 88 99 01", parsed.impedance10B!!.toHexString())
    }

    @Test
    fun `Bmh05108D0Decoder decodes D0 51-55 packets including signed control fields`() {
        fun putU16(buf: ByteArray, offset: Int, value: Int) {
            buf[offset] = (value and 0xFF).toByte()
            buf[offset + 1] = ((value shr 8) and 0xFF).toByte()
        }

        // Build D0_51 (80 bytes: AA 50 D0 51 ...)
        val p51 = ByteArray(80)
        p51[0] = 0xAA.toByte(); p51[1] = 0x50; p51[2] = 0xD0.toByte(); p51[3] = 0x51
        putU16(p51, 11, 412) // bodyWater = 41.2 kg
        // skeletalMuscle is index 7 -> offset 11 + 7*6 = 53
        putU16(p51, 53, 331); putU16(p51, 55, 290); putU16(p51, 57, 360)
        p51[79] = Bmh05108Protocol.checksum(p51, 79)

        // Build D0_52 (46 bytes: AA 2E D0 52 ...)
        val p52 = ByteArray(46)
        p52[0] = 0xAA.toByte(); p52[1] = 0x2E; p52[2] = 0xD0.toByte(); p52[3] = 0x52
        putU16(p52, 5, 11)   // rightArm fat = 1.1 kg
        putU16(p52, 25, 34)  // rightArm muscle = 3.4 kg
        p52[45] = Bmh05108Protocol.checksum(p52, 45)

        // Build D0_53 (58 bytes: AA 3A D0 53 ...)
        val p53 = ByteArray(58)
        p53[0] = 0xAA.toByte(); p53[1] = 0x3A; p53[2] = 0xD0.toByte(); p53[3] = 0x53
        p53[5] = 86  // bodyScore
        p53[6] = 29  // bodyAge
        p53[7] = 5   // bodyType
        p53[8] = 82  // smi
        p53[9] = 84; p53[10] = 75; p53[11] = 90 // whr 0.84 (0.75-0.90)
        p53[12] = 6; p53[13] = 1; p53[14] = 9   // visceralFat 6 (1-9)
        putU16(p53, 21, 224) // bmi = 22.4
        putU16(p53, 27, 178); putU16(p53, 29, 100); putU16(p53, 31, 200) // bodyFatPct = 17.8%
        putU16(p53, 33, 1650) // bmr = 1650 kcal
        putU16(p53, 45, (-35).toShort().toInt() and 0xFFFF) // weightControl = -3.5 kg (signed!)
        putU16(p53, 47, 24)                                  // muscleControl = +2.4 kg
        putU16(p53, 49, (-59).toShort().toInt() and 0xFFFF) // fatControl = -5.9 kg (signed!)
        p53[57] = Bmh05108Protocol.checksum(p53, 57)

        val p55 = ByteArray(22)
        p55[0] = 0xAA.toByte(); p55[1] = 0x16; p55[2] = 0xD0.toByte(); p55[3] = 0x55
        p55[4] = 0x00
        p55[21] = Bmh05108Protocol.checksum(p55, 21)

        val pl20 = ByteArray(10).also { putU16(it, 0, 3120) }
        val pl100 = ByteArray(10).also { putU16(it, 0, 2650) }
        val cache = RawImpedanceCache(weightKg = 68.5, pl20kHz = pl20, pl100kHz = pl100)

        val scan = Bmh05108D0Decoder.decode(
            rawPackets = mapOf("D0_51" to p51, "D0_52" to p52, "D0_53" to p53, "D0_55" to p55),
            cache = cache,
            userUuid = "user-1",
            gender = Gender.MALE,
            age = 34,
            heightCm = 175,
            measuredAtEpochMs = 1_700_000_000_000L,
            localMinuteOfDay = 540,
        ).getOrThrow()

        assertEquals(ScanMode.FULL_BIA, scan.scanMode)
        assertEquals(68.5, scan.weightKg)
        assertEquals(22.4, scan.bmi)
        assertEquals(17.8, scan.bodyFatPct)
        assertEquals(33.1, scan.muscleKg)
        assertEquals(6, scan.visceralFatLevel)
        assertEquals(1650, scan.bmrKcal)
        assertEquals(86, scan.bodyScore)
        assertEquals(41.2, scan.extended!!.bodyWaterKg.value)
        assertEquals(-3.5, scan.extended!!.weightControlKg)
        assertEquals(2.4, scan.extended!!.muscleControlKg)
        assertEquals(-5.9, scan.extended!!.fatControlKg)
        assertEquals(312.0, scan.extended!!.impedance20kHzOhm.rightArm)
        assertEquals(265.0, scan.extended!!.impedance100kHzOhm.rightArm)
        assertEquals(1.1, scan.segmental!!.fatKg.rightArm)
        assertEquals(3.4, scan.segmental!!.muscleKg.rightArm)
    }

    @Test
    fun `Bmh05108D0Decoder fails cleanly on bad checksum or non-zero D0_55 status`() {
        val p51 = ByteArray(80)
        p51[0] = 0xAA.toByte(); p51[1] = 0x50; p51[2] = 0xD0.toByte(); p51[3] = 0x51
        p51[79] = 0x00 // invalid checksum
        val cache = RawImpedanceCache(weightKg = 60.0, pl20kHz = ByteArray(10), pl100kHz = ByteArray(10))

        val res = Bmh05108D0Decoder.decode(
            rawPackets = mapOf("D0_51" to p51, "D0_52" to ByteArray(46), "D0_53" to ByteArray(58)),
            cache = cache,
            userUuid = "u1",
            gender = Gender.FEMALE,
            age = 30,
            heightCm = 160,
            measuredAtEpochMs = 1_700_000_000_000L,
            localMinuteOfDay = 600,
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun `Bmh05108D0Decoder rejects bad D0_55 checksum`() {
        fun validPacket(len: Int, sub: Int): ByteArray {
            val p = ByteArray(len)
            p[0] = 0xAA.toByte(); p[1] = len.toByte(); p[2] = 0xD0.toByte(); p[3] = sub.toByte()
            p[len - 1] = Bmh05108Protocol.checksum(p, len - 1)
            return p
        }
        val p55Bad = validPacket(22, 0x55).also { it[21] = (it[21].toInt() xor 0xFF).toByte() }
        val cache = RawImpedanceCache(weightKg = 60.0, pl20kHz = ByteArray(10), pl100kHz = ByteArray(10))

        val res = Bmh05108D0Decoder.decode(
            rawPackets = mapOf(
                "D0_51" to validPacket(80, 0x51),
                "D0_52" to validPacket(46, 0x52),
                "D0_53" to validPacket(58, 0x53),
                "D0_55" to p55Bad,
            ),
            cache = cache,
            userUuid = "u1",
            gender = Gender.FEMALE,
            age = 30,
            heightCm = 160,
            measuredAtEpochMs = 1_700_000_000_000L,
            localMinuteOfDay = 600,
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun `EscPosBandEncoder skips blank rows with ESC J and chunks raster bands`() {
        val rows = EscPosBandEncoder.buildDiagnosticTestRows()
        val job = EscPosBandEncoder.encodeMonochromeRows(rows, maxBandRows = 16)
        assertEquals(80, job.skippedBlankRows) // 48 + 32 blank rows
        assertTrue(job.rasterBands >= 5) // 24->2 bands, 40->3 bands, 16->1 band = 6 bands
        assertTrue(job.chunks.any { it.size == 3 && it[0] == 0x1B.toByte() && it[1] == 0x4A.toByte() })
    }

    @Test
    fun `IppRequestBuilder encodes IPP 2_0 headers, attributes, and PDF payload`() {
        val attrs = IppRequestBuilder.buildGetPrinterAttributes(
            printerUri = "ipp://192.168.1.50:631/ipp/print",
            requestId = 7,
        )
        // Version 2.0, opId 0x000B (Get-Printer-Attributes), reqId 7
        assertEquals(0x02.toByte(), attrs[0])
        assertEquals(0x00.toByte(), attrs[1])
        assertEquals(0x00.toByte(), attrs[2])
        assertEquals(0x0B.toByte(), attrs[3])
        assertEquals(0x07.toByte(), attrs[7])
        assertEquals(0x01.toByte(), attrs[8]) // operation-attributes-tag
        assertEquals(0x03.toByte(), attrs.last()) // end-of-attributes-tag
        val attrText = attrs.decodeToString()
        assertTrue(attrText.contains("ipp://192.168.1.50:631/ipp/print"))
        assertTrue(attrText.contains("document-format-supported"))

        val fakePdf = "%PDF-1.4\n".toByteArray()
        val printJob = IppRequestBuilder.buildPrintJob(
            printerUri = "ipp://localhost/ipp/print",
            pdfBytes = fakePdf,
            requestId = 42,
        )
        assertEquals(0x02.toByte(), printJob[0])
        assertEquals(0x00.toByte(), printJob[2])
        assertEquals(0x02.toByte(), printJob[3]) // Print-Job 0x0002
        assertEquals(42.toByte(), printJob[7])
        val jobText = printJob.decodeToString()
        assertTrue(jobText.contains("application/pdf"))
        assertTrue(jobText.endsWith("%PDF-1.4\n"))
    }

    @Test
    fun `Bmh05108Device resetHandshake and queryFirmwareVersion run against fake SerialTransport`() = runBlocking {
        val ackReset = byteArrayOf(0xAA.toByte(), 0x05, 0xB0.toByte(), 0x00, 0x00).also {
            it[4] = Bmh05108Protocol.checksum(it, 4)
        }
        val fwResp = byteArrayOf(0xAA.toByte(), 0x08, 0xE0.toByte(), 0x01, 0x02, 0x03, 0x04, 0x00).also {
            it[7] = Bmh05108Protocol.checksum(it, 7)
        }
        val rxQueue = ArrayDeque<ByteArray>()
        val written = mutableListOf<ByteArray>()

        val fakeTransport = object : SerialTransport {
            override var isOpen: Boolean = true
            override fun write(data: ByteArray, offset: Int, length: Int): Int {
                val slice = data.copyOfRange(offset, offset + length)
                written += slice
                if (slice.contentEquals(Bmh05108Protocol.CMD_RESET)) {
                    rxQueue.addLast(ackReset)
                } else if (slice.contentEquals(Bmh05108Protocol.CMD_QUERY_VERSION_MASTER)) {
                    rxQueue.addLast(fwResp)
                }
                return length
            }
            override fun read(buffer: ByteArray, timeoutMs: Int): Int {
                val next = rxQueue.removeFirstOrNull() ?: return 0
                System.arraycopy(next, 0, buffer, 0, next.size)
                return next.size
            }
            override fun signalWakeup() = Unit
            override fun close() {
                isOpen = false
            }
        }

        val device = Bmh05108Device(
            portPath = "/dev/fake-bia",
            opener = { _, _, _ -> fakeTransport },
        )

        assertTrue(device.resetHandshake())
        val fw = device.queryFirmwareVersion()
        assertTrue(!fw.isNullOrBlank())
        assertEquals(fw, device.cachedFirmwareVersion)
        assertTrue(written.any { it.contentEquals(Bmh05108Protocol.CMD_RESET) })
        device.closeForHandoff()
        assertFalse(fakeTransport.isOpen)
    }

    @Test
    fun `LanA4Printer isValidLanHost validates IPv4 and hostnames while rejecting paths or empty input`() {
        assertTrue(LanA4Printer.isValidLanHost("192.168.1.50"))
        assertTrue(LanA4Printer.isValidLanHost(" 10.0.0.12 "))
        assertTrue(LanA4Printer.isValidLanHost("printer.local"))
        assertFalse(LanA4Printer.isValidLanHost(""))
        assertFalse(LanA4Printer.isValidLanHost("   "))
        assertFalse(LanA4Printer.isValidLanHost("http://192.168.1.50"))
        assertFalse(LanA4Printer.isValidLanHost("192.168.1.50/admin"))
        assertFalse(LanA4Printer.isValidLanHost("999.1.1.1"))
        assertFalse(LanA4Printer.isValidLanHost("evil@192.168.1.1"))
        assertFalse(LanA4Printer.isValidLanHost("printer host"))
    }

    @Test
    fun `A70FrameParser decodes 0x02 WeighingInProgress and 0x07 Countdown frames from real A70 board`() {
        val parser = A70FrameParser(emitRawFrames = false)
        val stream = (
            "5AA5078200845A010002" + // A70.java showpage("02") -> WeighingInProgress
                "5AA505821007001E" // A70.java 05821007 -> Countdown(30)
            ).hexToBytes()
        val events = parser.feed(stream)
        assertEquals(2, events.size)
        assertTrue(events[0] is ScaleEvent.WeighingInProgress)
        assertEquals(ScaleEvent.Countdown(30), events[1])
    }

    @Test
    fun `A70ScaleDevice buildRtcSyncFrame matches ZC-356 hardware trace byte-for-byte`() {
        val tz = TimeZone.getTimeZone("GMT+7")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 24, 11, 53, 17)
            set(Calendar.MILLISECOND, 0)
        }
        val frame = A70ScaleDevice.buildRtcSyncFrame(cal.timeInMillis, tz)
        assertEquals("5A A5 0C 83 00 10 04 1A 0B 18 02 0B 35 11 00", frame.toHexString())
    }

    @Test
    fun `BmhPacketExtractor rescans past spurious 0xAA header and resets stale partial frames`() {
        var now = 1_000L
        val extractor = BmhPacketExtractor(staleGapMs = 500L, clockMs = { now })

        // Valid B0 ACK packet: AA 05 B0 00 A1
        val validAck = "AA05B000A1".hexToBytes()
        // Spurious 0xAA 0x05 followed by invalid checksum bytes, with real packet embedded inside
        val noisyStream = byteArrayOf(0xAA.toByte(), 0x05, 0x00) + validAck
        val recovered = extractor.feed(noisyStream)
        assertEquals(1, recovered.size)
        assertEquals("AA 05 B0 00 A1", recovered.first().toHexString())

        // Partial frame abandoned for >500ms must be cleared before next valid packet
        assertEquals(0, extractor.feed("AA05B0".hexToBytes()).size)
        now += 750L
        val afterGap = extractor.feed(validAck)
        assertEquals(1, afterGap.size)
        assertEquals("AA 05 B0 00 A1", afterGap.first().toHexString())
    }

    @Test
    fun `IppRequestBuilder parses HTTP body and rejects IPP error status codes`() {
        val okHttp = ("HTTP/1.1 200 OK\r\nContent-Length: 8\r\n\r\n").toByteArray() +
            byteArrayOf(0x02, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x01)
        val okBody = app.form.hal.printer.IppRequestBuilder.extractHttpBody(okHttp)!!
        val okStatus = app.form.hal.printer.IppRequestBuilder.parseIppStatusCode(okBody)!!
        assertEquals(0x0000, okStatus)
        assertTrue(app.form.hal.printer.IppRequestBuilder.isIppSuccess(okStatus))

        val errBody = byteArrayOf(0x02, 0x00, 0x04, 0x0A, 0x00, 0x00, 0x00, 0x01) // client-error-document-format-not-supported
        val errStatus = app.form.hal.printer.IppRequestBuilder.parseIppStatusCode(errBody)!!
        assertEquals(0x040A, errStatus)
        assertFalse(app.form.hal.printer.IppRequestBuilder.isIppSuccess(errStatus))
    }

    @Test
    fun `A70ScaleDevice startWeighingWithRecovery sends direct 00A3 then retries and escalates via 0016 cooldown`() = runTest {
        val writes = mutableListOf<String>()
        val fakeTransport = object : SerialTransport {
            override val isOpen: Boolean = true
            override fun write(data: ByteArray, offset: Int, length: Int): Int {
                writes.add(data.copyOfRange(offset, offset + length).toHexString())
                return length
            }
            override fun read(buffer: ByteArray, timeoutMs: Int): Int = 0
            override fun signalWakeup() = Unit
            override fun close() = Unit
        }
        val device = A70ScaleDevice(
            opener = { _, _, _ -> fakeTransport },
        )

        val ok = device.startWeighingWithRecovery(isAwaitingFirstWeight = { true })
        assertTrue(ok)
        assertEquals(
            listOf(
                A70ScaleDevice.CMD_START_WEIGHING.toHexString(),
                A70ScaleDevice.CMD_START_WEIGHING.toHexString(),
                A70ScaleDevice.CMD_STOP_WEIGHING.toHexString(),
                A70ScaleDevice.CMD_START_WEIGHING.toHexString(),
            ),
            writes,
        )
        device.destroy()
    }

    @Test
    fun `A70ScaleDevice sends periodic 00EE watchdog heartbeat while collecting events and stops on cancel`() = runBlocking {
        assertEquals("5A A5 06 83 10 00 01 00 EE", A70ScaleDevice.CMD_WATCHDOG_HEARTBEAT.toHexString())
        assertEquals("5A A5 06 83 10 00 01 00 FF", A70ScaleDevice.CMD_RESTART_MCU.toHexString())

        val writes = java.util.Collections.synchronizedList(mutableListOf<String>())
        val wakeupLatch = java.util.concurrent.CountDownLatch(1)
        val fakeTransport = object : SerialTransport {
            @Volatile
            override var isOpen: Boolean = true
            override fun write(data: ByteArray, offset: Int, length: Int): Int {
                writes.add(data.copyOfRange(offset, offset + length).toHexString())
                return length
            }
            override fun read(buffer: ByteArray, timeoutMs: Int): Int {
                wakeupLatch.await(2, java.util.concurrent.TimeUnit.SECONDS)
                return SerialPortHandle.READ_CLOSED
            }
            override fun signalWakeup() {
                wakeupLatch.countDown()
            }
            override fun close() {
                isOpen = false
                wakeupLatch.countDown()
            }
        }
        val device = A70ScaleDevice(
            opener = { _, _, _ -> fakeTransport },
            watchdogHeartbeatIntervalMs = 25L,
        )

        val collectorScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        val collector = collectorScope.launch {
            device.events().collect {}
        }
        kotlinx.coroutines.delay(90L)
        collector.cancel()
        kotlinx.coroutines.delay(60L)
        val countAfterCancel = writes.size
        kotlinx.coroutines.delay(60L)
        assertTrue(countAfterCancel >= 2, "Expected >= 2 watchdog heartbeats, got $countAfterCancel")
        assertTrue(writes.all { it == "5A A5 06 83 10 00 01 00 EE" })
        assertEquals(countAfterCancel, writes.size, "Heartbeats must stop after collector cancels")
        device.destroy()
    }

    @Test
    fun `A70ScaleDevice auto-recovers silent MCU with capped 00FF only when canAutoRecover is true`() = runBlocking {
        val writes = java.util.Collections.synchronizedList(mutableListOf<String>())
        val firstHeartbeatLatch = java.util.concurrent.CountDownLatch(1)
        val wakeupLatch = java.util.concurrent.CountDownLatch(1)
        val fakeTransport = object : SerialTransport {
            @Volatile
            override var isOpen: Boolean = true
            override fun write(data: ByteArray, offset: Int, length: Int): Int {
                writes.add(data.copyOfRange(offset, offset + length).toHexString())
                firstHeartbeatLatch.countDown()
                return length
            }
            override fun read(buffer: ByteArray, timeoutMs: Int): Int {
                wakeupLatch.await(2, java.util.concurrent.TimeUnit.SECONDS)
                return SerialPortHandle.READ_CLOSED
            }
            override fun signalWakeup() = wakeupLatch.countDown()
            override fun close() {
                isOpen = false
                wakeupLatch.countDown()
            }
        }
        val now = java.util.concurrent.atomic.AtomicLong(10_000L)
        val safeToRecover = java.util.concurrent.atomic.AtomicBoolean(false)
        val device = A70ScaleDevice(
            opener = { _, _, _ -> fakeTransport },
            watchdogHeartbeatIntervalMs = 20L,
            autoRecoverySilenceMs = 60_000L,
            autoRecoveryCooldownMs = 120_000L,
            maxConsecutiveAutoRecoveries = 1,
            clockMs = { now.get() },
        ).apply {
            canAutoRecover = { safeToRecover.get() }
        }

        val collectorScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        val collector = collectorScope.launch { device.events().collect {} }
        assertTrue(firstHeartbeatLatch.await(1, java.util.concurrent.TimeUnit.SECONDS))

        // Even after 65s of silence, unsafe predicate (e.g. user standing on scale) must block 00FF
        now.addAndGet(65_000L)
        kotlinx.coroutines.delay(55L)
        assertEquals(0, writes.count { it == A70ScaleDevice.CMD_RESTART_MCU.toHexString() })

        // Once platform is empty/standby, exactly 1 capped 00FF fires across subsequent ticks
        safeToRecover.set(true)
        now.addAndGet(5_000L)
        kotlinx.coroutines.delay(70L)
        assertEquals(1, writes.count { it == A70ScaleDevice.CMD_RESTART_MCU.toHexString() })

        collector.cancel()
        device.destroy()
    }
}
