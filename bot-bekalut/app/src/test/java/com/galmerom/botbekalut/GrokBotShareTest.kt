package com.galmerom.botbekalut

import com.galmerom.botbekalut.share.PROMPT_TEXT_LIMIT
import com.galmerom.botbekalut.share.buildAgentUri
import com.galmerom.botbekalut.share.buildPromptUri
import com.galmerom.botbekalut.share.lookupGrokBot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrokBotShareTest {
    @Test
    fun promptUriEncodesHebrewAndDropsTextOverTheLimit() {
        val hebrew = buildPromptUri("22677a17-be98-49f2-989c-dbecfdf9ba94", "שלום עולם")
        assertTrue(hebrew.startsWith("grokbot://app/v1/prompt?id=22677a17-be98-49f2-989c-dbecfdf9ba94&text="))
        assertTrue(hebrew.contains("%D7%A9%D7%9C%D7%95%D7%9D%20%D7%A2%D7%95%D7%9C%D7%9D"))
        val exact = "א".repeat(PROMPT_TEXT_LIMIT)
        assertTrue(buildPromptUri("id", exact).contains("text="))
        val tooLong = "א".repeat(PROMPT_TEXT_LIMIT + 1)
        assertEquals("grokbot://app/v1/prompt?id=id", buildPromptUri("id", tooLong))
        assertEquals("grokbot://app/v1/prompt?id=id", buildPromptUri("id", null))
        assertEquals("grokbot://app/v1/agent?id=id", buildAgentUri("id"))
    }

    @Test
    fun lookupMatchesIdThenHebrewName() {
        assertEquals("22677a17-be98-49f2-989c-dbecfdf9ba94", lookupGrokBot("ilan", "")?.agentId)
        assertEquals("1c853414-5785-4baf-a66c-f1526d0f507f", lookupGrokBot("groki", "אחר")?.agentId)
        assertEquals("79cd6dde-e947-4c0f-8487-9e969061519e", lookupGrokBot("unknown-id", "עוזר אישי")?.agentId)
        assertEquals("3568d790-5b51-4b70-8982-d76d59d0fac1", lookupGrokBot("", "ד״ר קניות")?.agentId)
        assertNull(lookupGrokBot("missing", "בוט לא מוכר"))
    }
}
