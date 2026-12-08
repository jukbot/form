package app.form.hal

import app.form.hal.bia.Bmh05108Device
import app.form.hal.printer.EscPos58mmPrinter
import app.form.hal.scale.A70ScaleDevice
import java.io.File

data class DetectedSerialPorts(
    val availablePorts: List<String>,
    val scalePortPath: String,
    val biaPortPath: String,
    /** Empty string means no 58mm thermal slip printer was detected on this board. */
    val thermalPortPath: String,
)

/**
 * Vendor-neutral serial port scanner & auto-detector for Android kiosks (ZC-356, Raspberry Pi 5,
 * and generic USB-to-Serial setups).
 *
 * On ZC-356 boards, `/dev/ttyS9`, `/dev/ttyS7`, and `/dev/ttyS5` are matched automatically.
 * On boards without `/dev/ttyS5` (e.g., Pi 5 or kiosks without a 58mm slip printer),
 * [DetectedSerialPorts.thermalPortPath] resolves to `""` (None) instead of guessing a random port.
 */
object SerialPortDiscovery {

    private val SERIAL_NAME_REGEX = Regex("^(ttyUSB|ttyACM|ttyAMA|ttyS)\\d+$")

    fun listAvailablePorts(devDir: File = File("/dev")): List<String> = runCatching {
        devDir.listFiles()
            ?.asSequence()
            ?.map { it.name }
            ?.filter { SERIAL_NAME_REGEX.matches(it) }
            ?.sortedWith(compareBy({ prefixPriority(it) }, { trailingNumber(it) }, { it }))
            ?.map { "/dev/$it" }
            ?.toList()
            ?: emptyList()
    }.getOrDefault(emptyList())

    fun autoDetect(availablePorts: List<String> = listAvailablePorts()): DetectedSerialPorts {
        val portSet = availablePorts.toSet()
        val genericCandidates = availablePorts.filter {
            it.startsWith("/dev/ttyUSB") || it.startsWith("/dev/ttyACM") || it.startsWith("/dev/ttyAMA")
        }

        val scalePort = when {
            A70ScaleDevice.DEFAULT_PORT_PATH in portSet -> A70ScaleDevice.DEFAULT_PORT_PATH
            genericCandidates.isNotEmpty() -> genericCandidates[0]
            else -> A70ScaleDevice.DEFAULT_PORT_PATH
        }

        val remainingGeneric = genericCandidates.filter { it != scalePort }
        val biaPort = when {
            Bmh05108Device.DEFAULT_PORT_PATH in portSet -> Bmh05108Device.DEFAULT_PORT_PATH
            remainingGeneric.isNotEmpty() -> remainingGeneric[0]
            else -> Bmh05108Device.DEFAULT_PORT_PATH
        }

        // Only auto-assign 58mm thermal printer if the dedicated /dev/ttyS5 port actually exists;
        // otherwise leave blank ("") because many kiosks do not have a 58mm slip printer.
        val thermalPort = if (EscPos58mmPrinter.DEFAULT_PORT_PATH in portSet) {
            EscPos58mmPrinter.DEFAULT_PORT_PATH
        } else {
            ""
        }

        return DetectedSerialPorts(
            availablePorts = availablePorts,
            scalePortPath = scalePort,
            biaPortPath = biaPort,
            thermalPortPath = thermalPort,
        )
    }

    private fun prefixPriority(name: String): Int = when {
        name.startsWith("ttyUSB") -> 0
        name.startsWith("ttyACM") -> 1
        name.startsWith("ttyAMA") -> 2
        name.startsWith("ttyS") -> 3
        else -> 4
    }

    private fun trailingNumber(name: String): Int =
        name.takeLastWhile { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE
}
