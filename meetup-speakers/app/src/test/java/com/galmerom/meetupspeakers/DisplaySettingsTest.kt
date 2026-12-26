package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplaySettingsTest {
    @Test
    fun fiveLightThemesWithBlueDefault() {
        assertEquals(5, AppThemeId.entries.size)
        assertEquals(AppThemeId.BLUE, AppThemeId.DEFAULT)
        assertEquals(listOf("כחול", "אוקיינוס", "מרווה", "לילך", "חמים"), AppThemeId.entries.map { it.hebrew })
        assertEquals(AppThemeId.DEFAULT, AppThemeId.fromStored("unknown"))
    }

    @Test
    fun fourFontSizesThatNeverShrinkBelowRegular() {
        assertEquals(4, FontSizeLevel.entries.size)
        assertEquals(FontSizeLevel.LARGE, FontSizeLevel.DEFAULT)
        FontSizeLevel.entries.forEach { assertTrue(it.scale >= 1.0f) }
        assertEquals(1.0f, FontSizeLevel.clampScale(0.5f))
        assertEquals(1.0f, FontSizeLevel.clampScale(Float.NaN))
    }
}
