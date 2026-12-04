package com.galmerom.voicenotebook.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

object AudioFiles {
    fun directory(context: Context): File = File(context.filesDir, "audio").apply { mkdirs() }

    fun file(context: Context, fileName: String): File = File(directory(context), fileName)

    fun md5(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    fun md5(file: File): String = md5(file.readBytes())
}
