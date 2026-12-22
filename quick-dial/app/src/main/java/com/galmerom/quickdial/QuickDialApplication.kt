package com.galmerom.quickdial

import android.app.Application
import com.galmerom.quickdial.data.CrashReporter

/**
 * App entry point (referenced as `.QuickDialApplication` in the manifest).
 * Its only job today is installing crash capture as early as possible,
 * per APP_RULES rule 18. [CrashReporter.install] never throws, and with
 * no Firebase in the app the pending report simply stays on the device.
 */
class QuickDialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}
