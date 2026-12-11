package com.galmerom.readar

import com.galmerom.readar.domain.Book
import com.galmerom.readar.domain.Recommendation
import com.galmerom.readar.domain.SELF_ID
import com.galmerom.readar.domain.Weights
import com.galmerom.readar.domain.buildGroups
import com.galmerom.readar.domain.formatScore
import com.galmerom.readar.domain.radarGroups
import com.galmerom.readar.domain.scoreLabel
import com.galmerom.readar.domain.scoreOf
import com.galmerom.readar.domain.sortGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringTest {
    @Test
    fun defaultWeightsMatchTheLockedTable() {
        val weights = Weights()
        assertEquals(0.6, weights.weightFor(1), 0.0001)
        assertEquals(0.8, weights.weightFor(2), 0.0001)
        assertEquals(1.0, weights.weightFor(3), 0.0001)
        assertEquals(1.2, weights.weightFor(4), 0.0001)
        assertEquals(1.4, weights.weightFor(5), 0.0001)
        assertEquals(1.0, weights.weightFor(0), 0.0001)
    }

    @Test
    fun scoreIsTheSumAndChangingWeightsRescoresExistingBooks() {
        val recs = listOf(rec(icons = 5), rec(icons = 3, createdAt = 2))
        assertEquals(2.4, scoreOf(recs, Weights()), 0.0001)
        val hotter = Weights(listOf(0.6, 0.8, 1.0, 1.2, 2.0))
        assertEquals(3.0, scoreOf(recs, hotter), 0.0001)
        val groups = buildGroups(listOf(book("b1")), recs.map { it.copy(bookId = "b1") }, hotter)
        assertEquals(3.0, groups.single().score, 0.0001)
    }

    @Test
    fun sortDescendsByScoreAndBreaksTiesWithTheNewerRecommendation() {
        val older = group("a", score = 1.0, latest = 10)
        val newer = group("b", score = 1.0, latest = 50)
        val bigger = group("c", score = 2.4, latest = 1)
        val sorted = sortGroups(listOf(older, newer, bigger))
        assertEquals(listOf("c", "b", "a"), sorted.map { it.book.id })
    }

    @Test
    fun labelIsOnlyTheScore() {
        assertEquals("2.4", scoreLabel(2.4))
        assertEquals("2", formatScore(2.0))
        assertEquals("1.4", formatScore(0.6 + 0.8))
        assertFalse(scoreLabel(4.2).contains("המלצ"))
        assertFalse(scoreLabel(3.0).contains("3 המלצות"))
    }

    @Test
    fun radarKeepsAyeletsActiveBooksOnly() {
        val ayelet = group("mine", score = 1.0, latest = 5, recipient = SELF_ID)
        val gal = group("gal", score = 9.0, latest = 9, recipient = "gal")
        val archived = group("done", score = 4.0, latest = 8, recipient = SELF_ID, archived = true)
        val visible = radarGroups(listOf(ayelet, gal, archived))
        assertEquals(listOf("mine"), visible.map { it.book.id })
        assertTrue(visible.none { it.book.archived })
    }

    private fun rec(icons: Int, createdAt: Long = 1L) = Recommendation(
        id = "r$createdAt$icons",
        bookId = null,
        transcript = "",
        bookIcons = icons,
        fromWhom = "",
        link = null,
        createdAt = createdAt,
        uncertain = false,
        recipientId = SELF_ID,
        needsArchiveChoice = false,
        audioLocal = null,
        audioRemote = null,
        firstSeenAt = createdAt,
    )

    private fun group(
        id: String,
        score: Double,
        latest: Long,
        recipient: String = SELF_ID,
        archived: Boolean = false,
    ) = com.galmerom.readar.domain.BookGroup(
        book = book(id, recipient, archived),
        recommendations = listOf(rec(3, latest).copy(bookId = id)),
        score = score,
        latestAt = latest,
    )

    private fun book(id: String, recipient: String = SELF_ID, archived: Boolean = false) = Book(
        id = id,
        titles = listOf(id),
        authors = listOf("author"),
        genre = "רומן",
        coverUrl = null,
        localCover = null,
        coverStoragePath = null,
        recipientId = recipient,
        archived = archived,
        rating = null,
        review = null,
        archivedAt = if (archived) 1L else null,
        updatedAt = 1L,
        volumeKey = null,
    )
}
