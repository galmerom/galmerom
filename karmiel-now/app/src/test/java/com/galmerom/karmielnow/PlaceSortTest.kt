package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.shabbatPlaces
import com.galmerom.karmielnow.domain.sortPlaces
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceSortTest {
    @Test
    fun highFamilyAverageThenMidPriceThenUnratedThenLow() {
        val highCheap = place("a", "אלף", price = 1)
        val mid = place("b", "בית", price = 3)
        val cheap = place("c", "גג", price = 1)
        val low = place("d", "דלת", price = 4)
        val higher = place("e", "הדר", price = 2)
        val unknownPrice = place("f", "ורד", price = null)
        val sorted = sortPlaces(
            listOf(low, cheap, mid, unknownPrice, highCheap, higher),
            mapOf("a" to 4.0, "e" to 3.2, "d" to 2.0),
        )
        assertEquals(listOf("a", "e", "b", "c", "f", "d"), sorted.map { it.id })
    }

    @Test
    fun shabbatKeepsOnlyFlaggedPlaces() {
        val open = place("s", "שבת", price = 2).copy(
            openShabbat = true,
            hours = mapOf("sat" to listOf(TimeRange("10:00", "14:00"))),
        )
        val closed = place("n", "חול", price = 3)
        val shown = shabbatPlaces(listOf(closed, open), emptyMap(), now = 0L)
        assertEquals(listOf("s"), shown.map { it.id })
    }

    private fun place(id: String, name: String, price: Int?) =
        Place(id = id, name = name, kind = "restaurant", priceLevel = price)
}
