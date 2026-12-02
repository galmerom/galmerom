package com.galmerom.karmielnow

import android.app.Application

class KarmielNowApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ensureYnetChannel(this)
    }
}
