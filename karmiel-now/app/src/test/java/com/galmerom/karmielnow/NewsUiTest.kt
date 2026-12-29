package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.NEWS_CHIP_CATEGORIES
import com.galmerom.karmielnow.domain.newsSummaryCollapsible
import com.galmerom.karmielnow.domain.newsSummaryVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsUiTest {
    @Test
    fun chipRowShowsOnlyAllAndProjects() {
        assertEquals(listOf("all", "projects"), NEWS_CHIP_CATEGORIES.map { it.first })
    }

    @Test
    fun summaryCollapseHelpers() {
        val short = "שורה אחת"
        // Collapsed news summary limit is 7 lines (R109-6).
        val long = (1..8).joinToString("\n") { "שורה $it" }
        assertFalse(newsSummaryCollapsible(short))
        assertTrue(newsSummaryCollapsible(long))
        assertEquals("שורה 1\nשורה 2\nשורה 3\nשורה 4\nשורה 5\nשורה 6\nשורה 7", newsSummaryVisible(long, expanded = false))
        assertEquals(long, newsSummaryVisible(long, expanded = true))
    }
}