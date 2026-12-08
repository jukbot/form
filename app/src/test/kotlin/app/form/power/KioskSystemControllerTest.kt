package app.form.power

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KioskSystemControllerTest {

    @Test
    fun `LEKA package list only keeps guanggao and lekaapps`() {
        assertEquals(listOf("yzhua.guanggao", "yzhua.common.lekaapps"), KioskSystemController.LEKA_PACKAGES)
    }

    @Test
    fun `non-ZC board without Device Owner does not run su or persist_zc commands`() = runTest {
        val commands = mutableListOf<String>()
        val result = KioskSystemController.claimKioskAsPrimary(
            context = null,
            shell = ShellExecutor { cmd ->
                commands.add(cmd)
                true to "FORM_TAKEOVER_OK"
            },
            deviceOwnerClaimer = { false },
            isZcBoard = { false },
            installedLekaProvider = { emptyList() },
        )

        assertTrue(commands.isEmpty(), "Must not invoke su/persist.zc on non-ZC boards")
        assertFalse(result.deviceOwnerApplied)
        assertFalse(result.rootApplied)
        assertFalse(result.launcherSetToForm)
    }

    @Test
    fun `ZC-356 fallback without LEKA installed runs persist_zc without LEKA teardown`() = runTest {
        val commands = mutableListOf<String>()
        val result = KioskSystemController.claimKioskAsPrimary(
            context = null,
            shell = ShellExecutor { cmd ->
                commands.add(cmd)
                true to "FORM_TAKEOVER_OK"
            },
            deviceOwnerClaimer = { false },
            isZcBoard = { true },
            installedLekaProvider = { emptyList() },
        )

        assertEquals(1, commands.size)
        assertFalse(commands[0].contains("yzhua.guanggao"))
        assertTrue(commands[0].contains("persist.zc.enableAutoOpenApp"))
        assertTrue(result.rootApplied)
        assertFalse(result.lekaStoppedAndDisabled)
        assertTrue(result.launcherSetToForm)
    }

    @Test
    fun `ZC-356 fallback stops only detected LEKA packages`() = runTest {
        val commands = mutableListOf<String>()
        val result = KioskSystemController.claimKioskAsPrimary(
            context = null,
            shell = ShellExecutor { cmd ->
                commands.add(cmd)
                true to "FORM_TAKEOVER_OK"
            },
            deviceOwnerClaimer = { false },
            isZcBoard = { true },
            installedLekaProvider = { listOf("yzhua.guanggao") },
        )

        assertEquals(1, commands.size)
        assertTrue(commands[0].contains("yzhua.guanggao"))
        assertFalse(commands[0].contains("yzhua.common.lekaapps"))
        assertTrue(result.rootApplied)
        assertTrue(result.lekaStoppedAndDisabled)
    }

    @Test
    fun `restoreLekaForSwitch skips shell when no LEKA packages are installed`() = runTest {
        val commands = mutableListOf<String>()
        val ok = KioskSystemController.restoreLekaForSwitch(
            shell = ShellExecutor { cmd ->
                commands.add(cmd)
                true to "LEKA_ENABLED_OK"
            },
            installedLekaProvider = { emptyList() },
        )

        assertFalse(ok)
        assertTrue(commands.isEmpty())
    }
}
