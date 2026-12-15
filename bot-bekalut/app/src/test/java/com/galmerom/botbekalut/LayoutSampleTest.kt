package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.tableIsRtl
import com.galmerom.botbekalut.fixtures.ANALYST_MORNING_SAMPLE_MARKDOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutSampleTest {
    @Test
    fun resourceSampleMatchesAnalystFixture() {
        val resource = readResource("layout_sample.md").trim()
        assertEquals(ANALYST_MORNING_SAMPLE_MARKDOWN.trim(), resource)
    }

    @Test
    fun layoutSampleTableUsesRtlFromHeaders() {
        val table = parseMarkdown(ANALYST_MORNING_SAMPLE_MARKDOWN).filterIsInstance<com.galmerom.botbekalut.domain.Block.Table>().single()
        assertTrue(tableIsRtl(table.rows))
    }

    private fun readResource(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) { "missing $name" }
            .bufferedReader()
            .use { it.readText() }
}