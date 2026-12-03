package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.epochMillis
import com.galmerom.karmielnow.domain.parseAlert
import com.galmerom.karmielnow.domain.parseEvent
import com.galmerom.karmielnow.domain.parseFilm
import com.galmerom.karmielnow.domain.parseMeta
import com.galmerom.karmielnow.domain.parseNews
import com.galmerom.karmielnow.domain.formatDate
import com.galmerom.karmielnow.domain.parsePharmacyInfo
import com.galmerom.karmielnow.domain.parseTerem
import com.galmerom.karmielnow.domain.parseTruck
import com.galmerom.karmielnow.domain.parseVet
import com.galmerom.karmielnow.domain.parseYardWaste
import com.galmerom.karmielnow.domain.parseWeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SchemaParseTest {
    private val instant = Instant.parse("2026-12-02T10:00:00Z").toEpochMilli()

    @Test
    fun timestampsFromSecondsMapsAndIsoStrings() {
        assertEquals(instant, epochMillis(mapOf("seconds" to instant / 1000, "nanoseconds" to 0)))
        assertEquals(instant, epochMillis("2026-12-02T10:00:00Z"))
        assertEquals(instant, epochMillis("2026-12-02T12:00:00+02:00"))
        assertEquals(instant, epochMillis(instant))
        assertNull(epochMillis("not-a-time"))
    }

    @Test
    fun newsDocument() {
        val item = parseNews(
            "abc123",
            mapOf(
                "title" to "שיפוץ הספרייה",
                "url" to "https://karmiel.muni.il/x",
                "source" to "עיריית כרמיאל",
                "source_kind" to "project",
                "published_at" to mapOf("seconds" to instant / 1000, "nanoseconds" to 0),
                "summary" to "הספרייה תיסגר",
                "category" to "projects",
                "sources" to listOf(mapOf("name" to "אתר העירייה", "url" to "https://karmiel.muni.il/x")),
                "expire_at" to "2026-12-16T12:00:00+02:00",
                "fetched_at" to instant,
            ),
        )
        assertEquals("abc123", item?.id)
        assertEquals("project", item?.sourceKind)
        assertEquals("projects", item?.category)
        assertEquals(instant, item?.publishedAt)
        assertEquals("אתר העירייה", item?.sources?.single()?.name)
        assertEquals(Instant.parse("2026-12-16T10:00:00Z").toEpochMilli(), item?.expireAt)
        assertNull(parseNews("x", mapOf("url" to "https://example.com")))
    }

    @Test
    fun alertDocument() {
        val item = parseAlert(
            "a1",
            mapOf(
                "kind" to "water",
                "text" to "אין מים בגבעת רם",
                "area" to "גבעת רם",
                "posted_at" to instant,
                "until" to "2026-12-02T18:00:00+02:00",
                "source" to "טלגרם",
                "url" to "https://t.me/karmielkarmiel/1",
            ),
        )
        assertEquals("water", item?.kind)
        assertEquals("גבעת רם", item?.area)
        assertEquals(Instant.parse("2026-12-02T16:00:00Z").toEpochMilli(), item?.until)
        assertNull(parseAlert("a", mapOf("kind" to "road")))
    }

    @Test
    fun eventDocument() {
        val item = parseEvent(
            "e1",
            mapOf(
                "title" to "הופעה",
                "start_at" to instant,
                "end_at" to instant + 3_600_000,
                "venue" to "היכל התרבות",
                "city" to "כרמיאל",
                "tier" to 1,
                "type" to "concert",
                "labels" to listOf("מוזיקה"),
                "hidden_default" to false,
                "price" to 80,
                "url" to "https://htk.co.il/1",
                "synopsis" to "ערב שירים",
                "cast" to listOf("אמנית"),
                "rating" to mapOf("value" to 4.5, "count" to 12, "url" to "https://theatre.example/1"),
                "source_kinds" to listOf("smarticket"),
            ),
        )
        assertEquals(1, item?.tier)
        assertEquals("80", item?.price)
        assertEquals(4.5, item?.rating?.value)
        assertEquals(12, item?.rating?.count)
        assertEquals(listOf("אמנית"), item?.cast)
        assertFalse(item?.hiddenDefault == true)
    }

    @Test
    fun cinemaDocument() {
        val film = parseFilm(
            "movieland_9",
            mapOf(
                "cinema" to "movieland",
                "default_visible" to true,
                "title" to "סרט",
                "synopsis" to "תקציר",
                "age" to "12",
                "minutes" to 110,
                "genres" to listOf("דרמה"),
                "special" to false,
                "screenings" to listOf(
                    mapOf(
                        "start" to instant,
                        "lang" to "עברית",
                        "dubbed" to false,
                        "3d" to true,
                        "vip" to false,
                        "url" to "https://movieland.co.il/1",
                    ),
                ),
            ),
        )
        assertEquals("movieland", film?.cinema)
        assertTrue(film?.screenings?.single()?.threeD == true)
        assertEquals("עברית", film?.screenings?.single()?.lang)
        assertEquals(110, film?.minutes)
    }

    @Test
    fun weatherDocumentKeepsBotShapeAndWarnings() {
        val snapshot = parseWeatherSnapshot(
            mapOf(
                "place" to "כרמיאל",
                "now" to mapOf("temp" to 18L, "code" to 1, "humidity" to 60),
                "day" to mapOf("max" to 21, "min" to 12, "rain_pct" to 30),
                "hours" to listOf(mapOf("h" to 12, "temp" to 18, "code" to 1, "rain_pct" to 10, "mm" to 0.2)),
                "days" to listOf(mapOf("date" to "2026-12-02", "code" to 1, "max" to 21, "min" to 12, "rain_pct" to 30)),
                "ims_warnings" to listOf("רוחות חזקות", mapOf("text" to "שיטפונות")),
                "updated_at" to instant,
            ),
        )
        assertEquals("כרמיאל", snapshot?.card?.place)
        assertEquals(18.0, snapshot?.card?.now?.temp)
        assertEquals(listOf("רוחות חזקות", "שיטפונות"), snapshot?.warnings)
        assertEquals(instant, snapshot?.updatedAt)
        assertFalse(snapshot?.fromPhone == true)
    }

    @Test
    fun metaDocument() {
        val row = parseMeta(
            "news",
            mapOf("last_ok_at" to instant, "last_error" to "timeout", "items" to 4, "ms" to 800),
        )
        assertEquals("news", row.source)
        assertEquals(instant, row.lastOkAt)
        assertEquals("timeout", row.lastError)
        assertEquals(4, row.items)
    }

    @Test
    fun roundTwoFieldsStayOptional() {
        assertNull(parseEvent("e", mapOf("title" to "ישן", "start_at" to instant))?.imageUrl)
        assertEquals("https://img", parseEvent("e", mapOf("title" to "חדש", "image_url" to "https://img"))?.imageUrl)
        val truck = parseTruck("t", mapOf("name" to "עגלה", "settlement" to "ראמה", "settlement_area" to "מועצה אזורית משגב"))
        assertEquals("ראמה", truck?.settlement)
        assertEquals("מועצה אזורית משגב", truck?.settlementArea)
        val yard = parseYardWaste(
            mapOf(
                "default_street" to "רמים",
                "extra_streets" to listOf(mapOf("street" to "רמים", "neighborhood" to "מגדים", "note_he" to "הערה")),
            ),
        )
        assertEquals("רמים", yard?.defaultStreet)
        assertEquals("מגדים", yard?.extraStreets?.single()?.neighborhood)
        val terem = parseTerem(mapOf("name" to "טרם", "hours_rows_he" to listOf(mapOf("days_he" to "א׳-ה׳", "hours" to "08:00-01:00"))))
        assertEquals("א׳-ה׳", terem?.hoursRows?.single()?.first)
        val vet = parseVet(mapOf("title_he" to "וטרינר", "entries" to listOf(mapOf("name" to "בן", "emergency_phone" to "052"))))
        assertEquals("בן", vet?.entries?.single()?.name)
        assertNull(terem?.verifiedAt)
        assertEquals("", terem?.noteHe)
        assertEquals("", terem?.hoursNote)
        assertNull(vet?.verifiedAt)
    }

    @Test
    fun roundThreeInfoDatesStayOptional() {
        val yard = parseYardWaste(mapOf("default_neighborhood" to "מגדים"))
        assertEquals("מגדים", yard?.defaultNeighborhood)
        val oldYard = parseYardWaste(mapOf("default_street" to "רמים"))
        assertEquals("", oldYard?.defaultNeighborhood)
        assertEquals("רמים", oldYard?.defaultStreet)
        val terem = parseTerem(mapOf("name" to "טרם", "verified_at" to "2026-12-03"))
        assertEquals("03.12.2026", terem?.verifiedAt?.let { formatDate(it) })
        assertEquals("", terem?.hoursNote)
        val vet = parseVet(mapOf("verified_at" to "2026-12-03", "note_he" to "אין לוח תורנות רשמי לווטרינרים באזור."))
        assertEquals("03.12.2026", vet?.verifiedAt?.let { formatDate(it) })
        val pharmacies = parsePharmacyInfo(mapOf("note_he" to "אין לוח תורנות רשמי לבתי מרקחת בכרמיאל.", "verified_at" to "2026-12-03"))
        assertEquals("03.12.2026", pharmacies.verifiedAt?.let { formatDate(it) })
        assertNull(parsePharmacyInfo(mapOf("moh_url" to "https://example")).verifiedAt)
        assertEquals("", parseTerem(mapOf("name" to "טרם"))?.noteHe)
    }
}
