package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 1.0.1 checks (task 088): secondary sort, loading status, duplicate
 * summary, compact speaker card, contact dialog, relevance lists, side menu,
 * scroll-to-top and version/signing. Neutral fixtures only.
 */
class MeetupSpeakersV101Test {

    // ------------------------------------------------------------ secondary sort

    @Test
    fun secondarySortTalkCountBeatsNorthAndRecentWithinSameRating() {
        val ratedFive = speaker(id = "r5", name = "Speaker R", sharonRating = 5, talkCount = 1)
        val manyTalks = speaker(id = "many", name = "Speaker M", sharonRating = 4, talkCount = 15)
        val recentNine = speaker(
            id = "recent", name = "Speaker A", sharonRating = 4, talkCount = 9,
            recentlyActive = true,
        )
        val northOne = speaker(
            id = "north", name = "Speaker N", sharonRating = 4, talkCount = 1,
            spokeInNorth = true, recentlyActive = true,
        )
        val unrated = speaker(
            id = "u", name = "Speaker U", talkCount = 20,
            spokeInNorth = true, recentlyActive = true,
        )
        val sorted = sortSpeakers(
            listOf(unrated, northOne, recentNine, ratedFive, manyTalks),
            SpeakerSort.SHARON_RATING,
        )
        // Higher rating first, then talk count, unrated last despite 20 talks.
        assertEquals(
            listOf("r5", "many", "recent", "north", "u"),
            sorted.map { it.id },
        )
    }

    @Test
    fun secondarySortTieBreakersNorthRecentThenName() {
        fun tied(id: String, name: String, north: Boolean, recent: Boolean) = speaker(
            id = id, name = name, sharonRating = 3, talkCount = 5,
            spokeInNorth = north, recentlyActive = recent,
        )
        val sorted = sortSpeakers(
            listOf(
                tied("plain-b", "Speaker E", north = false, recent = false),
                tied("recent", "Speaker B", north = false, recent = true),
                tied("plain-a", "Speaker A", north = false, recent = false),
                tied("north", "Speaker C", north = true, recent = false),
                tied("north-recent", "Speaker D", north = true, recent = true),
            ),
            SpeakerSort.SHARON_RATING,
        )
        assertEquals(
            listOf("north-recent", "north", "recent", "plain-a", "plain-b"),
            sorted.map { it.id },
        )
    }

    @Test
    fun ratingDropdownMapping() {
        assertEquals(
            listOf("ללא ציון", "1★", "2★", "3★", "4★", "5★"),
            RATING_DROPDOWN_OPTIONS,
        )
        assertNull(ratingForDropdownIndex(0))
        assertEquals(1, ratingForDropdownIndex(1))
        assertEquals(5, ratingForDropdownIndex(5))
        assertNull(ratingForDropdownIndex(6))
        assertNull(ratingForDropdownIndex(-1))
        assertEquals("ללא", ratingDropdownValueText(null))
        assertEquals("4★", ratingDropdownValueText(4))
        assertEquals("ללא", ratingDropdownValueText(0))
    }

    // ------------------------------------------------------------ loading status

    @Test
    fun loadingStatusPureTransitions() {
        // Attaching listeners does not change the status: it stays LOADING.
        assertEquals(RepoStatusKind.LOADING, RepoStatus().kind)
        // First speakers snapshot (cache or server) finishes loading.
        assertEquals(
            RepoStatusKind.READY,
            statusAfterSpeakersSnapshot(RepoStatus()).kind,
        )
        assertEquals(
            RepoStatusKind.READY,
            statusAfterSpeakersSnapshot(RepoStatus(RepoStatusKind.READY)).kind,
        )
        // A snapshot never overwrites an error or NOT_CONFIGURED.
        val denied = RepoStatus(RepoStatusKind.PERMISSION_DENIED, "denied")
        assertEquals(denied, statusAfterSpeakersSnapshot(denied))
        val error = RepoStatus(RepoStatusKind.ERROR, "error")
        assertEquals(error, statusAfterSpeakersSnapshot(error))
        val notConfigured = RepoStatus(RepoStatusKind.NOT_CONFIGURED, "missing")
        assertEquals(notConfigured, statusAfterSpeakersSnapshot(notConfigured))

        // Listener error before the first snapshot does not end as READY and
        // does not stay stuck in LOADING.
        val failed = statusAfterSpeakersListenerError(
            current = RepoStatus(),
            permissionDenied = false,
            firstSnapshotArrived = false,
        )
        assertEquals(RepoStatusKind.ERROR, failed.kind)
        assertEquals(REPO_CONNECTION_ERROR_MESSAGE, failed.message)
        assertTrue(failed.message.isNotBlank())
        val deniedEarly = statusAfterSpeakersListenerError(
            current = RepoStatus(),
            permissionDenied = true,
            firstSnapshotArrived = false,
        )
        assertEquals(RepoStatusKind.PERMISSION_DENIED, deniedEarly.kind)
        assertEquals(REPO_PERMISSION_DENIED_MESSAGE, deniedEarly.message)

        // After the first snapshot a non-permission error keeps READY, while a
        // permission error still shows PERMISSION_DENIED as before.
        assertEquals(
            RepoStatusKind.READY,
            statusAfterSpeakersListenerError(
                current = RepoStatus(RepoStatusKind.READY),
                permissionDenied = false,
                firstSnapshotArrived = true,
            ).kind,
        )
        assertEquals(
            RepoStatusKind.PERMISSION_DENIED,
            statusAfterSpeakersListenerError(
                current = RepoStatus(RepoStatusKind.READY),
                permissionDenied = true,
                firstSnapshotArrived = true,
            ).kind,
        )
        // An existing error is not downgraded by a later listener error.
        assertEquals(
            denied,
            statusAfterSpeakersListenerError(
                current = denied,
                permissionDenied = false,
                firstSnapshotArrived = false,
            ),
        )
        assertEquals(
            notConfigured,
            statusAfterSpeakersListenerError(
                current = notConfigured,
                permissionDenied = true,
                firstSnapshotArrived = false,
            ),
        )
    }

    @Test
    fun loadingWiringSource() {
        val repository = mainSource("Repository.kt")
        // READY is set only from the speakers snapshot, not after attaching.
        assertFalse(repository.contains("status.value = RepoStatus(RepoStatusKind.READY)"))
        assertTrue(repository.contains("status.value = statusAfterSpeakersSnapshot(status.value)"))
        assertTrue(repository.contains("firstSpeakersSnapshotArrived = true"))
        assertTrue(repository.contains("speakersListener = true"))

        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("CircularProgressIndicator()"))
        assertTrue(list.contains("טוען מאגר מרצים…"))
        assertFalse(list.contains("טוען מרצים…"))
    }

    // ------------------------------------------------------------ duplicate summary

    @Test
    fun duplicateSummaryCardDecision() {
        assertFalse(showSummaryCard("Cloud Expert", "Cloud Expert"))
        assertFalse(showSummaryCard("  Cloud Expert  ", "cloud expert"))
        assertFalse(showSummaryCard("Cloud Expert", "  CLOUD EXPERT "))
        assertTrue(showSummaryCard("Cloud Expert", "Works on cloud platforms."))
        assertTrue(showSummaryCard("", "Works on cloud platforms."))
        assertFalse(showSummaryCard("Cloud Expert", ""))
        assertFalse(showSummaryCard("Cloud Expert", "   "))
        assertFalse(showSummaryCard("", ""))
    }

    // ------------------------------------------------------------ speaker card

    @Test
    fun speakerCardCompactRowSource() {
        val detail = mainSource("SpeakerDetailScreen.kt")
        // The two large cards, the fixed contact card and the long
        // explanation are gone.
        assertFalse(detail.contains("SectionCard(title = \"סטטוס פנייה\")"))
        assertFalse(detail.contains("SectionCard(title = \"ציון של שרון\")"))
        assertFalse(detail.contains("SectionCard(title = \"פרטי קשר\")"))
        assertFalse(
            detail.contains("לחיצה על כוכב קובעת ציון 1–5, לחיצה נוספת על אותו כוכב מוחקת."),
        )
        assertFalse(detail.contains("StarsRow("))
        // One compact row with two dropdowns and the green circle.
        assertTrue(detail.contains("CompactDropdown("))
        assertTrue(detail.contains("label = \"ציון\""))
        assertTrue(detail.contains("סטטוס פנייה"))
        assertTrue(detail.contains("options = RATING_DROPDOWN_OPTIONS"))
        assertTrue(detail.contains("OutreachStatus.entries.forEach"))
        assertTrue(detail.contains("appState.setRating("))
        assertTrue(detail.contains("appState.setOutreach("))
        assertTrue(
            detail.contains("MeetupCountCircle(count = greenCircleCount(speaker), size = 44.dp)"),
        )
        assertTrue(detail.contains("showSummaryCard(speaker.headline, speaker.shortBio)"))
        // Order (1.2.0, R106-6): rating + notes directly under the
        // header, then summary and talks.
        assertBefore(detail, "label = \"ציון\"", "הערות של שרון")
        assertBefore(detail, "הערות של שרון", "showSummaryCard(")
        assertBefore(detail, "showSummaryCard(", "הרצאות קודמות")

        // The shared dropdown keeps its label on one line.
        val uiCommon = mainSource("UiCommon.kt")
        assertTrue(uiCommon.contains("maxLines = 1"))
        assertTrue(uiCommon.contains("contentPadding: PaddingValues"))
    }

    @Test
    fun contactDialogFromAvatarSource() {
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertTrue(detail.contains("showContactDialog = true"))
        assertTrue(detail.contains("title = \"פרטי קשר\""))
        assertTrue(detail.contains("confirmText = \"שמירת פרטי קשר\""))
        assertTrue(detail.contains("טלפון, מייל או פרט קשר אחר"))
        assertTrue(detail.contains("appState.saveContactNotes(speaker.id, contactNotes)"))
        assertTrue(detail.contains("פרטי הקשר נשמרו."))
        // Opening the dialog resets the draft to the saved details, and a
        // marker is shown only when saved details exist.
        assertTrue(detail.contains("contactNotes = speaker.contactNotes"))
        assertTrue(detail.contains("speaker.contactNotes.isNotBlank()"))
        // List cards keep their photos as they are.
        assertFalse(mainSource("SpeakerCard.kt").contains("showContactDialog"))
    }

    // ------------------------------------------------------------ lists and menu

    @Test
    fun relevanceListsButtonsSource() {
        val communities = mainSource("CommunitiesScreen.kt")
        assertFalse(communities.contains("העברה ללא רלוונטיים"))
        val screen = communities
            .substringAfter("fun RelevanceScreen")
            .substringBefore("/** «קהילות»")
        assertTrue(screen.contains("פתיחת כרטיס"))
        assertTrue(screen.contains("העברה למעניינים"))
        assertTrue(screen.contains("הסרה"))
        assertTrue(screen.contains("if (tab == Relevance.IRRELEVANT)"))
        assertTrue(screen.contains("Relevance.NONE"))
        assertTrue(occurrences(screen, "maxLines = 1") >= 3)
        assertTrue(occurrences(screen, "Modifier.weight(1f)") >= 3)
    }

    @Test
    fun sideMenuCleanupSource() {
        val shell = mainSource("AppShell.kt")
        assertFalse(shell.contains("ערכת בהירה בלבד. בלי מצב כהה."))
        assertFalse(shell.contains("אפשר רק להגדיל. אין הקטנה מתחת לגודל הרגיל."))
        assertFalse(shell.contains("אודות"))
        assertTrue(shell.contains("AppVersionFooter"))
        assertTrue(shell.contains("צבעים"))
        assertTrue(shell.contains("גודל גופן"))
        assertTrue(shell.contains("עדכון שבועי אוטומטי"))
        assertTrue(shell.contains("AppThemeId.entries"))
        assertTrue(shell.contains("FontSizeLevel.entries"))
    }

    // ------------------------------------------------------------ scroll to top

    @Test
    fun scrollToTopOnQueryChangeSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("scrollToItem(0)"))
        // 1.0.6: the query runs debounced (250 ms) and in the background, so the
        // scroll-to-top moved into the query effect and runs when the new
        // results are applied, keyed by the applied (debounced) keyword state.
        assertTrue(list.contains("delay(250)"))
        val queryEffect = list.indexOf("index, filters, listState.sort, appliedKeywordState,")
        assertTrue("query effect keyed by filters, sort and applied keyword", queryEffect >= 0)
        val scrollCall = list.indexOf("listState.listState.scrollToItem(0)", queryEffect.coerceAtLeast(0))
        assertTrue("scroll-to-top runs inside the query effect", scrollCall > queryEffect)
        val staleGuard = list.indexOf("if (generation != queryGeneration) return@LaunchedEffect")
        assertTrue("stale results are dropped before scrolling", staleGuard in (queryEffect + 1) until scrollCall)
        // Remembered values live in SpeakerListState, outside composition, so
        // re-entering the screen does not scroll; empty results are guarded.
        assertTrue(list.contains("var rememberedSort: SpeakerSort? = null"))
        assertTrue(list.contains("var rememberedFilters: SpeakerFilters? = null"))
        assertTrue(list.contains("var rememberedKeywordState: KeywordState? = null"))
        assertTrue(list.contains("listState.rememberedSort != null &&"))
        assertTrue(list.contains("listState.rememberedSort != listState.sort"))
        assertTrue(list.contains("listState.rememberedFilters != filters"))
        assertTrue(list.contains("listState.rememberedKeywordState != appliedKeywordState"))
        assertTrue(list.contains("if (changed && newResults.isNotEmpty())"))
    }

    // ------------------------------------------------------------ version/signing

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.2.0\""))
        assertFalse(gradle.contains("versionName = \"1.0.2\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))

        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.2.0"))
        assertFalse(readme.contains("1.0.1"))
    }

    // ------------------------------------------------------------ helpers

    private fun assertBefore(source: String, first: String, second: String) {
        val firstIndex = source.indexOf(first)
        val secondIndex = source.indexOf(second)
        assertTrue("missing: " + first, firstIndex >= 0)
        assertTrue("missing: " + second, secondIndex >= 0)
        assertTrue(first + " must come before " + second, firstIndex < secondIndex)
    }

    private fun occurrences(source: String, needle: String): Int =
        source.split(needle).size - 1

    private fun mainSource(fileName: String): String {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
        assertTrue("src/main/java not found (cwd=" + File(".").absolutePath + ")", root != null)
        val file = root!!.walkTopDown()
            .firstOrNull { it.isFile && it.name == fileName }
        assertTrue(fileName + " not found under " + root.path, file != null)
        return file!!.readText()
    }

    private fun projectFile(vararg candidates: String): String {
        val file = candidates.map { File(it) }.firstOrNull { it.isFile }
        assertTrue(
            "none of " + candidates.joinToString() + " found (cwd=" +
                File(".").absolutePath + ")",
            file != null,
        )
        return file!!.readText()
    }
}
