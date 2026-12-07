package app.form.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.form.MainActivity
import app.form.admin.AppSettingsStore
import app.form.admin.PortOwnerApp

/**
 * Auto-launches FORM kiosk on device boot when FORM is configured as the primary app.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in BOOT_ACTIONS) return
        if (MainActivity.isActivityActive) return
        val settings = AppSettingsStore(context).load()
        if (settings.preferredOwner != PortOwnerApp.FORM) return

        runCatching {
            val launch = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(launch)
        }
    }

    private companion object {
        val BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
        )
    }
}
