package com.galmerom.seriesmovies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainSmokeTest {
    @Test
    fun appConfigIsFilledIn() {
        assertTrue(AppConfig.APP_NAME.isNotBlank())
        assertEquals("series-movies", AppConfig.SLUG)
        assertEquals("com.galmerom.seriesmovies", AppConfig.PACKAGE)
    }

    @Test
    fun opaqueDialogSurfaceIsFullyOpaque() {
        assertEquals(1f, OpaqueSurface.alpha, 0f)
    }
}
