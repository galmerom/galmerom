package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreMappingTest {

    @Test
    fun speakerRoundTrip() {
        val original = speaker(
            id = "speaker-1",
            sharonRating = 4,
            relevance = Relevance.INTERESTING,
            outreachStatus = OutreachStatus.AGREED,
            notes = "note",
            contactNotes = "contact",
            addedAtMillis = 1_700_000_000_000L,
        ).copy(cityManual = "כרמיאל", deletedAtMillis = null)
        val restored = speakerFromMap(original.id, speakerToMap(original))
        assertEquals(original, restored)
    }

    @Test
    fun missingFieldsGetDefaults() {
        val restored = speakerFromMap("x", emptyMap())
        assertEquals("x", restored.id)
        assertEquals("", restored.name)
        assertEquals("unknown", restored.residenceRegion)
        assertEquals(0, restored.talkCount)
        assertNull(restored.sharonRating)
        assertEquals(Relevance.NONE, restored.relevance)
        assertEquals(OutreachStatus.NOT_CONTACTED, restored.outreachStatus)
        assertFalse(restored.deleted)
        assertTrue(restored.talks.isEmpty())
        assertNull(restored.displayCity)
    }

    @Test
    fun ratingOnlyOneToFiveOrNull() {
        assertEquals(1, speakerFromMap("x", mapOf("sharonRating" to 1)).sharonRating)
        assertEquals(5, speakerFromMap("x", mapOf("sharonRating" to 5L)).sharonRating)
        assertNull(speakerFromMap("x", mapOf("sharonRating" to 0)).sharonRating)
        assertNull(speakerFromMap("x", mapOf("sharonRating" to 6)).sharonRating)
        assertNull(speakerFromMap("x", mapOf("sharonRating" to null)).sharonRating)
        assertNull(validRating(10))
        assertEquals(3, validRating(3))
    }

    @Test
    fun relevanceAndOutreachValues() {
        assertEquals(
            Relevance.INTERESTING,
            speakerFromMap("x", mapOf("relevance" to "interesting")).relevance,
        )
        assertEquals(
            Relevance.IRRELEVANT,
            speakerFromMap("x", mapOf("relevance" to "irrelevant")).relevance,
        )
        assertEquals(
            Relevance.NONE,
            speakerFromMap("x", mapOf("relevance" to "bogus")).relevance,
        )
        val expected = mapOf(
            "not_contacted" to "טרם פניתי",
            "contacted" to "פניתי",
            "agreed" to "הסכים",
            "declined" to "סירב",
            "spoke_here" to "הרצה אצלנו",
        )
        for ((stored, hebrew) in expected) {
            val status = OutreachStatus.fromStored(stored)
            assertEquals(stored, status.stored)
            assertEquals(hebrew, status.hebrew)
        }
        assertEquals(
            OutreachStatus.NOT_CONTACTED,
            OutreachStatus.fromStored("bogus"),
        )
    }

    @Test
    fun userFieldsOnly() {
        val fields = userFieldsMap(speaker(sharonRating = 3))
        assertEquals(
            setOf(
                "sharonRating", "relevance", "outreachStatus", "contactNotes",
                "notes", "cityManual", "deleted", "deletedAt", "customCategoryIds",
            ),
            fields.keys,
        )
        val sanitized = sanitizeUserFields(
            mapOf("notes" to "ok", "name" to "must drop", "talkCount" to 99),
        )
        assertEquals(mapOf("notes" to "ok"), sanitized)
    }

    @Test
    fun talksMappingWithDefaults() {
        val restored = speakerFromMap(
            "x",
            mapOf(
                "talks" to listOf(
                    mapOf(
                        "date" to "2026-01-15",
                        "eventTitle" to "Example Event",
                        "locationBucket" to "north",
                    ),
                ),
            ),
        )
        assertEquals(1, restored.talks.size)
        assertEquals("Example Event", restored.talks[0].displayTitle)
        assertEquals("north", restored.talks[0].locationBucket)
        assertEquals("", restored.talks[0].summary)
    }

    @Test
    fun communityAndEventMapping() {
        val community = communityFromMap(
            "meetup_example",
            mapOf(
                "name" to "Example Community",
                "source" to "Meetup",
                "region" to "חיפה",
                "cities" to listOf("חיפה"),
                "topics" to listOf("הייטק"),
                "eventsCount" to 12L,
            ),
        )
        assertEquals(12, community.eventsCount)
        assertEquals("חיפה", community.locationText)
        val event = communityEventFromMap(
            "event-1",
            mapOf(
                "title" to "Example Event",
                "date" to "2026-01-15",
                "speakerIds" to listOf("a", "b"),
            ),
        )
        assertEquals(listOf("a", "b"), event.speakerIds)
        assertTrue(event.speakerNames.isEmpty())
    }

    @Test
    fun metaDocumentsMapping() {
        val state = metaStateFromMap(
            mapOf(
                "lastWeeklyUpdateAt" to 1_700_000_000_000L,
                "lastWeeklyUpdateStatus" to "ok",
                "speakerCount" to 300,
            ),
        )
        assertEquals("ok", state.lastWeeklyUpdateStatus)
        assertEquals(300, state.speakerCount)
        assertEquals(MetaState(), metaStateFromMap(null))

        val taxonomy = taxonomyFromMap(
            mapOf(
                "domains" to Domains.ALL,
                "subcategoriesByDomain" to mapOf("סייבר" to listOf("אבטחת ענן")),
            ),
        )
        assertEquals(listOf("אבטחת ענן"), taxonomy.subcategoriesByDomain["סייבר"])
        assertTrue(taxonomyFromMap(null).isEmpty)

        val groups = synonymGroupsFromMap(
            mapOf("groups" to listOf(listOf("ענן", "Cloud"), listOf("סייבר", "Cyber"))),
        )
        assertEquals(2, groups.size)
        assertTrue(synonymGroupsFromMap(null).isEmpty())
    }

    @Test
    fun blocklistMappingNormalizes() {
        val blocklist = blocklistFromMap(
            mapOf(
                "linkedinUrls" to listOf("https://www.linkedin.com/in/Blocked-Example/"),
                "normalizedNames" to listOf("Hidden Example"),
            ),
        )
        assertEquals(
            setOf("https://www.linkedin.com/in/blocked-example"),
            blocklist.linkedinUrls,
        )
        assertEquals(setOf("hidden example"), blocklist.normalizedNames)
        assertTrue(blocklistFromMap(null).isEmpty)
    }

    @Test
    fun pendingMapping() {
        val map = pendingToMap(
            PendingSpeaker(
                linkedinUrl = "linkedin.com/in/New-Example",
                domains = listOf("סייבר"),
                subcategories = listOf("אבטחת ענן"),
                note = "note",
            ),
        )
        assertEquals("https://www.linkedin.com/in/new-example", map["linkedinUrl"])
        assertEquals("pending", map["status"])
        assertEquals(listOf("סייבר"), map["domains"])
    }
}
