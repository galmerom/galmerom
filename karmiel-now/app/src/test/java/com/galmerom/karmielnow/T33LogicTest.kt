package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.Film
import com.galmerom.karmielnow.domain.HomeWeatherIcon
import com.galmerom.karmielnow.domain.Screening
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.WHATSAPP_106_JID
import com.galmerom.karmielnow.domain.badgeLabel
import com.galmerom.karmielnow.domain.countNewer
import com.galmerom.karmielnow.domain.eventBadgeCount
import com.galmerom.karmielnow.domain.groupFilms
import com.galmerom.karmielnow.domain.homeWeatherIcon
import com.galmerom.karmielnow.domain.keyMatches
import com.galmerom.karmielnow.domain.medAnswerText
import com.galmerom.karmielnow.domain.matchChain
import com.galmerom.karmielnow.domain.normKey
import com.galmerom.karmielnow.domain.parseDealsChunk
import com.galmerom.karmielnow.domain.parseNews
import com.galmerom.karmielnow.domain.report106Text
import com.galmerom.karmielnow.domain.shabbatServices
import com.galmerom.karmielnow.domain.shabbatUntilLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class T33LogicTest {
    @Test
    fun normKeyAndLongestLocalMatch() {
        assertEquals("סופר פארמ", normKey("רשת סופר-פארם"))
        assertEquals("סופר פארמ", normKey("סוּפֶר פארם"))
        assertEquals("h m", normKey("H&M"))
        assertFalse(keyMatches("בזארהחדש", "זארה"))
        assertTrue(keyMatches("חנות זארה בקניון", "זארה"))
        val chains = listOf(
            DealChain(chainId = "short", nameHe = "קצר", keys = listOf("קפה"), localKarmiel = true),
            DealChain(chainId = "long", nameHe = "ארוך", keys = listOf("קפה עלית"), localKarmiel = false),
            DealChain(chainId = "tie-far", nameHe = "רחוק", keys = listOf("סופר"), localKarmiel = false),
            DealChain(chainId = "tie-near", nameHe = "קרוב", keys = listOf("סופר"), localKarmiel = true),
        )
        assertEquals("long", matchChain("קפה עלית בכרמיאל", chains)?.chainId)
        assertEquals("tie-near", matchChain("סופר השכונה", chains)?.chainId)
    }

    @Test
    fun badgesIgnoreInstallAndCapTheLabel() {
        val install = 1_000L
        assertEquals(0, countNewer(listOf(500L, 1_000L), install))
        assertEquals(1, countNewer(listOf(1_001L, 500L), install))
        assertEquals("99+", badgeLabel(120))
        assertNull(badgeLabel(0))
        val now = Instant.parse("2026-12-02T12:00:00Z").toEpochMilli()
        val local = EventItem(id = "k", title = "כאן", startAt = now + 3_600_000, tier = 1, firstSeenAt = 50)
        val krayot = EventItem(id = "q", title = "שם", startAt = now + 3_600_000, tier = 3, firstSeenAt = 50)
        assertEquals(1, eventBadgeCount(listOf(local, krayot), openedAt = 0L, installTime = 10L, now = now))
    }

    @Test
    fun cinemaGroupsByFilmKeyAndFiltersDay() {
        val now = Instant.parse("2026-12-02T08:00:00Z").toEpochMilli()
        val today = Instant.parse("2026-12-02T18:00:00Z").toEpochMilli()
        val later = Instant.parse("2026-12-04T18:00:00Z").toEpochMilli()
        val movie = Film(
            id = "m",
            cinema = "movieland",
            title = "סרט",
            filmKey = "seret",
            inKarmiel = true,
            screenings = listOf(Screening(start = today)),
        )
        val hot = Film(
            id = "h",
            cinema = "hot_karmiel",
            title = "סרט",
            filmKey = "seret",
            inKarmiel = true,
            city = "כרמיאל",
            screenings = listOf(Screening(start = today + 3_600_000)),
        )
        val outside = Film(
            id = "o",
            cinema = "hot_kiryon",
            title = "חוץ",
            filmKey = "out",
            inKarmiel = false,
            city = "קריית ביאליק",
            screenings = listOf(Screening(start = today)),
        )
        val next = movie.copy(id = "w", filmKey = "week", screenings = listOf(Screening(start = later)))
        val todayCards = groupFilms(listOf(movie, hot, outside, next), now, todayOnly = true, includeOutside = false)
        assertEquals(listOf("seret"), todayCards.map { it.filmKey })
        assertEquals(listOf("movieland", "hot_karmiel"), todayCards.single().cinemas.map { it.cinema })
        val week = groupFilms(listOf(movie, next), now, todayOnly = false, includeOutside = false)
        assertEquals(setOf("seret", "week"), week.map { it.filmKey }.toSet())
        val withOutside = groupFilms(listOf(outside), now, todayOnly = true, includeOutside = true)
        assertEquals("out", withOutside.single().filmKey)
        assertTrue(groupFilms(listOf(outside), now, todayOnly = true, includeOutside = false).isEmpty())
    }

    @Test
    fun weatherIconThresholds() {
        assertEquals(HomeWeatherIcon.Rain, homeWeatherIcon(61, 10, 32.0, 20.0))
        assertEquals(HomeWeatherIcon.Rain, homeWeatherIcon(1, 60, 18.0, 10.0))
        assertEquals(HomeWeatherIcon.Hot, homeWeatherIcon(0, 10, 30.0, 18.0))
        assertEquals(HomeWeatherIcon.Cold, homeWeatherIcon(0, 0, 12.0, 7.0))
        assertEquals(HomeWeatherIcon.Cold, homeWeatherIcon(71, 0, 12.0, 8.0))
        assertEquals(HomeWeatherIcon.Default, homeWeatherIcon(2, 20, 22.0, 12.0))
    }

    @Test
    fun reportTemplateAndWhatsAppJid() {
        val text = report106Text(
            description = "בור גדול בכביש, מסוכן לאופנועים.",
            address = "רחוב לדוגמה 12, כרמיאל",
            lat = 32.919,
            lng = 35.296,
            whenMillis = Instant.parse("2026-12-02T18:55:00Z").toEpochMilli(),
            photoCount = 2,
        )
        assertEquals(
            """
            שלום, אני מדווח למוקד 106 של עיריית כרמיאל.
            תיאור: בור גדול בכביש, מסוכן לאופנועים.
            מיקום: רחוב לדוגמה 12, כרמיאל (כתובת קרובה לפי המיקום שלי)
            מפה: https://maps.google.com/?q=32.9190,35.2960
            תאריך ושעה: 02.12.2026, 20:55
            מצורפות 2 תמונות.
            """.trimIndent(),
            text,
        )
        assertEquals("972542070106@s.whatsapp.net", WHATSAPP_106_JID)
    }

    @Test
    fun shabbatLabelHidesUnknownHours() {
        val hours = listOf(TimeRange("08:00", "23:00"))
        assertEquals("פתוח בשבת עד 23:00", shabbatUntilLabel(hours, open24h = false, hoursKnown = true))
        assertEquals(
            "פתוח בשבת עד 02:00",
            shabbatUntilLabel(listOf(TimeRange("20:00", "02:00")), open24h = false, hoursKnown = true),
        )
        assertNull(shabbatUntilLabel(hours, open24h = false, hoursKnown = false))
        val known = CityService(id = "a", name = "א", kind = "supermarket", openShabbat = true, hoursKnown = true)
        val unknown = CityService(id = "b", name = "ב", kind = "supermarket", openShabbat = true, hoursKnown = false)
        assertEquals(listOf("a"), shabbatServices(listOf(unknown, known), "supermarket").map { it.id })
    }

    @Test
    fun oldDocsAndDealsChunkParse() {
        val old = parseNews("n", mapOf("title" to "ישן", "published_at" to 1L))
        assertNull(old?.imageUrl)
        assertNull(old?.videoUrl)
        assertEquals("none", old?.mediaKind)
        assertFalse(old?.imageOnly == true)
        val media = parseNews(
            "m",
            mapOf(
                "title" to "כתבה",
                "image_url" to "https://example.com/a.jpg",
                "video_url" to "https://example.com/a.mp4",
                "embed_url" to "https://t.me/x/1?embed=1",
                "media_kind" to "video",
                "image_only" to false,
            ),
        )
        assertEquals("https://example.com/a.jpg", media?.imageUrl)
        assertEquals("video", media?.mediaKind)
        val chains = parseDealsChunk(
            mapOf(
                "chains" to listOf(
                    mapOf(
                        "chain_id" to "sp",
                        "name_he" to "סופר-פארם",
                        "keys" to listOf("סופר פארמ"),
                        "benefits" to listOf(mapOf("club_he" to "הייטקזון", "discount_pct" to 15)),
                    ),
                ),
            ),
        )
        assertEquals("sp", chains.single().chainId)
        assertEquals(15.0, chains.single().benefits.single().discountPct)
        assertEquals("מלאי", medAnswerText("מלאי", "ישן"))
        assertEquals("ישן", medAnswerText("  ", "ישן"))
    }
}
