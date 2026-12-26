package com.galmerom.meetupspeakers

import android.app.Application

/** Installs crash reporting as early as possible (QA-39). */
class MeetupSpeakersApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        ErrorReporter.install(this)
    }
}
