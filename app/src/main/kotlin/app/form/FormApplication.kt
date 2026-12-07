package app.form

import android.app.Application
import app.form.power.KioskWatchdog

class FormApplication : Application() {
    lateinit var container: FormAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        KioskWatchdog.installCrashLogger(this)
        container = FormAppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized) {
            container.onTrimMemory(level)
        }
    }
}
