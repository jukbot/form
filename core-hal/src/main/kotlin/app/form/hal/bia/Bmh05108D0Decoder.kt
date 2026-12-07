package app.form.hal.bia

import app.form.model.CanonicalScan
import app.form.model.ExtendedBodyMetrics
import app.form.model.Gender
import app.form.model.MetricRange
import app.form.model.RawImpedanceCache
import app.form.model.ScanMode
import app.form.model.SegmentalSummary
import app.form.model.SegmentalValues
import java.util.Locale
import java.util.UUID

/**
 * Typed exception raised when `D0_55` reports a non-zero on-chip calculation status code
 * (e.g., `0x01`/`0x02` profile out of range, `0x09..0x0D` incomplete limb reading).
 */
class BmhD0StatusException(
    val statusCode: Int,
    message: String,
) : IllegalArgumentException(message)

/**
 * Decodes the 5 BMH05108 on-chip calculation response packets (`D0_51`..`D0_55`)
 * into a [CanonicalScan] with full segmental and extended body composition metrics.
 *
 * Byte offsets and scaling factors match LEKA A70 (`Bmh05108.process1`..`process4`)
 * byte-for-byte (all multi-byte fields are Little-Endian; control fields are signed int16).
 */
object Bmh05108D0Decoder {

    fun decode(
        rawPackets: Map<String, ByteArray>,
        cache: RawImpedanceCache,
        userUuid: String,
        gender: Gender,
        age: Int,
        heightCm: Int,
        measuredAtEpochMs: Long,
        localMinuteOfDay: Int,
        scanUuid: String = UUID.randomUUID().toString(),
    ): Result<CanonicalScan> = runCatching {
        val p51 = requirePacket(rawPackets, "D0_51", minLen = 80)
        val p52 = requirePacket(rawPackets, "D0_52", minLen = 46)
        val p53 = requirePacket(rawPackets, "D0_53", minLen = 58)
        // D0_55 signals completion status (byte[4] == 0x00)
        val p55 = rawPackets["D0_55"]
        if (p55 != null) {
            require(p55.size >= 5) { "Packet D0_55 too short: ${p55.size} < 5" }
            require(Bmh05108Protocol.verifyChecksum(p55)) { "Invalid checksum on packet D0_55" }
            val status = p55[4].toInt() and 0xFF
            if (status != 0x00) {
                throw BmhD0StatusException(
                    statusCode = status,
                    message = "D0_55 reported non-zero status: ${String.format(Locale.US, "0x%02X", status)}",
                )
            }
        }

        // D0_51 (AA 50 D0 51 ...): starts at byte offset 11 (pos=22 hex chars)
        val r51 = LeReader(p51, startOffset = 11)
        val bodyWater = r51.readRangeDiv10()          // sfl
        val bodyFatMass = r51.readRangeDiv10()        // tzl
        val protein = r51.readRangeDiv10()            // dbzl
        val minerals = r51.readRangeDiv10()           // wjy
        val fatFreeMass = r51.readRangeDiv10()        // qztz
        val muscleMass = r51.readRangeDiv10()         // jrl
        val boneMass = r51.readRangeDiv10()           // gl
        val skeletalMuscle = r51.readRangeDiv10()     // ggjl
        val intracellularWater = r51.readRangeDiv10() // xbnyl
        val extracellularWater = r51.readRangeDiv10() // xbwyl
        val bodyCellMass = r51.readRangeDiv10()       // txbl
        val subcutaneousFatMassKg = r51.readU16Div10() // pxzf

        // D0_52 (AA 2E D0 52 ...): starts at byte offset 5 (pos=10 hex chars)
        val r52 = LeReader(p52, startOffset = 5)
        val segFatKg = r52.readSegmentalDiv10()
        val segFatPct = r52.readSegmentalDiv10()
        val segMuscleKg = r52.readSegmentalDiv10()
        val segMusclePct = r52.readSegmentalDiv10()
        val segmental = SegmentalSummary(
            fatKg = segFatKg,
            fatPctStandard = segFatPct,
            muscleKg = segMuscleKg,
            musclePctStandard = segMusclePct,
        )

        // D0_53 (AA 3A D0 53 ...): starts at byte offset 5 (pos=10 hex chars)
        val r53 = LeReader(p53, startOffset = 5)
        val bodyScore = r53.readU8()            // stdf
        val bodyAge = r53.readU8()              // stnl
        val bodyType = r53.readU8()             // stlx
        val smi = r53.readU8()                  // ggjzs
        val whr = MetricRange(
            value = r53.readU8() / 100.0,       // ytb
            low = r53.readU8() / 100.0,
            high = r53.readU8() / 100.0,
        )
        val visceralFat = r53.readU8()          // nzzfdj
        val visceralFatLow = r53.readU8()
        val visceralFatHigh = r53.readU8()

        val obesityDegreePct = r53.readU16Div10() // fpd
        val obesityDegreeLow = r53.readU16()
        val obesityDegreeHigh = r53.readU16()

        val bmi = r53.readU16Div10()            // stzlzs
        val bmiLow = r53.readU16Div10()
        val bmiHigh = r53.readU16Div10()

        val bodyFatPct = r53.readU16Div10()     // tzlv
        val bodyFatLowPct = r53.readU16Div10()
        val bodyFatHighPct = r53.readU16Div10()

        val bmrKcal = r53.readU16()             // jcdx
        val bmrLowKcal = r53.readU16()
        val bmrHighKcal = r53.readU16()

        val recommendedCaloriesKcal = r53.readU16() // jysrl
        val idealWeightKg = r53.readU16Div10()  // lxtz
        val targetWeightKg = r53.readU16Div10() // mbtz

        // Signed 16-bit LE (processXiaoduanYoufuhao)
        val weightControlKg = r53.readS16Div10() // tzkz
        val muscleControlKg = r53.readS16Div10() // jrkzl
        val fatControlKg = r53.readS16Div10()    // zfkzl

        val subcutaneousFatPct = r53.readRangeDiv10() // pxzflv

        // Impedance 20 kHz & 100 kHz (from RawImpedanceCache, matching process4)
        val imp20 = LeReader(cache.pl20kHz, 0).readSegmentalDiv10()
        val imp100 = LeReader(cache.pl100kHz, 0).readSegmentalDiv10()

        val extended = ExtendedBodyMetrics(
            bodyWaterKg = bodyWater,
            bodyFatMassKg = bodyFatMass,
            proteinKg = protein,
            mineralsKg = minerals,
            fatFreeMassKg = fatFreeMass,
            muscleMassKg = muscleMass,
            boneMassKg = boneMass,
            skeletalMuscleKg = skeletalMuscle,
            intracellularWaterKg = intracellularWater,
            extracellularWaterKg = extracellularWater,
            bodyCellMassKg = bodyCellMass,
            subcutaneousFatMassKg = subcutaneousFatMassKg,
            bodyAge = bodyAge,
            bodyType = bodyType,
            smi = smi,
            whr = whr,
            visceralFatLow = visceralFatLow,
            visceralFatHigh = visceralFatHigh,
            obesityDegreePct = obesityDegreePct,
            obesityDegreeLow = obesityDegreeLow,
            obesityDegreeHigh = obesityDegreeHigh,
            bmiLow = bmiLow,
            bmiHigh = bmiHigh,
            bmrLowKcal = bmrLowKcal,
            bmrHighKcal = bmrHighKcal,
            recommendedCaloriesKcal = recommendedCaloriesKcal,
            idealWeightKg = idealWeightKg,
            targetWeightKg = targetWeightKg,
            weightControlKg = weightControlKg,
            muscleControlKg = muscleControlKg,
            fatControlKg = fatControlKg,
            subcutaneousFatPct = subcutaneousFatPct,
            impedance20kHzOhm = imp20,
            impedance100kHzOhm = imp100,
        )

        CanonicalScan(
            scanUuid = scanUuid,
            userUuid = userUuid,
            measuredAtEpochMs = measuredAtEpochMs,
            localMinuteOfDay = localMinuteOfDay,
            scanMode = ScanMode.FULL_BIA,
            sexAtScan = gender,
            ageAtScan = age,
            heightCmAtScan = heightCm,
            weightKg = cache.weightKg,
            bmi = bmi,
            bodyFatPct = bodyFatPct,
            bodyFatLowPct = bodyFatLowPct,
            bodyFatHighPct = bodyFatHighPct,
            muscleKg = skeletalMuscle.value,
            muscleLowKg = skeletalMuscle.low,
            muscleHighKg = skeletalMuscle.high,
            visceralFatLevel = visceralFat,
            bmrKcal = bmrKcal,
            bodyScore = bodyScore,
            segmental = segmental,
            extended = extended,
        )
    }

    private fun requirePacket(map: Map<String, ByteArray>, key: String, minLen: Int): ByteArray {
        val pkt = map[key] ?: error("Missing required BMH05108 packet $key")
        require(pkt.size >= minLen) { "Packet $key too short: ${pkt.size} < $minLen" }
        require(Bmh05108Protocol.verifyChecksum(pkt)) { "Invalid checksum on packet $key" }
        return pkt
    }

    private class LeReader(private val buf: ByteArray, startOffset: Int) {
        private var pos = startOffset

        fun readU8(): Int = buf[pos++].toInt() and 0xFF

        fun readU16(): Int {
            val lo = buf[pos++].toInt() and 0xFF
            val hi = buf[pos++].toInt() and 0xFF
            return lo or (hi shl 8)
        }

        fun readS16(): Int {
            val raw = readU16()
            return raw.toShort().toInt()
        }

        fun readU16Div10(): Double = readU16() / 10.0

        fun readS16Div10(): Double = readS16() / 10.0

        fun readRangeDiv10(): MetricRange = MetricRange(
            value = readU16Div10(),
            low = readU16Div10(),
            high = readU16Div10(),
        )

        fun readSegmentalDiv10(): SegmentalValues = SegmentalValues(
            rightArm = readU16Div10(),
            leftArm = readU16Div10(),
            trunk = readU16Div10(),
            rightLeg = readU16Div10(),
            leftLeg = readU16Div10(),
        )
    }
}
