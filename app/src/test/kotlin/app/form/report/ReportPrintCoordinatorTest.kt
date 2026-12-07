package app.form.report

import app.form.admin.AppSettings
import app.form.hal.ReportPrinter
import app.form.hal.printer.EscPosBandEncoder
import app.form.model.CanonicalScan
import app.form.model.Gender
import app.form.model.GuidanceEngine
import app.form.model.ScanMode
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ReportPrintCoordinatorTest {

    private class StubPrinter(
        override val name: String,
        private val available: Boolean,
        private val succeed: Boolean = true,
    ) : ReportPrinter {
        var printCount = 0
        override suspend fun isAvailable(): Boolean = available
        override suspend fun printBytes(payload: ByteArray): Result<Unit> {
            printCount++
            return if (succeed) Result.success(Unit) else Result.failure(IllegalStateException("$name error"))
        }
        override suspend fun closeForHandoff() = Unit
    }

    @Test
    fun `default AppSettings returns Disabled without rendering or calling printers`(@TempDir tmpDir: File) = runTest {
        var renderCalled = false
        val usb = StubPrinter("USB", available = true)
        val coordinator = ReportPrintCoordinator(
            settingsProvider = { AppSettings() },
            renderA4Pdf = { _, _, _, _, _, _ -> renderCalled = true; byteArrayOf(1) },
            renderThermal58mm = { _, _, _, _, _, _ -> renderCalled = true; EscPosBandEncoder.EncodedJob(emptyList(), 0, 0, 0) },
            savePdfArtifact = { uuid, bytes, _ -> File(tmpDir, "$uuid.pdf").apply { writeBytes(bytes) } },
            usbA4Printer = usb,
            printThermalJob = { Result.success(10L) },
        )

        val outcome = coordinator.print(sampleRequest())
        assertTrue(outcome is PrintOutcome.Disabled)
        assertFalse(renderCalled)
        assertEquals(0, usb.printCount)
    }

    @Test
    fun `A4 routing prefers USB over LAN and falls back cleanly`(@TempDir tmpDir: File) = runTest {
        val usbAvailable = StubPrinter("USB", available = true)
        val lanUnused = StubPrinter("LAN", available = true)
        var printMgrCalled = false

        val usbCoordinator = ReportPrintCoordinator(
            settingsProvider = { AppSettings(enableA4Printer = true, lanA4Host = "192.168.1.50") },
            renderA4Pdf = { _, _, _, _, _, _ -> "%PDF-1.4".toByteArray() },
            renderThermal58mm = { _, _, _, _, _, _ -> EscPosBandEncoder.EncodedJob(emptyList(), 0, 0, 0) },
            savePdfArtifact = { uuid, bytes, _ -> File(tmpDir, "$uuid.pdf").apply { writeBytes(bytes) } },
            usbA4Printer = usbAvailable,
            lanA4PrinterFactory = { _, _, _ -> lanUnused },
            printThermalJob = { Result.success(10L) },
            onAndroidPrintManagerFallback = { _, _ -> printMgrCalled = true; true },
        )

        val resUsb = usbCoordinator.print(sampleRequest(PrintTarget.A4))
        assertTrue(resUsb is PrintOutcome.Printed && resUsb.channel == "USB IPP A4")
        assertEquals(1, usbAvailable.printCount)
        assertEquals(0, lanUnused.printCount)
        assertFalse(printMgrCalled)

        // When USB is unavailable, falls back to LAN
        val usbDown = StubPrinter("USB", available = false)
        val lanUp = StubPrinter("LAN", available = true)
        val lanCoordinator = ReportPrintCoordinator(
            settingsProvider = { AppSettings(enableA4Printer = true, lanA4Host = "192.168.1.50") },
            renderA4Pdf = { _, _, _, _, _, _ -> "%PDF-1.4".toByteArray() },
            renderThermal58mm = { _, _, _, _, _, _ -> EscPosBandEncoder.EncodedJob(emptyList(), 0, 0, 0) },
            savePdfArtifact = { uuid, bytes, _ -> File(tmpDir, "$uuid.pdf").apply { writeBytes(bytes) } },
            usbA4Printer = usbDown,
            lanA4PrinterFactory = { _, _, _ -> lanUp },
            printThermalJob = { Result.success(10L) },
            onAndroidPrintManagerFallback = { _, _ -> printMgrCalled = true; true },
        )
        val resLan = lanCoordinator.print(sampleRequest(PrintTarget.A4))
        assertTrue(resLan is PrintOutcome.Printed && resLan.channel.startsWith("LAN A4"))
        assertEquals(1, lanUp.printCount)
        assertFalse(printMgrCalled)

        // When USB & LAN are unavailable, uses Android PrintManager fallback
        val fallbackCoordinator = ReportPrintCoordinator(
            settingsProvider = { AppSettings(enableA4Printer = true) },
            renderA4Pdf = { _, _, _, _, _, _ -> "%PDF-1.4".toByteArray() },
            renderThermal58mm = { _, _, _, _, _, _ -> EscPosBandEncoder.EncodedJob(emptyList(), 0, 0, 0) },
            savePdfArtifact = { uuid, bytes, _ -> File(tmpDir, "$uuid.pdf").apply { writeBytes(bytes) } },
            usbA4Printer = usbDown,
            printThermalJob = { Result.success(10L) },
            onAndroidPrintManagerFallback = { _, _ -> printMgrCalled = true; true },
        )
        val resFallback = fallbackCoordinator.print(sampleRequest(PrintTarget.A4))
        assertTrue(resFallback is PrintOutcome.Printed && resFallback.channel == "Android PrintManager")
        assertTrue(printMgrCalled)
    }

    @Test
    fun `58mm thermal target prints only when enabled`(@TempDir tmpDir: File) = runTest {
        var thermalSent = 0
        val coordinator = ReportPrintCoordinator(
            settingsProvider = { AppSettings(enable58mmPrinter = true) },
            renderA4Pdf = { _, _, _, _, _, _ -> byteArrayOf() },
            renderThermal58mm = { _, _, _, _, _, _ -> EscPosBandEncoder.EncodedJob(listOf(byteArrayOf(1)), 1, 1, 0) },
            savePdfArtifact = { uuid, bytes, _ -> File(tmpDir, "$uuid.pdf").apply { writeBytes(bytes) } },
            usbA4Printer = StubPrinter("USB", available = false),
            printThermalJob = { thermalSent++; Result.success(120L) },
        )

        val out = coordinator.print(sampleRequest(PrintTarget.THERMAL_58MM))
        assertTrue(out is PrintOutcome.Printed && out.channel.contains("58mm Thermal"))
        assertEquals(1, thermalSent)
    }

    private fun sampleRequest(target: PrintTarget = PrintTarget.AUTO): PrintRequest {
        val scan = CanonicalScan(
            scanUuid = "scan-uuid-1234",
            userUuid = "user-1",
            measuredAtEpochMs = 1_700_050_000_000L,
            localMinuteOfDay = 540,
            scanMode = ScanMode.FULL_BIA,
            sexAtScan = Gender.MALE,
            ageAtScan = 32,
            heightCmAtScan = 175,
            weightKg = 70.0,
            bmi = 22.9,
            bodyFatPct = 18.0,
            muscleKg = 33.0,
            visceralFatLevel = 6,
            bmrKcal = 1650,
            bodyScore = 86,
        )
        return PrintRequest(
            scan = scan,
            phoneNormalized = "0812345678",
            historyDesc = emptyList(),
            guidance = GuidanceEngine.evaluate(scan, null),
            target = target,
        )
    }
}
