package com.galmerom.seriesmovies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Task 099: Series Movies 1.1.3 actor and sharing fixes. */
class SeriesMoviesV113Test {

    private fun source(name: String): String {
        val rel = "java/com/galmerom/seriesmovies/" + name
        val file = listOf(File("src/main/" + rel), File("app/src/main/" + rel))
            .firstOrNull { it.isFile }
        assertTrue("source not found: " + name, file != null)
        return file!!.readText()
    }

    private fun item(cast: List<CastMember> = emptyList()) = TitleItem(
        tmdbKey = "tv_1",
        titleHe = "גאווה ודעה קדומה",
        notes = "הערה פרטית",
        cast = cast,
    )

    private val member = CastMember(
        id = 7, nameHe = "קולין פירת", nameEn = "Colin Firth",
        profilePath = "/colin.jpg", characterHe = "", characterEn = "Mr Darcy",
    )

    private fun existing() = ActorRating(
        personId = 7, nameHe = "קולין פירת", nameEn = "Colin Firth",
        profilePath = "/colin.jpg", rating = 8.0, note = "הערת שחקן",
        titles = listOf(
            ActorTitleRating(
                tmdbKey = "tv_1", titleHe = "גאווה ודעה קדומה",
                characterHe = "", characterEn = "Mr Darcy", roleHe = "ראשי",
                rating = 8.0, note = "הערה לכותר", updatedAt = 100,
            ),
            ActorTitleRating(tmdbKey = "tv_2", titleHe = "אחר", rating = 7.0, note = "אחרת"),
        ),
        updatedAt = 100,
    )

    // ---------------------------------------------------------- section 1

    @Test
    fun actorRatingRowPhotoAndNameOpenActorCard() {
        val details = source("Details.kt")
        val row = details.substringAfter("private fun ActorRatingRow")
            .substringBefore("// ---------------------------------------------------------------- my actors")
        assertEquals(
            2,
            row.split("Screen.Actor(member.id, member.displayName, member.profilePath)").size - 1,
        )
        assertTrue(row.contains("Modifier.size(64.dp).clickable"))
        assertTrue(row.contains("modifier = Modifier.clickable"))
    }

    // ---------------------------------------------------------- section 2

    @Test
    fun characterForTitlePrefersHebrewThenEnglish() {
        val hebrew = member.copy(characterHe = "מר דארסי")
        assertEquals("מר דארסי", ActorLogic.characterForTitle(7, item(listOf(hebrew)), null))
        assertEquals("Mr Darcy", ActorLogic.characterForTitle(7, item(listOf(member)), null))
    }

    @Test
    fun characterForTitleFallsBackToStoredRating() {
        val blank = member.copy(characterEn = "")
        assertEquals(
            "Mr Darcy",
            ActorLogic.characterForTitle(7, item(listOf(blank)), existing()),
        )
        assertEquals("Mr Darcy", ActorLogic.characterForTitle(7, item(), existing()))
    }

    @Test
    fun characterForTitleBlankWhenUnknown() {
        assertEquals("", ActorLogic.characterForTitle(7, item(), null))
        val creatorOnly = item().copy(creators = listOf(member.copy(characterEn = "")))
        assertEquals("", ActorLogic.characterForTitle(7, creatorOnly, null))
    }

    @Test
    fun personCreditsCharacterParsingFields() {
        // parseResults feeds these fields through characterFields (099 section 2).
        assertEquals(
            "" to "Mr Darcy",
            ActorLogic.characterFields("", "", "Mr Darcy", ""),
        )
        assertEquals(
            "מר דארסי" to "Mr Darcy",
            ActorLogic.characterFields("מר דארסי", "", "Mr Darcy", ""),
        )
        assertEquals(
            "מר דארסי" to "",
            ActorLogic.characterFields("", "", "", "מר דארסי"),
        )
        val server = source("ServerClients.kt")
        assertTrue(server.contains("character = o.optString(\"character\")"))
        assertTrue(server.contains("characterHe = o.optString(\"characterHe\")"))
        assertTrue(server.contains("characterEn = characterEn"))
    }

    @Test
    fun searchResultCharacterDefaultsAndDisplay() {
        val bare = TmdbSearchResult(tmdbId = 1, type = TitleType.SERIES)
        assertEquals("", bare.displayCharacter)
        val withCharacter = bare.copy(characterEn = "Mr Darcy")
        assertEquals("Mr Darcy", withCharacter.displayCharacter)
        assertEquals(
            "מר דארסי",
            withCharacter.copy(characterHe = "מר דארסי").displayCharacter,
        )
        val details = source("Details.kt")
        assertTrue(details.contains("characterLine = ActorLogic.characterForTitle("))
        assertTrue(details.contains("result.displayCharacter"))
        assertTrue(source("Screens.kt").contains("characterLine: String? = null"))
    }

    // ---------------------------------------------------------- section 3

    @Test
    fun whatsappShareNeverIncludesPrivateNote() {
        assertFalse(WhatsappShare.text(item()).contains("הערה פרטית"))
        assertFalse(WhatsappShare.text(item(), "").contains("הערה פרטית"))
        assertFalse(WhatsappShare.text(item(), "   ").contains("💬"))
    }

    @Test
    fun whatsappShareIncludesTypedSentenceOnly() {
        val text = WhatsappShare.text(item(), "משפט שלי")
        assertTrue(text.contains("💬 «משפט שלי»"))
        assertFalse(text.contains("הערה פרטית"))
    }

    @Test
    fun whatsappDialogStartsWithEmptyPersonalLine() {
        val ui = source("UiCommon.kt")
        val dialog = ui.substringAfter("fun WhatsappShareDialog")
            .substringBefore("suspend fun shareToWhatsapp")
        assertTrue(dialog.contains("mutableStateOf(\"\")"))
        assertFalse(dialog.contains("mutableStateOf(item.notes)"))
    }

    // ---------------------------------------------------------- section 4

    @Test
    fun profileRatingOnlySaveKeepsStoredNote() {
        val saved = ActorLogic.profileRatingOnlySave(
            existing(), 7, "קולין פירת", "/colin.jpg", 8.5, 200,
        )
        assertEquals(8.5, saved.rating!!, 0.0)
        assertEquals("הערת שחקן", saved.note)
        assertEquals(existing().titles, saved.titles)
        assertEquals(200L, saved.updatedAt)
    }

    @Test
    fun profileNoteOnlySaveKeepsStoredRating() {
        val saved = ActorLogic.profileNoteOnlySave(
            existing(), 7, "קולין פירת", "/colin.jpg", "  הערה חדשה  ", 200,
        )
        assertEquals(8.0, saved.rating!!, 0.0)
        assertEquals("הערה חדשה", saved.note)
        assertEquals(existing().titles, saved.titles)
    }

    @Test
    fun profileSavesCreateDocumentWhenMissing() {
        val rated = ActorLogic.profileRatingOnlySave(null, 7, "קולין", null, 8.5, 200)
        assertEquals(8.5, rated.rating!!, 0.0)
        assertEquals("", rated.note)
        val noted = ActorLogic.profileNoteOnlySave(null, 7, "קולין", null, "הערה", 200)
        assertNull(noted.rating)
        assertEquals("הערה", noted.note)
    }

    @Test
    fun titleRatingOnlySaveKeepsStoredNotes() {
        val saved = ActorLogic.titleRatingOnlySave(existing(), item(), member, 8.5, 200)
        assertEquals(8.5, saved.rating!!, 0.0)
        assertEquals("הערת שחקן", saved.note)
        val entry = saved.titles.first { it.tmdbKey == "tv_1" }
        assertEquals(8.5, entry.rating!!, 0.0)
        assertEquals("הערה לכותר", entry.note)
        assertEquals("Mr Darcy", entry.characterEn)
        assertEquals("ראשי", entry.roleHe)
        assertEquals(200L, entry.updatedAt)
        // Other titles untouched.
        assertEquals("אחרת", saved.titles.first { it.tmdbKey == "tv_2" }.note)
    }

    @Test
    fun titleRatingClearKeepsActorLevelRating() {
        val saved = ActorLogic.titleRatingOnlySave(existing(), item(), member, null, 200)
        assertNull(saved.titles.first { it.tmdbKey == "tv_1" }.rating)
        assertEquals(8.0, saved.rating!!, 0.0)
        assertEquals("הערה לכותר", saved.titles.first { it.tmdbKey == "tv_1" }.note)
    }

    @Test
    fun titleNoteOnlySaveKeepsStoredRatings() {
        val saved = ActorLogic.titleNoteOnlySave(existing(), item(), member, "  חדשה  ", 200)
        assertEquals(8.0, saved.rating!!, 0.0)
        assertEquals("הערת שחקן", saved.note)
        val entry = saved.titles.first { it.tmdbKey == "tv_1" }
        assertEquals(8.0, entry.rating!!, 0.0)
        assertEquals("חדשה", entry.note)
        assertEquals("Mr Darcy", entry.characterEn)
    }

    @Test
    fun ratingSavesImmediatelyAndButtonSavesNote() {
        val details = source("Details.kt")
        assertTrue(details.contains("ActorLogic.profileRatingOnlySave("))
        assertTrue(details.contains("ActorLogic.titleRatingOnlySave("))
        assertTrue(details.contains("ActorLogic.profileNoteOnlySave("))
        assertTrue(details.contains("ActorLogic.titleNoteOnlySave("))
        assertEquals(2, details.split("PrimaryActionButton(\"שמור הערה\"").size - 1)
        assertFalse(details.contains("שמור ציון לשחקן"))
    }

    // ---------------------------------------------------------- version

    @Test
    fun version113AndSigningUnchanged() {
        val gradle = listOf(File("build.gradle.kts"), File("app/build.gradle.kts"))
            .firstOrNull { it.isFile && it.readText().contains("versionName") }
        assertTrue("app build.gradle.kts not found", gradle != null)
        val text = gradle!!.readText()
        assertTrue(text.contains("versionName = \"1.1.3\""))
        assertTrue(text.contains("versionCode = (System.getenv(\"GITHUB_RUN_NUMBER\")"))
        assertTrue(text.contains("keystore.properties"))
    }
}
