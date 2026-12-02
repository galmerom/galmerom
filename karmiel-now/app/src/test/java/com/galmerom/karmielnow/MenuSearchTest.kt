package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.MenuItem
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.matchingDishes
import com.galmerom.karmielnow.domain.matchesQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuSearchTest {
    private val place = Place(
        id = "p",
        name = "קפה השכונה",
        kind = "cafe",
        menuText = "מרק יום, סלט, עוגת גבינה",
    )

    @Test
    fun matchesDishOrNameAndIgnoresBlank() {
        assertTrue(matchesQuery(place, "  "))
        assertTrue(matchesQuery(place, "מרק"))
        assertTrue(matchesQuery(place, "שכונה"))
        assertFalse(matchesQuery(place, "פיצה"))
        assertTrue(matchesQuery(place.copy(menuText = "Tomato Soup"), "soup"))
        assertFalse(matchesQuery(place.copy(menuText = null), "מרק"))
        val namedOnly = place.copy(menuText = null, menuItems = listOf(com.galmerom.karmielnow.domain.MenuItem(name = "פיצה")))
        assertTrue(matchesQuery(namedOnly, "פיצה"))
        assertFalse(matchesQuery(namedOnly, "מרק"))
    }

    @Test
    fun matchingDishesUsesNameSectionAndMenuText() {
        val items = place.copy(
            menuText = null,
            menuItems = listOf(
                MenuItem(name = "מרק עדשים", section = "חמים"),
                MenuItem(name = "סלט", section = "מרקים"),
            ),
        )
        assertEquals(listOf("מרק עדשים", "סלט"), matchingDishes(items, "מרק").map { it.name })
        val textOnly = place.copy(menuItems = emptyList(), menuText = "מרק עדשים\nעוגה")
        assertEquals(listOf("מרק עדשים"), matchingDishes(textOnly, "מרק").map { it.name })
        assertTrue(matchingDishes(place.copy(menuText = null, menuItems = emptyList()), "מרק").isEmpty())
    }
}
