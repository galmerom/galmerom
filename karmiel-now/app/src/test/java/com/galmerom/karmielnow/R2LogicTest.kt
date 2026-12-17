package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.ExtraStreet
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.YardNeighborhood
import com.galmerom.karmielnow.domain.YardWaste
import com.galmerom.karmielnow.domain.eventFallbackDrawable
import com.galmerom.karmielnow.domain.findStreet
import com.galmerom.karmielnow.domain.parseYardWaste
import com.galmerom.karmielnow.domain.sortByGoogle
import com.galmerom.karmielnow.domain.sortPharmacies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class R2LogicTest {
    @Test
    fun googleSortUsesStarsThenCountAndPutsNullLast() {
        val places = listOf(
            Place(id = "low", name = "ב", kind = "cafe", googleRating = 4.0, googleCount = 10),
            Place(id = "tie-few", name = "א", kind = "cafe", googleRating = 4.6, googleCount = 20),
            Place(id = "tie-many", name = "ג", kind = "cafe", googleRating = 4.6, googleCount = 200),
            Place(id = "none", name = "ד", kind = "cafe"),
        )
        assertEquals(listOf("tie-many", "tie-few", "low", "none"), sortByGoogle(places).map { it.id })
    }

    @Test
    fun findStreetPrefersExactAndSkipsInnerWords() {
        val magadim = YardNeighborhood("מגדים", "יום ג׳", "06:00–24:00", emptyList())
        val tena = YardNeighborhood("טנא", "יום א׳", "06:00–24:00", listOf("מעלה הכרמים"))
        val waste = YardWaste(
            neighborhoods = listOf(magadim, tena),
            extraStreets = listOf(ExtraStreet("רמים", "מגדים", "לא ברשימת העירייה, לפי המפה — כדאי לוודא")),
        )
        val ramim = findStreet(waste, "רמים")
        assertEquals("מגדים", ramim?.neighborhood?.name)
        assertTrue(ramim?.fromExtra == true)
        assertEquals("טנא", findStreet(waste, "מעלה הכרמים")?.neighborhood?.name)
        assertNull(findStreet(waste, "כרמים"))
    }

    @Test
    fun pharmaciesOpenThenChainThenDistance() {
        val openFar = service("far", lat = 32.95, lng = 35.30, open = true, name = "בית מרקחת")
        val openChain = service("chain", lat = 32.94, lng = 35.30, open = true, name = "סופר-פארם")
        val closed = service("closed", lat = 32.921, lng = 35.294, open = false, name = "סופר-פארם")
        val unknown = service("unk", lat = 32.921, lng = 35.293, open = false, name = "בלי שעות").copy(hoursKnown = false, hours = emptyMap())
        val sorted = sortPharmacies(
            listOf(unknown, closed, openFar, openChain),
            now = java.time.Instant.parse("2026-12-02T10:00:00Z").toEpochMilli(),
            homeLat = 32.9212332,
            homeLng = 35.2936563,
            chainKeys = listOf("סופר-פארם", "super-pharm"),
        )
        assertEquals(listOf("chain", "far", "closed", "unk"), sorted.map { it.id })
    }

    @Test
    fun eventFallbackMapsTypes() {
        assertEquals(com.galmerom.karmielnow.R.drawable.kn_wide_event_concert, eventFallbackDrawable("concert"))
        assertEquals(com.galmerom.karmielnow.R.drawable.kn_wide_event_theater, eventFallbackDrawable("theater"))
        assertEquals(com.galmerom.karmielnow.R.drawable.kn_wide_event_festival, eventFallbackDrawable("festival"))
        assertEquals(com.galmerom.karmielnow.R.drawable.kn_wide_event_lecture, eventFallbackDrawable("lecture"))
        assertEquals(com.galmerom.karmielnow.R.drawable.kn_wide_event_general, eventFallbackDrawable("meetup"))
    }

    private fun service(id: String, lat: Double, lng: Double, open: Boolean, name: String): CityService {
        val hours = if (open) {
            mapOf("wed" to listOf(TimeRange("08:00", "23:00")))
        } else {
            mapOf("wed" to listOf(TimeRange("01:00", "02:00")))
        }
        return CityService(id = id, name = name, kind = "pharmacy", lat = lat, lng = lng, hours = hours, hoursKnown = true)
    }

    @Test
    fun defaultNeighborhoodDoesNotDisturbStreetMatching() {
        val waste = parseYardWaste(
            mapOf(
                "default_neighborhood" to "מגדים",
                "neighborhoods" to listOf(mapOf("name" to "מגדים", "day_he" to "יום ג׳", "streets" to emptyList<String>())),
                "extra_streets" to listOf(mapOf("street" to "רמים", "neighborhood" to "מגדים")),
            ),
        )
        assertEquals("מגדים", waste?.defaultNeighborhood)
        assertEquals("מגדים", findStreet(waste!!, "רמים")?.neighborhood?.name)
        assertEquals("", parseYardWaste(mapOf("default_street" to "רמים"))?.defaultNeighborhood)
    }
}
