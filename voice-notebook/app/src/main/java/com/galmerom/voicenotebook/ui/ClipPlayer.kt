package com.galmerom.voicenotebook.ui

import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

class ClipPlayer {
    var playingName by mutableStateOf<String?>(null)
        private set
    private var player: MediaPlayer? = null

    fun toggle(file: File) {
        if (playingName == file.name) {
            stop()
            return
        }
        stop()
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener { stop() }
            prepare()
            start()
        }
        playingName = file.name
    }

    fun stop() {
        player?.runCatching {
            stop()
            release()
        }
        player = null
        playingName = null
    }
}
