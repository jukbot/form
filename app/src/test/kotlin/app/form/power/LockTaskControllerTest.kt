package app.form.power

import android.app.ActivityManager
import kotlinx.coroutines.runBlocking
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

    @Test
    fun `provisionDeviceOwnerViaRoot returns PROVISIONED immediately when already Device Owner`() = runBlocking {
        var shellCalled = false
        var configured = false
        val result = LockTaskController.provisionDeviceOwnerViaRoot(
            context = null,
            shell = ShellExecutor {
                shellCalled = true
                true to "0"
            },
            isDeviceOwnerChecker = { true },
            lockTaskConfigurer = {
                configured = true
                true
            },
        )
        assertEquals(DeviceOwnerProvisionOutcome.PROVISIONED, result.outcome)
        assertFalse(shellCalled)
        assertTrue(configured)
    }

    @Test
    fun `provisionDeviceOwnerViaRoot returns NO_ROOT when su is unavailable`() = runBlocking {
        val executed = mutableListOf<String>()
        var configured = false
        val result = LockTaskController.provisionDeviceOwnerViaRoot(
            context = null,
            shell = ShellExecutor { cmd ->
                executed += cmd
                false to "Cannot run program \"su\": No such file"
            },
            isDeviceOwnerChecker = { false },
            lockTaskConfigurer = {
                configured = true
                true
            },
        )
        assertEquals(DeviceOwnerProvisionOutcome.NO_ROOT, result.outcome)
        assertEquals(listOf("id -u"), executed)
        assertFalse(configured)
    }

    @Test
    fun `provisionDeviceOwnerViaRoot runs dpm and configures LockTask on rooted device`() = runBlocking {
        val executed = mutableListOf<String>()
        var deviceOwner = false
        var configured = false
        val result = LockTaskController.provisionDeviceOwnerViaRoot(
            context = null,
            shell = ShellExecutor { cmd ->
                executed += cmd
                if (cmd == "id -u") {
                    true to "0"
                } else {
                    deviceOwner = true
                    true to "Success: Device owner set to package ComponentInfo{app.form.kiosk/app.form.power.FormDeviceAdminReceiver}"
                }
            },
            isDeviceOwnerChecker = { deviceOwner },
            lockTaskConfigurer = {
                configured = true
                true
            },
        )
        assertEquals(DeviceOwnerProvisionOutcome.PROVISIONED, result.outcome)
        assertEquals(listOf("id -u", LockTaskController.PROVISION_DPM_COMMAND), executed)
        assertTrue(configured)
    }

    @Test
    fun `provisionDeviceOwnerViaRoot returns REJECTED_BY_OS when dpm fails on rooted device`() = runBlocking {
        var configured = false
        val result = LockTaskController.provisionDeviceOwnerViaRoot(
            context = null,
            shell = ShellExecutor { cmd ->
                if (cmd == "id -u") {
                    true to "0"
                } else {
                    false to "java.lang.IllegalStateException: Not allowed to set the device owner because there are already some accounts on the device"
                }
            },
            isDeviceOwnerChecker = { false },
            lockTaskConfigurer = {
                configured = true
                true
            },
        )
        assertEquals(DeviceOwnerProvisionOutcome.REJECTED_BY_OS, result.outcome)
        assertTrue(result.detail.contains("accounts on the device"))
        assertFalse(configured)
    }
}
