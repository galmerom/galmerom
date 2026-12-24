package com.galmerom.readar

import com.galmerom.readar.domain.ParseOutcome
import com.galmerom.readar.domain.Themes
import com.galmerom.readar.domain.bubblesOverlap
import com.galmerom.readar.domain.googleBooksQueryVariants
import com.galmerom.readar.domain.layoutBubbles
import com.galmerom.readar.domain.normalizeCoverUrl
import com.galmerom.readar.domain.openLibraryCoverUrl
import com.galmerom.readar.domain.parseCloudAnalysis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverAndCloudTest {
    @Test
    fun coverUrlsAreHttpsWithoutTheCleartextEdgeParam() {
        val normalized = normalizeCoverUrl("http://books.google.com/books/content?id=abc&edge=curl&zoom=1")
        assertEquals("https://books.google.com/books/content?id=abc&zoom=2", normalized)
        assertEquals(
            "https://books.google.com/books/content?id=xyz&zoom=2",
            normalizeCoverUrl("http://books.google.com/books/content?id=xyz"),
        )
        assertEquals("https://covers.openlibrary.org/b/id/42-L.jpg", openLibraryCoverUrl(42))
    }

    @Test
    fun googleQueriesFallBackFromAuthorToTitle() {
        assertEquals(
            listOf("intitle:הארי פוטר inauthor:רולינג", "intitle:הארי פוטר", "הארי פוטר רולינג"),
            googleBooksQueryVariants("הארי פוטר", "רולינג"),
        )
        assertEquals(
            listOf("intitle:דנידין", "דנידין"),
            googleBooksQueryVariants("דנידין", ""),
        )
    }

    @Test
    fun cloudResponseKeepsEveryBookAndFallsBackToTheTopLevel() {
        val raw = """
            {"transcript":"שני ספרים","confidence":0.9,"books":[
              {"title":"הארי פוטר ואוצרות המוות","author":"רולינג","recommender":"גל","genre":"פנטזיה","weight":5,"recipient":"איילת"},
              {"title":"היקום הקוונטי","author":"","recommender":"","genre":"מדע","weight":3,"recipient":""}
            ]}
        """.trimIndent()
        val parsed = parseCloudAnalysis(raw)
        val books = (parsed.books as ParseOutcome.Ok).books
        assertEquals("שני ספרים", parsed.transcript)
        assertEquals(2, books.size)
        assertEquals("הארי פוטר ואוצרות המוות", books[0].titles.single())
        assertEquals(5, books[0].bookIcons)
        assertEquals("גל", books[0].fromWhom)
        assertTrue(books[1].confident)
        assertEquals("איילת", books[1].recipientName)
        val fallback = parseCloudAnalysis("""{"transcript":"רק כותרת","title":"דנידין","author":"דני","weight":4,"confidence":0.2}""")
        val one = (fallback.books as ParseOutcome.Ok).books.single()
        assertEquals("דנידין", one.titles.single())
        assertEquals(4, one.bookIcons)
        assertFalse(one.confident)
    }

    @Test
    fun bubblesStayApartAndThemesAreDistinct() {
        val slots = layoutBubbles(listOf("a" to 4.0, "b" to 2.0, "c" to 1.0, "d" to 1.0, "e" to 0.6))
        assertEquals(5, slots.size)
        assertFalse(bubblesOverlap(slots))
        assertTrue(slots.first { it.id == "a" }.radius > slots.first { it.id == "e" }.radius)
        val backgrounds = Themes.options.map { it.background }.toSet()
        assertEquals(5, Themes.options.size)
        assertEquals(5, backgrounds.size)
        assertEquals("ספרייה קלאסית", Themes.byId("navy").name)
    }
}
