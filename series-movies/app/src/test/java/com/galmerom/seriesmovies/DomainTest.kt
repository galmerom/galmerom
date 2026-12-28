package com.galmerom.seriesmovies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DomainTest {

    private fun item(
        key: String = "tv_1",
        title: String = "מנהל הלילה",
        type: TitleType = TitleType.SERIES,
        status: WatchStatus = WatchStatus.WATCHED,
        rating: Double? = null,
        watchedMonth: Int? = null,
        watchedYear: Int? = null,
        updatedAt: Long = 0,
    ) = TitleItem(
        tmdbKey = key,
        type = type,
        tmdbId = 1,
        titleHe = title,
        status = status,
        rating = rating,
        watchedMonth = watchedMonth,
        watchedYear = watchedYear,
        updatedAt = updatedAt,
    )

    // ---------------------------------------------------------- status mapping

    @Test
    fun statusMappingFromFirestore() {
        assertEquals(WatchStatus.WATCHING, WatchStatus.fromFirestore("watching"))
        assertEquals(WatchStatus.WAITING_NEW_SEASON, WatchStatus.fromFirestore("waiting_new_season"))
        assertEquals(WatchStatus.WATCHED, WatchStatus.fromFirestore("watched"))
        assertEquals(WatchStatus.DROPPED, WatchStatus.fromFirestore("dropped"))
        assertEquals(WatchStatus.WANT, WatchStatus.fromFirestore("want"))
        assertEquals(WatchStatus.NOT_FOR_ME, WatchStatus.fromFirestore("not_for_me"))
        assertEquals(WatchStatus.WANT, WatchStatus.fromFirestore("unknown"))
        assertEquals(WatchStatus.WANT, WatchStatus.fromFirestore(null))
    }

    @Test
    fun statusMappingFromHebrew() {
        assertEquals(WatchStatus.WATCHED, WatchStatus.fromHebrew("צפיתי"))
        assertEquals(WatchStatus.DROPPED, WatchStatus.fromHebrew("פרשתי"))
        assertNull(WatchStatus.fromHebrew("משהו אחר"))
    }

    @Test
    fun movieStatusesExcludeWatching() {
        assertFalse(statusesFor(TitleType.MOVIE).contains(WatchStatus.WATCHING))
        assertFalse(statusesFor(TitleType.MOVIE).contains(WatchStatus.WAITING_NEW_SEASON))
        assertTrue(statusesFor(TitleType.SERIES).contains(WatchStatus.WATCHING))
    }

    // ---------------------------------------------------------- ratings

    @Test
    fun halfPointRatings() {
        assertEquals(19, Ratings.VALUES.size)
        // Wheel order (079): 10 first, down to 1.
        assertEquals(10.0, Ratings.VALUES.first(), 0.0)
        assertEquals(1.0, Ratings.VALUES.last(), 0.0)
        assertTrue(Ratings.isValid(8.5))
        assertTrue(Ratings.isValid(9.5))
        assertFalse(Ratings.isValid(8.3))
        assertFalse(Ratings.isValid(0.5))
        assertFalse(Ratings.isValid(10.5))
        assertFalse(Ratings.isValid(null))
    }

    @Test
    fun ratingSnapAndFormat() {
        assertEquals(8.5, Ratings.snap(8.4)!!, 0.0)
        assertEquals(9.0, Ratings.snap(8.8)!!, 0.0)
        assertEquals(10.0, Ratings.snap(42.0)!!, 0.0)
        assertEquals(1.0, Ratings.snap(0.0)!!, 0.0)
        assertNull(Ratings.snap(null))
        assertEquals("9.5", Ratings.format(9.5))
        assertEquals("9", Ratings.format(9.0))
        assertEquals("—", Ratings.format(null))
    }

    @Test
    fun seasonRatingsAreOptionalAndCleaned() {
        val cleaned = Ratings.cleanSeasonRatings(
            mapOf(1 to 9.5, 2 to null, 3 to 8.3, 0 to 7.0, -1 to 6.0),
        )
        assertEquals(mapOf(1 to 9.5, 3 to 8.5), cleaned)
        assertEquals(9.0, Ratings.seasonAverage(cleaned)!!, 0.0)
        assertNull(Ratings.seasonAverage(emptyMap()))
    }

    // ---------------------------------------------------------- font size / themes

    @Test
    fun fontSizeCannotGoBelowNormal() {
        assertEquals(4, FontSizeLevel.entries.size)
        assertEquals(FontSizeLevel.LARGE, FontSizeLevel.DEFAULT)
        assertTrue(FontSizeLevel.entries.all { it.scale >= 1.0f })
        assertEquals(1.0f, FontSizeLevel.NORMAL.scale, 0.0f)
        assertEquals(1.0f, FontSizeLevel.clampScale(0.5f), 0.0f)
        assertEquals(1.0f, FontSizeLevel.clampScale(Float.NaN), 0.0f)
        assertEquals(FontSizeLevel.HUGE, FontSizeLevel.fromStored("huge"))
        assertEquals(FontSizeLevel.DEFAULT, FontSizeLevel.fromStored("tiny"))
        assertEquals(FontSizeLevel.DEFAULT, FontSizeLevel.fromStored(null))
    }

    @Test
    fun themeSelection() {
        assertEquals(5, AppThemeId.entries.size)
        assertEquals(AppThemeId.BLUE, AppThemeId.DEFAULT)
        assertEquals(
            listOf("כחול", "אוקיינוס", "מרווה", "לילך", "חמים"),
            AppThemeId.entries.map { it.hebrew },
        )
        assertEquals(AppThemeId.SAGE, AppThemeId.fromStored("sage"))
        assertEquals(AppThemeId.DEFAULT, AppThemeId.fromStored("dark"))
        // Every theme changes both accent and background tint, all distinct.
        assertEquals(5, AppThemeId.entries.map { it.accentArgb }.distinct().size)
        assertEquals(5, AppThemeId.entries.map { it.backgroundArgb }.distinct().size)
    }

    // ---------------------------------------------------------- delete (decision 1)

    @Test
    fun deleteConfirmationText() {
        assertEquals("למחוק את מנהל הלילה מהרשימה?", DeleteFlow.confirmationText("מנהל הלילה"))
    }

    @Test
    fun softDeleteWritesSyncEvent() {
        val original = item()
        val (deleted, event) = DeleteFlow.softDelete(original, nowMillis = 12345)
        assertTrue(deleted.deleted)
        assertEquals(12345, deleted.updatedAt)
        assertFalse(original.deleted)
        assertEquals("item", event.entity)
        assertEquals("tv_1", event.entityId)
        assertEquals("delete", event.op)
        assertEquals("app", event.origin)
        assertEquals(listOf("deleted"), event.changedFields)
        assertEquals(12345, event.createdAt)
    }

    @Test
    fun listSettlesOnNextItemAfterDelete() {
        assertEquals(2, DeleteFlow.indexAfterDelete(deletedIndex = 2, sizeBefore = 5))
        assertEquals(3, DeleteFlow.indexAfterDelete(deletedIndex = 4, sizeBefore = 5))
        assertEquals(0, DeleteFlow.indexAfterDelete(deletedIndex = 0, sizeBefore = 2))
        assertEquals(-1, DeleteFlow.indexAfterDelete(deletedIndex = 0, sizeBefore = 1))
    }

    // ---------------------------------------------------------- default sort (decision 2)

    @Test
    fun defaultSortKeyUsesLaterOfWatchDateAndUpdatedAt() {
        val watchedRecently = item(
            key = "tv_1", watchedMonth = 12, watchedYear = 2026, updatedAt = 1000,
        )
        val updatedRecently = item(
            key = "tv_2", watchedMonth = 1, watchedYear = 2020,
            updatedAt = TitleSorting.watchedAtMillis(6, 2026)!!,
        )
        val noWatchDate = item(key = "tv_3", updatedAt = 5000)
        assertEquals(
            TitleSorting.watchedAtMillis(12, 2026),
            TitleSorting.defaultSortKey(watchedRecently),
        )
        assertEquals(
            TitleSorting.watchedAtMillis(6, 2026),
            TitleSorting.defaultSortKey(updatedRecently),
        )
        assertEquals(5000, TitleSorting.defaultSortKey(noWatchDate))
        // RECENT (079) groups by entry day (updatedAt), not watched month:
        // tv_2 entered Jun 2026 first; tv_3/tv_1 share the epoch day, both
        // unrated, so the later updatedAt (tv_3) comes first.
        val sorted = TitleSorting.sort(
            listOf(noWatchDate, updatedRecently, watchedRecently), SortMode.RECENT,
        )
        assertEquals(listOf("tv_2", "tv_3", "tv_1"), sorted.map { it.tmdbKey })
    }

    @Test
    fun sortByRatingAndAlphabetical() {
        val a = item(key = "tv_1", title = "בית", rating = 7.0)
        val b = item(key = "tv_2", title = "אבא", rating = 9.5)
        val c = item(key = "tv_3", title = "גשר", rating = null)
        assertEquals(
            listOf("tv_2", "tv_1", "tv_3"),
            TitleSorting.sort(listOf(a, b, c), SortMode.RATING).map { it.tmdbKey },
        )
        assertEquals(
            listOf("tv_2", "tv_1", "tv_3"),
            TitleSorting.sort(listOf(a, b, c), SortMode.ALPHABETICAL).map { it.tmdbKey },
        )
    }

    // ---------------------------------------------------------- want flow (decision 3)

    @Test
    fun markingWatchedFromWantOpensQuickRating() {
        val want = item(status = WatchStatus.WANT)
        val result = WantFlow.markWatched(want, LocalDate.of(2026, 12, 25), nowMillis = 999)
        assertTrue(result.openQuickRating)
        assertEquals(WatchStatus.WATCHED, result.item.status)
        assertEquals(12, result.item.watchedMonth)
        assertEquals(2026, result.item.watchedYear)
        // Closing the sheet without a rating leaves the item watched.
        val closed = WantFlow.applyQuickRating(result.item, rating = null, note = "", nowMillis = 1000)
        assertEquals(WatchStatus.WATCHED, closed.status)
        assertNull(closed.rating)
        val rated = WantFlow.applyQuickRating(result.item, rating = 9.5, note = "מעולה", nowMillis = 1000)
        assertEquals(9.5, rated.rating!!, 0.0)
        assertEquals("מעולה", rated.notes)
    }

    // ---------------------------------------------------------- recommendations

    @Test
    fun newRecommendationsComeFirst() {
        val old = Recommendation(id = "1", titleHe = "ישן", isNew = false, createdAt = 300)
        val newOlder = Recommendation(id = "2", titleHe = "חדש ישן", isNew = true, createdAt = 100)
        val newNewer = Recommendation(id = "3", titleHe = "חדש חדש", isNew = true, createdAt = 200)
        val sorted = RecommendationOrdering.sort(listOf(old, newOlder, newNewer))
        assertEquals(listOf("3", "2", "1"), sorted.map { it.id })
        assertEquals(0, RecommendationOrdering.firstNewIndex(listOf(old, newOlder)))
        assertEquals(-1, RecommendationOrdering.firstNewIndex(listOf(old)))
    }

    // ---------------------------------------------------------- links / share

    @Test
    fun moridimUrlUsesOriginalNameAndTable() {
        val series = item().copy(originalTitle = "The Night Manager")
        assertEquals(
            "https://moridimtv.com/search?q=The+Night+Manager&table=series",
            ExternalLinks.moridimSearchUrl(series),
        )
        val movie = item(type = TitleType.MOVIE).copy(originalTitle = "Dune")
        assertEquals(
            "https://moridimtv.com/search?q=Dune&table=movies",
            ExternalLinks.moridimSearchUrl(movie),
        )
    }

    @Test
    fun whatsappTextIncludesOnlyKnownLines() {
        val full = item(rating = 9.5).copy(
            titleEn = "The Night Manager",
            year = 2016,
            notes = "סדרה מעולה",
            overviewHe = "סוכן שחודר לרשת של סוחר נשק.",
            genres = listOf("מתח"),
            providersIL = ProvidersIl(flatrate = listOf("נטפליקס")),
            availableOnMoridim = true,
        )
        val text = WhatsappShare.text(full)
        assertTrue(text.contains("*מנהל הלילה* (The Night Manager)"))
        assertTrue(text.contains("⭐ הציון שלי: 9.5/10"))
        assertTrue(text.contains("⬇️ זמין גם באתר מורידים"))
        assertTrue(text.contains("איפה לצפות בישראל: נטפליקס"))
        // 099 section 3: the private note never enters the share text.
        assertFalse(text.contains("סדרה מעולה"))

        val bare = WhatsappShare.text(item())
        assertFalse(bare.contains("הציון שלי"))
        assertFalse(bare.contains("מורידים"))
        assertFalse(bare.contains("איפה לצפות"))
    }

    // ---------------------------------------------------------- voice parsing

    @Test
    fun voiceParseExampleFromSpec() {
        val parsed = VoiceParser.parse("סיימתי עונה 2 של מנהל הלילה, ציון 9.5, שחקנים מעולים")
        assertEquals(WatchStatus.WATCHED, parsed.status)
        assertEquals(2, parsed.season)
        assertEquals(9.5, parsed.rating!!, 0.0)
        assertEquals("מנהל הלילה", parsed.titleQuery)
        assertEquals("שחקנים מעולים", parsed.note)
        assertFalse(parsed.needsServerParse)
    }

    @Test
    fun voiceParseWantAndDropped() {
        val want = VoiceParser.parse("רוצה לראות האוס, המליץ לי חבר")
        assertEquals(WatchStatus.WANT, want.status)
        assertEquals("חבר", want.recommendedBy)

        val dropped = VoiceParser.parse("פרשתי מהאוס כי משעמם")
        assertEquals(WatchStatus.DROPPED, dropped.status)
        assertEquals("משעמם", dropped.dropReason)
    }

    @Test
    fun voiceParseEmptyNeedsServer() {
        assertTrue(VoiceParser.parse("").needsServerParse)
        assertTrue(VoiceParser.parse("   ").needsServerParse)
    }

    // ---------------------------------------------------------- reason formatting

    @Test
    fun reasonFormatterParsesHeadingsAndBullets() {
        val blocks = ReasonFormatter.parse(
            """
            **למה זה תפור עליך:**
            • **קצב מהיר** – מתח ואקשן
            • שחקנים מעולים
            פסקה רגילה
            """.trimIndent(),
        )
        assertEquals(4, blocks.size)
        assertEquals(ReasonBlock.Heading("למה זה תפור עליך:"), blocks[0])
        assertEquals(ReasonBlock.Bullet("קצב מהיר", "מתח ואקשן"), blocks[1])
        assertEquals(ReasonBlock.Bullet(null, "שחקנים מעולים"), blocks[2])
        assertEquals(ReasonBlock.Paragraph("פסקה רגילה"), blocks[3])
    }

    // ---------------------------------------------------------- filters / stats / actors

    @Test
    fun wantFilters() {
        val horror = item().copy(genres = listOf("אימה"), lengthCategory = "long_series")
        val drama = item(key = "tv_2").copy(genres = listOf("דרמה"), companyFit = "together")
        assertFalse(WantFilters(excludeHorror = true).matches(horror))
        assertTrue(WantFilters(excludeHorror = true).matches(drama))
        assertTrue(WantFilters(genre = "דרמה").matches(drama))
        assertFalse(WantFilters(genre = "קומדיה").matches(drama))
        assertEquals(2, WantFilters(genre = "דרמה", excludeHorror = true).activeCount)
    }

    @Test
    fun statisticsTopAndRecommenders() {
        val items = listOf(
            item(key = "tv_1", rating = 9.5, watchedYear = 2026).copy(recommendedBy = "תרבותי"),
            item(key = "tv_2", rating = 8.0, watchedYear = 2026).copy(recommendedBy = "תרבותי"),
            item(key = "movie_3", type = TitleType.MOVIE, rating = 10.0, watchedYear = 2025)
                .copy(recommendedBy = "חבר"),
            item(key = "tv_4", rating = 9.0).copy(deleted = true),
        )
        assertEquals(listOf("movie_3", "tv_1"), Statistics.top(items, 2).map { it.tmdbKey })
        assertEquals(2 to 0, Statistics.watchedInYear(items, 2026))
        val reliability = Statistics.recommenderReliability(items)
        assertEquals("תרבותי", reliability[0].name)
        assertEquals(2, reliability[0].count)
        assertEquals(8.75, reliability[0].averageRating!!, 0.001)
    }

    @Test
    fun actorPreviousRatingBadge() {
        val ratings = listOf(
            ActorRating(
                personId = 7,
                nameHe = "יו לורי",
                rating = 10.0,
                titles = listOf(
                    ActorTitleRating(tmdbKey = "tv_1408", titleHe = "האוס", rating = 10.0, updatedAt = 5),
                    ActorTitleRating(tmdbKey = "tv_1", titleHe = "מנהל הלילה", rating = 9.0, updatedAt = 9),
                ),
            ),
        )
        val previous = ActorLogic.previousRating(7, "tv_1", ratings)
        assertEquals("האוס", previous?.titleHe)
        assertEquals("דירגת 10 · האוס", ActorLogic.badgeText(previous!!))
        assertNull(ActorLogic.previousRating(99, "tv_1", ratings))
    }

    @Test
    fun tmdbTagsAndDuration() {
        assertEquals("הסתיימה", TmdbTags.statusTag(item().copy(tmdbStatus = "Ended")))
        assertEquals("רצה", TmdbTags.statusTag(item().copy(tmdbStatus = "Returning Series")))
        assertEquals("בוטלה בלי סוף", TmdbTags.statusTag(item().copy(tmdbStatus = "Canceled")))
        assertEquals("מיני־סדרה", TmdbTags.statusTag(item().copy(seriesType = "Miniseries")))
        assertEquals(
            "2 עונות · 12 פרקים · ~45 דק׳ לפרק",
            TmdbTags.durationText(
                item().copy(seasonsCount = 2, episodesCount = 12, episodeRuntime = 45),
            ),
        )
        assertEquals("שעתיים ו־10 דק׳", TmdbTags.movieDurationText(130))
    }

    @Test
    fun returningSoonSortedAndFiltered() {
        val items = listOf(
            item(key = "tv_1").copy(nextSeasonAirDate = "2027-03-01", nextSeasonNumber = 3),
            item(key = "tv_2").copy(nextSeasonAirDate = "2027-01-15", nextSeasonNumber = 2),
            item(key = "tv_3", status = WatchStatus.DROPPED)
                .copy(nextSeasonAirDate = "2027-01-01"),
            item(key = "tv_4").copy(nextSeasonAirDate = "2026-01-01"),
        )
        val returning = ReturningSoon.list(items, todayIso = "2026-12-25")
        assertEquals(listOf("tv_2", "tv_1"), returning.map { it.tmdbKey })
        assertEquals("מרץ 2027", ReturningSoon.monthYearHe("2027-03-01"))
    }
}
