package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.DecorativeLineColor
import com.galmerom.botbekalut.domain.DecorativeLineStyle
import com.galmerom.botbekalut.domain.blankLinesBeforeEachBlock
import com.galmerom.botbekalut.domain.blocksToPlain
import com.galmerom.botbekalut.domain.parseDecorativeLineMarker
import com.galmerom.botbekalut.domain.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecorativeLineTest {

    @Test
    fun everyHebrewStyleParses() {
        assertEquals(DecorativeLineStyle.Thin, parseDecorativeLineMarker("{קו}")?.style)
        assertEquals(DecorativeLineStyle.Thick, parseDecorativeLineMarker("{קו:עבה}")?.style)
        assertEquals(DecorativeLineStyle.Wave, parseDecorativeLineMarker("{קו:גל}")?.style)
        assertEquals(DecorativeLineStyle.Arc, parseDecorativeLineMarker("{קו:קשת}")?.style)
        assertEquals(DecorativeLineStyle.Gradient, parseDecorativeLineMarker("{קו:גרדיאנט}")?.style)
        assertNull(parseDecorativeLineMarker("{קו}")?.color)
    }

    @Test
    fun everyEnglishAliasParses() {
        assertEquals(DecorativeLineStyle.Thin, parseDecorativeLineMarker("{line}")?.style)
        assertEquals(DecorativeLineStyle.Thick, parseDecorativeLineMarker("{line:thick}")?.style)
        assertEquals(DecorativeLineStyle.Wave, parseDecorativeLineMarker("{line:wave}")?.style)
        assertEquals(DecorativeLineStyle.Arc, parseDecorativeLineMarker("{line:arc}")?.style)
        assertEquals(DecorativeLineStyle.Gradient, parseDecorativeLineMarker("{line:gradient}")?.style)
    }

    @Test
    fun everyColorParsesInHebrewAndEnglish() {
        val cases = listOf(
            "אדום" to DecorativeLineColor.Red,
            "red" to DecorativeLineColor.Red,
            "ירוק" to DecorativeLineColor.Green,
            "green" to DecorativeLineColor.Green,
            "כחול" to DecorativeLineColor.Blue,
            "blue" to DecorativeLineColor.Blue,
            "צהוב" to DecorativeLineColor.Yellow,
            "yellow" to DecorativeLineColor.Yellow,
            "אפור" to DecorativeLineColor.Gray,
            "gray" to DecorativeLineColor.Gray,
        )
        cases.forEach { (name, color) ->
            val hebrew = parseDecorativeLineMarker("{קו:$name}")
            assertEquals(color, hebrew?.color)
            assertEquals(DecorativeLineStyle.Thin, hebrew?.style)
            assertEquals(color, parseDecorativeLineMarker("{line:$name}")?.color)
        }
    }

    @Test
    fun styleAndColorCombine() {
        val wave = parseDecorativeLineMarker("{קו:גל-ירוק}")
        assertEquals(DecorativeLineStyle.Wave, wave?.style)
        assertEquals(DecorativeLineColor.Green, wave?.color)
        val gradient = parseDecorativeLineMarker("{קו:גרדיאנט-אדום}")
        assertEquals(DecorativeLineStyle.Gradient, gradient?.style)
        assertEquals(DecorativeLineColor.Red, gradient?.color)
        val english = parseDecorativeLineMarker("{line:arc-blue}")
        assertEquals(DecorativeLineStyle.Arc, english?.style)
        assertEquals(DecorativeLineColor.Blue, english?.color)
        val thick = parseDecorativeLineMarker("{line:thick-gray}")
        assertEquals(DecorativeLineStyle.Thick, thick?.style)
        assertEquals(DecorativeLineColor.Gray, thick?.color)
    }

    @Test
    fun unknownOrMalformedMarkersAreNotMarkers() {
        assertNull(parseDecorativeLineMarker("{קו:סגול}"))
        assertNull(parseDecorativeLineMarker("{קו:גל-גל}"))
        assertNull(parseDecorativeLineMarker("{קו:אדום-כחול}"))
        assertNull(parseDecorativeLineMarker("{קו:}"))
        assertNull(parseDecorativeLineMarker("{משהו}"))
        assertNull(parseDecorativeLineMarker("קו"))
        assertNull(parseDecorativeLineMarker("{קו} ועוד טקסט"))
        assertNull(parseDecorativeLineMarker(""))
    }

    @Test
    fun markerRightAfterHeadingAttachesToHeading() {
        val blocks = parseMarkdown("## כותרת\n{קו:גל-ירוק}\n\nגוף")
        assertEquals(2, blocks.size)
        val heading = blocks[0] as Block.Heading
        assertEquals(DecorativeLineStyle.Wave, heading.decorativeLine?.style)
        assertEquals(DecorativeLineColor.Green, heading.decorativeLine?.color)
        assertTrue(blocksToPlain(blocks).contains("כותרת"))
        assertTrue(!blocksToPlain(blocks).contains("קו"))
    }

    @Test
    fun markerWorksForEveryHeadingLevel() {
        for (level in 1..6) {
            val blocks = parseMarkdown("${"#".repeat(level)} כותרת\n{line:thick}\n\nגוף")
            val heading = blocks[0] as Block.Heading
            assertEquals(level, heading.level)
            assertEquals(DecorativeLineStyle.Thick, heading.decorativeLine?.style)
        }
    }

    @Test
    fun markerThatDoesNotFollowHeadingStaysPlainText() {
        val blocks = parseMarkdown("גוף\n\n{קו}\n\nעוד גוף")
        assertTrue(blocks.none { it is Block.Heading })
        assertTrue(blocksToPlain(blocks).contains("{קו}"))

        val afterBlank = parseMarkdown("## כותרת\n\n{קו}\n\nגוף")
        val heading = afterBlank[0] as Block.Heading
        assertNull(heading.decorativeLine)
        assertTrue(blocksToPlain(afterBlank).contains("{קו}"))
    }

    @Test
    fun existingRuleStillWorksAndHeadingWithoutMarkerIsUnchanged() {
        val blocks = parseMarkdown("## כותרת\n\nא\n\n---\n\nב")
        assertNull((blocks[0] as Block.Heading).decorativeLine)
        assertTrue(blocks.any { it is Block.Rule })
    }

    @Test
    fun markerDoesNotShiftBlankLineSpacing() {
        val markdown = "## כותרת\n{קו}\n\n\nגוף"
        val blocks = parseMarkdown(markdown)
        val gaps = blankLinesBeforeEachBlock(markdown)
        assertEquals(blocks.size, gaps.size)
        assertEquals(2, gaps[1])
    }
}
