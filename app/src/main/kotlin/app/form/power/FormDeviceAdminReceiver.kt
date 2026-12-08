package app.form.power

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Device Owner receiver for standard Android LockTask Mode (Kiosk Lock) across AOSP,
 * LineageOS, Emteria.OS, and ZC-356 devices.
 *
 * Provision once on a clean device via:
 *   adb shell dpm set-device-owner app.form.kiosk/app.form.power.FormDeviceAdminReceiver
 */
class FormDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        LockTaskController.configureLockTaskIfDeviceOwner(context)
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, FormDeviceAdminReceiver::class.java)
    }
}
