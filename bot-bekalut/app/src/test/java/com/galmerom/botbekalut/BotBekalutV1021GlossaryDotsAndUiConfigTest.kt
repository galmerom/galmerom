package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.UiConfig
import com.galmerom.botbekalut.domain.chooseUiConfig
import com.galmerom.botbekalut.domain.decodeUiConfigCache
import com.galmerom.botbekalut.domain.encodeUiConfigCache
import com.galmerom.botbekalut.domain.normalizeHexColor
import com.galmerom.botbekalut.domain.parseHexColorOrNull
import com.galmerom.botbekalut.domain.parseUiConfig
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_BASELINE_OFFSET_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_DIAMETER_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_SPACING_DP
import com.galmerom.botbekalut.ui.GlossaryLineSpan
import com.galmerom.botbekalut.ui.glossaryDots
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
 * 1.0.21 (task 092): glossary dots doubled again (diameter 4.6dp, spacing
 * 10.5dp, offset 3.6dp), and the glossary sizing/colors/style plus the
 * scroll bubble placement are controllable from Firestore `config/ui`,
 * with a local cache and silent fallback to the built-in defaults.
 */
class BotBekalutV1021GlossaryDotsAndUiConfigTest {

    // ---- New defaults ----

    @Test
    fun doubledDotDefaultsAndUiConfigDefaults() {
        assertEquals(4.6f, GLOSSARY_DOT_DIAMETER_DP, 0.001f)
        assertEquals(10.5f, GLOSSARY_DOT_SPACING_DP, 0.001f)
        assertEquals(3.6f, GLOSSARY_DOT_BASELINE_OFFSET_DP, 0.001f)
        assertEquals(
            UiConfig(
                glossaryDotDiameterDp = 4.6f,
                glossaryDotSpacingDp = 10.5f,
                glossaryDotOffsetDp = 3.6f,
                glossaryDotColorHex = "#7EC89A",
                glossaryTextColorHex = "#1B7A43",
                glossaryUnderlineStyle = "dots",
                scrollBubbleOffsetXDp = 2f,
                scrollBubbleGapDp = 4f,
            ),
            UiConfig(),
        )
    }

    @Test
    fun dotsAtDoubledDefaultsAreRoundEvenlySpacedAndInsideSpan() {
        // Density 2: spacing 10.5dp = 21px, radius 2.3dp = 4.6px.
        val dots = glossaryDots(
            spans = listOf(GlossaryLineSpan(left = 10f, right = 80f, centerY = 100f)),
            spacingPx = GLOSSARY_DOT_SPACING_DP * 2f,
            radiusPx = GLOSSARY_DOT_DIAMETER_DP / 2f * 2f,
        )
        assertEquals(3, dots.size)
        dots.forEachIndexed { index, dot ->
            assertEquals(100f, dot.centerY, 0.001f)
            assertEquals(4.6f, dot.radius, 0.001f)
            assertTrue(dot.centerX - dot.radius >= 10f)
            assertTrue(dot.centerX + dot.radius <= 80f)
            if (index > 0) {
                assertEquals(21f, dot.centerX - dots[index - 1].centerX, 0.001f)
            }
        }
        assertEquals(14.6f, dots.first().centerX, 0.001f)
        assertEquals(56.6f, dots.last().centerX, 0.001f)
    }

    // ---- Parsing ----

    @Test
    fun nullAndEmptyMapGiveAllDefaults() {
        assertEquals(UiConfig(), parseUiConfig(null))
        assertEquals(UiConfig(), parseUiConfig(emptyMap()))
    }

    @Test
    fun fullValidMapIsReadAsGiven() {
        val config = parseUiConfig(
            mapOf(
                "glossaryDotDiameterDp" to 6L,
                "glossaryDotSpacingDp" to 14.5,
                "glossaryDotOffsetDp" to 5,
                "glossaryDotColorHex" to "#ff0000",
                "glossaryTextColorHex" to " #80112233 ",
                "glossaryUnderlineStyle" to "WAVY",
                "scrollBubbleOffsetXDp" to "7.5",
                "scrollBubbleGapDp" to 9.25f,
            ),
        )
        assertEquals(6f, config.glossaryDotDiameterDp, 0.001f)
        assertEquals(14.5f, config.glossaryDotSpacingDp, 0.001f)
        assertEquals(5f, config.glossaryDotOffsetDp, 0.001f)
        assertEquals("#FF0000", config.glossaryDotColorHex)
        assertEquals("#80112233", config.glossaryTextColorHex)
        assertEquals("wavy", config.glossaryUnderlineStyle)
        assertEquals(7.5f, config.scrollBubbleOffsetXDp, 0.001f)
        assertEquals(9.25f, config.scrollBubbleGapDp, 0.001f)
    }

    @Test
    fun outOfRangeNumbersAreClampedToBounds() {
        val low = parseUiConfig(
            mapOf(
                "glossaryDotDiameterDp" to 0.1,
                "glossaryDotSpacingDp" to 1.0,
                "glossaryDotOffsetDp" to -3.0,
                "scrollBubbleOffsetXDp" to -1.0,
                "scrollBubbleGapDp" to -2.0,
            ),
        )
        assertEquals(1.0f, low.glossaryDotDiameterDp, 0.001f)
        assertEquals(2.0f, low.glossaryDotSpacingDp, 0.001f)
        assertEquals(0.0f, low.glossaryDotOffsetDp, 0.001f)
        assertEquals(0.0f, low.scrollBubbleOffsetXDp, 0.001f)
        assertEquals(0.0f, low.scrollBubbleGapDp, 0.001f)
        val high = parseUiConfig(
            mapOf(
                "glossaryDotDiameterDp" to 99.0,
                "glossaryDotSpacingDp" to 99.0,
                "glossaryDotOffsetDp" to 99.0,
                "scrollBubbleOffsetXDp" to 99.0,
                "scrollBubbleGapDp" to 99.0,
            ),
        )
        assertEquals(12.0f, high.glossaryDotDiameterDp, 0.001f)
        assertEquals(24.0f, high.glossaryDotSpacingDp, 0.001f)
        assertEquals(12.0f, high.glossaryDotOffsetDp, 0.001f)
        assertEquals(40.0f, high.scrollBubbleOffsetXDp, 0.001f)
        assertEquals(40.0f, high.scrollBubbleGapDp, 0.001f)
    }

    @Test
    fun nanNonNumericAndWrongTypesFallBackPerField() {
        val config = parseUiConfig(
            mapOf(
                "glossaryDotDiameterDp" to Double.NaN,
                "glossaryDotSpacingDp" to "wide",
                "glossaryDotOffsetDp" to Double.POSITIVE_INFINITY,
                "scrollBubbleOffsetXDp" to true,
                "scrollBubbleGapDp" to " 6.5 ",
            ),
        )
        assertEquals(4.6f, config.glossaryDotDiameterDp, 0.001f)
        assertEquals(10.5f, config.glossaryDotSpacingDp, 0.001f)
        assertEquals(3.6f, config.glossaryDotOffsetDp, 0.001f)
        assertEquals(2f, config.scrollBubbleOffsetXDp, 0.001f)
        // The one valid field is still read.
        assertEquals(6.5f, config.scrollBubbleGapDp, 0.001f)
    }

    @Test
    fun validColorsAcceptedAndNormalizedInvalidFallBack() {
        assertEquals("#7EC89A", normalizeHexColor(" #7ec89a "))
        assertEquals("#80112233", normalizeHexColor("#80112233"))
        assertEquals(0xFF7EC89AL, parseHexColorOrNull("#7EC89A"))
        assertEquals(0x80112233L, parseHexColorOrNull("#80112233"))
        for (bad in listOf("7EC89A", "#12", "#GGGGGG", "#12345", "#1234567", "")) {
            assertNull(normalizeHexColor(bad))
            assertNull(parseHexColorOrNull(bad))
        }
        val config = parseUiConfig(
            mapOf(
                "glossaryDotColorHex" to "7EC89A",
                "glossaryTextColorHex" to 123456,
            ),
        )
        assertEquals("#7EC89A", config.glossaryDotColorHex)
        assertEquals("#1B7A43", config.glossaryTextColorHex)
    }

    @Test
    fun stylesAcceptedWithAliasAndUnknownFallsBackToDots() {
        fun style(value: Any?) =
            parseUiConfig(mapOf("glossaryUnderlineStyle" to value)).glossaryUnderlineStyle
        assertEquals("dots", style("dots"))
        assertEquals("dots", style("dotted"))
        assertEquals("dots", style(" DOTTED "))
        assertEquals("solid", style("Solid"))
        assertEquals("wavy", style("wavy"))
        assertEquals("dots", style("zigzag"))
        assertEquals("dots", style(42))
        assertEquals("dots", style(null))
    }

    @Test
    fun oneInvalidFieldAndUnknownFieldsDoNotAffectOthers() {
        val config = parseUiConfig(
            mapOf(
                "glossaryDotDiameterDp" to "huge",
                "glossaryDotSpacingDp" to 12.0,
                "someFutureField" to "ignored",
                "another" to 7,
            ),
        )
        assertEquals(4.6f, config.glossaryDotDiameterDp, 0.001f)
        assertEquals(12f, config.glossaryDotSpacingDp, 0.001f)
        assertEquals(UiConfig().glossaryTextColorHex, config.glossaryTextColorHex)
    }

    // ---- Cache and fallback ----

    @Test
    fun cacheRoundTripsAndCorruptOrPartialFallsBack() {
        val config = UiConfig(
            glossaryDotDiameterDp = 6f,
            glossaryDotSpacingDp = 14.5f,
            glossaryDotOffsetDp = 5f,
            glossaryDotColorHex = "#FF0000",
            glossaryTextColorHex = "#80112233",
            glossaryUnderlineStyle = "solid",
            scrollBubbleOffsetXDp = 7.5f,
            scrollBubbleGapDp = 9.25f,
        )
        assertEquals(config, decodeUiConfigCache(encodeUiConfigCache(config)))
        assertEquals(UiConfig(), decodeUiConfigCache(null))
        assertEquals(UiConfig(), decodeUiConfigCache(""))
        assertEquals(UiConfig(), decodeUiConfigCache("not a cache at all"))
        val partial = decodeUiConfigCache("glossaryDotDiameterDp=8.0\ngarbage line")
        assertEquals(8f, partial.glossaryDotDiameterDp, 0.001f)
        assertEquals(10.5f, partial.glossaryDotSpacingDp, 0.001f)
        val corrupt = decodeUiConfigCache("glossaryDotDiameterDp=wide")
        assertEquals(4.6f, corrupt.glossaryDotDiameterDp, 0.001f)
    }

    @Test
    fun failedRemoteKeepsCacheAndNoCacheKeepsDefaults() {
        val cached = UiConfig(glossaryDotDiameterDp = 8f)
        val remote = UiConfig(glossaryDotDiameterDp = 9f)
        assertEquals(remote, chooseUiConfig(remote, cached))
        assertEquals(cached, chooseUiConfig(null, cached))
        assertEquals(UiConfig(), chooseUiConfig(null, null))
        assertEquals(remote, chooseUiConfig(remote, null))
    }

    // ---- Source checks ----

    @Test
    fun glossaryAndViewsUseConfigValues() {
        val helper = mainSource("com/galmerom/botbekalut/ui/GlossaryUnderline.kt")
        assertTrue(helper.contains("LocalUiConfig.current"))
        assertTrue(helper.contains("config.glossaryDotDiameterDp"))
        assertTrue(helper.contains("config.glossaryDotSpacingDp"))
        assertTrue(helper.contains("config.glossaryDotOffsetDp"))
        assertTrue(helper.contains("config.glossaryDotColorHex"))
        assertTrue(helper.contains("config.glossaryUnderlineStyle"))
        assertTrue(helper.contains("\"solid\" ->"))
        assertTrue(helper.contains("\"wavy\" ->"))
        assertTrue(helper.contains("drawCircle"))
        listOf("MessageView.kt", "TableView.kt").forEach { name ->
            val source = mainSource("com/galmerom/botbekalut/ui/$name")
            assertTrue(source.contains("LocalUiConfig.current.glossaryTextColorHex"))
            assertTrue(source.contains("glossaryTextColor"))
            assertTrue(source.contains("glossaryDottedUnderline(annotated, textLayout)"))
        }
    }

    @Test
    fun scrollbarBubbleUsesConfigAndStillHasNoPointerInput() {
        val scrollbar = mainSource("com/galmerom/botbekalut/ui/FeedScrollbar.kt")
        assertTrue(scrollbar.contains("uiConfig.scrollBubbleOffsetXDp"))
        assertTrue(scrollbar.contains("uiConfig.scrollBubbleGapDp"))
        val bubble = scrollbar.substringAfter("scrollPercentVisible(scrollable")
        assertFalse(bubble.contains("pointerInput"))
    }

    @Test
    fun configIsReadFromConfigUiAndProvidedAtRoot() {
        val repo = mainSource("com/galmerom/botbekalut/data/FirestoreRepository.kt")
        assertTrue(repo.contains("db.collection(\"config\").document(\"ui\")"))
        val app = mainSource("com/galmerom/botbekalut/ui/BotBekalutApp.kt")
        assertTrue(app.contains("CompositionLocalProvider("))
        assertTrue(app.contains("LocalUiConfig provides uiConfig,"))
        assertTrue(app.contains("LocalAnnotations provides LocalAnnotationsUi("))
        assertTrue(app.contains("viewModel.refreshUiConfig()"))
        val store = mainSource("com/galmerom/botbekalut/data/UiConfigStore.kt")
        assertTrue(store.contains("bot_bekalut_ui_config"))
    }

    @Test
    fun versionIs1021AndSigningStillReadsKeystoreProperties() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 26"))
        assertTrue(gradle.contains("versionName = \"1.1.2\""))
        assertTrue(gradle.contains("keystore.properties"))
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
