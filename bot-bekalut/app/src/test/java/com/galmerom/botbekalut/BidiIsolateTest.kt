package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.BIDI_LRI
import com.galmerom.botbekalut.domain.BIDI_PDI
import com.galmerom.botbekalut.domain.ltrIsolate
import com.galmerom.botbekalut.domain.wrapEmbeddedLtrRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BidiIsolateTest {
    @Test
    fun isolateWrappingIsIdempotent() {
        val sentence = "עלה כ-+3.7% ועוד ${'$'}16.5 ו-₪12."
        val once = wrapEmbeddedLtrRuns(sentence)
        val twice = wrapEmbeddedLtrRuns(once)
        assertEquals(once, twice)
    }

    @Test
    fun hebrewSentenceWrapsSignedPercentWithoutFlippingPrefix() {
        val line = "מדד עלה כ-+1.3%."
        val wrapped = wrapEmbeddedLtrRuns(line)
        val isolated = ltrIsolate("+1.3%")
        assertTrue(wrapped.contains("כ-$isolated"))
        assertTrue(wrapped.indexOf("כ-") < wrapped.indexOf(BIDI_LRI))
    }

    @Test
    fun publisherIsolatesAreNotDoubleWrapped() {
        val publisher = "עלה ${BIDI_LRI}+1.3%${BIDI_PDI} לכ"
        assertEquals(publisher, wrapEmbeddedLtrRuns(publisher))
        assertEquals("${BIDI_LRI}+1.3%${BIDI_PDI}", ltrIsolate("${BIDI_LRI}+1.3%${BIDI_PDI}"))
    }

    @Test
    fun unicodeAndAsciiMinusPercentsAreWrapped() {
        assertTrue(wrapEmbeddedLtrRuns("ירד −0.4%").contains(ltrIsolate("−0.4%")))
        assertTrue(wrapEmbeddedLtrRuns("ירד -2%").contains(ltrIsolate("-2%")))
        assertTrue(wrapEmbeddedLtrRuns("סכום ₪12").contains(ltrIsolate("₪12")))
        assertTrue(wrapEmbeddedLtrRuns("שינוי (-0.4%)").contains(ltrIsolate("-0.4%")))
    }

    @Test
    fun hyphenInHebrewPrefixOrDateIsNotWrapped() {
        val cases = listOf(
            "החל מ-2026",
            "עד ל-30\$ בלבד",
            "לכ-5,130 נקודות",
            "2026-12-15",
            "03-1234567",
            "14-12",
        )
        cases.forEach { original ->
            assertEquals("must not wrap: $original", original, wrapEmbeddedLtrRuns(original))
        }
    }

    @Test
    fun negativeAfterSpaceOrParenStillWraps() {
        assertTrue(wrapEmbeddedLtrRuns("ירד -2% היום").contains(ltrIsolate("-2%")))
        assertTrue(wrapEmbeddedLtrRuns("כ-+3.7%").contains(ltrIsolate("+3.7%")))
    }
}