package com.galmerom.readar.widget

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.galmerom.readar.MainActivity
import com.galmerom.readar.confirm.ConfirmActivity
import com.galmerom.readar.record.RecordingService

/**
 * The home-screen widget cannot start a microphone foreground service unless the app
 * is visible. This transparent activity is that foreground, then it gets out of the way.
 */
class RecordTrampolineActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (RecordingService.active) {
            RecordingService.requestStop { path ->
                runOnUiThread {
                    if (path != null) {
                        startActivity(
                            Intent(this, ConfirmActivity::class.java)
                                .putExtra(ConfirmActivity.EXTRA_PATH, path)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } else {
                        Toast.makeText(this, "ההקלטה קצרה מדי ולא נשמרה.", Toast.LENGTH_SHORT).show()
                    }
                    finish()
                }
            }
            return
        }
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_NEED_MIC, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
            finish()
            return
        }
        RecordingService.start(this)
        Handler(Looper.getMainLooper()).postDelayed({ if (!isFinishing) finish() }, 700)
    }
}
