package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.leisureServicesAll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeisureDistanceTest {
    private val homeLat = 32.919
    private val homeLng = 35.299

    @Test
    fun leisureListSortedByHaversineFromHome() {
        val near = CityService(id = "n", name = "קרוב", kind = "leisure", lat = 32.92, lng = 35.30)
        val far = CityService(id = "f", name = "רחוק", kind = "leisure", lat = 33.10, lng = 35.50)
        val other = CityService(id = "x", name = "לא בילוי", kind = "pharmacy", lat = 32.92, lng = 35.30)
        val rows = leisureServicesAll(listOf(far, near, other), homeLat, homeLng)
        assertEquals(listOf("n", "f"), rows.map { it.id })
        assertNotNull(rows.first().distanceKm)
        assertTrue(rows.first().distanceKm!! < rows.last().distanceKm!!)
    }
}