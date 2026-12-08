package app.form.power

import app.form.admin.AppSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IdlePowerScheduleTest {

    private class FakePowerSink : DisplayPowerSink {
        val applied = mutableListOf<Pair<PowerTier, Float>>()
        override fun apply(tier: PowerTier, brightnessFraction: Float) {
            applied.add(tier to brightnessFraction)
        }
        override fun release() = Unit
    }

    @Test
    fun overnightNightWindowWrapsMidnightCorrectly() {
        assertTrue(IdlePowerController.isInNightWindow(hourOfDay = 22, startHour = 22, endHour = 6))
        assertTrue(IdlePowerController.isInNightWindow(hourOfDay = 23, startHour = 22, endHour = 6))
        assertTrue(IdlePowerController.isInNightWindow(hourOfDay = 0, startHour = 22, endHour = 6))
        assertTrue(IdlePowerController.isInNightWindow(hourOfDay = 5, startHour = 22, endHour = 6))
        assertFalse(IdlePowerController.isInNightWindow(hourOfDay = 6, startHour = 22, endHour = 6))
        assertFalse(IdlePowerController.isInNightWindow(hourOfDay = 14, startHour = 22, endHour = 6))
    }

    @Test
    fun sameDayAndDisabledWindowsBehavePredictably() {
        assertTrue(IdlePowerController.isInNightWindow(hourOfDay = 2, startHour = 1, endHour = 5))
        assertFalse(IdlePowerController.isInNightWindow(hourOfDay = 5, startHour = 1, endHour = 5))
        assertFalse(IdlePowerController.isInNightWindow(hourOfDay = 12, startHour = 22, endHour = 22))
    }

    @Test
    fun `auto dims to 50 percent after 60s idle when nobody stands and wakes to 100 on touch`() = runTest {
        val sink = FakePowerSink()
        var standing = false
        val controller = IdlePowerController(
            sink = sink,
            scope = this,
            localHourProvider = { 14 },
            clockMs = { testScheduler.currentTime },
            isPersonStanding = { standing },
        )

        controller.start(AppSettings(dimTimeoutSec = 60, dimBrightnessPct = 50, deepIdleTimeoutSec = 900))
        runCurrent()
        assertEquals(PowerTier.ACTIVE, controller.status.value.tier)
        assertEquals(1.0f, controller.status.value.appliedBrightnessFraction)

        // Still active before 60s
        advanceTimeBy(59_000L)
        runCurrent()
        assertEquals(PowerTier.ACTIVE, controller.status.value.tier)

        // At 60s idle with nobody standing -> dims to 50%
        advanceTimeBy(1_500L)
        runCurrent()
        assertEquals(PowerTier.DIM, controller.status.value.tier)
        assertEquals(0.5f, controller.status.value.appliedBrightnessFraction)

        // Touch wakes immediately to 100%
        controller.onUserActivity("Touch")
        runCurrent()
        assertEquals(PowerTier.ACTIVE, controller.status.value.tier)
        assertEquals(1.0f, controller.status.value.appliedBrightnessFraction)

        // While someone is standing on the scale, never auto-dims even past 60s
        standing = true
        advanceTimeBy(120_000L)
        runCurrent()
        assertEquals(PowerTier.ACTIVE, controller.status.value.tier)
        assertEquals(1.0f, controller.status.value.appliedBrightnessFraction)

        // Once they step off, dims 60s later
        standing = false
        advanceTimeBy(65_000L)
        runCurrent()
        assertEquals(PowerTier.DIM, controller.status.value.tier)
        assertEquals(0.5f, controller.status.value.appliedBrightnessFraction)

        controller.release()
    }

    @Test
    fun `power save timeout 0 disables auto dim and wakes if currently dimmed`() = runTest {
        val sink = FakePowerSink()
        val controller = IdlePowerController(
            sink = sink,
            scope = this,
            localHourProvider = { 14 },
            clockMs = { testScheduler.currentTime },
        )

        controller.start(AppSettings(dimTimeoutSec = 60, dimBrightnessPct = 50))
        advanceTimeBy(61_000L)
        runCurrent()
        assertEquals(PowerTier.DIM, controller.status.value.tier)

        // Switching Power Save Timeout to Off (0) wakes screen back to 100% and never dims again
        controller.updateConfig(AppSettings(dimTimeoutSec = 0, dimBrightnessPct = 50))
        runCurrent()
        assertEquals(PowerTier.ACTIVE, controller.status.value.tier)
        assertEquals(1.0f, controller.status.value.appliedBrightnessFraction)

        advanceTimeBy(3_600_000L)
        runCurrent()
        assertEquals(PowerTier.ACTIVE, controller.status.value.tier)
        assertEquals(1.0f, controller.status.value.appliedBrightnessFraction)

        controller.release()
    }
}
