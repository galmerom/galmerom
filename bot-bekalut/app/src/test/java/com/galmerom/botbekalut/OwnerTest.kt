package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.GAL_OWNER_KEY
import com.galmerom.botbekalut.domain.RINA_EMAIL
import com.galmerom.botbekalut.domain.RINA_OWNER_KEY
import com.galmerom.botbekalut.domain.documentOwnerKey
import com.galmerom.botbekalut.domain.filterMessagesForOwner
import com.galmerom.botbekalut.domain.isAllowedSignInEmail
import com.galmerom.botbekalut.domain.ownerKeyForEmail
import com.galmerom.botbekalut.domain.ownerMatchesDocument
import com.galmerom.botbekalut.domain.topicFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerTest {
    @Test
    fun galOwnsBlankOwnerField() {
        assertEquals(GAL_OWNER_KEY, documentOwnerKey(null))
        assertTrue(ownerMatchesDocument(GAL_OWNER_KEY, null))
        assertFalse(ownerMatchesDocument(RINA_OWNER_KEY, null))
    }

    @Test
    fun rinaKeyAndEmail() {
        assertEquals(RINA_OWNER_KEY, documentOwnerKey(RINA_EMAIL))
        assertEquals(RINA_OWNER_KEY, documentOwnerKey("rina"))
        assertEquals(RINA_OWNER_KEY, ownerKeyForEmail(RINA_EMAIL))
    }

    @Test
    fun filtersMessagesPerUser() {
        val messages = listOf(
            ChatMessage(id = "1", botId = "ilan", publishedAt = 1L),
            ChatMessage(id = "2", botId = "ilan", publishedAt = 2L, owner = RINA_EMAIL),
            ChatMessage(id = "3", botId = "ilan", publishedAt = 3L, owner = GAL_OWNER_KEY),
        )
        assertEquals(2, filterMessagesForOwner(messages, GAL_OWNER_KEY).size)
        assertEquals(1, filterMessagesForOwner(messages, RINA_OWNER_KEY).size)
    }

    @Test
    fun authWhitelistAndTopics() {
        assertTrue(isAllowedSignInEmail("energy2@gmail.com"))
        assertTrue(isAllowedSignInEmail(RINA_EMAIL))
        assertFalse(isAllowedSignInEmail("other@example.com"))
        assertEquals("bot_ilan", topicFor("ilan", GAL_OWNER_KEY))
        assertEquals("rina_bot_ilan", topicFor("ilan", RINA_OWNER_KEY))
    }
}