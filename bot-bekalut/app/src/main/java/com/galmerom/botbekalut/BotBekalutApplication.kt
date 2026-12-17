package com.galmerom.botbekalut

import android.app.Application
import com.galmerom.botbekalut.data.CrashReporter
import com.galmerom.botbekalut.fcm.NotificationCenter

class BotBekalutApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        CrashReporter.setStage("startup")
        NotificationCenter.ensureChannel(this)
    }
}
