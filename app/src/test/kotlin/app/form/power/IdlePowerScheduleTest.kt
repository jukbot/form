package app.form.power

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IdlePowerScheduleTest {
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
}
