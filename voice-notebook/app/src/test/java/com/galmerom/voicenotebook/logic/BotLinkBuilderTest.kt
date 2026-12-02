package com.galmerom.voicenotebook.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class BotLinkBuilderTest {
    @Test
    fun putsTitleFirstAndEncodesHebrewAndSpaces() {
        val text = BotLinkBuilder.promptText("כותרת", "Call Dana about milk")
        assertEquals("כותרת\nCall Dana about milk", text)
        val url = BotLinkBuilder.promptUrl(BotLinkBuilder.bots[0].id, text)
        assertTrue(url.startsWith("grokbot://app/v1/prompt?id=848d97c5-e5af-4449-bdac-60ec08e26b99&text="))
        assertFalse(url.contains("כותרת"))
        assertTrue(url.contains("%D7%9B%D7%95%D7%AA%D7%A8%D7%AA"))
        assertTrue(url.contains("%20"))
        val encoded = url.substringAfter("text=")
        assertEquals(text, URLDecoder.decode(encoded, StandardCharsets.UTF_8))
    }

    @Test
    fun truncatesTo1000CharactersWithTitleFirst() {
        val title = "א".repeat(40)
        val body = "b".repeat(2000)
        val text = BotLinkBuilder.promptText(title, body)
        val full = title + "\n" + body
        assertEquals(full.take(BotLinkBuilder.MAX_CHARS), text)
        assertEquals(BotLinkBuilder.MAX_CHARS, text.length)
        assertTrue(text.startsWith(title + "\n"))
        assertTrue(text.count { it == 'b' } < body.length)
    }

    @Test
    fun titleLongerThanTheLimitIsCutWithoutTheBody() {
        val text = BotLinkBuilder.promptText("א".repeat(1200), "body")
        assertEquals(1000, text.length)
        assertFalse(text.contains("body"))
    }

    @Test
    fun encodesAmpersandAndBuildsAgentLink() {
        val url = BotLinkBuilder.promptUrl("bot", "a&b")
        assertTrue(url.contains("text=a%26b"))
        assertEquals(
            "grokbot://app/v1/agent?id=1c853414-5785-4baf-a66c-f1526d0f507f",
            BotLinkBuilder.agentUrl(BotLinkBuilder.bots[1].id),
        )
    }
}
