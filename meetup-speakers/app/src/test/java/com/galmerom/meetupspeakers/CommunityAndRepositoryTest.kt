package com.galmerom.meetupspeakers

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityAndRepositoryTest {

    private val haifaTech = community(
        id = "meetup_haifa", name = "Haifa Example", region = "חיפה",
        topics = listOf("הייטק"), source = "Meetup", eventsCount = 8,
    )
    private val northAi = community(
        id = "luma_north", name = "North AI Example", region = "צפון",
        city = "כרמיאל", topics = listOf("AI"), source = "Luma", eventsCount = 3,
    )
    private val centerProduct = community(
        id = "meetup_center", name = "Center Product", region = "מרכז ותל אביב",
        city = "תל אביב", topics = listOf("מוצר"), source = "Meetup", eventsCount = 20,
    )
    private val all = listOf(haifaTech, northAi, centerProduct)

    @Test
    fun communityRegionTopicSourceFilters() {
        assertEquals(
            listOf("luma_north"),
            filterCommunities(all, CommunityFilters(region = "צפון")).map { it.id },
        )
        assertEquals(
            listOf("meetup_center"),
            filterCommunities(all, CommunityFilters(topic = "מוצר")).map { it.id },
        )
        assertEquals(
            listOf("luma_north"),
            filterCommunities(all, CommunityFilters(source = "Luma")).map { it.id },
        )
        assertEquals(
            listOf("meetup_haifa"),
            filterCommunities(
                all,
                CommunityFilters(region = "חיפה", source = "Meetup", topic = "הייטק"),
            ).map { it.id },
        )
    }

    @Test
    fun communitySearchAndSorting() {
        assertEquals(
            listOf("luma_north"),
            filterCommunities(all, CommunityFilters(search = "כרמיאל")).map { it.id },
        )
        assertEquals(
            listOf("meetup_center"),
            filterCommunities(all, CommunityFilters(search = "product")).map { it.id },
        )
        assertEquals(
            listOf("meetup_center", "meetup_haifa", "luma_north"),
            filterCommunities(all, CommunityFilters(sort = CommunitySort.EVENTS))
                .map { it.id },
        )
        assertEquals(
            listOf("meetup_center", "meetup_haifa", "luma_north"),
            filterCommunities(all, CommunityFilters(sort = CommunitySort.NAME))
                .map { it.id },
        )
    }

    @Test
    fun eventsNewestFirst() {
        val events = listOf(
            CommunityEvent(id = "old", date = "2025-01-01"),
            CommunityEvent(id = "new", date = "2026-01-01"),
        )
        assertEquals(listOf("new", "old"), eventsNewestFirst(events).map { it.id })
    }

    @Test
    fun fakeRepositoryWritesUserFieldsOnly() = runBlocking {
        val repo = InMemorySpeakersRepository(initialSpeakers = listOf(speaker(id = "a")))
        repo.setRating("a", 5)
        repo.setRelevance("a", Relevance.INTERESTING)
        repo.setOutreach("a", OutreachStatus.CONTACTED)
        repo.saveNotes("a", "hello")
        // A non-user field must be dropped by the guarded write path.
        repo.updateUserFields("a", mapOf("name" to "Changed", "talkCount" to 99))
        val updated = repo.speakers.value[0]
        assertEquals(5, updated.sharonRating)
        assertEquals(Relevance.INTERESTING, updated.relevance)
        assertEquals(OutreachStatus.CONTACTED, updated.outreachStatus)
        assertEquals("hello", updated.notes)
        assertEquals("Speaker One", updated.name)
        assertEquals(2, updated.talkCount)
    }

    @Test
    fun fakeRepositoryResetDeleteAndPending() = runBlocking {
        val repo = InMemorySpeakersRepository(
            initialSpeakers = listOf(
                speaker(id = "a", relevance = Relevance.INTERESTING, sharonRating = 4),
                speaker(
                    id = "b", relevance = Relevance.IRRELEVANT,
                    linkedinUrl = "https://www.linkedin.com/in/speaker-b",
                ),
            ),
            eventsByCommunity = mapOf(
                "meetup_example" to listOf(
                    CommunityEvent(id = "old", date = "2025-01-01"),
                    CommunityEvent(id = "new", date = "2026-01-01"),
                ),
            ),
        )
        repo.resetAllRelevance()
        assertTrue(repo.speakers.value.all { it.relevance == Relevance.NONE })
        assertEquals(4, repo.speakers.value[0].sharonRating)

        repo.softDelete("b")
        assertTrue(repo.speakers.value[1].deleted)
        assertTrue(repo.speakers.value[1].deletedAtMillis != null)

        val pendingId = repo.createPending(
            PendingSpeaker(linkedinUrl = "https://www.linkedin.com/in/new-example"),
        )
        assertEquals("pending-1", pendingId)
        assertEquals(1, repo.pendingCreated.size)

        assertEquals(
            listOf("new", "old"),
            repo.loadEvents("meetup_example").map { it.id },
        )
        assertEquals(RepoStatusKind.READY, repo.status.value.kind)
    }
}
