package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenAndQuickAddTest {

    private val visible = speaker(id = "a", name = "Speaker A")
    private val deleted = speaker(
        id = "b", name = "Speaker B", deleted = true,
        linkedinUrl = "https://www.linkedin.com/in/speaker-b",
    )
    private val blockedByUrl = speaker(
        id = "c", name = "Speaker C",
        linkedinUrl = "https://www.linkedin.com/in/blocked-example",
    )
    private val blockedByName = speaker(
        id = "d", name = "Hidden Example",
        linkedinUrl = "https://www.linkedin.com/in/hidden-example",
    )
    private val blocklist = Blocklist(
        linkedinUrls = setOf("https://www.linkedin.com/in/blocked-example"),
        normalizedNames = setOf(normalizeName("Hidden Example")),
    )
    private val all = listOf(visible, deleted, blockedByUrl, blockedByName)

    @Test
    fun deletedAndBlocklistedAreHiddenEverywhere() {
        assertEquals(listOf("a"), visibleSpeakers(all, blocklist).map { it.id })
        assertFalse(isVisible(deleted, Blocklist()))
        assertTrue(isBlocked(blockedByUrl, blocklist))
        assertTrue(isBlocked(blockedByName, blocklist))
        assertFalse(isBlocked(visible, blocklist))
    }

    @Test
    fun hiddenSpeakersAbsentFromSearchResults() {
        val results = applySpeakerQuery(
            speakers = all,
            blocklist = blocklist,
            filters = SpeakerFilters(),
            keywordState = KeywordState(text = "ענן"),
            synonymGroups = synonymGroupsWithRemote(emptyList()),
        )
        assertEquals(listOf("a"), results.map { it.speaker.id })
    }

    @Test
    fun hiddenSpeakersAbsentFromCommunityChips() {
        val event = CommunityEvent(
            id = "event-1",
            title = "Example Event",
            speakerIds = listOf("a", "b", "c", "d", "missing"),
            speakerNames = listOf("Speaker A", "Speaker B"),
        )
        val chips = eventSpeakers(event, all.associateBy { it.id }, blocklist)
        assertEquals(listOf("a"), chips.map { it.id })
    }

    @Test
    fun extractAndNormalizeLinkedinUrls() {
        assertEquals(
            "https://www.linkedin.com/in/speaker-one",
            extractLinkedinUrl("Check this profile: https://www.linkedin.com/in/Speaker-One/ thanks"),
        )
        assertEquals(
            "https://www.linkedin.com/in/speaker-one",
            normalizeLinkedinUrl("linkedin.com/in/speaker-one?trk=public"),
        )
        assertEquals(
            "https://www.linkedin.com/in/speaker-one",
            normalizeLinkedinUrl("https://il.linkedin.com/in/speaker-one#about"),
        )
        assertNull(normalizeLinkedinUrl("https://example.com/in/speaker-one"))
        assertNull(normalizeLinkedinUrl("https://www.linkedin.com/company/example"))
        assertNull(normalizeLinkedinUrl("not a link"))
        assertNull(extractLinkedinUrl("no link here"))
        assertNull(extractLinkedinUrl(null))
        assertTrue(isLinkedinProfileUrl("https://www.linkedin.com/in/speaker-one"))
        assertFalse(isLinkedinProfileUrl("https://www.linkedin.com/feed"))
    }

    @Test
    fun quickAddCreatesPendingForNewLink() {
        val outcome = decideQuickAdd(
            "https://www.linkedin.com/in/new-example",
            all,
            blocklist,
        )
        assertEquals(QuickAddDecision.CREATE_PENDING, outcome.decision)
        assertEquals("https://www.linkedin.com/in/new-example", outcome.normalizedUrl)
    }

    @Test
    fun quickAddOpensExistingSpeaker() {
        val outcome = decideQuickAdd(
            "shared: https://www.linkedin.com/in/Speaker-A/",
            all,
            blocklist,
        )
        // Fixture A's slug is speaker-one, so this is a new link; use the real one:
        assertEquals(QuickAddDecision.CREATE_PENDING, outcome.decision)
        val existing = decideQuickAdd(visible.linkedinUrl, all, blocklist)
        assertEquals(QuickAddDecision.OPEN_EXISTING, existing.decision)
        assertEquals("a", existing.existing?.id)
    }

    @Test
    fun quickAddDoesNotRestoreDeletedSpeaker() {
        val outcome = decideQuickAdd(deleted.linkedinUrl, all, blocklist)
        assertEquals(QuickAddDecision.DELETED_BEFORE, outcome.decision)
        assertEquals("b", outcome.existing?.id)
    }

    @Test
    fun quickAddRefusesBlocklistedLink() {
        val byUrl = decideQuickAdd(blockedByUrl.linkedinUrl, all, blocklist)
        assertEquals(QuickAddDecision.BLOCKED, byUrl.decision)
        val byName = decideQuickAdd(blockedByName.linkedinUrl, all, blocklist)
        assertEquals(QuickAddDecision.BLOCKED, byName.decision)
        val unknownBlocked = decideQuickAdd(
            "https://www.linkedin.com/in/blocked-example",
            emptyList(),
            blocklist,
        )
        assertEquals(QuickAddDecision.BLOCKED, unknownBlocked.decision)
    }

    @Test
    fun quickAddRejectsInvalidLink() {
        assertEquals(
            QuickAddDecision.INVALID_URL,
            decideQuickAdd("https://example.com/profile", all, blocklist).decision,
        )
        assertEquals(
            QuickAddDecision.INVALID_URL,
            decideQuickAdd("", all, blocklist).decision,
        )
    }

    @Test
    fun normalizeNameForBlocklistMatching() {
        assertEquals("hidden example", normalizeName("  Hidden   Example "))
        assertEquals("speaker one", normalizeName("Speaker-One"))
        assertEquals("", normalizeName("..."))
    }
}
