package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.AlertItem
import com.galmerom.karmielnow.domain.CINEMA_CINEMALL
import com.galmerom.karmielnow.domain.CINEMA_HOT
import com.galmerom.karmielnow.domain.CINEMA_KIRYON
import com.galmerom.karmielnow.domain.CINEMA_MOVIELAND
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.Film
import com.galmerom.karmielnow.domain.NEWS_TTL_MS
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.Screening
import com.galmerom.karmielnow.domain.alertsForFeed
import com.galmerom.karmielnow.domain.cinemaLists
import com.galmerom.karmielnow.domain.compactScreeningsByDay
import com.galmerom.karmielnow.domain.eventsForFeed
import com.galmerom.karmielnow.domain.filterNewsCategory
import com.galmerom.karmielnow.domain.firstUnreadIndex
import com.galmerom.karmielnow.domain.forecastDayLabel
import com.galmerom.karmielnow.domain.formatHour
import com.galmerom.karmielnow.domain.newsForFeed
import com.galmerom.karmielnow.domain.openMeteoUrl
import com.galmerom.karmielnow.domain.railForFeed
import com.galmerom.karmielnow.domain.unreadCount
import com.galmerom.karmielnow.domain.weatherCardFromOpenMeteo
import com.galmerom.karmielnow.domain.weatherGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FeedLogicTest {
    private val now = 1_700_000_000_000L

    @Test
    fun firstUnreadIsTheEarliestItemAfterTheCursor() {
        assertEquals(2, firstUnreadIndex(listOf(10L, 20L, 30L), 20L))
        assertNull(firstUnreadIndex(listOf(10L, 20L, 30L), 30L))
        assertEquals(0, firstUnreadIndex(listOf(10L, 20L), 0L))
        assertEquals(1, unreadCount(listOf(10L, 20L, 30L), 20L))
    }

    @Test
    fun newsSplitsRailAndDropsExpired() {
        val fresh = NewsItem(id = "n", title = "עירייה", publishedAt = now, category = "muni", sourceKind = "muni")
        val rail = NewsItem(id = "r", title = "רכבת", publishedAt = now, category = "rail", sourceKind = "rail")
        val old = NewsItem(id = "o", title = "ישן", publishedAt = now - NEWS_TTL_MS - 1, category = "general")
        val items = listOf(old, rail, fresh)
        assertEquals(listOf("n"), newsForFeed(items, now).map { it.id })
        assertEquals(listOf("r"), railForFeed(items, now).map { it.id })
        assertEquals(listOf("n"), filterNewsCategory(newsForFeed(items, now), "muni").map { it.id })
    }

    @Test
    fun alertsHonorUntilAndSortNewestFirst() {
        val early = AlertItem(id = "a", text = "כביש", postedAt = now - 1_000, kind = "road")
        val later = AlertItem(id = "b", text = "מים", postedAt = now, kind = "water")
        val ended = AlertItem(id = "c", text = "נגמר", postedAt = now, until = now - 1, kind = "power")
        assertEquals(listOf("b", "a"), alertsForFeed(listOf(later, ended, early), now).map { it.id })
    }

    @Test
    fun eventsHideGalleryAndCyrillicAndSortByTier() {
        val karmiel = EventItem(id = "k", title = "הופעה", startAt = now + 10_000, tier = 1, type = "concert")
        val krayot = EventItem(id = "q", title = "פסטיבל", startAt = now, tier = 3, type = "festival")
        val hidden = EventItem(id = "h", title = "גלריה", startAt = now, tier = 1, hiddenDefault = true)
        val russian = EventItem(id = "ru", title = "Концерт", startAt = now, tier = 1)
        val shown = eventsForFeed(listOf(krayot, hidden, russian, karmiel), now, showHidden = false, tier = null)
        assertEquals(listOf("k", "q"), shown.map { it.id })
        val withHidden = eventsForFeed(listOf(hidden, karmiel), now, showHidden = true, tier = 1)
        assertEquals(listOf("h", "k"), withHidden.map { it.id })
    }

    @Test
    fun compactScreeningsGroupsTimesByDay() {
        val zone = com.galmerom.karmielnow.domain.JERUSALEM
        val day = java.time.LocalDate.of(2026, 12, 17)
        val morning = day.atTime(10, 30).atZone(zone).toInstant().toEpochMilli()
        val evening = day.atTime(19, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrow = day.plusDays(1).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
        val text = compactScreeningsByDay(
            listOf(
                Screening(start = evening),
                Screening(start = morning),
                Screening(start = tomorrow),
            ),
        )
        assertTrue(text.contains(","))
        assertEquals(2, text.lines().size)
    }

    @Test
    fun cinemaDefaultsAndSpecials() {
        val soon = now + 3_600_000
        val movieland = film("m", CINEMA_MOVIELAND, "סרט", soon, special = false)
        val hot = film("h", CINEMA_HOT, "עוד", soon + 1000, special = false)
        val kiryon = film("k", CINEMA_KIRYON, "קריון", soon, special = false, visible = false)
        val mall = film("c", CINEMA_CINEMALL, "מול", soon, special = true, visible = false)
        val past = film("p", CINEMA_MOVIELAND, "עבר", now - 3_600_000, special = false)
        val russian = film("ru", CINEMA_MOVIELAND, "Фильм", soon, special = false)
        val closed = cinemaLists(listOf(movieland, hot, kiryon, mall, past, russian), now, false, false)
        assertEquals(listOf("m", "h"), closed.regular.map { it.id })
        assertTrue(closed.special.isEmpty())
        val open = cinemaLists(listOf(movieland, kiryon, mall), now, showKiryon = true, showCinemall = true)
        assertEquals(listOf("m", "k"), open.regular.map { it.id })
        assertEquals(listOf("c"), open.special.map { it.id })
    }

    @Test
    fun openMeteoBuildsTheSharedWeatherCard() {
        val url = openMeteoUrl()
        assertTrue(url.contains("latitude=32.919"))
        assertTrue(url.contains("longitude=35.296"))
        assertTrue(url.contains("timezone=Asia%2FJerusalem"))
        val card = weatherCardFromOpenMeteo(
            """
            {
              "current": {"temperature_2m": 18.2, "apparent_temperature": 17.0, "relative_humidity_2m": 55, "wind_speed_10m": 12.0, "weather_code": 2},
              "hourly": {
                "time": ["2026-12-02T00:00", "2026-12-02T01:00"],
                "temperature_2m": [14.0, 13.5],
                "precipitation_probability": [10, null],
                "precipitation": [0.0, 0.4],
                "weather_code": [1, 61]
              },
              "daily": {
                "time": ["2026-12-02", "2026-12-03"],
                "weather_code": [2, 61],
                "temperature_2m_max": [20.0, 18.0],
                "temperature_2m_min": [11.0, 10.0],
                "precipitation_probability_max": [40, 70]
              }
            }
            """.trimIndent(),
        )
        assertEquals("כרמיאל", card?.place)
        assertEquals(18.2, card?.now?.temp)
        assertEquals(17.0, card?.now?.feels)
        assertEquals(55, card?.now?.humidity)
        assertEquals(12.0, card?.now?.windKmh)
        assertEquals(2, card?.hours?.size)
        assertEquals(0.4, card?.hours?.get(1)?.mm)
        assertNull(card?.hours?.get(1)?.rainPct)
        assertEquals(listOf("2026-12-02", "2026-12-03"), card?.days?.map { it.date })
        assertEquals(2, card?.days?.first()?.hours?.size)
        assertEquals("גשם", weatherGlyph(card?.days?.get(1)?.code).label)
        assertEquals("09:00", formatHour(9))
        assertEquals("היום", forecastDayLabel("2026-12-02", LocalDate.of(2026, 12, 2)))
        assertEquals("מחר", forecastDayLabel("2026-12-03", LocalDate.of(2026, 12, 2)))
    }

    private fun film(id: String, cinema: String, title: String, start: Long, special: Boolean, visible: Boolean = true) =
        Film(
            id = id,
            cinema = cinema,
            defaultVisible = visible,
            title = title,
            special = special,
            screenings = listOf(Screening(start = start)),
        )
}
