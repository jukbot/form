package app.form.power

import android.app.ActivityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LockTaskControllerTest {

    @Test
    fun `missing device_admin feature or DPM reports OS_UNSUPPORTED`() {
        val noFeature = LockTaskController.evaluateStatus(
            hasDeviceAdminFeature = false,
            hasDevicePolicyService = true,
            isDeviceOwner = false,
            isLockTaskPermitted = false,
            lockTaskModeState = ActivityManager.LOCK_TASK_MODE_NONE,
            apiLevel = 30,
        )
        assertEquals(LockTaskAvailability.OS_UNSUPPORTED, noFeature.availability)
        assertFalse(noFeature.osSupportsDeviceAdmin)
        assertFalse(noFeature.canControlLockTask)
        assertFalse(noFeature.isActive)

        val noDpm = LockTaskController.evaluateStatus(
            hasDeviceAdminFeature = true,
            hasDevicePolicyService = false,
            isDeviceOwner = false,
            isLockTaskPermitted = false,
            lockTaskModeState = ActivityManager.LOCK_TASK_MODE_NONE,
            apiLevel = 30,
        )
        assertEquals(LockTaskAvailability.OS_UNSUPPORTED, noDpm.availability)
        assertFalse(noDpm.canControlLockTask)
    }

    @Test
    fun `supported OS without Device Owner reports NEEDS_DEVICE_OWNER`() {
        val status = LockTaskController.evaluateStatus(
            hasDeviceAdminFeature = true,
            hasDevicePolicyService = true,
            isDeviceOwner = false,
            isLockTaskPermitted = false,
            lockTaskModeState = ActivityManager.LOCK_TASK_MODE_NONE,
            apiLevel = 30,
        )
        assertEquals(LockTaskAvailability.NEEDS_DEVICE_OWNER, status.availability)
        assertTrue(status.osSupportsDeviceAdmin)
        assertFalse(status.canControlLockTask)
        assertFalse(status.isActive)
    }

    @Test
    fun `device owner ready and locked states map accurately`() {
        val readyOff = LockTaskController.evaluateStatus(
            hasDeviceAdminFeature = true,
            hasDevicePolicyService = true,
            isDeviceOwner = true,
            isLockTaskPermitted = true,
            lockTaskModeState = ActivityManager.LOCK_TASK_MODE_NONE,
            apiLevel = 35,
        )
        assertEquals(LockTaskAvailability.READY, readyOff.availability)
        assertTrue(readyOff.canControlLockTask)
        assertFalse(readyOff.isActive)
        assertEquals(LockTaskRuntimeState.NONE, readyOff.runtimeState)

        val locked = LockTaskController.evaluateStatus(
            hasDeviceAdminFeature = true,
            hasDevicePolicyService = true,
            isDeviceOwner = true,
            isLockTaskPermitted = true,
            lockTaskModeState = ActivityManager.LOCK_TASK_MODE_LOCKED,
            apiLevel = 35,
        )
        assertEquals(LockTaskAvailability.READY, locked.availability)
        assertTrue(locked.isActive)
        assertEquals(LockTaskRuntimeState.LOCKED, locked.runtimeState)

        val pinned = LockTaskController.evaluateStatus(
            hasDeviceAdminFeature = true,
            hasDevicePolicyService = true,
            isDeviceOwner = false,
            isLockTaskPermitted = true,
            lockTaskModeState = ActivityManager.LOCK_TASK_MODE_PINNED,
            apiLevel = 35,
        )
        assertEquals(LockTaskAvailability.READY, pinned.availability)
        assertTrue(pinned.isActive)
        assertEquals(LockTaskRuntimeState.PINNED, pinned.runtimeState)
    }
}
