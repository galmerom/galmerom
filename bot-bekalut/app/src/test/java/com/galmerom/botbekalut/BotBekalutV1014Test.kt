package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatImage
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.GAL_OWNER_KEY
import com.galmerom.botbekalut.domain.KOREH_BOT_ID
import com.galmerom.botbekalut.domain.MOM_PICKS_COLLECTION
import com.galmerom.botbekalut.domain.MOM_PICK_STATUS_PENDING
import com.galmerom.botbekalut.domain.MOM_PICK_STATUS_SENT
import com.galmerom.botbekalut.domain.MomArticleLayoutKind
import com.galmerom.botbekalut.domain.MomMedia
import com.galmerom.botbekalut.domain.MomPickDoc
import com.galmerom.botbekalut.domain.MomPickMutation
import com.galmerom.botbekalut.domain.RINA_EMAIL
import com.galmerom.botbekalut.domain.SHAHAR_EMAIL
import com.galmerom.botbekalut.domain.extractArticleLinks
import com.galmerom.botbekalut.domain.momArticleLayout
import com.galmerom.botbekalut.domain.momButtonVisibleForEmail
import com.galmerom.botbekalut.domain.momMediaForArticle
import com.galmerom.botbekalut.domain.momPickDocId
import com.galmerom.botbekalut.domain.momPickMapKey
import com.galmerom.botbekalut.domain.momPickMutation
import com.galmerom.botbekalut.domain.momPickStatusesFromDocs
import com.galmerom.botbekalut.domain.momPickWriteFields
import com.galmerom.botbekalut.domain.nextMomPickStatus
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
 * 1.0.14 «לאמא» picks. The two digest samples are the real `koreh` message
 * bodies supplied with task 048 (`samples/msg_1530_2.md`,
 * `samples/news_1530_3.md`).
 */
class BotBekalutV1014Test {

    // 1. Visibility: Gal + koreh only

    @Test
    fun momButtonShownOnlyForGalAndKoreh() {
        // 1.0.15: strict explicit Gal-email check (see BotBekalutV1015Test).
        assertTrue(momButtonVisibleForEmail("energy2@gmail.com", KOREH_BOT_ID))
        assertFalse(momButtonVisibleForEmail(RINA_EMAIL, KOREH_BOT_ID))
        assertFalse(momButtonVisibleForEmail(SHAHAR_EMAIL, KOREH_BOT_ID))
        assertFalse(momButtonVisibleForEmail("rina.merom@gmail.com", "koreh"))
        assertFalse(momButtonVisibleForEmail("shxboxgames@gmail.com", "koreh"))
        for (botId in listOf("ilan", "analyst", "ayelet", "groki", "kore", "KOREH", "")) {
            assertFalse("bot $botId", momButtonVisibleForEmail("energy2@gmail.com", botId))
        }
        assertFalse(momButtonVisibleForEmail(null, KOREH_BOT_ID))
        assertFalse(momButtonVisibleForEmail("energy2@gmail.com", null))
    }

    // 2. Article segmentation on the supplied samples

    @Test
    fun sampleMsg1530SplitsPerBulletWithSource() {
        val layout = momArticleLayout(SAMPLE_MSG_1530_2)
        assertEquals(MomArticleLayoutKind.BulletDigest, layout.kind)
        assertEquals(
            listOf("bullet_0", "bullet_1", "bullet_2", "bullet_3"),
            layout.articles.map { it.itemKey },
        )
        assertEquals(
            listOf("לבנון", "דרום סוריה", "טורקיה", "קטר"),
            layout.articles.map { it.title },
        )
        // The bold source line is the section label, not an article.
        assertTrue(layout.articles.all { it.source == "חננאל" })
        assertTrue(layout.articles.none { it.text.startsWith("חננאל") })
        assertEquals(
            listOf("https://t.me/b3976a/27473"),
            layout.articles[0].links,
        )
        assertTrue(layout.articles[0].text.contains("נביה ברי"))
        assertTrue(layout.articles[0].text.contains("https://t.me/b3976a/27473"))
        assertFalse(layout.articles[0].text.contains("•"))
        // 1.0.15 regression: anchors unchanged from 1.0.14 (one paragraph
        // block per bullet, no list items).
        assertEquals(listOf(0, 1, 2, 3), layout.articles.map { it.startBlockIndex })
        assertEquals(listOf(1, 2, 3, 4), layout.articles.map { it.endBlockIndex })
        assertTrue(layout.articles.all { it.bulletItemIndex == null })
        assertTrue(layout.articles.all { it.endBulletItemIndex == null })
    }

    @Test
    fun sampleNews1530SplitsPerBulletAcrossSectionsWithDetails() {
        val layout = momArticleLayout(SAMPLE_NEWS_1530_3)
        assertEquals(MomArticleLayoutKind.BulletDigest, layout.kind)
        assertEquals(6, layout.articles.size)
        assertEquals(
            (0..5).map { "bullet_$it" },
            layout.articles.map { it.itemKey },
        )
        assertEquals(
            listOf(
                "חניה לגמלאים",
                "משאיות כבדות",
                "בנייה בחיפה",
                "ואדי אל־נעם",
                "תקציבי החברה הערבית",
                "בית הקברות של עז א־דין אל־קסאם בחיפה",
            ),
            layout.articles.map { it.title },
        )
        assertEquals(
            listOf(
                "כלבו חיפה", "כלבו חיפה", "כלבו חיפה",
                "התקשורת הערבית בישראל", "התקשורת הערבית בישראל",
                "התקשורת הערבית בישראל",
            ),
            layout.articles.map { it.source },
        )
        // :::details expansions attach to the preceding bullet (bullets 3-5).
        assertTrue(layout.articles[3].text.contains("הצעד החדש בא אחרי מבצע רחב"))
        assertTrue(layout.articles[4].text.contains("402.5 מיליון שקל"))
        assertTrue(layout.articles[5].text.contains("בלד א־שייח"))
        assertFalse(layout.articles[2].text.contains("הרחבה"))
        assertEquals(
            listOf("https://www.colbonews.co.il/the-skewer/219054/"),
            layout.articles[0].links,
        )
        assertTrue(layout.articles[3].links.single().startsWith("https://www.arab48.com/"))
        // Keys are stable across re-segmentation, and offsets shift them.
        assertEquals(
            layout.articles.map { it.itemKey },
            momArticleLayout(SAMPLE_NEWS_1530_3).articles.map { it.itemKey },
        )
        assertEquals(
            "bullet_6",
            momArticleLayout(SAMPLE_NEWS_1530_3, bulletOffset = 6).articles.first().itemKey,
        )
        // 1.0.15 regression: anchors unchanged from 1.0.14; bullets 3-5 end
        // after their :::details block.
        assertEquals(
            listOf(0, 1, 2, 3, 5, 7),
            layout.articles.map { it.startBlockIndex },
        )
        assertEquals(
            listOf(1, 2, 3, 5, 7, 9),
            layout.articles.map { it.endBlockIndex },
        )
        assertTrue(layout.articles.all { it.bulletItemIndex == null })
        assertTrue(layout.articles.all { it.endBulletItemIndex == null })
    }

    @Test
    fun boldTitleItemsAndWholeMessageSegmentation() {
        val items = momArticleLayout(
            "**כותרת ראשונה**\nגוף ראשון [לכתבה](https://example.com/a)\n\n" +
                "**כותרת שנייה**\nגוף שני",
        )
        assertEquals(MomArticleLayoutKind.PerItem, items.kind)
        assertEquals(listOf("item_0", "item_1"), items.articles.map { it.itemKey })
        assertEquals(listOf("כותרת ראשונה", "כותרת שנייה"), items.articles.map { it.title })
        assertEquals(listOf("https://example.com/a"), items.articles[0].links)

        val whole = momArticleLayout("ידיעה אחת קצרה בלי כותרות ובלי בולטים.")
        assertEquals(MomArticleLayoutKind.WholeMessage, whole.kind)
        assertEquals("msg", whole.articles.single().itemKey)
        assertEquals("", whole.articles.single().title)
        assertEquals("ידיעה אחת קצרה בלי כותרות ובלי בולטים.", whole.articles.single().text)
    }

    @Test
    fun articleLinksAreOrderedAndDeduped() {
        assertEquals(
            listOf("https://example.com/a", "https://example.com/b"),
            extractArticleLinks(
                "ראה https://example.com/a וגם (https://example.com/b) ושוב https://example.com/a.",
            ),
        )
    }

    // 3. Toggle / mutation logic

    @Test
    fun momPickToggleWriteDeleteAndSent() {
        assertEquals(MomPickMutation.WritePending(false), momPickMutation(null))
        assertEquals(MomPickMutation.WritePending(false), momPickMutation("unknown"))
        assertEquals(MomPickMutation.Delete, momPickMutation(MOM_PICK_STATUS_PENDING))
        assertEquals(MomPickMutation.AlreadySent, momPickMutation(MOM_PICK_STATUS_SENT))
        assertEquals(MOM_PICK_STATUS_PENDING, nextMomPickStatus(null))
        assertNull(nextMomPickStatus(MOM_PICK_STATUS_PENDING))
        assertEquals(MOM_PICK_STATUS_SENT, nextMomPickStatus(MOM_PICK_STATUS_SENT))
    }

    // 4. Document id and written fields

    @Test
    fun momPickDocIdAndWriteFields() {
        assertEquals("bb_mom_picks", MOM_PICKS_COLLECTION)
        assertEquals("gal_msg1_bullet_3", momPickDocId("gal", "msg1", "bullet_3"))
        val article = momArticleLayout(SAMPLE_NEWS_1530_3).articles[3]
        val fields = momPickWriteFields(
            owner = GAL_OWNER_KEY,
            email = "energy2@gmail.com",
            botId = KOREH_BOT_ID,
            botName = "קורא",
            messageId = "msg1",
            article = article,
            media = listOf(
                MomMedia(type = "image", url = "https://example.com/i.jpg", alt = "תמונה"),
                MomMedia(type = "video", url = "https://example.com/v.mp4"),
            ),
            publishedAtMillis = 1_700_000_000_000L,
        )
        assertEquals("gal", fields["owner"])
        assertEquals("energy2@gmail.com", fields["email"])
        assertEquals("koreh", fields["bot_id"])
        assertEquals("קורא", fields["bot_name"])
        assertEquals("msg1", fields["message_id"])
        assertEquals("bullet_3", fields["item_key"])
        assertEquals("ואדי אל־נעם", fields["title"])
        assertEquals(article.text, fields["text"])
        assertEquals(article.links, fields["links"])
        assertEquals("התקשורת הערבית בישראל", fields["source"])
        assertEquals(1_700_000_000_000L, fields["published_at"])
        assertEquals(MOM_PICK_STATUS_PENDING, fields["status"])
        @Suppress("UNCHECKED_CAST")
        val media = fields["media"] as List<Map<String, String>>
        assertEquals(
            mapOf("type" to "image", "url" to "https://example.com/i.jpg", "alt" to "תמונה"),
            media[0],
        )
        // alt is omitted when blank.
        assertEquals(mapOf("type" to "video", "url" to "https://example.com/v.mp4"), media[1])
        // created_at is a server timestamp added by the repository, not here.
        assertFalse(fields.containsKey("created_at"))
    }

    @Test
    fun wholeMessageMediaComesFromMessageAttachments() {
        val message = ChatMessage(
            id = "m1",
            botId = KOREH_BOT_ID,
            publishedAt = 1L,
            content = "ידיעה אחת",
            images = listOf(ChatImage(url = "https://example.com/i.jpg", alt = "תמונה")),
            videos = listOf(ChatVideo(url = "https://example.com/v.mp4", name = "סרטון")),
        )
        val whole = momArticleLayout(message.content).articles.single()
        assertEquals(
            listOf(
                MomMedia("image", "https://example.com/i.jpg", "תמונה"),
                // 1.0.22: a video's name is its own field (stored as `name`),
                // no longer the image `alt`.
                MomMedia("video", "https://example.com/v.mp4", name = "סרטון"),
            ),
            momMediaForArticle(message, whole),
        )
        // A per-bullet pick does not repeat message-level media.
        val bullet = momArticleLayout(SAMPLE_MSG_1530_2).articles.first()
        assertEquals(emptyList<MomMedia>(), momMediaForArticle(message, bullet))
    }

    // 5. Persistence: loaded documents → UI state

    @Test
    fun loadedMomPicksMapToUiState() {
        val statuses = momPickStatusesFromDocs(
            listOf(
                MomPickDoc("m1", "bullet_0", "pending"),
                MomPickDoc("m1", "bullet_1", "sent"),
                MomPickDoc("m2", "msg", " pending "),
                MomPickDoc("", "bullet_0", "pending"),
                MomPickDoc("m3", null, "pending"),
                MomPickDoc("m4", "item_0", "archived"),
                MomPickDoc("m5", "item_1", null),
            ),
        )
        assertEquals(
            mapOf(
                momPickMapKey("m1", "bullet_0") to MOM_PICK_STATUS_PENDING,
                momPickMapKey("m1", "bullet_1") to MOM_PICK_STATUS_SENT,
                momPickMapKey("m2", "msg") to MOM_PICK_STATUS_PENDING,
            ),
            statuses,
        )
        assertEquals(emptyMap<String, String>(), momPickStatusesFromDocs(emptyList()))
    }

    // 6. Firestore rules + version + wiring

    @Test
    fun firestoreRulesContainMomPicksOwnerOnlyRule() {
        val rules = repoFile("firestore.rules")
        assertTrue(rules.contains("match /bb_mom_picks/{id}"))
        assertTrue(rules.contains("allow read, create, update, delete: if isGalOwner();"))
        assertTrue(rules.contains("request.auth.token.email == 'energy2@gmail.com'"))
        assertTrue(rules.contains("request.auth.token.email_verified == true"))
        // Other rules are unchanged.
        assertTrue(rules.contains("match /bb_feedback/{id}"))
        assertTrue(rules.contains("allow read, write: if isAllowedUser();"))
    }

    @Test
    fun schemaDocumentsMomPicks() {
        val schema = repoFile("SCHEMA.md")
        assertTrue(schema.contains("bb_mom_picks"))
        assertTrue(schema.contains("sent_at"))
        assertTrue(schema.contains("bullet_<n>"))
    }

    @Test
    fun versionIs1014() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 30"))
        assertTrue(gradle.contains("versionName = \"1.1.6\""))
    }

    @Test
    fun momButtonWiringFeedAndReadLater() {
        val button = mainSource("com/galmerom/botbekalut/ui/MomPickButton.kt")
        assertTrue(button.contains("לאמא"))
        assertTrue(button.contains("✓ לאמא"))
        assertTrue(button.contains("56.dp"))
        assertTrue(button.contains("primaryContainer"))
        assertTrue(button.contains("contentDescription"))
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("momAllowed && message.botId == KOREH_BOT_ID"))
        assertTrue(chat.contains("MomPickButton("))
        val readLater = mainSource("com/galmerom/botbekalut/ui/ReadLaterScreen.kt")
        assertTrue(readLater.contains("onToggleMomPick"))
        val viewModel = mainSource("com/galmerom/botbekalut/BotBekalutViewModel.kt")
        assertTrue(viewModel.contains("fun toggleMomPick"))
        assertTrue(viewModel.contains("fun reloadMomPicks"))
        assertTrue(viewModel.contains("כבר נשלח"))
        val repo = mainSource("com/galmerom/botbekalut/data/FirestoreRepository.kt")
        assertTrue(repo.contains("MOM_PICKS_COLLECTION"))
        assertTrue(repo.contains("whereEqualTo(\"owner\", GAL_OWNER_KEY)"))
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

    private companion object {
        // samples/msg_1530_2.md, verbatim.
        val SAMPLE_MSG_1530_2 = """**{כחול}חננאל{/כחול}**
• **לבנון:** לפי דיווח של ערוץ "ביירות טיים", חיזבאללה ואיראן מגבירים את הלחץ על יו"ר הפרלמנט נביה ברי ותנועת אמל, אחרי שברי נטה לאחרונה לנייטרליות ולתמיכה במדינה. חיזבאללה מנסה למשוך פעילי אמל בכסף, ודורש מברי להחרים ישיבות ממשלה תחת איום לפצל את אמל. טהראן מאיימת לנתק את המימון של ברי. [לפוסט](https://t.me/b3976a/27473)

• **דרום סוריה:** בתיעודים מהחוראן נראים עשרות ילדים ובני נוער צועדים וקוראים "ח'יבר ח'יבר יא יהוד", ובתיעוד נוסף נערים דורכים על דגלי ישראל ושורפים אותם. הפוסט מתאר הקצנה שהולכת ומונחלת לבני הנוער בדרום סוריה. [לפוסט](https://t.me/b3976a/27478)

• **טורקיה:** חברת "בייקאר" צפויה למסור היום לחיל האוויר הטורקי שני מטוסי קרב לא מאוישים נוספים מדגם Kızılelma, ואם המסירה תושלם יגיע מספר הכלים המבצעיים ל־==5==. החברה מציבה יעד ייצור של 100 מטוסים בשנה, ויש הסכם מסגרת עם אינדונזיה לרכישת 12 כלים, עם אופציה ל־48 נוספים, החל מ־2028. [לפוסט](https://t.me/b3976a/27480)

• **קטר:** במצעד היום הלאומי בדוחא הוצגו לראשונה רחפני יירוט קומפקטיים, שמשוגרים ממתקן על הכתף ומיועדים להפלת רחפנים וכטב"מים בטווח קצר. [לפוסט](https://t.me/b3976a/27481)"""

        // samples/news_1530_3.md, verbatim.
        val SAMPLE_NEWS_1530_3 = """**{כחול}כלבו חיפה{/כחול}**
• **חניה לגמלאים:** כשלושה שבועות אחרי שעיריית חיפה הודיעה שתפסיק מ־1 בינואר את הפטור מתשלום על חניה בכחול־לבן לגמלאים וליקירי העיר, משרד התחבורה פרסם תזכיר חוק שמציע לדחות בחצי שנה את רפורמת החניה הארצית. [לכתבה](https://www.colbonews.co.il/the-skewer/219054/)

• **משאיות כבדות:** מ־1 בינואר תיאסר ברחבי חיפה חניית משאיות במשקל של 10 טון ומעלה בשעות הערב והלילה. העירייה מקדמת במקביל הכשרה של שבעה מתחמי חניה ייעודיים למשאיות. [לכתבה](https://www.colbonews.co.il/haifa-news/219074/)

• **בנייה בחיפה:** התחלות הבנייה בחיפה זינקו ב־==153%==, ובשנה האחרונה החלה בעיר בנייתן של 3,970 דירות, בזמן שבארץ נרשמה ירידה של 7.5%. בקרית אתא נרשמה ירידה של 18.7%. [לכתבה](https://www.colbonews.co.il/real-estate-arena/219060/)

**{כחול}התקשורת הערבית בישראל{/כחול}**
• **ואדי אל־נעם:** מפקחי רשות מקרקעי ישראל הדביקו בתחילת השבוע עשרות צווי הריסה ופינוי על בתים מאוכלסים בכפר הבדואי ואדי אל־נעם בנגב. התושבים חוששים ממערכה מחודשת של הריסות, כחודש אחרי שחולקו בכפר צווים לכ־400 בתים. [לכתבה](https://www.arab48.com/محليات/أخبار-محلية/2026/12/22/تجدد-أوامر-الهدم-في-وادي-النعم-يهدد-مئات-العائلات-بالتهجير)
:::details הרחבה
הצעד החדש בא אחרי מבצע רחב בכפר לפני כחודש, ערב הבחירות לכנסת, שבו נכנסו לכפר כוחות משטרה מתוגברים עם מפקחי רשות מקרקעי ישראל וועדות התכנון והבנייה, וחילקו צווי הריסה ופינוי לכ־400 בתים.
לפי הכתבה, אין פתרונות תכנון שמבטיחים לתושבים את הזכות לדיור וליציבות, והתושבים חוששים מחזרה של מדיניות ההריסות שהחריפה בתקופת ממשלת הימין הקודמת.
התושבים, ששיעור ההצבעה שלהם בבחירות האחרונות עבר 80%, כעסו על חידוש המבצע, אחרי שקיוו שהשינוי הפוליטי יביא לעצירת איומי ההריסה ולפתרונות תכנון ודיור.
ואדי אל־נעם הוא מהיישובים הבדואיים הגדולים בנגב, והוא הוכר רשמית לפני כעשור, אבל תושביו עדיין מתמודדים עם בעיות תכנון, דיור ותשתיות.
במקביל התכנסה המועצה האזורית של הכפרים הלא מוכרים בנגב עם נציגי הוועדים העממיים וההנהגה הפוליטית, כדי לתאם צעדים נגד ההריסות וצווי הפינוי.
:::

• **תקציבי החברה הערבית:** הרשימה המשותפת הודיעה שהממשלה אישרה פה אחד להחזיר ==522.5 מיליון שקל== לתוכנית הפיתוח הכלכלי של החברה הערבית (תוכנית 550), אחרי שהסכום קוצץ בעבר. [לכתבה](https://www.arab48.com/محليات/سياسة/2026/12/22/المشتركة-استعادة-نحو-نصف-مليار-شيكل-لتطوير-مجتمعنا-العربي-ثمرة-العمل-الوحدوي-وتضافر-الجهود-السياسية)
:::details הרחבה
לפי המשותפת, הכסף חולק כך: 402.5 מיליון שקל לרשויות המקומיות ולמועצות האזוריות שנכללות בתוכנית, 20 מיליון שקל להקמת מרכז לבריאות הנפש בבית החולים האנגלי בנצרת, ו־100 מיליון שקל לסעיפים אחרים בתוכנית.
המשותפת רואה בהחזרת התקציבים הישג של עבודה משותפת ולחץ פוליטי ופרלמנטרי, יחד עם ועד ראשי הרשויות המקומיות הערביות, ומדגישה שהכסף הוא זכות של החברה הערבית ולא חסד של הממשלה.
הצעד בא אחרי שני דיונים של הוועדה לשוויון חברתי וכלכלי בכנסת, בראשות יו"ר המשותפת פרופ' יוסף ג'בארין, בתחילת החודש, בהשתתפות ראשי רשויות ומומחים.
אחרי הדיונים הועברו המלצות הוועדה ללשכת ראש הממשלה, ובמקביל נעשו מגעים עם גורמים בממשלה כדי ללחוץ להחזיר את התקציבים.
המשותפת הודיעה שתמשיך לפעול להחזרת כל המשאבים שקוצצו, ולקידום תוכנית חומש חדשה לשנים 2027 עד 2031.
לפי האתר, התקציבים שקוצצו מהחברה הערבית הועברו למימון השב"כ והמשטרה.
:::

• **בית הקברות של עז א־דין אל־קסאם בחיפה:** הממונה על הווקף בחיפה מאשים חברה ישראלית בעבודות חישוף ובהקמת גדר סביב בית הקברות של השייח' עז א־דין אל־קסאם בנשר, בניגוד להחלטת בית משפט השלום ובלי רישיונות. [לכתבה](https://www.arab48.com/محليات/أخبار-محلية/2026/12/22/اعتداء-على-مقبرة-القسام)
:::details הרחבה
לפי הודעת הווקף, העבודות החלו בשעות הבוקר, וכוחות משטרה היו במקום.
עורכת הדין סמר קדחה פנתה לקצין המשטרה באתר וניסתה לעצור את העבודות ולהסביר את ההחלטה של בית המשפט, אבל העבודות לא הופסקו.
הווקף מתכוון לפנות שוב לבית המשפט כדי לקבל צו שימנע את המשך העבודות.
בית הקברות נמצא בנשר, שנבנתה על חורבות הכפר בלד א־שייח' שממזרח לחיפה, ובו קבורים אל־קסאם וכמה מחבריו שנהרגו בנובמבר 1935 בקרב עם הכוחות הבריטיים ליד יעבד.
לפי הכתבה, בית הקברות מתמודד כבר עשרות שנים עם ניסיונות להפקיע חלקים מאדמתו, ויש סכסוך משפטי עם חברות ישראליות שטוענות לבעלות על חלקים ממנו.
:::"""
    }
}
