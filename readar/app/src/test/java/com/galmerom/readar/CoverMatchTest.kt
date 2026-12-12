package com.galmerom.readar

import com.galmerom.readar.domain.CONFIRM_DEFAULT_ICONS
import com.galmerom.readar.domain.EMPTY_GENRE_COLOR
import com.galmerom.readar.domain.decodeGenreColors
import com.galmerom.readar.domain.defaultGenreColor
import com.galmerom.readar.domain.encodeGenreColors
import com.galmerom.readar.domain.formatRecommendationDate
import com.galmerom.readar.domain.genreColor
import com.galmerom.readar.domain.imageLooksValid
import com.galmerom.readar.domain.isLatinTitle
import com.galmerom.readar.domain.parseSteimatzkyPhotos
import com.galmerom.readar.domain.steimatzkyAltMatches
import com.galmerom.readar.domain.upgradeItunesArtwork
import com.galmerom.readar.domain.wikipediaTitleAccepts
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverMatchTest {
    @Test
    fun steimatzkySkipsPlaceholdersAndRejectsExhibitionExtras() {
        val html = """
            <img class="product-image-photo" src="https://cdn.example/placeholder.jpg" alt="הזמיר">
            <img class="product-image-photo" alt="הזמיר" src="https://cdn.example/night.jpg">
            <img class="product-image-photo" src="https://cdn.example/show.jpg" alt="קיצור תולדות האנושות התערוכה">
        """.trimIndent()
        val photos = parseSteimatzkyPhotos(html)
        assertEquals(listOf("https://cdn.example/night.jpg", "https://cdn.example/show.jpg"), photos.map { it.first })
        assertTrue(steimatzkyAltMatches("הזמיר", "הזמיר"))
        assertFalse(steimatzkyAltMatches("קיצור תולדות האנושות", "קיצור תולדות האנושות התערוכה"))
        assertTrue(steimatzkyAltMatches("הארי פוטר", "הארי פוטר וחדר הסודות"))
        assertFalse(steimatzkyAltMatches("הארי פוטר", "הארי פוטר יומן"))
    }

    @Test
    fun wikipediaRejectsFilmsAndADifferentParenthetical() {
        assertTrue(wikipediaTitleAccepts("דנידין", "דנידין"))
        assertFalse(wikipediaTitleAccepts("פרסי ג'קסון וגנב הברק", "פרסי ג'קסון וגנב הברק (סרט)"))
        assertFalse(wikipediaTitleAccepts("האלכימאי", "האלכימאי (מייקל סקוט)"))
        assertFalse(wikipediaTitleAccepts("פו הדב", "פו הדב משחק"))
    }

    @Test
    fun genresStayDistinctAndCustomColorsRoundTrip() {
        assertTrue(defaultGenreColor("פנטזיה") != defaultGenreColor("ילדים"))
        assertTrue(defaultGenreColor("מדע") != defaultGenreColor("מתח"))
        assertEquals(EMPTY_GENRE_COLOR, defaultGenreColor(""))
        val saved = encodeGenreColors(mapOf("פנטזיה" to 0xFF112233))
        assertEquals(0xFF112233, decodeGenreColors(saved)["פנטזיה"])
        assertEquals(0xFF112233, genreColor("פנטזיה", decodeGenreColors(saved)))
        assertEquals(defaultGenreColor("ילדים"), genreColor("ילדים", decodeGenreColors(saved)))
    }

    @Test
    fun confirmRatingDefaultsToThreeAndDatesUseIsrael() {
        assertEquals(3, CONFIRM_DEFAULT_ICONS)
        val evening = Instant.parse("2026-12-11T20:30:00Z").toEpochMilli()
        assertEquals("11.12.2026", formatRecommendationDate(evening))
        assertTrue(isLatinTitle("The Nightingale"))
        assertFalse(isLatinTitle("הזמיר"))
        assertEquals(
            "https://example.com/600x600bb.jpg",
            upgradeItunesArtwork("https://example.com/100x100bb.jpg"),
        )
        assertTrue(imageLooksValid(200, "image/jpeg", 0, 3_000))
        assertFalse(imageLooksValid(200, "text/html", 5_000, 5_000))
        assertFalse(imageLooksValid(200, "image/jpeg", 100, -1))
    }
}
