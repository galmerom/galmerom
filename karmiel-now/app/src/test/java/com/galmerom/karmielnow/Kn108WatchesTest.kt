package com.galmerom.karmielnow

import com.galmerom.karmielnow.data.ArtistShow
import com.galmerom.karmielnow.data.FavoriteArtist
import com.galmerom.karmielnow.data.canAddArtist
import com.galmerom.karmielnow.data.filterEndedWatches
import com.galmerom.karmielnow.data.filterFavoriteNorthShows
import com.galmerom.karmielnow.data.isNewArtistShow
import com.galmerom.karmielnow.data.mergeArtistShowsIntoEvents
import com.galmerom.karmielnow.data.normalizeArtistName
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.KnWatch
import com.galmerom.karmielnow.domain.WatchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Items 5–7, 12, 14 (watches, crash reporting, favorite artists). */
class Kn108WatchesTest {

    // --- Item 7: ended watches, client-side filter/sort ---

    @Test
    fun endedWatchesExcludeActiveAndOldAndSortNewestFirst() {
        val since = 1_000L
        val watches = listOf(
            KnWatch(id = "active", status = "active", createdAt = 5_000L),
            KnWatch(id = "old-found", status = "found", createdAt = 500L),
            KnWatch(id = "found", status = "found", createdAt = 3_000L),
            KnWatch(id = "stopped", status = "stopped", createdAt = 4_000L),
            KnWatch(id = "expired", status = "expired", createdAt = 2_000L),
            KnWatch(id = "failed", status = "failed", createdAt = 1_000L),
            KnWatch(id = "no-date", status = "found", createdAt = null),
        )
        val ended = filterEndedWatches(watches, since)
        assertEquals(listOf("stopped", "found", "expired", "failed"), ended.map { it.id })
    }

    @Test
    fun endedWatchesApplyToMedicineKindToo() {
        val watches = listOf(
            KnWatch(id = "med", kind = WatchKind.MEDICINE, status = "found", createdAt = 2_000L),
            KnWatch(id = "doc", kind = WatchKind.DOCTOR, status = "found", createdAt = 3_000L),
        )
        assertEquals(listOf("doc", "med"), filterEndedWatches(watches, 0L).map { it.id })
    }

    // --- Item 12: root-cause header, truncation, de-duplication ---

    @Test
    fun stackTraceStartsWithRootCause() {
        val root = IllegalStateException("deep cause")
        val mid = RuntimeException("middle", root)
        val top = RuntimeException("top", mid)
        val trace = CrashReporter.formatStackTrace(top, 12_000)
        assertTrue(trace.startsWith("=== ROOT CAUSE ==="))
        val header = trace.lineSequence().take(2).joinToString("\n")
        assertTrue(header.contains("IllegalStateException"))
        assertTrue(header.contains("deep cause"))
        assertTrue(trace.contains("Caused by:"))
    }

    @Test
    fun stackTraceTruncationKeepsRootCauseAndRespectsLimit() {
        var error: Throwable = IllegalArgumentException("the real cause")
        repeat(60) { error = RuntimeException("wrap $it " + "x".repeat(200), error) }
        val trace = CrashReporter.formatStackTrace(error, 12_000)
        assertTrue(trace.length <= 12_000)
        assertTrue(trace.startsWith("=== ROOT CAUSE ==="))
        assertTrue(trace.contains("the real cause"))
    }

    @Test
    fun stackTraceWithoutCauseStillHasHeader() {
        val trace = CrashReporter.formatStackTrace(RuntimeException("boom"), 12_000)
        assertTrue(trace.startsWith("=== ROOT CAUSE ==="))
        assertTrue(trace.contains("boom"))
    }

    @Test
    fun nonFatalDedupKeyIsClassPlusMessage() {
        assertEquals(
            CrashReporter.dedupKey(RuntimeException("same")),
            CrashReporter.dedupKey(RuntimeException("same")),
        )
        assertFalse(
            CrashReporter.dedupKey(RuntimeException("a")) ==
                CrashReporter.dedupKey(RuntimeException("b")),
        )
        assertFalse(
            CrashReporter.dedupKey(RuntimeException("a")) ==
                CrashReporter.dedupKey(IllegalStateException("a")),
        )
    }

    // --- Item 14: favorite artists ---

    @Test
    fun artistNameNormalizationIsTrimmedAndCaseInsensitive() {
        assertEquals("shahar hason", normalizeArtistName("  Shahar   Hason "))
        assertEquals("שחר חסון", normalizeArtistName(" שחר  חסון "))
    }

    @Test
    fun canAddArtistRejectsEmptyAndDuplicates() {
        val existing = listOf(FavoriteArtist(id = "1", nameHe = "שחר חסון"))
        assertFalse(canAddArtist("", existing))
        assertFalse(canAddArtist("   ", existing))
        assertFalse(canAddArtist("שחר חסון", existing))
        assertFalse(canAddArtist(" שחר  חסון ", existing))
        assertTrue(canAddArtist("אמן אחר", existing))
    }

    @Test
    fun favoriteNorthShowsFilterAndSortWithoutHorizon() {
        val now = 1_000_000L
        val day = 24L * 60 * 60 * 1000
        val artists = listOf(FavoriteArtist(id = "a1", nameHe = "שחר חסון"))
        val shows = listOf(
            ArtistShow(id = "far-future", artistHe = "שחר חסון", startAt = now + 90 * day, north = true),
            ArtistShow(id = "soon", artistHe = "שחר חסון", startAt = now + day, north = true),
            ArtistShow(id = "south", artistHe = "שחר חסון", startAt = now + day, north = false),
            ArtistShow(id = "past", artistHe = "שחר חסון", startAt = now - day, north = true),
            ArtistShow(id = "other", artistHe = "אמן אחר", startAt = now + day, north = true),
        )
        val result = filterFavoriteNorthShows(shows, artists, now)
        assertEquals(listOf("soon", "far-future"), result.map { it.id })
    }

    @Test
    fun favoriteShowMatchesByArtistIdToo() {
        val artists = listOf(FavoriteArtist(id = "doc1", nameHe = "שם אחר"))
        val shows = listOf(
            ArtistShow(id = "s", artistId = "doc1", artistHe = "שחר חסון", startAt = 10L, north = true),
        )
        assertEquals(1, filterFavoriteNorthShows(shows, artists, 0L).size)
    }

    @Test
    fun newArtistShowMarking() {
        val show = ArtistShow(id = "s", firstSeenAt = 5_000L)
        assertTrue(isNewArtistShow(show, lastSeenAt = 4_000L))
        assertFalse(isNewArtistShow(show, lastSeenAt = 5_000L))
        assertFalse(isNewArtistShow(show, lastSeenAt = 6_000L))
        assertFalse(isNewArtistShow(show, lastSeenAt = 0L))
        assertFalse(isNewArtistShow(ArtistShow(id = "x"), lastSeenAt = 4_000L))
    }

    @Test
    fun artistShowsMergeIntoEventsWithMarkAndDedup() {
        val events = listOf(
            EventItem(id = "e1", title = "הופעה קיימת", startAt = 100L, url = "https://tickets/1"),
        )
        val shows = listOf(
            ArtistShow(
                id = "dup-url", artistHe = "שחר חסון", title = "שחר חסון",
                startAt = 200L, north = true, url = "https://tickets/1",
            ),
            ArtistShow(
                id = "new", artistHe = "שחר חסון", title = "שחר חסון בהופעה",
                startAt = 300L, venue = "היכל התרבות, כרמיאל", north = true,
                url = "https://tickets/2", firstSeenAt = 50L,
            ),
            ArtistShow(
                id = "sold", artistHe = "שחר חסון", title = "עוד הופעה",
                startAt = 400L, north = true, soldOut = true,
            ),
        )
        val merged = mergeArtistShowsIntoEvents(events, shows)
        assertEquals(listOf("e1", "artist-show:new", "artist-show:sold"), merged.map { it.id })
        val added = merged.first { it.id == "artist-show:new" }
        assertTrue(added.labels.contains("אמן מועדף"))
        assertEquals(listOf("שחר חסון"), added.cast)
        assertEquals(50L, added.firstSeenAt)
        assertEquals("אזלו הכרטיסים", merged.first { it.id == "artist-show:sold" }.price)
    }
}
