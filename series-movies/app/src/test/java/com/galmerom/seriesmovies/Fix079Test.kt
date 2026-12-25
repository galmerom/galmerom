package com.galmerom.seriesmovies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 079: Series Movies 1.1.2 fix batch. */
class Fix079Test {

    private fun item(
        key: String,
        title: String = key,
        status: WatchStatus = WatchStatus.WATCHED,
        rating: Double? = null,
        updatedAt: Long = 0,
        createdAt: Long = 0,
    ) = TitleItem(
        tmdbKey = key,
        titleHe = title,
        status = status,
        rating = rating,
        updatedAt = updatedAt,
        createdAt = createdAt,
    )

    // 2026-12-18 in Asia/Jerusalem (UTC+2): 08:00Z and 10:00Z same day.
    private val dec18Morning = 1797588000000L // 2026-12-18T10:00Z
    private val dec18Later = 1797595200000L // 2026-12-18T12:00Z
    private val dec17 = 1797501600000L // 2026-12-17T10:00Z
    private val dec19 = 1797667200000L // 2026-12-19T08:00Z

    @Test
    fun ratingWheelStartsAtTenAndGoesDown() {
        assertEquals(19, Ratings.VALUES.size)
        assertEquals(
            listOf(10.0, 9.5, 9.0, 8.5, 8.0, 7.5, 7.0, 6.5, 6.0, 5.5, 5.0, 4.5, 4.0, 3.5, 3.0, 2.5, 2.0, 1.5, 1.0),
            Ratings.VALUES,
        )
    }

    @Test
    fun tmdbRatingAlwaysOneDecimal() {
        assertEquals("8.6", Ratings.formatTmdb(8.618))
        assertEquals("8.0", Ratings.formatTmdb(8.0))
        assertEquals("7.3", Ratings.formatTmdb(7.25))
        // Own ratings keep the old format.
        assertEquals("9", Ratings.format(9.0))
        assertEquals("8.5", Ratings.format(8.5))
    }

    @Test
    fun recentSortSameDayByRatingUnratedLast() {
        val low = item("tv_low", rating = 6.0, updatedAt = dec18Later)
        val high = item("tv_high", rating = 9.5, updatedAt = dec18Morning)
        val unrated = item("tv_unrated", rating = null, updatedAt = dec18Later + 60_000)
        val sorted = TitleSorting.sort(listOf(low, unrated, high), SortMode.RECENT)
        assertEquals(listOf("tv_high", "tv_low", "tv_unrated"), sorted.map { it.tmdbKey })
    }

    @Test
    fun recentSortNewerDayBeforeHigherRatedOlderDay() {
        val olderHigh = item("tv_old", rating = 10.0, updatedAt = dec17)
        val newerLow = item("tv_new", rating = 5.0, updatedAt = dec19)
        val sorted = TitleSorting.sort(listOf(olderHigh, newerLow), SortMode.RECENT)
        assertEquals(listOf("tv_new", "tv_old"), sorted.map { it.tmdbKey })
    }

    @Test
    fun recentSortUsesJerusalemDayNearMidnightUtc() {
        // 2026-12-17T23:24Z is 18.12.2026 in Israel, so it shares the
        // entry day with dec18Morning and rating decides, not the clock.
        val lateUtc = item("tv_late", rating = 9.0, updatedAt = 1797549840000L)
        val morning = item("tv_morning", rating = 7.0, updatedAt = dec18Morning)
        assertEquals(
            TitleSorting.entryEpochDay(morning),
            TitleSorting.entryEpochDay(lateUtc),
        )
        val sorted = TitleSorting.sort(listOf(morning, lateUtc), SortMode.RECENT)
        assertEquals(listOf("tv_late", "tv_morning"), sorted.map { it.tmdbKey })
    }

    @Test
    fun recentSortCreatedAtFallbackAndZeroLast() {
        val createdOnly = item("tv_created", rating = 8.0, updatedAt = 0, createdAt = dec18Morning)
        val noDates = item("tv_none", rating = 10.0, updatedAt = 0, createdAt = 0)
        val sorted = TitleSorting.sort(listOf(noDates, createdOnly), SortMode.RECENT)
        assertEquals(listOf("tv_created", "tv_none"), sorted.map { it.tmdbKey })
    }

    @Test
    fun filteredListCountFollowsStatusFilterAndSearch() {
        val all = (1..98).map { i ->
            item(
                key = "tv_$i",
                title = "סדרה $i",
                status = if (i <= 3) WatchStatus.WATCHING else WatchStatus.WATCHED,
            )
        }
        val watching = TitleLists.visibleItems(all, WatchStatus.WATCHING, "")
        assertEquals(3, watching.size)
        assertEquals("3 סדרות", TitleLists.countLabel(watching.size, TitleType.SERIES))
        assertEquals(98, TitleLists.visibleItems(all, null, "").size)
        assertEquals(1, TitleLists.visibleItems(all, null, "סדרה 98").size)
    }

    private val cast = listOf(
        CastMember(id = 1, nameEn = "Debra Monk", characterEn = "Armstrong"),
        CastMember(id = 2, nameEn = "Someone Else", characterEn = "Mrs. Armstrong"),
        CastMember(id = 3, nameHe = "מייקל פסבנדר", characterHe = "הגיבור"),
    )

    @Test
    fun characterSearchEnglishSubstring() {
        assertEquals(listOf(1L, 2L), ActorLogic.findByCharacter(cast, "arm").map { it.id })
        assertEquals(emptyList<CastMember>(), ActorLogic.findByCharacter(cast, "  "))
    }

    @Test
    fun characterSearchHebrewQueryMatchesEnglishCharacter() {
        assertEquals(
            listOf(1L, 2L),
            ActorLogic.findByCharacter(cast, "ארמסטרונג").map { it.id },
        )
        // Partial Hebrew query also matches.
        assertEquals(
            listOf(1L, 2L),
            ActorLogic.findByCharacter(cast, "ארמסטרונ").map { it.id },
        )
        assertEquals("rmstrng", ActorLogic.phoneticSkeleton("ארמסטרונג"))
        assertEquals("rmstrng", ActorLogic.phoneticSkeleton("Armstrong"))
    }

    @Test
    fun characterSearchLatinQueryMatchesHebrewName() {
        assertEquals(listOf(3L), ActorLogic.findByCharacter(cast, "fassbender").map { it.id })
        assertEquals(listOf(3L), ActorLogic.findByCharacter(cast, "פסבנדר").map { it.id })
    }

    @Test
    fun castMergeKeepsExistingAndAddsServerMembers() {
        val existing = (1..8).map { i ->
            CastMember(
                id = i.toLong(),
                nameHe = "שחקן $i",
                characterHe = if (i == 1) "דמות ראשית" else "",
                profilePath = if (i == 2) "/stored.jpg" else null,
            )
        }
        val server = (1..30).map { i ->
            CastMember(
                id = i.toLong(),
                nameEn = "Actor $i",
                characterEn = if (i == 11) "Armstrong" else "Character $i",
                profilePath = if (i == 2) null else "/p$i.jpg",
            )
        }
        val merged = ActorLogic.mergeCast(existing, server)
        assertEquals(30, merged.size)
        assertEquals(merged.map { it.id }.distinct().size, merged.size)
        assertTrue(merged.any { it.characterEn == "Armstrong" })
        // Stored Hebrew character and profile survive where server is blank.
        assertEquals("דמות ראשית", merged.first { it.id == 1L }.characterHe)
        assertEquals("/stored.jpg", merged.first { it.id == 2L }.profilePath)
        // A stored member the server did not return is not dropped.
        val extra = CastMember(id = 999, nameHe = "נוסף")
        assertEquals(31, ActorLogic.mergeCast(existing + extra, server).size)
    }

    @Test
    fun characterFieldsRouteLatinAndHebrew() {
        assertEquals(
            "" to "Armstrong",
            ActorLogic.characterFields("", "", "Armstrong", ""),
        )
        assertEquals(
            "ארמסטרונג" to "",
            ActorLogic.characterFields("", "", "", "ארמסטרונג"),
        )
        // Latin value stuck in the Hebrew field moves to characterEn.
        assertEquals(
            "" to "Armstrong",
            ActorLogic.characterFields("Armstrong", "", "", ""),
        )
        assertEquals(
            "דמות" to "Armstrong",
            ActorLogic.characterFields("דמות", "Armstrong", "Other", ""),
        )
    }

    @Test
    fun actorProfileSaveKeepsPerTitleRatingsAndNotes() {
        val existing = ActorRating(
            personId = 7,
            nameHe = "מייקל פסבנדר",
            nameEn = "Michael Fassbender",
            profilePath = "/mf.jpg",
            rating = 8.0,
            titles = listOf(
                ActorTitleRating(tmdbKey = "tv_1", titleHe = "סדרה", rating = 9.0, note = "מעולה"),
            ),
            note = "ישנה",
            updatedAt = 1,
        )
        val saved = ActorLogic.profileRatingSave(
            existing, 7, "מייקל פסבנדר", "/mf.jpg", rating = 9.5, note = " חדשה ", nowMillis = 99,
        )
        assertEquals(9.5, saved.rating!!, 0.0)
        assertEquals("חדשה", saved.note)
        assertEquals(existing.titles, saved.titles)
        assertEquals("Michael Fassbender", saved.nameEn)
        assertEquals("/mf.jpg", saved.profilePath)

        val created = ActorLogic.profileRatingSave(
            null, 8, "שחקן חדש", "/new.jpg", rating = 7.0, note = "", nowMillis = 5,
        )
        assertEquals(8L, created.personId)
        assertEquals("שחקן חדש", created.displayName)
        assertEquals("/new.jpg", created.profilePath)
        assertTrue(created.titles.isEmpty())
    }
}
