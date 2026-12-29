package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.KOREH_BOT_ID
import com.galmerom.botbekalut.domain.MomArticleLayoutKind
import com.galmerom.botbekalut.domain.RINA_EMAIL
import com.galmerom.botbekalut.domain.SHAHAR_EMAIL
import com.galmerom.botbekalut.domain.isGalEmail
import com.galmerom.botbekalut.domain.momArticleLayout
import com.galmerom.botbekalut.domain.momButtonVisibleForEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * 1.0.15: sub-bullet article rows, week percent on the empty feed, and the
 * strict Gal-only «לאמא» check. The two supplied digest samples keep their
 * 1.0.14 counts, keys and anchors (asserted in BotBekalutV1014Test, which
 * embeds them verbatim).
 */
class BotBekalutV1015Test {

    // Item 1: sub-bullets belong to the parent article

    @Test
    fun topLevelBulletWithSubBulletsIsOneArticleAnchoredAtLastSubBullet() {
        val layout = momArticleLayout(
            "**מקור**\n" +
                "- **ראשון:** גוף ראשון\n" +
                "  - תת ראשון\n" +
                "  - תת שני [לכתבה](https://example.com/sub)\n" +
                "- **שני:** גוף שני",
        )
        assertEquals(MomArticleLayoutKind.BulletDigest, layout.kind)
        assertEquals(listOf("bullet_0", "bullet_1"), layout.articles.map { it.itemKey })
        assertEquals(listOf("ראשון", "שני"), layout.articles.map { it.title })
        assertTrue(layout.articles.all { it.source == "מקור" })
        val first = layout.articles[0]
        // Anchor at the last sub-bullet (item 2), not after the opening line.
        assertEquals(0, first.bulletItemIndex)
        assertEquals(2, first.endBulletItemIndex)
        assertEquals(first.startBlockIndex + 1, first.endBlockIndex)
        // Full text (what «לאמא» and the thumbs store) includes sub-bullets.
        assertTrue(first.text.contains("גוף ראשון"))
        assertTrue(first.text.contains("תת ראשון"))
        assertTrue(first.text.contains("תת שני"))
        assertEquals(listOf("https://example.com/sub"), first.links)
        val second = layout.articles[1]
        assertEquals(3, second.bulletItemIndex)
        assertEquals(3, second.endBulletItemIndex)
        assertFalse(second.text.contains("תת"))
    }

    @Test
    fun subBulletsAndTrailingLinkParagraphAnchorAfterTheLink() {
        val layout = momArticleLayout(
            "**מקור**\n" +
                "- **ראשון:** גוף\n" +
                "  - תת אחד\n" +
                "[לפוסט](https://example.com/post)\n" +
                "\n" +
                "- **שני:** גוף שני",
        )
        assertEquals(2, layout.articles.size)
        val first = layout.articles[0]
        // Blocks: source paragraph, list, trailing-link paragraph, list.
        assertEquals(1, first.startBlockIndex)
        assertEquals(3, first.endBlockIndex)
        assertEquals(1, first.endBulletItemIndex)
        assertTrue(first.text.contains("תת אחד"))
        assertTrue(first.text.contains("לפוסט"))
        assertEquals(listOf("https://example.com/post"), first.links)
        assertEquals("bullet_1", layout.articles[1].itemKey)
        assertEquals(3, layout.articles[1].startBlockIndex)
    }

    @Test
    fun trailingLinkLineAfterParagraphBulletBelongsToIt() {
        val layout = momArticleLayout(
            "**מקור**\n" +
                "• **ראשון:** גוף\n" +
                "[לפוסט](https://example.com/a)\n" +
                "\n" +
                "• **שני:** גוף שני",
        )
        assertEquals(2, layout.articles.size)
        assertEquals(listOf("https://example.com/a"), layout.articles[0].links)
        assertTrue(layout.articles[0].text.contains("לפוסט"))
        assertEquals(emptyList<String>(), layout.articles[1].links)
    }

    @Test
    fun linkOnlyListItemIsTrailingLinkNotAnArticle() {
        val layout = momArticleLayout(
            "- **ראשון:** גוף\n" +
                "  - תת אחד\n" +
                "- [לפוסט](https://example.com/b)\n" +
                "- **שני:** גוף שני",
        )
        assertEquals(listOf("bullet_0", "bullet_1"), layout.articles.map { it.itemKey })
        val first = layout.articles[0]
        assertEquals(2, first.endBulletItemIndex)
        assertEquals(listOf("https://example.com/b"), first.links)
        assertTrue(first.text.contains("תת אחד"))
        assertEquals(3, layout.articles[1].bulletItemIndex)
    }

    @Test
    fun mixedListKeysStaySequentialPerTopLevelArticle() {
        val layout = momArticleLayout(
            "- **רגיל:** גוף\n" +
                "- **עם תת:** גוף\n" +
                "  - תת א\n" +
                "    - תת עמוק\n" +
                "  - תת ב\n" +
                "- **אחרון:** גוף",
            bulletOffset = 5,
        )
        assertEquals(
            listOf("bullet_5", "bullet_6", "bullet_7"),
            layout.articles.map { it.itemKey },
        )
        // The plain bullet keeps its row directly below itself.
        assertEquals(0, layout.articles[0].bulletItemIndex)
        assertEquals(0, layout.articles[0].endBulletItemIndex)
        // Sub-bullets (including the deeper one) consume no key.
        assertEquals(1, layout.articles[1].bulletItemIndex)
        assertEquals(4, layout.articles[1].endBulletItemIndex)
        assertTrue(layout.articles[1].text.contains("תת עמוק"))
        assertEquals(5, layout.articles[2].bulletItemIndex)
        assertEquals(5, layout.articles[2].endBulletItemIndex)
    }

    @Test
    fun paragraphBulletWithIndentedListSubBullets() {
        val layout = momArticleLayout(
            "**מקור**\n" +
                "• **ראשון:** גוף ראשון\n" +
                "  - תת אחד\n" +
                "  - תת שני\n" +
                "• **שני:** גוף שני",
        )
        assertEquals(listOf("bullet_0", "bullet_1"), layout.articles.map { it.itemKey })
        val first = layout.articles[0]
        assertNull(first.bulletItemIndex)
        assertEquals(1, first.endBulletItemIndex)
        // Blocks: source+bullet paragraph, sub-bullet list, bullet paragraph.
        assertEquals(0, first.startBlockIndex)
        assertEquals(2, first.endBlockIndex)
        assertTrue(first.text.contains("תת אחד"))
        assertTrue(first.text.contains("תת שני"))
        assertEquals(2, layout.articles[1].startBlockIndex)
        assertFalse(layout.articles[1].text.contains("תת"))
    }

    @Test
    fun paragraphBulletWithOneSpaceIndentedListSubBullets() {
        // A one-space indent parses as level 0; relative to the `•` parent
        // these items are still its sub-bullets, not articles of their own.
        val layout = momArticleLayout(
            "• **ראשון:** גוף\n" +
                " - תת אחד\n" +
                " - תת שני\n" +
                "\n" +
                "• **שני:** גוף שני",
        )
        assertEquals(listOf("bullet_0", "bullet_1"), layout.articles.map { it.itemKey })
        assertEquals(1, layout.articles[0].endBulletItemIndex)
        assertTrue(layout.articles[0].text.contains("תת אחד"))
        assertTrue(layout.articles[0].text.contains("תת שני"))
    }

    @Test
    fun paragraphBulletSubListTrailingLinkAndDetailsChain() {
        val layout = momArticleLayout(
            "• **ראשון:** גוף\n" +
                "  - תת אחד\n" +
                "[לפוסט](https://example.com/c)\n" +
                ":::details הרחבה\n" +
                "גוף ההרחבה\n" +
                ":::\n" +
                "\n" +
                "• **שני:** גוף שני",
        )
        assertEquals(2, layout.articles.size)
        val first = layout.articles[0]
        // Blocks: bullet, sub-list, link, details, bullet.
        assertEquals(0, first.startBlockIndex)
        assertEquals(4, first.endBlockIndex)
        assertTrue(first.text.contains("תת אחד"))
        assertTrue(first.text.contains("גוף ההרחבה"))
        assertEquals(listOf("https://example.com/c"), first.links)
    }

    @Test
    fun detailsAfterSubBulletsBelongToParentArticle() {
        val layout = momArticleLayout(
            "- **ראשון:** גוף\n" +
                "  - תת אחד\n" +
                ":::details הרחבה\n" +
                "גוף ההרחבה\n" +
                ":::\n" +
                "- **שני:** גוף שני",
        )
        assertEquals(2, layout.articles.size)
        val first = layout.articles[0]
        assertEquals(0, first.startBlockIndex)
        assertEquals(2, first.endBlockIndex)
        assertEquals(1, first.endBulletItemIndex)
        assertTrue(first.text.contains("תת אחד"))
        assertTrue(first.text.contains("גוף ההרחבה"))
    }

    @Test
    fun indentedContinuationLinesBelongToParentArticle() {
        val inList = momArticleLayout(
            "- **ראשון:** גוף\n" +
                "  המשך של הראשון\n" +
                "  - תת אחד\n" +
                "- **שני:** גוף שני",
        )
        assertEquals(2, inList.articles.size)
        assertTrue(inList.articles[0].text.contains("המשך של הראשון"))
        assertEquals(1, inList.articles[0].endBulletItemIndex)

        val inParagraph = momArticleLayout(
            "**מקור א**\n" +
                "• **ראשון:** גוף\n" +
                "  המשך מוזח\n" +
                "[לפוסט](https://example.com/a)\n" +
                "\n" +
                "**מקור ב**\n" +
                "• **שני:** גוף\n" +
                "[לפוסט](https://example.com/b)",
        )
        assertEquals(2, inParagraph.articles.size)
        assertEquals("מקור א", inParagraph.articles[0].source)
        assertTrue(inParagraph.articles[0].text.contains("המשך מוזח"))
        assertEquals(listOf("https://example.com/a"), inParagraph.articles[0].links)
        // The bold source line ends the first article and labels the second.
        assertEquals("מקור ב", inParagraph.articles[1].source)
        assertEquals(listOf("https://example.com/b"), inParagraph.articles[1].links)
        assertFalse(inParagraph.articles[1].text.contains("המשך מוזח"))
    }

    @Test
    fun plainParagraphAndOrphanSubBulletsDoNotAttachOrConsumeKeys() {
        val layout = momArticleLayout(
            "• **ראשון:** גוף\n" +
                "\n" +
                "פסקה רגילה [קישור](https://example.com/no)\n" +
                "\n" +
                "• **שני:** גוף שני",
        )
        assertEquals(2, layout.articles.size)
        assertFalse(layout.articles[0].text.contains("פסקה רגילה"))
        assertEquals(emptyList<String>(), layout.articles[0].links)
        assertEquals(1, layout.articles[0].endBlockIndex)

        val orphan = momArticleLayout(
            "  - תת יתום\n" +
                "- **ראשון:** גוף\n" +
                "- **שני:** גוף שני",
        )
        assertEquals(listOf("bullet_0", "bullet_1"), orphan.articles.map { it.itemKey })
        assertFalse(orphan.articles[0].text.contains("יתום"))
    }

    @Test
    fun actionRowAnchorsAtArticleEndInMessageView() {
        // Task 084 moved the per-article row placement out of MessageView.kt
        // into the pure mapping in domain/ArticleSegmentRows.kt; the rule
        // itself is unchanged: a sub-bullet article's action row anchors at
        // the end of its article (its last sub-bullet), and MessageView only
        // draws the mapped row at that anchor.
        val rows = mainSource("com/galmerom/botbekalut/domain/ArticleSegmentRows.kt")
        assertTrue(
            rows.contains("article.endBulletItemIndex ?: article.bulletItemIndex"),
        )
        assertTrue(
            rows.contains("article.endBlockIndex == article.startBlockIndex + 1"),
        )
        val view = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        assertTrue(view.contains("anchorBulletItemIndex == itemIndex"))
    }

    // Item 2: week percent chip on the empty feed

    @Test
    fun weekPercentChipShowsOnEmptyFeedBeforeSearch() {
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        // Two call sites: the empty-feed row and the non-empty row.
        assertEquals(2, chat.split("WeekPercentChip()").size - 1)
        val emptyRow = chat.indexOf("אין הודעות ב-24 השעות האחרונות")
        assertTrue(emptyRow > 0)
        val beforeEmptyText = chat.substring(0, emptyRow)
        assertTrue(
            beforeEmptyText.endsWith(
                "Spacer(Modifier.weight(1f))\n" +
                    "                WeekPercentChip()\n" +
                    "                SearchIconButton(onOpenSearch)\n" +
                    "            }\n" +
                    "            PullToRefreshBox(\n" +
                    "                isRefreshing = state.refreshing,\n" +
                    "                onRefresh = {\n" +
                    "                    if (shouldTriggerScrollResync(ScrollResyncTrigger.PullToRefresh)) {\n" +
                    "                        onScrollResync(ScrollResyncTrigger.PullToRefresh)\n" +
                    "                    }\n" +
                    "                    onRefresh()\n" +
                    "                },\n" +
                    "                modifier = Modifier.fillMaxSize(),\n" +
                    "            ) {\n" +
                    "                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {\n" +
                    "                    Column(\n" +
                    "                        horizontalAlignment = Alignment.CenterHorizontally,\n" +
                    "                        modifier = Modifier.padding(24.dp),\n" +
                    "                    ) {\n" +
                    "                        Text(\n" +
                    "                            \"",
            ),
        )
    }

    // Item 3: strict explicit Gal-only check

    @Test
    fun momButtonStrictGalEmailOnly() {
        assertTrue(isGalEmail("energy2@gmail.com"))
        assertTrue(isGalEmail("  energy2@gmail.com  "))
        assertTrue(isGalEmail("energy2@gmail.com"))
        assertTrue(momButtonVisibleForEmail("energy2@gmail.com", KOREH_BOT_ID))
        assertTrue(momButtonVisibleForEmail("  energy2@gmail.com ", "koreh"))

        assertFalse(isGalEmail(null))
        assertFalse(isGalEmail(""))
        assertFalse(isGalEmail("   "))
        assertFalse(isGalEmail("someone@example.com"))
        assertFalse(isGalEmail(RINA_EMAIL))
        assertFalse(isGalEmail(SHAHAR_EMAIL))

        for (email in listOf<String?>(
            null, "", "   ", "someone@example.com", RINA_EMAIL, SHAHAR_EMAIL,
            "rina.merom@gmail.com", "shxboxgames@gmail.com",
        )) {
            assertFalse("email $email", momButtonVisibleForEmail(email, KOREH_BOT_ID))
        }
        for (botId in listOf<String?>("ilan", "analyst", "ayelet", "groki", "kore", "KOREH", "", null)) {
            assertFalse("bot $botId", momButtonVisibleForEmail("energy2@gmail.com", botId))
        }
    }

    @Test
    fun strictGalCheckWiringFeedReadLaterAndViewModel() {
        val app = mainSource("com/galmerom/botbekalut/ui/BotBekalutApp.kt")
        // Feed and «לקריאה מאוחרת» both get the strict flag from the email.
        assertEquals(
            2,
            app.split("momAllowed = isGalEmail((state.gate as? Gate.Ready)?.email)")
                .size - 1,
        )
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("momAllowed && message.botId == KOREH_BOT_ID"))
        assertFalse(chat.contains("momButtonVisible(ownerKey"))
        val readLater = mainSource("com/galmerom/botbekalut/ui/ReadLaterScreen.kt")
        assertTrue(readLater.contains("momAllowed = momAllowed"))
        val viewModel = mainSource("com/galmerom/botbekalut/BotBekalutViewModel.kt")
        assertTrue(viewModel.contains("momButtonVisibleForEmail(gate.email, message.botId)"))
        assertFalse(viewModel.contains("momButtonVisible(ownerKeyForEmail"))
        // ownerKeyForEmail itself is unchanged for owner filtering.
        val owner = mainSource("com/galmerom/botbekalut/domain/Owner.kt")
        assertTrue(owner.contains("fun ownerKeyForEmail(email: String?): String"))
    }

    @Test
    fun versionIs1015() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 25"))
        assertTrue(gradle.contains("versionName = \"1.1.1\""))
    }

    private fun mainSource(relative: String): String {
        val candidates = listOf(
            Paths.get("src/main/java", relative),
            Paths.get("app/src/main/java", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }

    private fun repoFile(relative: String): String {
        val candidates = listOf(
            Paths.get(relative),
            Paths.get("..", relative),
            Paths.get("bot-bekalut", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }
}
