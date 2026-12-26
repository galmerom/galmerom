package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainSmokeTest {
    @Test
    fun appConfigIsFilledIn() {
        assertTrue(AppConfig.APP_NAME.isNotBlank())
        assertEquals("meetup-speakers", AppConfig.SLUG)
        assertEquals("com.galmerom.meetupspeakers", AppConfig.PACKAGE)
    }

    @Test
    fun opaqueDialogSurfaceIsFullyOpaque() {
        assertEquals(1f, OpaqueSurface.alpha, 0f)
    }
}
