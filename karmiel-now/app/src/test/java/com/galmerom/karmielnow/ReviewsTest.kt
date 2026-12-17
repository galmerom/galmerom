package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.Review
import com.galmerom.karmielnow.domain.categoryAverages
import com.galmerom.karmielnow.domain.familyAverage
import com.galmerom.karmielnow.domain.parseReview
import com.galmerom.karmielnow.domain.sortByFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewsTest {
    @Test
    fun parseKeepsMissingOptionalsEmpty() {
        val full = parseReview(
            "r1",
            mapOf(
                "target" to "dish",
                "place_id" to "p",
                "dish_name" to "מרק",
                "stars" to 5,
                "cat_stars" to mapOf("food" to 4),
                "text" to "טעים",
                "photo_count" to 2,
                "author_uid" to "u",
                "author_name" to "גל",
            ),
        )
        assertEquals("dish", full?.target)
        assertEquals("מרק", full?.dishName)
        assertEquals(4, full?.catStars?.get("food"))
        val bare = parseReview("r2", mapOf("place_id" to "p", "stars" to 3))
        assertEquals("place", bare?.target)
        assertTrue(bare?.catStars?.isEmpty() == true)
        assertNull(bare?.text)
        assertNull(parseReview("bad", mapOf("place_id" to "p")))
    }

    @Test
    fun familyAverageMixesLegacyAndSkipsDishes() {
        val reviews = listOf(
            Review(id = "a", target = "place", placeId = "p", stars = 5),
            Review(id = "b", target = "dish", placeId = "p", dishName = "מרק", stars = 1),
        )
        val legacy = listOf(FamilyRating(placeId = "p", uid = "u", stars = 3))
        assertEquals(4.0, familyAverage("p", reviews, legacy))
        assertNull(familyAverage("other", reviews, legacy))
        val cats = categoryAverages(
            "p",
            listOf(Review(id = "c", target = "place", placeId = "p", stars = 4, catStars = mapOf("food" to 2))),
        )
        assertEquals(2.0, cats["food"])
        assertNull(cats["service"])
    }

    @Test
    fun familySortPutsUnreviewedAfter() {
        val places = listOf(
            Place(id = "low", name = "ב", kind = "restaurant", googleRating = 5.0),
            Place(id = "high", name = "א", kind = "restaurant", googleRating = 3.0),
            Place(id = "none", name = "ג", kind = "restaurant", googleRating = 4.8),
        )
        val sorted = sortByFamily(places, mapOf("high" to 4.5, "low" to 3.0))
        assertEquals(listOf("high", "low", "none"), sorted.map { it.id })
    }
}
