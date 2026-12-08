package app.form.power

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BoardWatchdogControllerTest {

    @Test
    fun `debug build never arms or triggers freeze recovery even when setting is enabled`() = runTest {
        var pings = 0
        val freezes = mutableListOf<WatchdogRecoveryMode>()
        val controller = BoardWatchdogController(
            isReleaseBuild = false,
            scope = this,
            postMainThreadPing = { pings += 1 },
            checkDeviceOwnerRebootAvailable = { true },
            checkKernelWatchdogPresent = { true },
            onFreezeDetected = { freezes.add(it) },
            pingIntervalMs = 5_000L,
            freezeTimeoutMs = 30_000L,
        )

        controller.updatePolicy(enabled = true, isFormOwner = true)
        advanceTimeBy(60_000L)
        runCurrent()

        assertEquals(0, pings, "Debug build must never run watchdog ping loop")
        assertTrue(freezes.isEmpty())
        assertFalse(controller.status.value.isArmed)
        assertTrue(controller.status.value.settingEnabled)
        assertFalse(controller.status.value.isReleaseBuild)
        assertEquals(WatchdogRecoveryMode.DEVICE_OWNER_REBOOT, controller.status.value.recoveryMode)
        assertTrue(controller.status.value.kernelWatchdogPresent)
    }

    @Test
    fun `release build pings main thread, does not reboot while responsive, and recovers on freeze`() = runTest {
        var now = 1_000L
        var uiResponsive = true
        var deviceOwner = true
        val freezes = mutableListOf<WatchdogRecoveryMode>()

        val controller = BoardWatchdogController(
            isReleaseBuild = true,
            scope = this,
            postMainThreadPing = { ack ->
                if (uiResponsive) ack()
            },
            checkDeviceOwnerRebootAvailable = { deviceOwner },
            checkKernelWatchdogPresent = { false },
            onFreezeDetected = { freezes.add(it) },
            pingIntervalMs = 5_000L,
            freezeTimeoutMs = 15_000L,
            clockMs = { now },
        )

        controller.updatePolicy(enabled = true, isFormOwner = true)
        runCurrent()
        assertTrue(controller.status.value.isArmed)
        assertEquals(1L, controller.status.value.feedCount)
        assertTrue(freezes.isEmpty())

        // Responsive UI: 3 intervals pass without triggering freeze recovery.
        repeat(3) {
            now += 5_000L
            advanceTimeBy(5_000L)
            runCurrent()
        }
        assertTrue(freezes.isEmpty())
        assertEquals(4L, controller.status.value.feedCount)

        // Simulate UI freeze -> after 15s of silence, Device Owner reboot triggers.
        uiResponsive = false
        repeat(3) {
            now += 5_000L
            advanceTimeBy(5_000L)
            runCurrent()
        }
        assertEquals(listOf(WatchdogRecoveryMode.DEVICE_OWNER_REBOOT), freezes)
        assertEquals(1, controller.status.value.freezeCount)

        // Non-Device-Owner fallback triggers PROCESS_RESTART on next freeze window.
        deviceOwner = false
        repeat(3) {
            now += 5_000L
            advanceTimeBy(5_000L)
            runCurrent()
        }
        assertEquals(
            listOf(WatchdogRecoveryMode.DEVICE_OWNER_REBOOT, WatchdogRecoveryMode.PROCESS_RESTART),
            freezes,
        )

        // Toggle OFF stops monitoring cleanly.
        controller.updatePolicy(enabled = false, isFormOwner = true)
        runCurrent()
        assertFalse(controller.status.value.isArmed)
        val freezeCountAfterOff = freezes.size
        repeat(5) {
            now += 5_000L
            advanceTimeBy(5_000L)
            runCurrent()
        }
        assertEquals(freezeCountAfterOff, freezes.size)

        // Re-enable, then hand off to LEKA -> disarms cleanly.
        controller.updatePolicy(enabled = true, isFormOwner = true)
        runCurrent()
        assertTrue(controller.status.value.isArmed)
        controller.updatePolicy(enabled = true, isFormOwner = false)
        runCurrent()
        assertFalse(controller.status.value.isArmed)

        // Re-enable, then disarmForShutdown -> disarms cleanly.
        controller.updatePolicy(enabled = true, isFormOwner = true)
        runCurrent()
        assertTrue(controller.status.value.isArmed)
        controller.disarmForShutdown()
        assertFalse(controller.status.value.isArmed)
    }

    @Test
    fun `background pause via setForegroundActive prevents false freeze recovery and resumes on foreground`() = runTest {
        var now = 1_000L
        val freezes = mutableListOf<WatchdogRecoveryMode>()

        val controller = BoardWatchdogController(
            isReleaseBuild = true,
            scope = this,
            postMainThreadPing = { /* simulate frozen/cached main thread while in background */ },
            checkDeviceOwnerRebootAvailable = { true },
            onFreezeDetected = { freezes.add(it) },
            pingIntervalMs = 5_000L,
            freezeTimeoutMs = 15_000L,
            clockMs = { now },
        )

        controller.updatePolicy(enabled = true, isFormOwner = true)
        runCurrent()
        assertTrue(controller.status.value.isArmed)

        // Activity moves to background (e.g., Android Settings opened) -> pauses watchdog.
        controller.setForegroundActive(false)
        runCurrent()
        assertFalse(controller.status.value.isArmed)

        repeat(6) {
            now += 5_000L
            advanceTimeBy(5_000L)
            runCurrent()
        }
        assertTrue(freezes.isEmpty(), "Backgrounded activity must not trigger false freeze recovery")

        // Return to foreground -> watchdog resumes cleanly with fresh ack window.
        controller.setForegroundActive(true)
        runCurrent()
        assertTrue(controller.status.value.isArmed)
        assertTrue(freezes.isEmpty())

        controller.disarmForShutdown()
    }
}
