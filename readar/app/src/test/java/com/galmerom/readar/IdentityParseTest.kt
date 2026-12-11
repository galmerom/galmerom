package com.galmerom.readar

import com.galmerom.readar.domain.OTHER_ID
import com.galmerom.readar.domain.OTHER_NAME
import com.galmerom.readar.domain.Person
import com.galmerom.readar.domain.SELF_ID
import com.galmerom.readar.domain.SELF_NAME
import com.galmerom.readar.domain.alreadyReadLabel
import com.galmerom.readar.domain.canDeletePerson
import com.galmerom.readar.domain.deletePerson
import com.galmerom.readar.domain.draftsFromParse
import com.galmerom.readar.domain.findMergeTarget
import com.galmerom.readar.domain.iconsFromSpeech
import com.galmerom.readar.domain.normalizeTitle
import com.galmerom.readar.domain.parseRecommendationJson
import com.galmerom.readar.domain.sameWork
import com.galmerom.readar.domain.LibraryEdit
import com.galmerom.readar.domain.Book
import com.galmerom.readar.domain.FontScale
import com.galmerom.readar.domain.ParseOutcome
import com.galmerom.readar.domain.Recommendation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityParseTest {
    @Test
    fun normalizationFoldsCasePunctuationNiqqudAndFinalLetters() {
        assertEquals("atomic habits", normalizeTitle("Atomic  Habits!"))
        assertEquals("atomic habits", normalizeTitle("atomic-habits"))
        assertEquals("אטומי", normalizeTitle("אַטוֹמִי"))
        assertEquals("ארצ", normalizeTitle("ארץ"))
        assertEquals("ספר כ", normalizeTitle("ספר ך"))
    }

    @Test
    fun hebrewAndEnglishAliasesOfTheSameBookMerge() {
        val same = sameWork(
            titlesA = listOf("Atomic Habits", "הרגלים אטומיים"),
            authorsA = listOf("James Clear"),
            volumeA = null,
            titlesB = listOf("הרגלים אטומיים"),
            authorsB = listOf("ג'יימס קליר"),
            volumeB = null,
        )
        assertTrue(same)
        val target = findMergeTarget(
            books = listOf(sampleBook(titles = listOf("Atomic Habits", "הרגלים אטומיים"), authors = listOf("James Clear"))),
            titles = listOf("הרגלים אטומיים"),
            authors = listOf("ג'יימס קליר"),
            volumeKey = null,
            recipientId = SELF_ID,
        )
        assertEquals("b1", target?.id)
    }

    @Test
    fun differentAuthorsInTheSameScriptStaySeparate() {
        val same = sameWork(
            titlesA = listOf("Dune"),
            authorsA = listOf("Frank Herbert"),
            volumeA = null,
            titlesB = listOf("Dune"),
            authorsB = listOf("Someone Else"),
            volumeB = null,
        )
        assertFalse(same)
    }

    @Test
    fun speechWeightAndMultiBookJson() {
        assertEquals(5, iconsFromSpeech("זו המלצה של 5 ספרים"))
        assertEquals(5, iconsFromSpeech("המלצה חמה ממש"))
        assertNull(iconsFromSpeech("סתם ספר ששמעתי עליו"))
        val raw = """
            ```json
            {"books":[
              {"titles":["Atomic Habits","הרגלים אטומיים"],"authors":["James Clear","ג'יימס קליר"],"genre":"עזרה עצמית","bookIcons":5,"fromWhom":"טיקטוק","recipient":"איילת","link":"","confident":true},
              {"titles":["האלכימאי"],"authors":["פאולו קואלו"],"genre":"רומן","bookIcons":0,"fromWhom":"","recipient":"","link":"https://example.com/a","confident":false},
              {"titles":["Project Hail Mary"],"authors":["Andy Weir"],"genre":"מדע בדיוני","bookIcons":4,"fromWhom":"גל","recipient":"גל","link":"","confident":true}
            ]}
            ```
        """.trimIndent()
        val parsed = parseRecommendationJson(raw, "דיברתי על שלושה ספרים")
        val books = (parsed as ParseOutcome.Ok).books
        assertEquals(3, books.size)
        assertEquals(5, books[0].bookIcons)
        assertEquals(listOf("Atomic Habits", "הרגלים אטומיים"), books[0].titles)
        assertEquals(3, books[1].bookIcons)
        assertEquals(SELF_NAME, books[1].recipientName)
        assertFalse(books[1].confident)
        assertEquals("גל", books[2].recipientName)
        val drafts = draftsFromParse(parsed, "דיברתי על שלושה ספרים", "/audio/one.m4a")
        assertEquals(3, drafts.size)
        assertEquals(1, drafts.map { it.audioPath }.toSet().size)
        assertTrue(drafts.all { it.audioPath == "/audio/one.m4a" })
    }

    @Test
    fun singleBookWithoutIconsUsesSpokenWeight() {
        val raw = """{"books":[{"titles":["דון קישוט"],"authors":["סרוונטס"],"genre":"קלאסיקה","bookIcons":0,"confident":true}]}"""
        val parsed = parseRecommendationJson(raw, "חמישה ספרים, בחיי") as ParseOutcome.Ok
        assertEquals(5, parsed.books.single().bookIcons)
    }

    @Test
    fun invalidJsonBecomesAnUncertainDraftThatKeepsTheAudio() {
        val outcome = parseRecommendationJson("לא ג׳ייסון", "ספר אחד שאהבתי")
        assertTrue(outcome is ParseOutcome.Invalid)
        val drafts = draftsFromParse(outcome, "ספר אחד שאהבתי", "/audio/two.m4a")
        assertEquals(1, drafts.size)
        assertFalse(drafts.single().parsed.confident)
        assertEquals("/audio/two.m4a", drafts.single().audioPath)
        assertEquals(1, drafts.single().parsed.bookIcons)
    }

    @Test
    fun deletingAPersonMovesTheirBooksToOther() {
        val gal = Person("gal", "גל", self = false, locked = false)
        val library = LibraryEdit(
            people = listOf(
                Person(SELF_ID, SELF_NAME, self = true, locked = true),
                Person(OTHER_ID, OTHER_NAME, self = false, locked = true),
                gal,
            ),
            books = listOf(sampleBook(id = "g", recipient = "gal")),
            recommendations = listOf(sampleRec(bookId = "g", recipient = "gal")),
        )
        assertFalse(canDeletePerson(library.people.first()))
        val next = deletePerson(library, "gal")
        assertTrue(next.people.none { it.id == "gal" })
        assertEquals(OTHER_ID, next.books.single().recipientId)
        assertEquals(OTHER_ID, next.recommendations.single().recipientId)
        assertEquals(library, deletePerson(library, SELF_ID))
    }

    @Test
    fun archiveLabelAndFontScaleCanShrink() {
        assertEquals("כבר קראת (דירוג 4★)", alreadyReadLabel(4))
        assertEquals("כבר קראת", alreadyReadLabel(null))
        assertTrue(FontScale.smaller(1f) < 1f)
        assertTrue(FontScale.larger(1f) > 1f)
        assertEquals(FontScale.MIN, FontScale.clamp(0.1f))
    }

    private fun sampleBook(
        id: String = "b1",
        titles: List<String> = listOf("Dune"),
        authors: List<String> = listOf("Frank Herbert"),
        recipient: String = SELF_ID,
    ) = Book(
        id = id,
        titles = titles,
        authors = authors,
        genre = "",
        coverUrl = null,
        localCover = null,
        coverStoragePath = null,
        recipientId = recipient,
        archived = false,
        rating = null,
        review = null,
        archivedAt = null,
        updatedAt = 1L,
        volumeKey = null,
    )

    private fun sampleRec(bookId: String, recipient: String) = Recommendation(
        id = "r1",
        bookId = bookId,
        transcript = "טקסט",
        bookIcons = 3,
        fromWhom = "",
        link = null,
        createdAt = 1L,
        uncertain = false,
        recipientId = recipient,
        needsArchiveChoice = false,
        audioLocal = null,
        audioRemote = null,
        firstSeenAt = 1L,
    )
}
