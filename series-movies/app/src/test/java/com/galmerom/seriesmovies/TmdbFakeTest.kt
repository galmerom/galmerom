package com.galmerom.seriesmovies

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TmdbFakeTest {

    @Test
    fun fakeSearchHebrewAndEnglish() = runBlocking {
        val fake = FakeTmdbClient()
        assertEquals(1, fake.search("מנהל הלילה").size)
        assertEquals(1, fake.search("night manager").size)
        assertEquals(1, fake.search("האוס").size)
        assertTrue(fake.search("").isEmpty())
        assertTrue(fake.search("לא קיים בכלל").isEmpty())
    }

    @Test
    fun fakeDetailsCreditsProvidersTrailerSeasons() = runBlocking {
        val fake = FakeTmdbClient(
            castByKey = mapOf(
                "tv_60735" to listOf(CastMember(id = 1, nameHe = "טום הידלסטון")),
            ),
            providersByKey = mapOf(
                "tv_60735" to ProvidersIl(flatrate = listOf("נטפליקס")),
            ),
            trailerByKey = mapOf("tv_60735" to "abc123"),
            seasonsById = mapOf(
                60735L to listOf(TmdbSeasonDate(1, "2016-02-21"), TmdbSeasonDate(2, "2027-01-01")),
            ),
        )
        val details = fake.details(TitleType.SERIES, 60735)
        assertEquals("מנהל הלילה", details.titleHe)
        assertEquals("טום הידלסטון", fake.credits(TitleType.SERIES, 60735)[0].nameHe)
        assertEquals(
            listOf("נטפליקס"),
            fake.watchProvidersIl(TitleType.SERIES, 60735).flatrate,
        )
        assertEquals("abc123", fake.trailerKey(TitleType.SERIES, 60735))
        assertNull(fake.trailerKey(TitleType.SERIES, 1408))
        assertEquals(2, fake.seasonDates(60735).size)
    }

    @Test
    fun fakePersonCreditsSortedByRating() = runBlocking {
        val fake = FakeTmdbClient(
            personCreditsById = mapOf(
                7L to listOf(
                    TmdbSearchResult(1, TitleType.SERIES, titleHe = "א", tmdbRating = 7.0),
                    TmdbSearchResult(2, TitleType.MOVIE, titleHe = "ב", tmdbRating = 9.0),
                ),
            ),
        )
        assertEquals(listOf(2L, 1L), fake.personCredits(7).map { it.tmdbId })
    }

    @Test
    fun productionClientWithoutServerFailsInHebrew() = runBlocking {
        val client = ServerTmdbClient(baseUrl = "")
        try {
            client.search("האוס")
            fail("expected TmdbUnavailableException")
        } catch (e: TmdbUnavailableException) {
            assertTrue(e.message!!.contains("החיפוש עדיין לא מחובר לשרת"))
        }
    }

    @Test
    fun searchResultBecomesTitleItem() {
        val result = TmdbSearchResult(
            tmdbId = 42, type = TitleType.MOVIE,
            titleHe = "סרט", titleEn = "Movie", year = 2020,
        )
        val item = result.toTitleItem(WatchStatus.WANT, nowMillis = 100)
        assertEquals("movie_42", item.tmdbKey)
        assertEquals(WatchStatus.WANT, item.status)
        assertEquals(100, item.createdAt)
    }
}
