package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.SavedType
import com.galmerom.botbekalut.domain.canSaveVideoUrlToSaved
import com.galmerom.botbekalut.domain.extensionForSavedMedia
import com.galmerom.botbekalut.domain.generateSavedMediaFileName
import com.galmerom.botbekalut.domain.parseSavedType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedMediaTest {
    @Test
    fun parseTypeDefaultsToTextForOldDocs() {
        assertEquals(SavedType.TEXT, parseSavedType(null))
        assertEquals(SavedType.TEXT, parseSavedType(""))
        assertEquals(SavedType.IMAGE, parseSavedType("image"))
        assertEquals(SavedType.VIDEO, parseSavedType("VIDEO"))
    }

    @Test
    fun fileNameIsStableAndIncludesExtension() {
        val a = generateSavedMediaFileName(SavedType.IMAGE, "msg-1", "https://x.com/a.png?token=1")
        val b = generateSavedMediaFileName(SavedType.IMAGE, "msg-1", "https://x.com/a.png?token=1")
        assertEquals(a, b)
        assertTrue(a.startsWith("img_"))
        assertTrue(a.endsWith(".png"))
    }

    @Test
    fun extensionMapping() {
        assertEquals(".webp", extensionForSavedMedia(SavedType.IMAGE, "https://h/i.webp"))
        assertEquals(".mp4", extensionForSavedMedia(SavedType.VIDEO, "https://h/v.MP4?x=1"))
    }

    @Test
    fun onlyDirectVideosAreSavable() {
        assertTrue(canSaveVideoUrlToSaved("https://cdn/x.mp4"))
        assertFalse(canSaveVideoUrlToSaved("https://www.youtube.com/watch?v=abc"))
    }
}