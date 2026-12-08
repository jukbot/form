package app.form.hal

import app.form.hal.bia.Bmh05108Device
import app.form.hal.printer.EscPos58mmPrinter
import app.form.hal.scale.A70ScaleDevice
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SerialPortDiscoveryTest {

    @Test
    fun `autoDetect matches ZC-356 ttyS9, ttyS7, and ttyS5 when present`() {
        val detected = SerialPortDiscovery.autoDetect(
            listOf("/dev/ttyS0", "/dev/ttyS5", "/dev/ttyS7", "/dev/ttyS9"),
        )
        assertEquals(A70ScaleDevice.DEFAULT_PORT_PATH, detected.scalePortPath)
        assertEquals(Bmh05108Device.DEFAULT_PORT_PATH, detected.biaPortPath)
        assertEquals(EscPos58mmPrinter.DEFAULT_PORT_PATH, detected.thermalPortPath)
    }

    @Test
    fun `autoDetect maps USB or AMA ports on Pi 5 and leaves 58mm thermal blank when ttyS5 is absent`() {
        val detected = SerialPortDiscovery.autoDetect(
            listOf("/dev/ttyUSB0", "/dev/ttyUSB1", "/dev/ttyAMA0"),
        )
        assertEquals("/dev/ttyUSB0", detected.scalePortPath)
        assertEquals("/dev/ttyUSB1", detected.biaPortPath)
        assertEquals("", detected.thermalPortPath)
    }

    @Test
    fun `autoDetect on ZC-356 without 58mm printer leaves thermalPortPath blank`() {
        val detected = SerialPortDiscovery.autoDetect(
            listOf("/dev/ttyS7", "/dev/ttyS9"),
        )
        assertEquals("/dev/ttyS9", detected.scalePortPath)
        assertEquals("/dev/ttyS7", detected.biaPortPath)
        assertEquals("", detected.thermalPortPath)
    }
}
